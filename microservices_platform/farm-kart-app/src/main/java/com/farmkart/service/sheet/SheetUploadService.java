package com.farmkart.service.sheet;

import com.farmkart.client.dto.sheet.SheetUploadResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/** Service contract; the implementation logic lives in SheetUploadServiceImpl. */
public interface SheetUploadService {

    SheetUploadResponse upload(Long userId, MultipartFile file) throws IOException;

    List<SheetUploadResponse> listByUser(Long userId);

    SheetUploadResponse getStatus(Long uploadId);
}
