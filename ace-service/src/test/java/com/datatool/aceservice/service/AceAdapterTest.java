package com.datatool.aceservice.service;

import com.datatool.aceservice.config.AceProperties;
import com.datatool.aceservice.dto.AceResult;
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
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AceAdapter}. Mock mode is exercised directly; real mode
 * is exercised with a mocked {@link RestTemplate} returning realistic ACE
 * backend JSON responses (no live ACE backend).
 */
@ExtendWith(MockitoExtension.class)
class AceAdapterTest {

    @Mock RestTemplate restTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ObjectNode obj() {
        return objectMapper.createObjectNode();
    }

    private AceProperties mockProps() {
        AceProperties p = new AceProperties();
        p.setMock(true);
        return p;
    }

    private AceProperties realProps() {
        AceProperties p = new AceProperties();
        p.setMock(false);
        p.setBaseUrl("http://localhost:9009");
        p.setApiVersion("v1");
        p.setModel("sales-forecast");
        return p;
    }

    @Test
    void legacyMockRunReturnsSimulatedResult() {
        AceAdapter adapter = new AceAdapter(mockProps(), restTemplate);
        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("ace");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceUrl()).contains("/runs/");
        assertThat(result.rawResponse()).contains("simulated");
    }

    @Test
    void mockSubmitReturnsRunningWithoutOutput() {
        AceAdapter adapter = new AceAdapter(mockProps(), restTemplate);
        AceResult result = adapter.submitCalculation(new byte[]{1, 2}, "input.xlsx", "dj-1", "alice");

        assertThat(result.mock()).isTrue();
        assertThat(result.status()).isEqualTo("RUNNING");
        assertThat(result.runId()).isNull();      // mock: no real run id
        assertThat(result.detail()).contains("not configured");
    }

    @Test
    void mockPollCompletesWithoutOutput() {
        AceAdapter adapter = new AceAdapter(mockProps(), restTemplate);
        String id = adapter.submitCalculation(new byte[]{1}, "input.xlsx", "dj-1", "alice").executionId();
        AceResult polled = adapter.poll(id);

        assertThat(polled.status()).isEqualTo("COMPLETED");
        assertThat(polled.mock()).isTrue();
        assertThat(adapter.retrieveCalculationOutput(id)).isNull(); // mock: no fake output
    }

    @Test
    void realSubmitPostsToPipelineRunsAndReturnsRunning() {
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("runId", "RUN-1").put("status", "RUNNING")));
        AceAdapter adapter = new AceAdapter(realProps(), restTemplate);
        AceResult result = adapter.submitCalculation(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(result.mock()).isFalse();
        assertThat(result.status()).isEqualTo("RUNNING");
        assertThat(result.runId()).isEqualTo("RUN-1");
        assertThat(result.rawResponse()).contains("RUN-1");
    }

    @Test
    void realPollCompletesAndRetrievesOutput() {
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("runId", "RUN-1")));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("status", "COMPLETED")));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(new byte[]{9, 9, 9}));

        AceAdapter adapter = new AceAdapter(realProps(), restTemplate);
        String id = adapter.submitCalculation(new byte[]{1}, "input.xlsx", "dj-1", "alice").executionId();
        AceResult polled = adapter.poll(id);

        assertThat(polled.status()).isEqualTo("COMPLETED");
        assertThat(polled.runId()).isEqualTo("RUN-1");
        assertThat(polled.resultsUrl()).contains("/runs/RUN-1/results");
        assertThat(adapter.retrieveCalculationOutput(id)).containsExactly(9, 9, 9);
    }

    @Test
    void realPollStillRunningDoesNotFetchOutput() {
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("runId", "RUN-1")));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(obj().put("status", "RUNNING")));

        AceAdapter adapter = new AceAdapter(realProps(), restTemplate);
        String id = adapter.submitCalculation(new byte[]{1}, "input.xlsx", "dj-1", "alice").executionId();
        AceResult polled = adapter.poll(id);

        assertThat(polled.status()).isEqualTo("RUNNING");
        assertThat(adapter.retrieveCalculationOutput(id)).isNull();
    }

    @Test
    void realSubmitFailsWhenBackendUnreachable() {
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenThrow(new RestClientException("Connection refused"));
        AceAdapter adapter = new AceAdapter(realProps(), restTemplate);
        AceResult result = adapter.submitCalculation(new byte[]{1}, "input.xlsx", "dj-1", "alice");

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.detail()).contains("unreachable");
    }
}
