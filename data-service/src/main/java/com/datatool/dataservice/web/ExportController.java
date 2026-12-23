package com.datatool.dataservice.web;

import com.datatool.dataservice.service.ExportService;
import com.datatool.shared.security.SecurityConstants;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Dataset export endpoint. {@code POST /api/data/jobs/{jobId}/export} builds a
 * CSV of a completed job's valid records, uploads it via {@code SftpService}
 * (SFTP when enabled, local fallback otherwise) and returns the bytes with the
 * filename / location / path / record-count in response headers so the Analytics
 * Consumer can forward the dataset to a platform adapter.
 *
 * <p>The export is the machine-readable INPUT file for analytics platforms,
 * distinct from the human-readable Excel report ({@code /reports}).
 */
@RestController
@RequestMapping("/api/data")
public class ExportController {

    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv");

    private final ExportService exportService;

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    @PostMapping("/jobs/{jobId}/export")
    public ResponseEntity<byte[]> export(@PathVariable String jobId, Authentication authentication) {
        ExportService.ExportedDataset dataset = exportService.export(
                jobId, authentication.getName(), isAdmin(authentication));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(CSV_MEDIA_TYPE);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(dataset.filename(), StandardCharsets.UTF_8).build());
        headers.setContentLength(dataset.content().length);
        headers.set("X-Export-Filename", dataset.filename());
        headers.set("X-Export-Location", dataset.location());
        headers.set("X-Export-Path", dataset.path());
        headers.set("X-Export-Record-Count", String.valueOf(dataset.recordCount()));
        headers.set("X-Export-Total-Records", String.valueOf(dataset.totalRecords()));
        headers.set("X-Export-Invalid-Records", String.valueOf(dataset.invalidRecords()));

        return ResponseEntity.ok().headers(headers).body(dataset.content());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
