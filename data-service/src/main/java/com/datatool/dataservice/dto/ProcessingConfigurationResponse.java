package com.datatool.dataservice.dto;

import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import java.time.Instant;

/** Public representation of a saved processing configuration. */
public record ProcessingConfigurationResponse(
        Long id,
        String name,
        String description,
        ProcessingConfigDefinition definition,
        String ownerUsername,
        Instant createdAt) {
}
