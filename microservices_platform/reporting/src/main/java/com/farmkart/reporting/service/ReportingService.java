package com.farmkart.reporting.service;

import com.farmkart.reporting.client.dto.ReportRequest;
import com.farmkart.reporting.client.dto.ReportResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in ReportingServiceImpl. */
public interface ReportingService {

    ReportResponse submitReport(ReportRequest req, Long requestedByUserId);

    ReportResponse getJob(Long jobId);

    Page<ReportResponse> listByType(String reportType, Pageable pageable);
}
