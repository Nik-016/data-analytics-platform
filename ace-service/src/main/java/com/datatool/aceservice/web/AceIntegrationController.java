package com.datatool.aceservice.web;

import com.datatool.aceservice.service.AceAdapter;
import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ACE integration endpoint (Phase 4). Synchronously submits a dataset to the ACE
 * calculation pipeline (mock by default; real REST call when configured) and
 * returns the platform resource descriptor.
 */
@RestController
@RequestMapping("/api/ace")
public class AceIntegrationController {

    private final AceAdapter adapter;

    public AceIntegrationController(AceAdapter adapter) {
        this.adapter = adapter;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }
}
