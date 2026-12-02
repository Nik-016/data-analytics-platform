package com.datatool.tableauservice.web;

import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.tableauservice.service.TableauAdapter;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tableau integration endpoint (Phase 4). Synchronously publishes a dataset as a
 * Tableau datasource (mock by default; real REST call when configured) and
 * returns the platform resource descriptor.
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
}
