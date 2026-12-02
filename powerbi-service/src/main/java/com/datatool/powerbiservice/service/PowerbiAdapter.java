package com.datatool.powerbiservice.service;

import com.datatool.powerbiservice.config.PowerbiProperties;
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
 * Pushes a dataset into Power BI. In mock mode (default) the push is simulated
 * and the result is flagged {@code mock=true}; in real mode it calls the Power
 * BI REST API ({@code POST {baseUrl}{publishPath}} with an Azure AD bearer token).
 *
 * <p>The real-mode HTTP call is structurally complete but not runtime-tested
 * (it requires an Azure AD app registration, a Power BI workspace and a dataset
 * schema). See the README for the credentials needed to enable it.
 */
@Service
public class PowerbiAdapter {

    private static final Logger log = LoggerFactory.getLogger(PowerbiAdapter.class);

    private final PowerbiProperties properties;
    private final RestTemplate restTemplate;

    public PowerbiAdapter(PowerbiProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        String datasetName = "daia-" + targetDataJobId;
        if (properties.isMock()) {
            return mockPush(datasetName, targetDataJobId);
        }
        return realPush(datasetName, targetDataJobId);
    }

    private IntegrationResult mockPush(String datasetName, String targetDataJobId) {
        String datasetId = UUID.randomUUID().toString();
        String workspace = (properties.getWorkspace() != null && !properties.getWorkspace().isBlank())
                ? properties.getWorkspace() : "my-workspace";
        String resourceUrl = "https://app.powerbi.com/groups/" + workspace + "/datasets/" + datasetId;
        String raw = "{\"simulated\":true,\"dataset\":\"" + datasetName
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"note\":\"Power BI REST API not called (mock mode)\"}";
        log.info("Power BI mock push: dataset {} (targetDataJobId={})", datasetName, targetDataJobId);
        return new IntegrationResult("powerbi", datasetId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realPush(String datasetName, String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(properties.getToken());
        String uri = properties.getBaseUrl() + properties.getPublishPath();
        Map<String, Object> body = Map.of("name", datasetName, "targetDataJobId", targetDataJobId);
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String datasetId = (node != null && node.has("id")) ? node.get("id").asText() : "unknown";
        String resourceUrl = "https://app.powerbi.com/datasets/" + datasetId;
        return new IntegrationResult("powerbi", datasetId, resourceUrl, false,
                node != null ? node.toString() : "{}", Instant.now());
    }
}
