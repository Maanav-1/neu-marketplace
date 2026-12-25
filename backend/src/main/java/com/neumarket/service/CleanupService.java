package com.neumarket.service;

import com.neumarket.repository.ListingRepository;
import com.neumarket.repository.SavedItemRepository;
import com.neumarket.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Slf4j
public class CleanupService {

  private final UserRepository userRepository;
  private final ListingRepository listingRepository;
  private final SavedItemRepository savedItemRepository;
  private final ImageStorageService imageStorageService;
  private final TransactionTemplate transactionTemplate;

  @Value("${app.cleanup.unverified-user-expiry-hours:24}")
  private int unverifiedUserExpiryHours;

  @Value("${app.cleanup.purge-deleted-listings-days:30}")
  private int purgeDeletedListingsDays;

  /**
   * Delete unverified users who signed up more than 24 hours ago, unless they have listings,
   * conversations or reports
   * Runs every 30 minutes
   */
  @Scheduled(fixedRate = 1800000) // 30 minutes in milliseconds
  public void cleanupUnverifiedUsers() {
    LocalDateTime cutoffTime = LocalDateTime.now().minusHours(unverifiedUserExpiryHours);

    int deletedCount = forEachInItsOwnTransaction(
        "unverified user", userRepository.findRemovableUnverifiedUserIds(cutoffTime), this::deleteUnverifiedUser);

    if (deletedCount > 0) {
      log.info("Cleanup: Deleted {} unverified users older than {} hours",
          deletedCount, unverifiedUserExpiryHours);
    }
  }

  /**
   * Clear expired verification codes (keep user, just clear the code)
   * Runs every hour
   */
  @Scheduled(fixedRate = 3600000) // 1 hour in milliseconds
  @Transactional
  public void cleanupExpiredCodes() {
    LocalDateTime now = LocalDateTime.now();

    int verificationCodes = userRepository.clearExpiredVerificationCodes(now);
    int resetCodes = userRepository.clearExpiredPasswordResetCodes(now);

    if (verificationCodes > 0 || resetCodes > 0) {
      log.info("Cleanup: Cleared {} expired verification codes, {} expired reset codes",
          verificationCodes, resetCodes);
    }
  }

  /**
   * Mark expired listings as EXPIRED
   * Runs daily at 2 AM
   */
  @Scheduled(cron = "0 0 2 * * ?") // 2:00 AM every day
  @Transactional
  public void cleanupExpiredListings() {
    LocalDateTime now = LocalDateTime.now();

    int expiredCount = listingRepository.markExpiredListings(now);

    if (expiredCount > 0) {
      log.info("Cleanup: Marked {} listings as expired", expiredCount);
    }
  }

  /**
   * Permanently delete listings that have been in DELETED status for longer than
   * app.cleanup.purge-deleted-listings-days, with their photos, chats and saves.
   * Active and sold listings are never touched.
   * Runs daily at 3 AM
   */
  @Scheduled(cron = "0 0 3 * * ?") // 3:00 AM every day
  public void purgeDeletedListings() {
    LocalDateTime cutoffTime = LocalDateTime.now().minusDays(purgeDeletedListingsDays);

    int purgedCount = forEachInItsOwnTransaction(
        "deleted listing", listingRepository.findIdsDeletedBefore(cutoffTime), this::purgeListing);

    if (purgedCount > 0) {
      log.info("Cleanup: Permanently deleted {} old listings", purgedCount);
    }
  }

  private void deleteUnverifiedUser(Long userId) {
    savedItemRepository.deleteAllByUserId(userId);
    userRepository.deleteUnverifiedById(userId);
  }

  private void purgeListing(Long listingId) {
    listingRepository.findDeletedByIdForUpdate(listingId).ifPresent(listing -> {
      listing.getImages().forEach(image -> imageStorageService.deleteAfterCommit(image.getImageUrl()));
      // Cascades to the listing's photos, saves, conversations and their messages
      listingRepository.delete(listing);
    });
  }

  /**
   * Runs the action once per id. One failure is logged and does not undo or stop the others.
   *
   * @return how many succeeded
   */
  private int forEachInItsOwnTransaction(String description, List<Long> ids, Consumer<Long> action) {
    int succeeded = 0;
    for (Long id : ids) {
      try {
        transactionTemplate.executeWithoutResult(status -> action.accept(id));
        succeeded++;
      } catch (RuntimeException e) {
        log.error("Cleanup: Could not remove {} {}", description, id, e);
      }
    }
    return succeeded;
  }
}
