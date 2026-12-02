package com.datatool.powerbiservice.web;

import com.datatool.shared.dto.ServiceStatusResponse;
import com.datatool.shared.web.AbstractStatusController;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Phase 1 smoke-test endpoint. Gateway routes {@code /api/powerbi/**} here. */
@RestController
@RequestMapping("/api/powerbi")
public class PowerbiStatusController extends AbstractStatusController {

    @GetMapping("/status")
    public ServiceStatusResponse status(Authentication authentication) {
        return status("powerbi-service", authentication);
    }
}
