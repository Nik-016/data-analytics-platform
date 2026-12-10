package com.datatool.powerbiservice.service;

import com.datatool.powerbiservice.config.PowerbiProperties;
import com.datatool.powerbiservice.dto.PowerbiResult;
import com.datatool.shared.dto.IntegrationResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link PowerbiAdapter}. Mock mode is exercised directly; real
 * mode is exercised with a mocked {@link RestTemplate} returning realistic
 * Power BI / Entra ID JSON responses (no live tenant).
 */
@ExtendWith(MockitoExtension.class)
class PowerbiAdapterTest {

    @Mock RestTemplate restTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ObjectNode obj() {
        return objectMapper.createObjectNode();
    }

    private PowerbiProperties mockProps() {
        PowerbiProperties p = new PowerbiProperties();
        p.setMock(true);
        return p;
    }

    private PowerbiProperties realProps() {
        PowerbiProperties p = new PowerbiProperties();
        p.setMock(false);
        p.setBaseUrl("https://api.powerbi.com");
        p.setLoginUrl("https://login.microsoftonline.com");
        p.setTenantId("TENANT-1");
        p.setClientId("CLIENT-1");
        p.setClientSecret("secret");
        p.setWorkspaceId("WS-1");
        p.setDatasetId("DS-1");
        p.setReportId("RP-1");
        return p;
    }

    @Test
    void mockPushReturnsSimulatedResult() {
        PowerbiAdapter adapter = new PowerbiAdapter(mockProps(), restTemplate);
        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("powerbi");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceUrl()).startsWith("https://app.powerbi.com/");
        assertThat(result.rawResponse()).contains("simulated");
    }

    @Test
    void mockPublishReportReturnsCompletedWithoutUrl() {
        PowerbiAdapter adapter = new PowerbiAdapter(mockProps(), restTemplate);
        PowerbiResult result = adapter.publishReport(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(result.mock()).isTrue();
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.reportUrl()).isNull(); // mock mode: no real URL
    }

    @Test
    void mockRetrieveReportUrlIsNull() {
        PowerbiAdapter adapter = new PowerbiAdapter(mockProps(), restTemplate);
        adapter.publishReport(new byte[]{1}, "input.xlsx", "dj-1", "alice");
        assertThat(adapter.retrieveReportUrl("anything")).isNull();
    }

    @Test
    void realPublishReportAcquiresTokenImportsRefreshesAndRetrievesUrl() {
        // postForEntity call order: acquireToken -> importOrUpdate -> refreshDataset
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("access_token", "TOKEN-XYZ")),
                        ResponseEntity.ok(obj().put("id", "IMPORT-1")),
                        ResponseEntity.ok(obj()));
        // exchange call: retrieveReportUrl (GET report -> webUrl)
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("webUrl",
                        "https://app.powerbi.com/groups/WS-1/reports/RP-1")));

        PowerbiAdapter adapter = new PowerbiAdapter(realProps(), restTemplate);
        PowerbiResult result = adapter.publishReport(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(result.mock()).isFalse();
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.datasetId()).isEqualTo("DS-1");
        assertThat(result.reportUrl())
                .isEqualTo("https://app.powerbi.com/groups/WS-1/reports/RP-1");
        assertThat(result.rawResponse()).contains("IMPORT-1").contains("reportUrl");
        assertThat(result.detail()).contains("report URL retrieved");
    }

    @Test
    void realPublishFailsWhenEntraCredentialsNotConfigured() {
        PowerbiProperties p = realProps();
        p.setTenantId(null);
        PowerbiAdapter adapter = new PowerbiAdapter(p, restTemplate);
        PowerbiResult result = adapter.publishReport(new byte[]{1}, "input.xlsx", "dj-1", "alice");

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.detail()).contains("Entra ID credentials");
    }

    @Test
    void realPublishFailsWhenTokenEndpointReturnsNoToken() {
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("error", "invalid_client")));
        PowerbiAdapter adapter = new PowerbiAdapter(realProps(), restTemplate);
        PowerbiResult result = adapter.publishReport(new byte[]{1}, "input.xlsx", "dj-1", "alice");

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.detail()).contains("access_token");
    }

    @Test
    void exportReportPdfDisabledReturnsNull() {
        PowerbiProperties p = realProps(); // exportEnabled=false by default
        PowerbiAdapter adapter = new PowerbiAdapter(p, restTemplate);
        assertThat(adapter.exportReportPdf("any")).isNull();
    }

    @Test
    void exportReportPdfSucceedsAndReturnsBytes() {
        PowerbiProperties p = realProps();
        p.setExportEnabled(true);
        // postForEntity order: acquireToken -> startExport
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("access_token", "TOKEN-XYZ")),
                        ResponseEntity.ok(obj().put("id", "EXP-1")));
        // exchange: pollExport (JsonNode -> Succeeded), then downloadExport (byte[])
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("status", "Succeeded")));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(new byte[]{7, 7, 7}));

        PowerbiAdapter adapter = new PowerbiAdapter(p, restTemplate);
        byte[] pdf = adapter.exportReportPdf("any");

        assertThat(pdf).containsExactly(7, 7, 7);
    }
}
