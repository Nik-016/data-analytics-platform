package com.datatool.dataservice.dto;

import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Payload to create a named, reusable processing configuration. */
public record SaveConfigRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) String description,
        @NotNull ProcessingConfigDefinition definition) {
}
