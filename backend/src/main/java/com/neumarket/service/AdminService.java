package com.neumarket.service;

import com.neumarket.dto.request.BlockUserRequest;
import com.neumarket.dto.request.ReviewReportRequest;
import com.neumarket.dto.response.*;
import com.neumarket.enums.ListingStatus;
import com.neumarket.enums.ReportStatus;
import com.neumarket.enums.ReportType;
import com.neumarket.enums.Role;
import com.neumarket.exception.BadRequestException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.model.Conversation;
import com.neumarket.model.Listing;
import com.neumarket.model.Message;
import com.neumarket.model.Report;
import com.neumarket.model.User;
import com.neumarket.repository.*;
import com.neumarket.util.LikePattern;
import com.neumarket.util.Paging;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminService {

  private final UserRepository userRepository;
  private final ListingRepository listingRepository;
  private final ReportRepository reportRepository;
  private final ConversationRepository conversationRepository;
  private final MessageRepository messageRepository;
  private final MessageService messageService;

  // The id settles ties, so that a row cannot appear on two pages
  private static final Sort NEWEST_FIRST = Sort.by("createdAt", "id").descending();

  // ==================== USER MANAGEMENT ====================

  @Transactional(readOnly = true)
  public PagedResponse<AdminUserResponse> getAllUsers(String search, int page, int size) {
    Page<User> userPage = userRepository.findAllWithFilter(
        LikePattern.containing(search), Paging.of(page, size, NEWEST_FIRST));

    return PagedResponse.from(userPage, toResponses(userPage.getContent()));
  }

  @Transactional(readOnly = true)
  public AdminUserResponse getUserDetails(Long userId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    return toResponse(user);
  }

  private AdminUserResponse toResponse(User user) {
    return toResponses(List.of(user)).get(0);
  }

  /** Counts for all the users at once, so the number of queries does not depend on how many there are. */
  private List<AdminUserResponse> toResponses(List<User> users) {
    List<Long> ids = users.stream().map(User::getId).toList();
    Map<Long, Integer> listings = sumById(listingRepository.countByUserIds(ids));
    Map<Long, Integer> conversations = sumById(
        conversationRepository.countByBuyerIds(ids), conversationRepository.countBySellerIds(ids));

    return users.stream()
        .map(user -> AdminUserResponse.fromEntity(
            user, listings.getOrDefault(user.getId(), 0), conversations.getOrDefault(user.getId(), 0)))
        .toList();
  }

  @SafeVarargs
  private static Map<Long, Integer> sumById(List<CountById>... counts) {
    return Arrays.stream(counts).flatMap(List::stream)
        .collect(Collectors.toMap(CountById::getId, CountById::getTotal, Integer::sum));
  }

  @Transactional
  public AdminUserResponse blockUser(Long userId, BlockUserRequest request, Long adminId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    if (user.getRole() == Role.ADMIN) {
      throw new BadRequestException("Cannot block an admin user");
    }

    if (user.getBlocked()) {
      throw new BadRequestException("User is already blocked");
    }

    user.setBlocked(true);
    user.setBlockReason(request.getReason());
    user.setBlockedAt(LocalDateTime.now());

    User saved = userRepository.save(user);
    log.info("User {} blocked by admin {} for: {}", userId, adminId, request.getReason());

    return toResponse(saved);
  }

  @Transactional
  public AdminUserResponse unblockUser(Long userId, Long adminId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    if (!user.getBlocked()) {
      throw new BadRequestException("User is not blocked");
    }

    user.setBlocked(false);
    user.setBlockReason(null);
    user.setBlockedAt(null);

    User saved = userRepository.save(user);
    log.info("User {} unblocked by admin {}", userId, adminId);

    return toResponse(saved);
  }

  @Transactional
  public AdminUserResponse makeAdmin(Long userId, Long adminId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    if (user.getRole() == Role.ADMIN) {
      throw new BadRequestException("User is already an admin");
    }

    if (!user.getEmailVerified()) {
      throw new BadRequestException("Cannot make unverified user an admin");
    }

    user.setRole(Role.ADMIN);
    User saved = userRepository.save(user);
    log.info("User {} promoted to admin by admin {}", userId, adminId);

    return toResponse(saved);
  }

  @Transactional
  public AdminUserResponse removeAdmin(Long userId, Long adminId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    if (user.getRole() != Role.ADMIN) {
      throw new BadRequestException("User is not an admin");
    }

    if (userId.equals(adminId)) {
      throw new BadRequestException("Cannot remove your own admin role");
    }

    user.setRole(Role.USER);
    User saved = userRepository.save(user);
    log.info("User {} demoted from admin by admin {}", userId, adminId);

    return toResponse(saved);
  }

  // ==================== LISTING MANAGEMENT ====================

  @Transactional(readOnly = true)
  public PagedResponse<ListingSummaryResponse> getAllListings(ListingStatus status, String search, int page, int size) {
    Page<Listing> listingPage = listingRepository.findAllWithFilters(
        status, LikePattern.containing(search), Paging.of(page, size, NEWEST_FIRST));

    List<ListingSummaryResponse> content = listingPage.getContent().stream()
        .map(ListingSummaryResponse::fromEntity)
        .toList();

    return PagedResponse.from(listingPage, content);
  }

  @Transactional
  public void adminDeleteListing(Long listingId, Long adminId) {
    Listing listing = listingRepository.findById(listingId)
        .orElseThrow(() -> new ResourceNotFoundException("Listing", "id", listingId));

    listing.setStatus(ListingStatus.DELETED);
    listingRepository.save(listing);
    log.info("Listing {} deleted by admin {}", listingId, adminId);
  }

  // ==================== REPORT MANAGEMENT ====================

  @Transactional(readOnly = true)
  public PagedResponse<ReportResponse> getReports(ReportStatus status, ReportType type, int page, int size) {
    Page<Report> reportPage = reportRepository.findAllWithFilters(
        status, type, Paging.of(page, size, NEWEST_FIRST));

    List<ReportResponse> content = reportPage.getContent().stream()
        .map(ReportResponse::fromEntity)
        .toList();

    return PagedResponse.from(reportPage, content);
  }

  @Transactional(readOnly = true)
  public ReportResponse getReport(Long reportId) {
    Report report = reportRepository.findById(reportId)
        .orElseThrow(() -> new ResourceNotFoundException("Report", "id", reportId));
    return ReportResponse.fromEntity(report);
  }

  @Transactional
  public ReportResponse reviewReport(Long reportId, ReviewReportRequest request, Long adminId) {
    Report report = reportRepository.findById(reportId)
        .orElseThrow(() -> new ResourceNotFoundException("Report", "id", reportId));

    User admin = userRepository.findById(adminId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", adminId));

    report.setStatus(request.getStatus());
    report.setAdminNotes(request.getAdminNotes());
    report.setReviewedBy(admin);
    report.setReviewedAt(LocalDateTime.now());

    Report saved = reportRepository.save(report);
    log.info("Report {} reviewed by admin {} with status {}", reportId, adminId, request.getStatus());

    return ReportResponse.fromEntity(saved);
  }

  // ==================== CONVERSATIONS (Oversight) ====================

  @Transactional(readOnly = true)
  public PagedResponse<ConversationResponse> getAllConversations(int page, int size) {
    Page<Conversation> convPage = conversationRepository.findAll(
        Paging.of(page, size, Sort.by("updatedAt", "id").descending()));

    Map<Long, Message> newestMessages = messageService.getNewestMessages(
        convPage.getContent().stream().map(Conversation::getId).toList());

    List<ConversationResponse> content = convPage.getContent().stream()
        .map(conv -> ConversationResponse.fromEntity(
            conv, conv.getSeller().getId(), newestMessages.get(conv.getId()), 0))
        .toList();

    return PagedResponse.from(convPage, content);
  }

  @Transactional(readOnly = true)
  public List<ChatMessageResponse> getConversationMessages(Long conversationId) {
    return messageService.getMessagesForAdmin(conversationId);
  }

  // ==================== DASHBOARD STATS ====================

  @Transactional(readOnly = true)
  public DashboardStatsResponse getDashboardStats() {
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime startOfToday = now.toLocalDate().atStartOfDay();
    LocalDateTime startOfWeek = now.minusDays(7);
    LocalDateTime startOfMonth = now.minusDays(30);

    long totalUsers = userRepository.count();
    long verifiedUsers = userRepository.countByEmailVerifiedTrue();
    long blockedUsers = userRepository.countByBlockedTrue();
    long newUsersToday = userRepository.countNewUsersSince(startOfToday);
    long newUsersThisWeek = userRepository.countNewUsersSince(startOfWeek);
    long newUsersThisMonth = userRepository.countNewUsersSince(startOfMonth);

    long totalListings = listingRepository.count();
    long activeListings = listingRepository.countByStatus(ListingStatus.ACTIVE);
    long soldListings = listingRepository.countByStatus(ListingStatus.SOLD);
    long newListingsToday = listingRepository.countNewListingsSince(startOfToday);
    long newListingsThisWeek = listingRepository.countNewListingsSince(startOfWeek);
    BigDecimal averagePrice = listingRepository.getAveragePrice();

    Map<String, Long> listingsByCategory = new HashMap<>();
    listingRepository.countByCategory().forEach(row -> {
      listingsByCategory.put(row[0].toString(), (Long) row[1]);
    });

    long totalReports = reportRepository.count();
    long pendingReports = reportRepository.countByStatus(ReportStatus.PENDING);
    long resolvedReports = reportRepository.countByStatus(ReportStatus.ACTION_TAKEN)
        + reportRepository.countByStatus(ReportStatus.DISMISSED);

    long totalConversations = conversationRepository.count();
    long totalMessages = messageRepository.count();

    return DashboardStatsResponse.builder()
        .totalUsers(totalUsers)
        .verifiedUsers(verifiedUsers)
        .blockedUsers(blockedUsers)
        .newUsersToday(newUsersToday)
        .newUsersThisWeek(newUsersThisWeek)
        .newUsersThisMonth(newUsersThisMonth)
        .totalListings(totalListings)
        .activeListings(activeListings)
        .soldListings(soldListings)
        .newListingsToday(newListingsToday)
        .newListingsThisWeek(newListingsThisWeek)
        .averageListingPrice(averagePrice != null ? averagePrice : BigDecimal.ZERO)
        .listingsByCategory(listingsByCategory)
        .totalReports(totalReports)
        .pendingReports(pendingReports)
        .resolvedReports(resolvedReports)
        .totalConversations(totalConversations)
        .totalMessages(totalMessages)
        .build();
  }
}