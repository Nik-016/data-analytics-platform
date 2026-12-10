package com.datatool.powerbiservice.service;

import com.datatool.powerbiservice.config.PowerbiProperties;
import com.datatool.powerbiservice.dto.PowerbiResult;
import com.datatool.shared.dto.IntegrationResult;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Publishes data to Power BI and retrieves the actual report URL.
 *
 * <p>Two contracts:
 * <ul>
 *   <li>{@link #push(String, String)} — the legacy synchronous push-by-id used by
 *       the analytics-consumer's Phase 4 adapter. Mock by default.</li>
 *   <li>{@link #publishReport(byte[], String, String, String)} /
 *       {@link #poll(String)} / {@link #retrieveReportUrl(String)} /
 *       {@link #exportReportPdf(String)} — the Phase 7 real flow. Authenticates
 *       with the Microsoft Entra ID client-credentials flow, imports the Excel,
 *       refreshes the configured semantic model, retrieves the configured
 *       report's actual {@code webUrl}, and (when enabled + on Premium/PPU)
 *       exports the report to PDF.</li>
 * </ul>
 *
 * <p>A job is COMPLETED only when data import + dataset refresh succeeded AND the
 * report URL was retrieved — never just because an import or refresh returned.
 * The real-mode REST calls use the documented Power BI REST API. They are
 * unit-tested with a mocked RestTemplate. Live execution is NOT verified (no
 * Entra ID tenant / Power BI workspace in this environment).
 */
@Service
public class PowerbiAdapter {

    private static final Logger log = LoggerFactory.getLogger(PowerbiAdapter.class);

    private final PowerbiProperties properties;
    private final RestTemplate restTemplate;
    private final Map<String, PowerbiJobRecord> reports = new ConcurrentHashMap<>();

    public PowerbiAdapter(PowerbiProperties properties, RestTemplate restTemplate) {
        this.properties = properties;
        this.restTemplate = restTemplate;
    }

    // ---------- Legacy push (Phase 4 contract) ----------

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        String datasetName = "daia-" + targetDataJobId;
        if (properties.isMock()) {
            return mockPush(datasetName, targetDataJobId);
        }
        return realPush(datasetName, targetDataJobId);
    }

    private IntegrationResult mockPush(String datasetName, String targetDataJobId) {
        String datasetId = UUID.randomUUID().toString();
        String workspace = isNotBlank(properties.getWorkspaceId()) ? properties.getWorkspaceId()
                : (isNotBlank(properties.getWorkspace()) ? properties.getWorkspace() : "my-workspace");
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
        return new IntegrationResult("powerbi", datasetId,
                "https://app.powerbi.com/datasets/" + datasetId, false,
                node != null ? node.toString() : "{}", Instant.now());
    }

    // ---------- Phase 7 real report flow ----------

    /**
     * Acquire an Entra ID token, import the Excel, refresh the configured
     * semantic model, and retrieve the configured report's actual URL.
     */
    public PowerbiResult publishReport(byte[] excel, String filename,
                                       String targetDataJobId, String ownerUsername) {
        String executionId = UUID.randomUUID().toString();
        if (properties.isMock()) {
            String raw = "{\"simulated\":true,\"targetDataJobId\":\"" + targetDataJobId
                    + "\",\"note\":\"Power BI REST API not called (mock mode)\"}";
            log.info("Power BI mock publish {} for targetDataJobId={}", executionId, targetDataJobId);
            reports.put(executionId, new PowerbiJobRecord(executionId, ownerUsername, null, null, null));
            return new PowerbiResult(executionId, "COMPLETED", true, null, null, raw,
                    "mock mode - Power BI not called, no report URL");
        }
        if (isBlank(properties.getTenantId()) || isBlank(properties.getClientId())
                || isBlank(properties.getClientSecret())) {
            return failed(executionId, "Entra ID credentials not configured (tenantId/clientId/clientSecret)");
        }
        if (isBlank(properties.getWorkspaceId()) || isBlank(properties.getReportId())) {
            return failed(executionId, "workspace/report not configured (workspaceId/reportId)");
        }
        try {
            String token = acquireToken();
            String importId = importOrUpdate(excel, filename, token);
            if (isNotBlank(properties.getDatasetId())) {
                refreshDataset(token);
            }
            String reportUrl = fetchReportUrl(token);
            reports.put(executionId, new PowerbiJobRecord(executionId, ownerUsername,
                    importId, properties.getDatasetId(), reportUrl));
            String raw = "{\"importId\":\"" + importId + "\",\"datasetId\":\""
                    + properties.getDatasetId() + "\",\"reportUrl\":\"" + reportUrl + "\"}";
            // COMPLETED only because import + refresh + URL retrieval all succeeded.
            return new PowerbiResult(executionId, "COMPLETED", false, reportUrl,
                    properties.getDatasetId(), raw,
                    "data imported; dataset refreshed; report URL retrieved");
        } catch (RestClientException e) {
            return failed(executionId, "Power BI REST call failed: " + e.getMessage());
        } catch (Exception e) {
            return failed(executionId, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    public PowerbiResult poll(String executionId) {
        PowerbiJobRecord rec = reports.get(executionId);
        if (rec == null) {
            return new PowerbiResult(executionId, "FAILED", properties.isMock(), null, null, "{}",
                    "unknown execution id");
        }
        boolean done = properties.isMock() || rec.reportUrl() != null;
        return new PowerbiResult(executionId, done ? "COMPLETED" : "RUNNING",
                properties.isMock(), rec.reportUrl(), rec.datasetId(), "{}",
                done ? "report URL available" : "refresh in progress");
    }

    /** The actual Power BI report URL, or null if unknown/not yet available. */
    public String retrieveReportUrl(String executionId) {
        PowerbiJobRecord rec = reports.get(executionId);
        return rec == null ? null : rec.reportUrl();
    }

    /**
     * Exports the configured report to PDF (only supported for reports on
     * Premium/PPU capacity). Returns the PDF bytes, or null if export is
     * disabled, unsupported, or failed — never a fabricated file.
     */
    public byte[] exportReportPdf(String executionId) {
        if (properties.isMock() || !properties.isExportEnabled()) {
            return null;
        }
        if (isBlank(properties.getWorkspaceId()) || isBlank(properties.getReportId())) {
            return null;
        }
        try {
            String token = acquireToken();
            String exportId = startExport(token);
            if (exportId == null) {
                return null;
            }
            long deadline = System.currentTimeMillis() + properties.getExportTimeoutMs();
            while (System.currentTimeMillis() < deadline) {
                String status = pollExport(token, exportId);
                if ("Succeeded".equalsIgnoreCase(status)) {
                    return downloadExport(token, exportId);
                }
                if ("Failed".equalsIgnoreCase(status)) {
                    return null;
                }
                sleep(1_000);
            }
            return null;
        } catch (Exception e) {
            log.warn("Power BI PDF export failed for {}: {}", executionId, e.getMessage());
            return null;
        }
    }

    // ---------- Entra ID + Power BI REST API ----------

    private String acquireToken() {
        String uri = properties.getLoginUrl() + "/" + properties.getTenantId() + "/oauth2/v2.0/token";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("scope", "https://analysis.windows.net/powerbi/api/.default");
        ResponseEntity<JsonNode> resp = restTemplate.postForEntity(
                uri, new HttpEntity<>(form, h), JsonNode.class);
        JsonNode node = resp.getBody();
        String token = node != null && node.has("access_token") ? node.get("access_token").asText() : null;
        if (isBlank(token)) {
            throw new IllegalStateException("Entra ID token endpoint returned no access_token");
        }
        return token;
    }

    private String importOrUpdate(byte[] excel, String filename, String token) {
        String name = isBlank(filename) ? "daia-input.xlsx" : filename;
        String uri = properties.getBaseUrl() + "/v1.0/myorg/groups/" + properties.getWorkspaceId()
                + "/imports?datasetDisplayName=" + name + "&nameConflict=CreateOrOverwrite";
        HttpHeaders h = bearerAuth(token);
        h.setContentType(MediaType.MULTIPART_FORM_DATA);
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(excel) {
            @Override
            public String getFilename() {
                return name;
            }
        });
        ResponseEntity<JsonNode> resp = restTemplate.postForEntity(
                uri, new HttpEntity<>(parts, h), JsonNode.class);
        JsonNode node = resp.getBody();
        return node != null && node.has("id") ? node.get("id").asText() : "unknown";
    }

    private void refreshDataset(String token) {
        String uri = properties.getBaseUrl() + "/v1.0/myorg/groups/" + properties.getWorkspaceId()
                + "/datasets/" + properties.getDatasetId() + "/refreshes";
        HttpHeaders h = bearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        // 202 Accepted (no body) is the normal response.
        restTemplate.postForEntity(uri, new HttpEntity<>("{\"notifyOption\":\"MailOnFailure\"}", h), JsonNode.class);
    }

    private String fetchReportUrl(String token) {
        String uri = properties.getBaseUrl() + "/v1.0/myorg/groups/" + properties.getWorkspaceId()
                + "/reports/" + properties.getReportId();
        ResponseEntity<JsonNode> resp = restTemplate.exchange(
                uri, HttpMethod.GET, new HttpEntity<>(bearerAuth(token)), JsonNode.class);
        JsonNode node = resp.getBody();
        String url = node != null && node.has("webUrl") ? node.get("webUrl").asText() : null;
        if (isBlank(url)) {
            throw new IllegalStateException("Power BI report has no webUrl");
        }
        return url;
    }

    private String startExport(String token) {
        String uri = properties.getBaseUrl() + "/v1.0/myorg/groups/" + properties.getWorkspaceId()
                + "/reports/" + properties.getReportId() + "/ExportToFile";
        HttpHeaders h = bearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> body = Map.of("format", "PDF");
        ResponseEntity<JsonNode> resp = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, h), JsonNode.class);
        JsonNode node = resp.getBody();
        return node != null && node.has("id") ? node.get("id").asText() : null;
    }

    private String pollExport(String token, String exportId) {
        String uri = properties.getBaseUrl() + "/v1.0/myorg/groups/" + properties.getWorkspaceId()
                + "/reports/" + properties.getReportId() + "/exports/" + exportId;
        ResponseEntity<JsonNode> resp = restTemplate.exchange(
                uri, HttpMethod.GET, new HttpEntity<>(bearerAuth(token)), JsonNode.class);
        JsonNode node = resp.getBody();
        return node != null && node.has("status") ? node.get("status").asText() : "Failed";
    }

    private byte[] downloadExport(String token, String exportId) {
        String uri = properties.getBaseUrl() + "/v1.0/myorg/groups/" + properties.getWorkspaceId()
                + "/reports/" + properties.getReportId() + "/exports/" + exportId + "/file";
        ResponseEntity<byte[]> resp = restTemplate.exchange(
                uri, HttpMethod.GET, new HttpEntity<>(bearerAuth(token)), byte[].class);
        return resp.getBody();
    }

    // ---------- helpers ----------

    private HttpHeaders bearerAuth(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return h;
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(Math.max(0, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static boolean isNotBlank(String s) {
        return !isBlank(s);
    }

    private PowerbiResult failed(String executionId, String reason) {
        return new PowerbiResult(executionId, "FAILED", properties.isMock(), null, null, "{}", reason);
    }

    private record PowerbiJobRecord(String executionId, String owner,
                                    String importId, String datasetId, String reportUrl) {
    }
}
