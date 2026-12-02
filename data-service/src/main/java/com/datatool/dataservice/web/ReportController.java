package com.datatool.dataservice.web;

import com.datatool.dataservice.service.ReportService;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.security.SecurityConstants;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * XLSX report generation endpoints (Phase 3). A report is generated from a
 * completed data-processing job's records and uploaded to SFTP (or the local
 * fallback when SFTP is disabled).
 */
@RestController
@RequestMapping("/api/data")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping("/jobs/{jobId}/reports")
    public ReportResponse generate(@PathVariable String jobId, Authentication authentication) {
        return reportService.generate(jobId, authentication.getName(), isAdmin(authentication));
    }

    @GetMapping("/jobs/{jobId}/reports")
    public List<ReportResponse> list(@PathVariable String jobId, Authentication authentication) {
        return reportService.listForJob(jobId, authentication.getName(), isAdmin(authentication));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
