package com.datatool.knimeservice.web;

import com.datatool.shared.dto.ServiceStatusResponse;
import com.datatool.shared.web.AbstractStatusController;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Phase 1 smoke-test endpoint. Gateway routes {@code /api/knime/**} here. */
@RestController
@RequestMapping("/api/knime")
public class KnimeStatusController extends AbstractStatusController {

    @GetMapping("/status")
    public ServiceStatusResponse status(Authentication authentication) {
        return status("knime-service", authentication);
    }
}
