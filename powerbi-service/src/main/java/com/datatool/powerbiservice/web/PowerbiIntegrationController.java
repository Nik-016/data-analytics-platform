package com.datatool.powerbiservice.web;

import com.datatool.powerbiservice.dto.PowerbiResult;
import com.datatool.powerbiservice.service.PowerbiAdapter;
import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Power BI integration endpoints.
 * <ul>
 *   <li>{@code POST /api/powerbi/jobs} — legacy synchronous push-by-id (Phase 4).</li>
 *   <li>{@code POST /api/powerbi/reports} — submit the processed Excel + publish
 *       (Entra ID auth, import, refresh the semantic model, retrieve the report URL).</li>
 *   <li>{@code GET /api/powerbi/reports/{id}/status} — poll publish/refresh state.</li>
 *   <li>{@code GET /api/powerbi/reports/{id}/url} — the actual report URL (404 until available).</li>
 *   <li>{@code GET /api/powerbi/reports/{id}/pdf} — export the report to PDF (404 if
 *       export is disabled/unsupported).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/powerbi")
public class PowerbiIntegrationController {

    private final PowerbiAdapter adapter;

    public PowerbiIntegrationController(PowerbiAdapter adapter) {
        this.adapter = adapter;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }

    @PostMapping(value = "/reports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PowerbiResult publish(@RequestParam("file") MultipartFile file,
                                 @RequestParam("targetDataJobId") String targetDataJobId,
                                 Authentication authentication) throws IOException {
        return adapter.publishReport(file.getBytes(), file.getOriginalFilename(),
                targetDataJobId, authentication.getName());
    }

    @GetMapping("/reports/{id}/status")
    public PowerbiResult status(@PathVariable("id") String executionId) {
        return adapter.poll(executionId);
    }

    @GetMapping("/reports/{id}/url")
    public ResponseEntity<String> url(@PathVariable("id") String executionId) {
        String reportUrl = adapter.retrieveReportUrl(executionId);
        return reportUrl == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(reportUrl);
    }

    @GetMapping("/reports/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable("id") String executionId) {
        byte[] pdf = adapter.exportReportPdf(executionId);
        if (pdf == null) {
            return ResponseEntity.notFound().build();
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("powerbi-report.pdf", StandardCharsets.UTF_8).build());
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentLength(pdf.length);
        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
