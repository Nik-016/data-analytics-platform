package com.datatool.dataservice.web;

import com.datatool.dataservice.dto.ProcessingConfigurationResponse;
import com.datatool.dataservice.dto.SaveConfigRequest;
import com.datatool.dataservice.service.ProcessingConfigurationService;
import com.datatool.shared.security.SecurityConstants;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/**
 * CRUD for saved JSON processing configurations. Routed as
 * {@code /api/data/configs/**}. Users manage only their own configurations;
 * an admin may read/delete any.
 */
@RestController
@RequestMapping("/api/data/configs")
public class ProcessingConfigurationController {

    private final ProcessingConfigurationService configurationService;

    public ProcessingConfigurationController(ProcessingConfigurationService configurationService) {
        this.configurationService = configurationService;
    }

    @PostMapping
    public ResponseEntity<ProcessingConfigurationResponse> save(@Valid @RequestBody SaveConfigRequest request,
                                                                Principal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(configurationService.save(request, principal.getName()));
    }

    @GetMapping
    public List<ProcessingConfigurationResponse> list(Principal principal) {
        return configurationService.listForOwner(principal.getName());
    }

    @GetMapping("/{id}")
    public ProcessingConfigurationResponse get(@PathVariable Long id, Authentication authentication) {
        return configurationService.getForOwner(id, authentication.getName(), isAdmin(authentication));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication authentication) {
        configurationService.deleteForOwner(id, authentication.getName(), isAdmin(authentication));
        return ResponseEntity.noContent().build();
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(SecurityConstants.ROLE_ADMIN));
    }
}
