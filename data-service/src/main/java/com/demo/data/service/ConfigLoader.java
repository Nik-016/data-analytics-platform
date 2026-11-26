package com.demo.data.service;

import com.demo.data.dto.ProcessingConfig;
import com.demo.data.exception.ApiException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/**
 * Loads processing-config.json (on the classpath) once at startup into a map
 * keyed by config name, e.g. "default". The upload endpoint asks for a config
 * by name; this returns the matching ProcessingConfig (column rules).
 *
 * Using a JSON config file means column mappings can change without recompiling.
 */
@Component
public class ConfigLoader {

    private final Resource configResource;
    private final ObjectMapper mapper;
    private Map<String, ProcessingConfig> configs;

    public ConfigLoader(@Value("${processing.config-file:classpath:processing-config.json}") Resource configResource,
                        ObjectMapper mapper) {
        this.configResource = configResource;
        this.mapper = mapper;
    }

    @PostConstruct
    void load() throws IOException {
        try (InputStream in = configResource.getInputStream()) {
            configs = mapper.readValue(in, new TypeReference<Map<String, ProcessingConfig>>() {});
        }
    }

    public ProcessingConfig get(String name) {
        ProcessingConfig c = configs.get(name);
        if (c == null) {
            throw new ApiException("Unknown config: " + name
                    + ". Available: " + configs.keySet());
        }
        return c;
    }
}
