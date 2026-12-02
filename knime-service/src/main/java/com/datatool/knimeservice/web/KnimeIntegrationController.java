package com.datatool.knimeservice.web;

import com.datatool.knimeservice.service.KnimeAdapter;
import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * KNIME integration endpoint (Phase 4). Synchronously executes a KNIME workflow
 * for a dataset (mock by default; real REST call when configured) and returns
 * the platform resource descriptor.
 */
@RestController
@RequestMapping("/api/knime")
public class KnimeIntegrationController {

    private final KnimeAdapter adapter;

    public KnimeIntegrationController(KnimeAdapter adapter) {
        this.adapter = adapter;
    }

    @PostMapping("/jobs")
    public IntegrationResult push(@Valid @RequestBody CreateIntegrationJobRequest request,
                                  Authentication authentication) {
        return adapter.push(request.targetDataJobId(), authentication.getName());
    }
}
