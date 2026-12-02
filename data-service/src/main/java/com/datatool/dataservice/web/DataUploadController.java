package com.datatool.dataservice.web;

import com.datatool.dataservice.dto.JobDetailResponse;
import com.datatool.dataservice.dto.UploadResponse;
import com.datatool.dataservice.service.DataProcessingService;
import com.datatool.shared.security.SecurityConstants;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.util.List;

/**
 * CSV upload and job-query endpoints. Routed through the Gateway as
 * {@code /api/data/**}. All endpoints require a valid JWT (enforced by the
 * service security config).
 *
 * <p>Upload is multipart: a {@code file} part plus exactly one of
 * {@code configId} (a saved configuration) or {@code config} (inline JSON).
 */
@RestController
@RequestMapping("/api/data")
public class DataUploadController {

    private final DataProcessingService dataProcessingService;

    public DataUploadController(DataProcessingService dataProcessingService) {
        this.dataProcessingService = dataProcessingService;
    }

    @PostMapping(value = "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResponse upload(@RequestParam("file") MultipartFile file,
                                 @RequestParam(value = "configId", required = false) Long configId,
                                 @RequestParam(value = "config", required = false) String config,
                                 Principal principal) {
        return dataProcessingService.upload(file, configId, config, principal.getName());
    }

    @GetMapping("/jobs")
    public List<UploadResponse> listJobs(Authentication authentication) {
        return dataProcessingService.listJobs(authentication.getName());
    }

    @GetMapping("/jobs/{jobId}")
    public JobDetailResponse getJob(@PathVariable String jobId, Authentication authentication) {
        return dataProcessingService.getJob(jobId, authentication.getName(), isAdmin(authentication));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
