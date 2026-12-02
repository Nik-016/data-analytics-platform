package com.datatool.powerbiservice.web;

import com.datatool.powerbiservice.service.PowerbiAdapter;
import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Power BI integration endpoint (Phase 4). Synchronously pushes a dataset into
 * Power BI (mock by default; real REST call when configured) and returns the
 * platform resource descriptor.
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
}
