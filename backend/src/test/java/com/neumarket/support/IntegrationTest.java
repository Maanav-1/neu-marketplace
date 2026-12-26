package com.neumarket.support;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.neumarket.enums.Category;
import com.neumarket.enums.Condition;
import com.neumarket.enums.ListingStatus;
import com.neumarket.enums.Role;
import com.neumarket.model.Conversation;
import com.neumarket.model.Listing;
import com.neumarket.model.ListingImage;
import com.neumarket.model.Message;
import com.neumarket.model.User;
import com.neumarket.repository.ConversationRepository;
import com.neumarket.repository.ListingImageRepository;
import com.neumarket.repository.ListingRepository;
import com.neumarket.repository.MessageRepository;
import com.neumarket.repository.ReportRepository;
import com.neumarket.repository.SavedItemRepository;
import com.neumarket.repository.UserRepository;
import com.neumarket.ratelimit.AuthRateLimiter;
import com.neumarket.security.JwtTokenProvider;
import com.neumarket.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Base for tests that need the whole application. Everything shares one Spring context, runs
 * against in-memory H2, and has email and Azure Storage replaced with mocks. Tests really commit,
 * so the database and the rate limits are cleared before each one.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.jpa.show-sql=false",
        "logging.level.org.springframework.security=INFO",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.neumarket.support.SqlRecorder",
        // What Spring Boot switches on by itself when it runs on Azure App Service
        "server.forward-headers-strategy=native"
    })
@AutoConfigureMockMvc
@ActiveProfiles("dev")
public abstract class IntegrationTest {

  protected static final String PASSWORD = "correct-password";

  private static final List<String> TABLES_CHILDREN_FIRST = List.of(
      "messages", "conversations", "saved_items", "reports", "listing_images", "listings", "users");

  private static String passwordHash; // Hashing is slow on purpose, so every test user shares one

  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper json;
  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected UserRepository users;
  @Autowired protected ListingRepository listings;
  @Autowired protected ListingImageRepository images;
  @Autowired protected ConversationRepository conversations;
  @Autowired protected MessageRepository messages;
  @Autowired protected SavedItemRepository savedItems;
  @Autowired protected ReportRepository reports;
  @Autowired protected PasswordEncoder passwordEncoder;
  @Autowired protected JwtTokenProvider tokenProvider;
  @Autowired protected AuthRateLimiter rateLimiter;

  @MockitoBean protected JavaMailSender mailSender;
  @MockitoBean protected BlobContainerClient blobContainer;

  @BeforeEach
  void resetSharedState() {
    TABLES_CHILDREN_FIRST.forEach(table -> jdbc.update("DELETE FROM " + table));
    rateLimiter.reset();
  }

  // ==================== STORAGE ====================

  /** Gives every blob a mock client, with the same kind of URL as the real one (the "/" is encoded). */
  protected Map<String, BlobClient> fakeStorage() {
    Map<String, BlobClient> blobs = new ConcurrentHashMap<>();
    when(blobContainer.getBlobClient(anyString())).thenAnswer(call ->
        blobs.computeIfAbsent(call.getArgument(0), name -> {
          BlobClient blob = mock(BlobClient.class);
          when(blob.getBlobUrl()).thenReturn(storageUrl(name));
          return blob;
        }));
    return blobs;
  }

  protected static String storageUrl(String blobName) {
    return "https://test.blob.core.windows.net/listings-images/" + URLEncoder.encode(blobName, StandardCharsets.UTF_8);
  }

  // ==================== TEST DATA ====================

  protected User.UserBuilder userBuilder(String email) {
    if (passwordHash == null) {
      passwordHash = passwordEncoder.encode(PASSWORD);
    }
    return User.builder()
        .email(email)
        .name("Test User")
        .passwordHash(passwordHash)
        .role(Role.USER)
        .emailVerified(true);
  }

  protected User verifiedUser(String email) {
    return users.save(userBuilder(email).build());
  }

  protected User unverifiedUser(String email) {
    return users.save(userBuilder(email).emailVerified(false).build());
  }

  protected User admin(String email) {
    return users.save(userBuilder(email).role(Role.ADMIN).build());
  }

  protected Listing listing(User owner, ListingStatus status) {
    return listings.save(listingBuilder(owner).status(status).build());
  }

  protected Listing.ListingBuilder listingBuilder(User owner) {
    return Listing.builder()
        .user(owner)
        .title("Desk lamp")
        .price(new BigDecimal("15.00"))
        .category(Category.FURNITURE)
        .condition(Condition.GOOD)
        .slug("desk-lamp-" + UUID.randomUUID());
  }

  protected ListingImage photo(Listing listing, String url, int displayOrder) {
    return images.save(ListingImage.builder().listing(listing).imageUrl(url).displayOrder(displayOrder).build());
  }

  protected Conversation conversation(Listing listing, User buyer) {
    return conversations.save(
        Conversation.builder().listing(listing).buyer(buyer).seller(listing.getUser()).build());
  }

  protected Message message(Conversation conversation, User sender, String content) {
    return messages.save(Message.builder().conversation(conversation).sender(sender).content(content).build());
  }

  protected User reload(User user) {
    return users.findById(user.getId()).orElseThrow();
  }

  protected Listing reload(Listing listing) {
    return listings.findById(listing.getId()).orElseThrow();
  }

  // ==================== REQUESTS ====================

  protected String tokenFor(User user) {
    return tokenProvider.generateToken(UserPrincipal.create(user));
  }

  protected MockHttpServletRequestBuilder as(User user, MockHttpServletRequestBuilder request) {
    return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFor(user));
  }

  protected MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder request, Object body) throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }
}
