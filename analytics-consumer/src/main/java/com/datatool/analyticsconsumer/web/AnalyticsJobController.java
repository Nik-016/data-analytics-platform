package com.datatool.analyticsconsumer.web;

import com.datatool.analyticsconsumer.dto.AnalyticsJobResponse;
import com.datatool.analyticsconsumer.dto.CreateAnalyticsJobRequest;
import com.datatool.analyticsconsumer.service.AnalyticsJobService;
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
 * Analytics job endpoints (Phase 3). Creating a job returns 202 (Accepted) with
 * the job in QUEUED state; the client polls {@code GET /jobs/{jobId}} until the
 * status reaches COMPLETED or FAILED.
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

    /**
     * Owner-scoped download of a completed analytics job's output file. The
     * output is the Excel report for {@code GENERATE_REPORT} jobs, or the
     * platform analysis output (CSV, mock-flagged) for {@code PUSH_TO_*} jobs.
     * Returns 404 when the job has no stored output file (e.g. a platform that
     * returned only a resource URL).
     */
    @GetMapping("/jobs/{jobId}/output/download")
    public ResponseEntity<byte[]> downloadOutput(
            @PathVariable String jobId, Authentication authentication) {
        AnalyticsJobService.DownloadedOutput out = analyticsJobService.downloadOutput(
                jobId, authentication.getName(), isAdmin(authentication));

        MediaType type = out.filename().toLowerCase().endsWith(".xlsx")
                ? MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                : MediaType.parseMediaType("text/csv");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(type);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(out.filename(), StandardCharsets.UTF_8).build());
        headers.setContentLength(out.content().length);

        return ResponseEntity.ok().headers(headers).body(out.content());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
