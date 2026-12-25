package com.neumarket.service;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobUrlParts;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.options.BlobParallelUploadOptions;
import com.neumarket.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Stores photo files in Azure Blob Storage and keeps them in step with the database. Storage
 * cannot take part in a database transaction, so both methods require one and wait for its result:
 * uploads are removed again if it rolls back, and deletions only happen once it has committed.
 */
@Service
@Slf4j
public class ImageStorageService {

  // Absent in development, where uploads get a placeholder URL instead
  @Autowired(required = false)
  private BlobContainerClient blobContainerClient;

  @Value("${azure.storage.container-name:listings-images}")
  private String containerName;

  /**
   * Uploads a file and returns its public URL.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public String upload(MultipartFile file, String filename) {
    if (blobContainerClient == null) {
      return "https://placeholder.com/images/" + filename;
    }

    BlobClient blobClient = blobContainerClient.getBlobClient(filename);
    String url = blobClient.getBlobUrl();
    // Registered before uploading, so a file left behind by a half-finished upload is removed too
    deleteIfRolledBack(url);

    try {
      BlobHttpHeaders headers = new BlobHttpHeaders()
          .setContentType(file.getContentType())
          .setCacheControl("public, max-age=2592000, immutable");

      blobClient.uploadWithResponse(
          new BlobParallelUploadOptions(file.getInputStream(), file.getSize()).setHeaders(headers),
          null,
          null
      );
      log.info("Uploaded image: {}", filename);
      return url;
    } catch (IOException e) {
      log.error("Failed to upload image to Azure", e);
      throw new BadRequestException("Failed to upload image");
    }
  }

  /**
   * Deletes the file once the current transaction has committed, and not at all if it fails.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void deleteAfterCommit(String imageUrl) {
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        delete(imageUrl);
      }
    });
  }

  private void deleteIfRolledBack(String imageUrl) {
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCompletion(int status) {
        if (status == STATUS_ROLLED_BACK) {
          delete(imageUrl);
        }
      }
    });
  }

  /** A failure is only logged: the database is already final, and a leftover file does no harm. */
  private void delete(String imageUrl) {
    if (blobContainerClient == null) {
      return;
    }
    try {
      BlobUrlParts parts = BlobUrlParts.parse(imageUrl);
      if (!containerName.equals(parts.getBlobContainerName())) {
        return; // Not one of our files, e.g. a development placeholder
      }
      // parts.getBlobName() decodes the URL, where "listing-1/a.jpg" is written "listing-1%2Fa.jpg"
      if (blobContainerClient.getBlobClient(parts.getBlobName()).deleteIfExists()) {
        log.info("Deleted image file: {}", parts.getBlobName());
      } else {
        log.warn("Image file was already gone: {}", parts.getBlobName());
      }
    } catch (Exception e) {
      log.error("Failed to delete image file: {}", imageUrl, e);
    }
  }
}
