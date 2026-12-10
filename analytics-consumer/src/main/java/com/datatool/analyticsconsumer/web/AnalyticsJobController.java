package com.datatool.analyticsconsumer.web;

import com.datatool.analyticsconsumer.dto.AnalyticsJobResponse;
import com.datatool.analyticsconsumer.dto.CreateAnalyticsJobRequest;
import com.datatool.analyticsconsumer.service.AnalyticsJobService;
import com.datatool.analyticsconsumer.service.AnalyticsJobService.ReportDownload;
import com.datatool.shared.security.SecurityConstants;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;

/**
 * Analytics job endpoints. Creating a job returns 202 (Accepted) with the job in
 * QUEUED state; the client polls {@code GET /jobs/{jobId}} until the status
 * reaches a terminal state. {@code GET /jobs/{jobId}/output/download} streams
 * the stored platform output file for a completed job (owner-scoped).
 */
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsJobController {

    private final AnalyticsJobService analyticsJobService;

    public AnalyticsJobController(AnalyticsJobService analyticsJobService) {
        this.analyticsJobService = analyticsJobService;
    }

    @PostMapping("/jobs")
    public ResponseEntity<AnalyticsJobResponse> create(@Valid @RequestBody CreateAnalyticsJobRequest request,
                                                       @RequestHeader("Authorization") String authHeader,
                                                       Principal principal) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(analyticsJobService.create(request, principal.getName(), authHeader));
    }

    @GetMapping("/jobs")
    public List<AnalyticsJobResponse> list(Authentication authentication) {
        return analyticsJobService.list(authentication.getName());
    }

    @GetMapping("/jobs/{jobId}")
    public AnalyticsJobResponse get(@PathVariable String jobId, Authentication authentication) {
        return analyticsJobService.get(jobId, authentication.getName(), isAdmin(authentication));
    }

    @GetMapping("/jobs/{jobId}/output/download")
    public ResponseEntity<byte[]> downloadOutput(@PathVariable String jobId, Authentication authentication) {
        ReportDownload download = analyticsJobService.downloadOutput(
                jobId, authentication.getName(), isAdmin(authentication));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.filename(), StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(download.content().length);
        return ResponseEntity.ok().headers(headers).body(download.content());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
