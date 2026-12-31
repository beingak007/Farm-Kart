package com.farmkart.service.vendor;

import com.farmkart.client.dto.vendor.VendorOnboardRequest;
import com.farmkart.client.dto.vendor.VendorResponse;

/** Service contract; the implementation logic lives in VendorServiceImpl. */
public interface VendorService {

    VendorResponse onboard(VendorOnboardRequest request);

    VendorResponse getById(Long id);
}
