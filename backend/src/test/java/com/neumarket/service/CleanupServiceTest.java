package com.neumarket.service;

import com.azure.storage.blob.BlobClient;
import com.neumarket.enums.ListingStatus;
import com.neumarket.enums.ReportReason;
import com.neumarket.enums.ReportType;
import com.neumarket.model.Conversation;
import com.neumarket.model.Listing;
import com.neumarket.model.ListingImage;
import com.neumarket.model.Message;
import com.neumarket.model.Report;
import com.neumarket.model.SavedItem;
import com.neumarket.model.User;
import com.neumarket.repository.ConversationRepository;
import com.neumarket.repository.ListingImageRepository;
import com.neumarket.repository.MessageRepository;
import com.neumarket.repository.ReportRepository;
import com.neumarket.repository.SavedItemRepository;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

class CleanupServiceTest extends IntegrationTest {

  @Autowired private CleanupService cleanupService;
  @Autowired private ListingImageRepository images;
  @Autowired private ConversationRepository conversations;
  @Autowired private MessageRepository messages;
  @Autowired private SavedItemRepository savedItems;
  @Autowired private ReportRepository reports;

  private User seller;
  private User buyer;
  private Map<String, BlobClient> storage;

  @BeforeEach
  void createUsers() {
    seller = verifiedUser("seller@example.com");
    buyer = verifiedUser("buyer@example.com");
    storage = fakeStorage();
  }

  // ==================== DELETED LISTINGS ====================

  /** A listing with a photo, a chat and a save, last changed the given number of days ago. */
  private Listing usedListing(ListingStatus status, int daysAgo) {
    Listing listing = listing(seller, status);
    images.save(ListingImage.builder().listing(listing).imageUrl(storageUrl(photoName(listing))).build());
    Conversation conversation = conversations.save(
        Conversation.builder().listing(listing).buyer(buyer).seller(seller).build());
    messages.save(Message.builder().conversation(conversation).sender(buyer).content("Hi").build());
    savedItems.save(SavedItem.builder().user(buyer).listing(listing).build());
    jdbc.update("UPDATE listings SET updated_at = ? WHERE id = ?", LocalDateTime.now().minusDays(daysAgo), listing.getId());
    return listing;
  }

  private static String photoName(Listing listing) {
    return "listing-" + listing.getId() + "/photo.jpg";
  }

  @Test
  void oldDeletedListingIsPurgedWithEverythingAttachedToIt() {
    Listing listing = usedListing(ListingStatus.DELETED, 31);

    cleanupService.purgeDeletedListings();

    assertThat(listings.count()).isZero();
    assertThat(images.count()).isZero();
    assertThat(conversations.count()).isZero();
    assertThat(messages.count()).isZero();
    assertThat(savedItems.count()).isZero();
    assertThat(users.count()).isEqualTo(2);
    verify(storage.get(photoName(listing))).deleteIfExists();
  }

  @Test
  void recentlyDeletedActiveAndSoldListingsAreKept() {
    usedListing(ListingStatus.DELETED, 29);
    usedListing(ListingStatus.ACTIVE, 4000);
    usedListing(ListingStatus.SOLD, 4000);
    usedListing(ListingStatus.EXPIRED, 4000);

    cleanupService.purgeDeletedListings();

    assertThat(listings.count()).isEqualTo(4);
    assertThat(images.count()).isEqualTo(4);
    assertThat(storage).isEmpty();
  }

  @Test
  void oneListingThatCannotBePurgedDoesNotStopTheOthers() {
    Listing stuck = usedListing(ListingStatus.DELETED, 31);
    Listing other = usedListing(ListingStatus.DELETED, 31);
    // A row in another table that the purge knows nothing about makes the database refuse the delete
    jdbc.execute("CREATE TABLE purge_blocker (listing_id BIGINT REFERENCES listings(id))");
    try {
      jdbc.update("INSERT INTO purge_blocker VALUES (?)", stuck.getId());

      cleanupService.purgeDeletedListings();
    } finally {
      jdbc.execute("DROP TABLE purge_blocker");
    }

    assertThat(listings.findAll()).extracting(Listing::getId).containsExactly(stuck.getId());
    assertThat(images.count()).as("the failed purge was rolled back completely").isEqualTo(1);
    assertThat(storage).containsOnlyKeys(photoName(other));
  }

  @Test
  void purgeRunsEveryDayAtThree() throws Exception {
    String cron = CleanupService.class.getMethod("purgeDeletedListings").getAnnotation(Scheduled.class).cron();

    assertThat(CronExpression.parse(cron).next(LocalDateTime.of(2025, 6, 10, 12, 0)))
        .isEqualTo(LocalDateTime.of(2025, 6, 11, 3, 0));
  }

  // ==================== UNVERIFIED USERS ====================

  private User unverifiedUserFrom(String email, int hoursAgo) {
    User user = unverifiedUser(email);
    jdbc.update("UPDATE users SET created_at = ? WHERE id = ?", LocalDateTime.now().minusHours(hoursAgo), user.getId());
    return user;
  }

  @Test
  void onlyOldUnverifiedUsersAreRemoved() {
    User old = unverifiedUserFrom("old@example.com", 25);
    savedItems.save(SavedItem.builder().user(old).listing(listing(seller, ListingStatus.ACTIVE)).build());
    User recent = unverifiedUserFrom("recent@example.com", 23);
    jdbc.update("UPDATE users SET created_at = ? WHERE id = ?", LocalDateTime.now().minusYears(1), seller.getId());

    cleanupService.cleanupUnverifiedUsers();

    assertThat(users.findAll()).extracting(User::getId)
        .containsExactlyInAnyOrder(seller.getId(), buyer.getId(), recent.getId());
    assertThat(savedItems.count()).isZero();
  }

  @Test
  void unverifiedUsersWithListingsConversationsOrReportsAreSkipped() {
    User withListing = unverifiedUserFrom("listing@example.com", 25);
    listing(withListing, ListingStatus.DELETED);
    User withChat = unverifiedUserFrom("chat@example.com", 25);
    conversations.save(Conversation.builder()
        .listing(listing(seller, ListingStatus.ACTIVE)).buyer(withChat).seller(seller).build());
    User reporter = unverifiedUserFrom("reporter@example.com", 25);
    User reported = unverifiedUserFrom("reported@example.com", 25);
    reports.save(Report.builder().reporter(reporter).reportType(ReportType.USER)
        .targetId(reported.getId()).reason(ReportReason.SPAM).build());
    User removable = unverifiedUserFrom("nothing@example.com", 25);

    cleanupService.cleanupUnverifiedUsers();

    assertThat(users.findAll()).extracting(User::getId)
        .contains(withListing.getId(), withChat.getId(), reporter.getId(), reported.getId())
        .doesNotContain(removable.getId());
    assertThat(listings.count()).isEqualTo(2);
  }
}
