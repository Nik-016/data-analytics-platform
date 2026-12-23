package com.datatool.tableauservice.service;

import com.datatool.shared.analytics.MockAnalyticsOutputGenerator;
import com.datatool.shared.dto.ExecutionResult;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.tableauservice.config.TableauProperties;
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
 * Publishes a dataset as a Tableau datasource. In mock mode (default) the
 * publish is simulated and the result is flagged {@code mock=true}; in real mode
 * it calls the Tableau REST API
 * ({@code POST {baseUrl}/api/3.18/sites/{siteId}/datasources} with
 * {@code X-Tableau-Auth}). The real-mode call is structurally complete but not
 * runtime-tested (real publishing also needs a .hyper datasource file).
 */
@Service
public class TableauAdapter {

    private static final Logger log = LoggerFactory.getLogger(TableauAdapter.class);

    private final TableauProperties properties;
    private final RestTemplate restTemplate;

    public TableauAdapter(TableauProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        String datasourceName = "daia-" + targetDataJobId;
        if (properties.isMock()) {
            return mockPublish(datasourceName, targetDataJobId);
        }
        return realPublish(datasourceName, targetDataJobId);
    }

    private IntegrationResult mockPublish(String datasourceName, String targetDataJobId) {
        String datasourceId = UUID.randomUUID().toString();
        String site = (properties.getContentUrl() != null && !properties.getContentUrl().isBlank())
                ? properties.getContentUrl() : properties.getSite();
        String resourceUrl = properties.getBaseUrl() + "/#/site/" + site + "/datasources/" + datasourceId;
        String raw = "{\"simulated\":true,\"datasource\":\"" + datasourceName
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"note\":\"Tableau REST API not called (mock mode)\"}";
        log.info("Tableau mock publish: datasource {} (targetDataJobId={})", datasourceName, targetDataJobId);
        return new IntegrationResult("tableau", datasourceId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realPublish(String datasourceName, String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Tableau-Auth", properties.getToken());
        String uri = properties.getBaseUrl() + "/api/3.18/sites/" + properties.getSite() + "/datasources";
        Map<String, Object> body = Map.of("datasource",
                Map.of("name", datasourceName, "targetDataJobId", targetDataJobId));
        ResponseEntity<JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), JsonNode.class);
        JsonNode node = response.getBody();
        String datasourceId = (node != null && node.has("datasource") && node.get("datasource").has("id"))
                ? node.get("datasource").get("id").asText() : UUID.randomUUID().toString();
        String resourceUrl = properties.getBaseUrl() + "/#/datasources/" + datasourceId;
        return new IntegrationResult("tableau", datasourceId, resourceUrl, false,
                node != null ? node.toString() : "{}", Instant.now());
    }

    /**
     * Execute against an actual dataset file (the export CSV from data-service).
     * Mock mode produces a REAL analysis output CSV via
     * {@link MockAnalyticsOutputGenerator} (flagged {@code mock=true}); real
     * file-execution is not wired in this build and fails honestly.
     */
    public ExecutionResult execute(byte[] fileBytes, String filename,
                                   String targetDataJobId, String ownerUsername,
                                   int totalRecords, int validRecords, int invalidRecords) {
        if (properties.isMock()) {
            return mockExecuteWithFile(fileBytes, filename, targetDataJobId,
                    totalRecords, validRecords, invalidRecords);
        }
        throw new BadRequestException(
                "Real Tableau file-execution is not configured in this build: set TABLEAU_MOCK=true "
                        + "(default) for a real mock analysis output, or configure a Tableau site "
                        + "plus datasource-publish/output-retrieval support.");
    }

    private ExecutionResult mockExecuteWithFile(byte[] fileBytes, String filename, String targetDataJobId,
                                                int totalRecords, int validRecords, int invalidRecords) {
        MockAnalyticsOutputGenerator.Output out =
                MockAnalyticsOutputGenerator.generate("tableau", fileBytes, filename,
                        totalRecords, validRecords, invalidRecords);
        String datasourceId = UUID.randomUUID().toString();
        String site = (properties.getContentUrl() != null && !properties.getContentUrl().isBlank())
                ? properties.getContentUrl() : properties.getSite();
        String resourceUrl = properties.getBaseUrl() + "/#/site/" + site + "/datasources/" + datasourceId;
        log.info("Tableau mock execution with file: targetDataJobId={}, output={} ({} bytes)",
                targetDataJobId, out.filename(), out.content().length);
        return new ExecutionResult(out.content(), out.filename(), datasourceId,
                resourceUrl, true, out.summary());
    }
}
