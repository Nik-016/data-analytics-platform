package com.datatool.knimeservice.service;

import com.datatool.knimeservice.config.KnimeProperties;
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
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Executes a KNIME Server workflow against a dataset. In mock mode (default) the
 * execution is simulated and the result is flagged {@code mock=true}; in real
 * mode it calls the KNIME Server REST API
 * ({@code POST {baseUrl}/rest/v4/repository/{workflow}:execution} with HTTP basic
 * auth). The real-mode call is structurally complete but not runtime-tested.
 */
@Service
public class KnimeAdapter {

    private static final Logger log = LoggerFactory.getLogger(KnimeAdapter.class);

    private final KnimeProperties properties;
    private final RestTemplate restTemplate;

    public KnimeAdapter(KnimeProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        if (properties.isMock()) {
            return mockExecute(targetDataJobId);
        }
        return realExecute(targetDataJobId);
    }

    private IntegrationResult mockExecute(String targetDataJobId) {
        String executionId = UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/rest/v4/jobs/" + executionId;
        String raw = "{\"simulated\":true,\"workflow\":\"" + properties.getWorkflowPath()
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"status\":\"EXECUTED\",\"note\":\"KNIME Server not called (mock mode)\"}";
        log.info("KNIME mock execution: workflow {} for targetDataJobId={}",
                properties.getWorkflowPath(), targetDataJobId);
        return new IntegrationResult("knime", executionId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realExecute(String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String basic = Base64.getEncoder().encodeToString(
                (properties.getUser() + ":" + properties.getPassword()).getBytes());
        headers.set("Authorization", "Basic " + basic);
        String uri = properties.getBaseUrl() + "/rest/v4/repository"
                + properties.getWorkflowPath() + ":execution";
        Map<String, Object> body = Map.of("inputParameters",
                Map.of("targetDataJobId", targetDataJobId));
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String jobId = (node != null && node.has("id")) ? node.get("id").asText() : UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/rest/v4/jobs/" + jobId;
        return new IntegrationResult("knime", jobId, resourceUrl, false,
                node != null ? node.toString() : "{}", Instant.now());
    }
}
