package com.neumarket.repository;

import com.neumarket.enums.ReportStatus;
import com.neumarket.enums.ReportType;
import com.neumarket.model.Report;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long> {

  @EntityGraph(attributePaths = {"reporter", "reviewedBy"})
  @Query("SELECT r FROM Report r WHERE " +
      "(:status IS NULL OR r.status = :status) AND " +
      "(:type IS NULL OR r.reportType = :type)")
  Page<Report> findAllWithFilters(
      @Param("status") ReportStatus status,
      @Param("type") ReportType type,
      Pageable pageable
  );

  long countByStatus(ReportStatus status);

  // Check if user already reported this content
  boolean existsByReporterIdAndReportTypeAndTargetId(Long reporterId, ReportType reportType, Long targetId);
}
