package com.datatool.dataservice.web;

import com.datatool.dataservice.service.ReportService;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.security.SecurityConstants;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/data")
public class ReportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping("/jobs/{jobId}/reports")
    public ReportResponse generate(
            @PathVariable String jobId, Authentication authentication) {
        return reportService.generate(
                jobId, authentication.getName(), isAdmin(authentication));
    }

    @GetMapping("/jobs/{jobId}/reports")
    public List<ReportResponse> list(
            @PathVariable String jobId, Authentication authentication) {
        return reportService.listForJob(
                jobId, authentication.getName(), isAdmin(authentication));
    }

    @GetMapping("/jobs/{jobId}/reports/{reportId}/download")
    public ResponseEntity<byte[]> download(
            @PathVariable String jobId,
            @PathVariable Long reportId,
            Authentication authentication) {

        ReportService.DownloadedReport report = reportService.download(
                jobId, reportId, authentication.getName(), isAdmin(authentication));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(report.filename(), StandardCharsets.UTF_8)
                .build());
        headers.setContentType(XLSX_MEDIA_TYPE);
        headers.setContentLength(report.content().length);

        return ResponseEntity.ok()
                .headers(headers)
                .body(report.content());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
