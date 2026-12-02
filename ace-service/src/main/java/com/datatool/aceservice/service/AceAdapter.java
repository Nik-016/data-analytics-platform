package com.datatool.aceservice.service;

import com.datatool.aceservice.config.AceProperties;
import com.datatool.shared.dto.IntegrationResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Submits a dataset to the ACE Analytics Calculation Engine. In mock mode
 * (default) a pipeline run is simulated and the result is flagged
 * {@code mock=true}; in real mode it calls the ACE REST API
 * ({@code POST {baseUrl}/api/v1/pipeline/runs} with a bearer token). The
 * real-mode call is structurally complete but not runtime-tested.
 */
@Service
public class AceAdapter {

    private static final Logger log = LoggerFactory.getLogger(AceAdapter.class);

    private final AceProperties properties;
    private final RestTemplate restTemplate;

    public AceAdapter(AceProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        if (properties.isMock()) {
            return mockRun(targetDataJobId);
        }
        return realRun(targetDataJobId);
    }

    private IntegrationResult mockRun(String targetDataJobId) {
        String runId = UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/runs/" + runId;
        String raw = "{\"simulated\":true,\"model\":\"" + properties.getModel()
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"status\":\"RUNNING\",\"note\":\"ACE pipeline not called (mock mode)\"}";
        log.info("ACE mock run: model {} for targetDataJobId={}", properties.getModel(), targetDataJobId);
        return new IntegrationResult("ace", runId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realRun(String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(properties.getToken());
        String uri = properties.getBaseUrl() + "/api/v1/pipeline/runs";
        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "targetDataJobId", targetDataJobId);
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String runId = (node != null && node.has("runId")) ? node.get("runId").asText() : UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/runs/" + runId;
        return new IntegrationResult("ace", runId, resourceUrl, false,
                node != null ? node.toString() : "{}", Instant.now());
    }
}
