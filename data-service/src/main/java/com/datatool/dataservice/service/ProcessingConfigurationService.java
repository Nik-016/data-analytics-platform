package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.ProcessingConfiguration;
import com.datatool.dataservice.dto.ProcessingConfigurationResponse;
import com.datatool.dataservice.dto.SaveConfigRequest;
import com.datatool.dataservice.repository.ProcessingConfigurationRepository;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ConflictException;
import com.datatool.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * CRUD for saved processing configurations. Each configuration is owned by the
 * user who created it; the {@link ProcessingConfigDefinition} is structurally
 * validated (via {@link CsvProcessingService#validateDefinition}) before save.
 */
@Service
public class ProcessingConfigurationService {

    private final ProcessingConfigurationRepository repository;
    private final CsvProcessingService csvProcessingService;

    public ProcessingConfigurationService(ProcessingConfigurationRepository repository,
                                          CsvProcessingService csvProcessingService) {
        this.repository = repository;
        this.csvProcessingService = csvProcessingService;
    }

    @Transactional
    public ProcessingConfigurationResponse save(SaveConfigRequest request, String ownerUsername) {
        csvProcessingService.validateDefinition(request.definition());
        if (repository.existsByNameAndOwnerUsername(request.name(), ownerUsername)) {
            throw new ConflictException("A configuration named '" + request.name() + "' already exists");
        }
        ProcessingConfiguration saved = repository.save(
                new ProcessingConfiguration(request.name(), request.description(),
                        request.definition(), ownerUsername));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ProcessingConfigurationResponse> listForOwner(String ownerUsername) {
        return repository.findByOwnerUsernameOrderByNameAsc(ownerUsername).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProcessingConfigurationResponse getForOwner(Long id, String ownerUsername, boolean isAdmin) {
        ProcessingConfiguration config = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Configuration not found: " + id));
        if (!isAdmin && !config.getOwnerUsername().equals(ownerUsername)) {
            throw new ResourceNotFoundException("Configuration not found: " + id);
        }
        return toResponse(config);
    }

    @Transactional
    public void deleteForOwner(Long id, String ownerUsername, boolean isAdmin) {
        ProcessingConfiguration config = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Configuration not found: " + id));
        if (!isAdmin && !config.getOwnerUsername().equals(ownerUsername)) {
            throw new ResourceNotFoundException("Configuration not found: " + id);
        }
        repository.delete(config);
    }

    private ProcessingConfigurationResponse toResponse(ProcessingConfiguration c) {
        return new ProcessingConfigurationResponse(c.getId(), c.getName(), c.getDescription(),
                c.getDefinition(), c.getOwnerUsername(), c.getCreatedAt());
    }
}
