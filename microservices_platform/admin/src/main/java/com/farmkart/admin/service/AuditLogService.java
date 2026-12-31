package com.farmkart.admin.service;

import com.farmkart.admin.client.dto.AuditLogResponse;
import com.farmkart.admin.client.dto.CreateAuditLogRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in AuditLogServiceImpl. */
public interface AuditLogService {

    AuditLogResponse create(CreateAuditLogRequest req);

    Page<AuditLogResponse> getByUser(Long userId, Pageable pageable);

    Page<AuditLogResponse> getByService(String serviceName, Pageable pageable);

    Page<AuditLogResponse> getAll(Pageable pageable);
}
