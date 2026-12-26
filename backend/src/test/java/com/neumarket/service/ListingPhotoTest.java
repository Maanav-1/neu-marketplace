package com.neumarket.service;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.options.BlobParallelUploadOptions;
import com.neumarket.enums.ListingStatus;
import com.neumarket.exception.BadRequestException;
import com.neumarket.model.Listing;
import com.neumarket.model.ListingImage;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import com.neumarket.support.TestPhotos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ListingPhotoTest extends IntegrationTest {

  @Autowired private ImageService imageService;
  @Autowired private ImageStorageService imageStorageService;
  @Autowired private TransactionTemplate transaction;

  private User owner;
  private Listing listing;
  private Map<String, BlobClient> storage;

  @BeforeEach
  void createListing() {
    owner = verifiedUser("owner@example.com");
    listing = listing(owner, ListingStatus.ACTIVE);
    storage = fakeStorage();
  }

  private static MockMultipartFile photo() {
    return new MockMultipartFile("files", "photo.jpg", "image/jpeg", TestPhotos.jpeg());
  }

  private ResultActions upload(MockMultipartFile... files) throws Exception {
    MockMultipartHttpServletRequestBuilder request = multipart("/api/listings/" + listing.getId() + "/images");
    for (MockMultipartFile file : files) {
      request.file(file);
    }
    return mvc.perform(request.header("Authorization", "Bearer " + tokenFor(owner)));
  }

  private ListingImage savedPhoto(String blobName) {
    return photo(listing, storageUrl(blobName), 1);
  }

  @Test
  void fivePhotosAreAcceptedInOrderAndASixthIsRefused() throws Exception {
    upload(photo(), photo()).andExpect(status().isCreated())
        .andExpect(jsonPath("$[0].displayOrder").value(1))
        .andExpect(jsonPath("$[1].displayOrder").value(2));
    upload(photo(), photo(), photo()).andExpect(status().isCreated())
        .andExpect(jsonPath("$[2].displayOrder").value(5));

    upload(photo()).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("A listing can have at most 5 photos"));
    assertThat(images.count()).isEqualTo(5);
    assertThat(storage).hasSize(5);
  }

  @Test
  void sixPhotosAtOnceAreRefusedBeforeUploadingAny() throws Exception {
    upload(Collections.nCopies(6, photo()).toArray(MockMultipartFile[]::new)).andExpect(status().isBadRequest());

    assertThat(images.count()).isZero();
    verifyNoInteractions(blobContainer);
  }

  @Test
  void uploadsMadeInParallelCannotExceedTheLimit() {
    List<MultipartFile> twoPhotos = List.of(photo(), photo());
    AtomicInteger refused = new AtomicInteger();

    IntStream.range(0, 4).parallel().forEach(i -> {
      try {
        imageService.uploadImages(listing.getId(), twoPhotos, owner.getId());
      } catch (BadRequestException e) {
        refused.incrementAndGet();
      }
    });

    assertThat(images.count()).isEqualTo(4);
    assertThat(refused).hasValue(2);
  }

  @Test
  void aFileThatOnlyClaimsToBeAPhotoStopsTheWholeUploadBeforeItStarts() throws Exception {
    MockMultipartFile page = new MockMultipartFile("files", "photo.jpg", "image/jpeg", "<html>".getBytes());

    upload(photo(), page).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid file type. Allowed: JPEG, PNG, WebP"));

    assertThat(images.count()).isZero();
    verifyNoInteractions(blobContainer);
  }

  @Test
  void theServerChoosesTheStoredNameAndType() throws Exception {
    byte[] png = TestPhotos.encode(TestPhotos.fourColours(10, 10), "png");

    upload(new MockMultipartFile("files", "../page.html", "text/html", png)).andExpect(status().isCreated());

    String blobName = storage.keySet().iterator().next();
    assertThat(blobName).matches("listing-" + listing.getId() + "/[0-9a-f-]{36}\\.jpg");
    verify(storage.get(blobName)).uploadWithResponse(
        argThat((BlobParallelUploadOptions options) -> options.getHeaders().getContentType().equals("image/jpeg")),
        isNull(), isNull());
  }

  @Test
  void aStrangerCannotUpload() throws Exception {
    owner = verifiedUser("other@example.com");

    upload(photo()).andExpect(status().isForbidden());

    verifyNoInteractions(blobContainer);
  }

  @Test
  void filesAlreadyUploadedAreRemovedWhenALaterUploadFails() throws Exception {
    BlobClient first = mock(BlobClient.class);
    BlobClient second = mock(BlobClient.class);
    when(first.getBlobUrl()).thenReturn(storageUrl("first.jpg"));
    when(second.getBlobUrl()).thenReturn(storageUrl("second.jpg"));
    when(blobContainer.getBlobClient(anyString())).thenAnswer(call -> switch (call.<String>getArgument(0)) {
      case "first.jpg" -> first;
      case "second.jpg" -> second;
      default -> mockingDetails(first).getInvocations().isEmpty() ? first : second;
    });
    doThrow(new IllegalStateException("storage is down"))
        .when(second).uploadWithResponse(any(BlobParallelUploadOptions.class), isNull(), isNull());

    upload(photo(), photo()).andExpect(status().isInternalServerError());

    assertThat(images.count()).isZero();
    verify(first).deleteIfExists();
    verify(second).deleteIfExists();
  }

  @Test
  void uploadedFileIsRemovedWhenTheDatabaseRefusesIt() throws Exception {
    BlobClient blob = mock(BlobClient.class);
    when(blob.getBlobUrl()).thenReturn(storageUrl("x".repeat(300) + ".jpg")); // Too long for the column
    when(blobContainer.getBlobClient(anyString())).thenReturn(blob);

    upload(photo()).andExpect(status().isInternalServerError());

    assertThat(images.count()).isZero();
    verify(blob).deleteIfExists();
  }

  @Test
  void deletingAPhotoRemovesItsFile() throws Exception {
    ListingImage image = savedPhoto("listing-1/photo.jpg");

    mvc.perform(as(owner, delete("/api/images/" + image.getId()))).andExpect(status().isOk());

    assertThat(images.count()).isZero();
    verify(storage.get("listing-1/photo.jpg")).deleteIfExists();
  }

  @Test
  void onlyTheOwnerCanDeleteAPhoto() throws Exception {
    ListingImage image = savedPhoto("listing-1/photo.jpg");

    mvc.perform(as(verifiedUser("other@example.com"), delete("/api/images/" + image.getId())))
        .andExpect(status().isForbidden());

    assertThat(images.count()).isEqualTo(1);
    verifyNoInteractions(blobContainer);
  }

  @Test
  void storedFileIsKeptWhenTheDatabaseChangeRollsBack() {
    transaction.executeWithoutResult(status -> {
      imageStorageService.deleteAfterCommit(storageUrl("listing-1/photo.jpg"));
      verify(blobContainer, never()).getBlobClient(anyString()); // Nothing happens before the commit
      status.setRollbackOnly();
    });

    verifyNoInteractions(blobContainer);
  }
}
