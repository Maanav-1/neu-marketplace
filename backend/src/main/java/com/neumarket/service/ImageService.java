package com.neumarket.service;

import com.neumarket.dto.response.ListingResponse;
import com.neumarket.enums.ListingStatus;
import com.neumarket.exception.BadRequestException;
import com.neumarket.exception.ForbiddenException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.image.ImageProcessor;
import com.neumarket.model.Listing;
import com.neumarket.model.ListingImage;
import com.neumarket.repository.ListingImageRepository;
import com.neumarket.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageService {

  private final ListingRepository listingRepository;
  private final ListingImageRepository listingImageRepository;
  private final ImageStorageService imageStorageService;
  private final ImageProcessor imageProcessor;
  private final TransactionTemplate transactionTemplate;

  @Value("${app.images.max-file-size-mb:5}")
  private int maxFileSizeMb;

  @Value("${app.images.max-per-listing:5}")
  private int maxPerListing;

  public List<ListingResponse.ImageResponse> uploadImages(Long listingId, List<MultipartFile> files, Long userId) {
    // Checked again below with the listing locked. Checking first avoids processing photos for nothing.
    checkOwner(listingRepository.findNotDeletedById(listingId), listingId, userId);
    checkPhotoLimit(files.size());
    files.forEach(this::validateFile);

    // Slow, so it is done before the transaction takes a database connection and locks the listing
    List<byte[]> photos = files.stream().map(this::process).toList();

    return transactionTemplate.execute(status -> storePhotos(listingId, photos, userId));
  }

  private List<ListingResponse.ImageResponse> storePhotos(Long listingId, List<byte[]> photos, Long userId) {
    // Locked, so two uploads at the same time cannot both pass the photo limit
    Listing listing = checkOwner(listingRepository.findNotDeletedByIdForUpdate(listingId), listingId, userId);
    List<ListingImage> existing = listingImageRepository.findByListingIdForUpdate(listingId);
    checkPhotoLimit(existing.size() + photos.size());

    List<ListingResponse.ImageResponse> uploadedImages = new ArrayList<>();
    int displayOrder = existing.stream().mapToInt(ListingImage::getDisplayOrder).max().orElse(0);

    for (byte[] photo : photos) {
      String imageUrl = imageStorageService.uploadJpeg(photo, "listing-" + listingId + "/" + UUID.randomUUID() + ".jpg");
      displayOrder++;

      ListingImage image = ListingImage.builder()
          .listing(listing)
          .imageUrl(imageUrl)
          .displayOrder(displayOrder)
          .build();

      ListingImage saved = listingImageRepository.save(image);
      uploadedImages.add(ListingResponse.ImageResponse.builder()
          .id(saved.getId())
          .imageUrl(saved.getImageUrl())
          .displayOrder(saved.getDisplayOrder())
          .build());
    }

    return uploadedImages;
  }

  @Transactional
  public void deleteImage(Long imageId, Long userId) {
    ListingImage image = listingImageRepository.findById(imageId)
        .filter(img -> img.getListing().getStatus() != ListingStatus.DELETED)
        .orElseThrow(() -> new ResourceNotFoundException("Image", "id", imageId));

    if (!image.getListing().getUser().getId().equals(userId)) {
      throw new ForbiddenException("You can only delete images from your own listings");
    }

    listingImageRepository.delete(image);
    imageStorageService.deleteAfterCommit(image.getImageUrl());
    log.info("Image deleted: {}", imageId);
  }

  private Listing checkOwner(Optional<Listing> found, Long listingId, Long userId) {
    Listing listing = found.orElseThrow(() -> new ResourceNotFoundException("Listing", "id", listingId));
    if (!listing.getUser().getId().equals(userId)) {
      throw new ForbiddenException("You can only upload images to your own listings");
    }
    return listing;
  }

  private void checkPhotoLimit(int count) {
    if (count > maxPerListing) {
      throw new BadRequestException("A listing can have at most " + maxPerListing + " photos");
    }
  }

  private void validateFile(MultipartFile file) {
    if (file.isEmpty()) {
      throw new BadRequestException("File is empty");
    }
    long maxBytes = (long) maxFileSizeMb * 1024 * 1024;
    if (file.getSize() > maxBytes) {
      throw new BadRequestException("File size exceeds maximum limit of " + maxFileSizeMb + "MB");
    }
  }

  private byte[] process(MultipartFile file) {
    try {
      return imageProcessor.toStoredJpeg(file.getBytes());
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read the uploaded file", e);
    }
  }
}
