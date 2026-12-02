package com.datatool.dataservice.web;

import com.datatool.shared.dto.ServiceStatusResponse;
import com.datatool.shared.web.AbstractStatusController;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Phase 1 smoke-test endpoint. The Gateway routes {@code /api/data/**} here.
 * Returning 200 with a valid JWT proves routing + per-service authentication
 * both work; calling without a token returns 401.
 */
@RestController
@RequestMapping("/api/data")
public class DataStatusController extends AbstractStatusController {

    @GetMapping("/status")
    public ServiceStatusResponse status(Authentication authentication) {
        return status("data-service", authentication);
    }
}
