package com.farmkart.farmer.service;

import com.farmkart.farmer.client.dto.YardRequestCreateRequest;
import com.farmkart.farmer.client.dto.YardRequestResponse;
import com.farmkart.farmer.client.enums.YardRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Service contract; the implementation logic lives in YardRequestServiceImpl. */
public interface YardRequestService {

    YardRequestResponse create(Long callerUserId, YardRequestCreateRequest request);

    Page<YardRequestResponse> myRequests(Long callerUserId, Pageable pageable);

    Page<YardRequestResponse> pending(Pageable pageable);

    Page<YardRequestResponse> browse(YardRequestStatus status, Pageable pageable);

    YardRequestResponse accept(Long requestId, String note);

    YardRequestResponse reject(Long requestId, String note);

    YardRequestResponse cancel(Long requestId, Long callerUserId);

    YardRequestResponse complete(Long requestId, Long callerUserId);
}
