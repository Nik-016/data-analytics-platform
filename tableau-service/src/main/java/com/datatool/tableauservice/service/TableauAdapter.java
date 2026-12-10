package com.datatool.tableauservice.service;

import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageService;
import com.datatool.tableauservice.config.TableauProperties;
import com.datatool.tableauservice.dto.TableauResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Publishes data to Tableau and retrieves the actual dashboard view URL.
 *
 * <p>Two contracts:
 * <ul>
 *   <li>{@link #push(String, String)} — the legacy synchronous push-by-id used by
 *       the analytics-consumer's Phase 4 adapter. Mock by default.</li>
 *   <li>{@link #publishDashboard(byte[], String, String, String)} /
 *       {@link #poll(String)} / {@link #retrieveDashboardUrl(String)} — the
 *       Phase 6 real flow. The input Excel is stored on shared storage; the
 *       adapter signs in with a Personal Access Token, refreshes the configured
 *       published datasource, and retrieves the configured workbook's view URL
 *       from the Tableau REST API (constructed from the API-returned
 *       {@code contentUrl}s, not invented).</li>
 * </ul>
 *
 * <p>The real-mode REST calls use the documented Tableau REST API. They are
 * unit-tested with a mocked RestTemplate. Live execution against a real Tableau
 * Server/Cloud is NOT verified (no site in this environment).
 */
@Service
public class TableauAdapter {

    private static final Logger log = LoggerFactory.getLogger(TableauAdapter.class);

    private final TableauProperties properties;
    private final RestTemplate restTemplate;
    private final StorageService storageService;
    private final Map<String, TableauJobRecord> dashboards = new ConcurrentHashMap<>();

    public TableauAdapter(TableauProperties properties, RestTemplate restTemplate, StorageService storageService) {
        this.properties = properties;
        this.restTemplate = restTemplate;
        this.storageService = storageService;
    }

    // ---------- Legacy push (Phase 4 contract) ----------

    public IntegrationResult push(String targetDataJobId, String ownerUsername) {
        String datasourceName = "daia-" + targetDataJobId;
        if (properties.isMock()) {
            return mockPush(datasourceName, targetDataJobId);
        }
        return realPush(datasourceName, targetDataJobId);
    }

    private IntegrationResult mockPush(String datasourceName, String targetDataJobId) {
        String datasourceId = UUID.randomUUID().toString();
        String site = isNotBlank(properties.getContentUrl()) ? properties.getContentUrl() : properties.getSite();
        String resourceUrl = properties.getBaseUrl() + "/#/site/" + site + "/datasources/" + datasourceId;
        String raw = "{\"simulated\":true,\"datasource\":\"" + datasourceName
                + "\",\"targetDataJobId\":\"" + targetDataJobId
                + "\",\"note\":\"Tableau REST API not called (mock mode)\"}";
        log.info("Tableau mock push: datasource {} (targetDataJobId={})", datasourceName, targetDataJobId);
        return new IntegrationResult("tableau", datasourceId, resourceUrl, true, raw, Instant.now());
    }

    private IntegrationResult realPush(String datasourceName, String targetDataJobId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Tableau-Auth", properties.getToken());
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion()
                + "/sites/" + properties.getSite() + "/datasources";
        Map<String, Object> body = Map.of("datasource",
                Map.of("name", datasourceName, "targetDataJobId", targetDataJobId));
        ResponseEntity<com.fasterxml.jackson.databind.JsonNode> response = restTemplate.postForEntity(
                uri, new HttpEntity<>(body, headers), com.fasterxml.jackson.databind.JsonNode.class);
        com.fasterxml.jackson.databind.JsonNode node = response.getBody();
        String datasourceId = (node != null && node.has("datasource") && node.get("datasource").has("id"))
                ? node.get("datasource").get("id").asText() : UUID.randomUUID().toString();
        return new IntegrationResult("tableau", datasourceId,
                properties.getBaseUrl() + "/#/datasources/" + datasourceId, false,
                node != null ? node.toString() : "{}", Instant.now());
    }

    // ---------- Phase 6 real dashboard flow ----------

    /**
     * Store the input Excel on shared storage, sign in with the PAT, refresh the
     * configured datasource, and retrieve the configured workbook's view URL.
     */
    public TableauResult publishDashboard(byte[] excel, String filename,
                                          String targetDataJobId, String ownerUsername) {
        String executionId = UUID.randomUUID().toString();
        String inputName = isBlank(filename) ? "input.xlsx" : filename;

        StorageService.UploadResult input;
        try {
            input = storageService.upload(excel, inputName,
                    StorageContext.analyticsInput(ownerUsername, executionId));
        } catch (Exception e) {
            return failed(executionId, "Could not store input Excel: " + e.getMessage());
        }

        if (properties.isMock()) {
            String raw = "{\"simulated\":true,\"targetDataJobId\":\"" + targetDataJobId
                    + "\",\"note\":\"Tableau REST API not called (mock mode)\"}";
            log.info("Tableau mock dashboard {} for targetDataJobId={}", executionId, targetDataJobId);
            dashboards.put(executionId, new TableauJobRecord(executionId, ownerUsername, input, null, null, null, null));
            return new TableauResult(executionId, "COMPLETED", true, null, null, raw,
                    "mock mode - Tableau not called, no dashboard URL");
        }

        if (isBlank(properties.getDatasourceId()) || isBlank(properties.getWorkbookId())) {
            return failed(executionId, "datasource/workbook not configured (set workbookId + datasourceId)");
        }
        try {
            Auth auth = signIn();
            String siteId = isNotBlank(properties.getSiteId()) ? properties.getSiteId() : auth.siteId();
            String jobId = refreshDatasource(auth.token(), siteId, properties.getDatasourceId());
            String viewUrl = retrieveViewUrl(auth.token(), siteId,
                    properties.getWorkbookId(), properties.getViewId());
            dashboards.put(executionId, new TableauJobRecord(executionId, ownerUsername, input,
                    siteId, jobId, viewUrl, properties.getDatasourceId()));
            String raw = "{\"workbookId\":\"" + properties.getWorkbookId()
                    + "\",\"datasourceId\":\"" + properties.getDatasourceId()
                    + "\",\"refreshJob\":\"" + jobId + "\",\"viewUrl\":\"" + viewUrl + "\"}";
            return new TableauResult(executionId, "COMPLETED", false, viewUrl,
                    properties.getDatasourceId(), raw,
                    "datasource refreshed; dashboard URL retrieved");
        } catch (RestClientException e) {
            return failed(executionId, "Tableau REST call failed: " + e.getMessage());
        } catch (Exception e) {
            return failed(executionId, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    public TableauResult poll(String executionId) {
        TableauJobRecord rec = dashboards.get(executionId);
        if (rec == null) {
            return new TableauResult(executionId, "FAILED", properties.isMock(), null, null, "{}",
                    "unknown execution id");
        }
        boolean done = properties.isMock() || rec.viewUrl() != null;
        return new TableauResult(executionId, done ? "COMPLETED" : "RUNNING",
                properties.isMock(), rec.viewUrl(), rec.datasourceId(), "{}",
                done ? "dashboard URL available" : "refresh in progress");
    }

    /** The actual dashboard view URL, or null if unknown/not yet available. */
    public String retrieveDashboardUrl(String executionId) {
        TableauJobRecord rec = dashboards.get(executionId);
        return rec == null ? null : rec.viewUrl();
    }

    // ---------- Tableau REST API (v3.21) ----------

    private Auth signIn() throws Exception {
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion() + "/auth/signin";
        String contentUrl = properties.getContentUrl() == null ? "" : properties.getContentUrl();
        String body = "<tsRequest><credentials apiTokenName=\"" + xmlEscape(properties.getTokenName())
                + "\" apiTokenSecret=\"" + xmlEscape(properties.getTokenSecret())
                + "\"><site contentUrl=\"" + xmlEscape(contentUrl) + "\"/></credentials></tsRequest>";
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_XML);
        ResponseEntity<String> resp = restTemplate.exchange(
                uri, HttpMethod.POST, new HttpEntity<>(body, h), String.class);
        String xml = resp.getBody();
        String token = attr(xml, "credentials", "token");
        String siteId = attr(xml, "site", "id");
        if (isBlank(token) || isBlank(siteId)) {
            throw new IllegalStateException("Tableau sign-in returned no token/site id");
        }
        return new Auth(token, siteId);
    }

    private String refreshDatasource(String token, String siteId, String datasourceId) throws Exception {
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion()
                + "/sites/" + siteId + "/datasources/" + datasourceId + "/refresh";
        HttpHeaders h = new HttpHeaders();
        h.set("X-Tableau-Auth", token);
        h.setContentType(MediaType.APPLICATION_XML);
        ResponseEntity<String> resp = restTemplate.exchange(
                uri, HttpMethod.POST, new HttpEntity<>("<tsRequest/>", h), String.class);
        String jobId = attr(resp.getBody(), "job", "id");
        return isBlank(jobId) ? "unknown" : jobId;
    }

    private String retrieveViewUrl(String token, String siteId, String workbookId, String viewId) throws Exception {
        String uri = properties.getBaseUrl() + "/api/" + properties.getApiVersion()
                + "/sites/" + siteId + "/workbooks/" + workbookId;
        HttpHeaders h = new HttpHeaders();
        h.set("X-Tableau-Auth", token);
        ResponseEntity<String> resp = restTemplate.exchange(
                uri, HttpMethod.GET, new HttpEntity<>(h), String.class);
        String xml = resp.getBody();
        String workbookContentUrl = attr(xml, "workbook", "contentUrl");
        String viewContentUrl = viewContentUrl(xml, viewId);
        if (isBlank(workbookContentUrl) || isBlank(viewContentUrl)) {
            throw new IllegalStateException("Tableau workbook/view contentUrl not found");
        }
        // Documented Tableau view URL format, built from API-returned contentUrls.
        return properties.getBaseUrl() + "/#/views/" + workbookContentUrl + "/" + viewContentUrl;
    }

    // ---------- XML helpers ----------

    private Document parseXml(String xml) throws Exception {
        if (xml == null) throw new IllegalStateException("empty Tableau response");
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(false);
        DocumentBuilder b = f.newDocumentBuilder();
        return b.parse(new InputSource(new StringReader(xml)));
    }

    private String attr(String xml, String tagName, String attrName) throws Exception {
        Document doc = parseXml(xml);
        NodeList nodes = doc.getElementsByTagName(tagName);
        if (nodes.getLength() == 0) return null;
        return ((Element) nodes.item(0)).getAttribute(attrName);
    }

    private String viewContentUrl(String xml, String viewId) throws Exception {
        Document doc = parseXml(xml);
        NodeList views = doc.getElementsByTagName("view");
        for (int i = 0; i < views.getLength(); i++) {
            Element v = (Element) views.item(i);
            if (isBlank(viewId) || viewId.equals(v.getAttribute("id"))) {
                return v.getAttribute("contentUrl");
            }
        }
        return null;
    }

    private static String xmlEscape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
    private static boolean isNotBlank(String s) { return !isBlank(s); }

    private TableauResult failed(String executionId, String reason) {
        return new TableauResult(executionId, "FAILED", properties.isMock(), null, null, "{}", reason);
    }

    private record Auth(String token, String siteId) {
    }

    private record TableauJobRecord(String executionId, String owner,
                                    StorageService.UploadResult input, String siteId,
                                    String refreshJobId, String viewUrl, String datasourceId) {
    }
}
