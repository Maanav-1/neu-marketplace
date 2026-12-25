package com.neumarket.service;

import com.neumarket.dto.response.ListingResponse;
import com.neumarket.enums.ListingStatus;
import com.neumarket.exception.BadRequestException;
import com.neumarket.exception.ForbiddenException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.model.Listing;
import com.neumarket.model.ListingImage;
import com.neumarket.repository.ListingImageRepository;
import com.neumarket.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageService {

  private final ListingRepository listingRepository;
  private final ListingImageRepository listingImageRepository;
  private final ImageStorageService imageStorageService;

  @Value("${app.images.max-file-size-mb:5}")
  private int maxFileSizeMb;

  @Value("${app.images.max-per-listing:5}")
  private int maxPerListing;

  private static final List<String> ALLOWED_CONTENT_TYPES = Arrays.asList(
      "image/jpeg", "image/jpg", "image/png", "image/webp"
  );

  @Transactional
  public List<ListingResponse.ImageResponse> uploadImages(Long listingId, List<MultipartFile> files, Long userId) {
    // Locked, so two uploads at the same time cannot both pass the photo limit
    Listing listing = listingRepository.findNotDeletedByIdForUpdate(listingId)
        .orElseThrow(() -> new ResourceNotFoundException("Listing", "id", listingId));

    if (!listing.getUser().getId().equals(userId)) {
      throw new ForbiddenException("You can only upload images to your own listings");
    }

    List<ListingImage> existing = listingImageRepository.findByListingIdForUpdate(listingId);
    if (existing.size() + files.size() > maxPerListing) {
      throw new BadRequestException("A listing can have at most " + maxPerListing + " photos");
    }
    files.forEach(this::validateFile); // All of them before uploading any

    List<ListingResponse.ImageResponse> uploadedImages = new ArrayList<>();
    int displayOrder = existing.stream().mapToInt(ListingImage::getDisplayOrder).max().orElse(0);

    for (MultipartFile file : files) {
      String imageUrl = imageStorageService.upload(file, generateFilename(file, listingId));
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

  private void validateFile(MultipartFile file) {
    if (file.isEmpty()) {
      throw new BadRequestException("File is empty");
    }

    long maxBytes = (long) maxFileSizeMb * 1024 * 1024;
    if (file.getSize() > maxBytes) {
      throw new BadRequestException("File size exceeds maximum limit of " + maxFileSizeMb + "MB");
    }

    String contentType = file.getContentType();
    if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
      throw new BadRequestException("Invalid file type. Allowed: JPEG, PNG, WebP");
    }
  }

  private String generateFilename(MultipartFile file, Long listingId) {
    String originalFilename = file.getOriginalFilename();
    String extension = "";
    if (originalFilename != null && originalFilename.contains(".")) {
      extension = originalFilename.substring(originalFilename.lastIndexOf("."));
    }
    return "listing-" + listingId + "/" + UUID.randomUUID() + extension;
  }
}