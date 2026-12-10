package com.datatool.tableauservice.web;

import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.tableauservice.dto.TableauResult;
import com.datatool.tableauservice.service.TableauAdapter;
import jakarta.validation.Valid;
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

/**
 * Tableau integration endpoints.
 * <ul>
 *   <li>{@code POST /api/tableau/jobs} — legacy synchronous push-by-id (Phase 4).</li>
 *   <li>{@code POST /api/tableau/dashboards} — submit the processed Excel + publish
 *       (refresh the configured datasource + retrieve the dashboard URL).</li>
 *   <li>{@code GET /api/tableau/dashboards/{id}/status} — poll publish/refresh state.</li>
 *   <li>{@code GET /api/tableau/dashboards/{id}/url} — the actual dashboard view URL
 *       (404 until it is available).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/tableau")
public class TableauIntegrationController {

    private final TableauAdapter adapter;

    public TableauIntegrationController(TableauAdapter adapter) {
        this.adapter = adapter;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }

    @PostMapping(value = "/dashboards", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public TableauResult publish(@RequestParam("file") MultipartFile file,
                                 @RequestParam("targetDataJobId") String targetDataJobId,
                                 Authentication authentication) throws IOException {
        return adapter.publishDashboard(file.getBytes(), file.getOriginalFilename(),
                targetDataJobId, authentication.getName());
    }

    @GetMapping("/dashboards/{id}/status")
    public TableauResult status(@PathVariable("id") String executionId) {
        return adapter.poll(executionId);
    }

    @GetMapping("/dashboards/{id}/url")
    public ResponseEntity<String> url(@PathVariable("id") String executionId) {
        String viewUrl = adapter.retrieveDashboardUrl(executionId);
        return viewUrl == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(viewUrl);
    }
}
