package com.datatool.analyticsconsumer.web;

import com.datatool.shared.dto.ServiceStatusResponse;
import com.datatool.shared.web.AbstractStatusController;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Phase 1 smoke-test endpoint. The Gateway routes {@code /api/analytics/**}
 * here. Proves routing + per-service authentication.
 */
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsStatusController extends AbstractStatusController {

    @GetMapping("/status")
    public ServiceStatusResponse status(Authentication authentication) {
        return status("analytics-consumer", authentication);
    }
}
