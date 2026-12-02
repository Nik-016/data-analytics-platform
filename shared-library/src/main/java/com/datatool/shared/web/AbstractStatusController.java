package com.datatool.shared.web;

import com.datatool.shared.dto.ServiceStatusResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.time.Instant;
import java.util.List;

/**
 * Base class for each service's {@code /status} endpoint. Subclasses supply the
 * service name and the {@code @RequestMapping}; this base builds the response
 * from the authenticated principal, so the logic is identical everywhere.
 */
public abstract class AbstractStatusController {

    protected ServiceStatusResponse status(String serviceName, Authentication authentication) {
        List<String> roles = authentication == null
                ? List.of()
                : authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .toList();
        String user = authentication == null ? "anonymous" : authentication.getName();
        return new ServiceStatusResponse(serviceName, "UP", user, roles, Instant.now());
    }
}
