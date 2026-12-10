package com.datatool.knimeservice.service;

import com.datatool.knimeservice.config.KnimeProperties;
import com.datatool.knimeservice.dto.KnimeExecution;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link KnimeAdapter}. Mock mode is exercised directly; real
 * mode is exercised with a mocked {@link RestTemplate} (no live KNIME Server).
 */
@ExtendWith(MockitoExtension.class)
class KnimeAdapterTest {

    @Mock RestTemplate restTemplate;
    @Mock StorageService storageService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private KnimeProperties mockProps() {
        KnimeProperties p = new KnimeProperties();
        p.setMock(true);
        return p;
    }

    private KnimeProperties realProps() {
        KnimeProperties p = new KnimeProperties();
        p.setMock(false);
        p.setBaseUrl("http://knime-server:8080/knime");
        p.setWorkflowPath("/Users/daia/sales/RegionalAggregation");
        p.setUser("knime-user");
        p.setPassword("secret");
        return p;
    }

    private StorageService.UploadResult uploadResult() {
        return new StorageService.UploadResult("LOCAL", "/tmp/store/file.xlsx", 5L);
    }

    private void stubUpload() {
        when(storageService.upload(any(), anyString(), any(StorageContext.class)))
                .thenReturn(uploadResult());
    }

    @Test
    void mockPushReturnsSimulatedResult() {
        KnimeAdapter adapter = new KnimeAdapter(mockProps(), restTemplate, storageService);
        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("knime");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceUrl()).contains("/rest/v4/jobs/");
        assertThat(result.rawResponse()).contains("simulated");
    }

    @Test
    void mockSubmitExecutionStoresInputAndReturnsCompleted() {
        stubUpload();
        KnimeAdapter adapter = new KnimeAdapter(mockProps(), restTemplate, storageService);
        KnimeExecution exec = adapter.submitExecution(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(exec.mock()).isTrue();
        assertThat(exec.state()).isEqualTo("COMPLETED");
        assertThat(exec.executionId()).isNotBlank();
        verify(storageService).upload(any(), eq("input.xlsx"), any(StorageContext.class));
    }

    @Test
    void mockRetrieveOutputIsNull() {
        stubUpload();
        KnimeAdapter adapter = new KnimeAdapter(mockProps(), restTemplate, storageService);
        adapter.submitExecution(new byte[]{1}, "input.xlsx", "dj-1", "alice");
        assertThat(adapter.retrieveOutput("anything")).isNull();
    }

    @Test
    void realSubmitExecutionCallsKnimeServerAndRecordsOutput() throws Exception {
        stubUpload();
        JsonNode node = objectMapper.readTree("{\"id\":\"job-77\",\"state\":\"EXECUTING\"}");
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(node));

        KnimeAdapter adapter = new KnimeAdapter(realProps(), restTemplate, storageService);
        KnimeExecution exec = adapter.submitExecution(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(exec.mock()).isFalse();
        assertThat(exec.executionId()).isEqualTo("job-77");
        assertThat(exec.state()).isEqualTo("RUNNING"); // EXECUTING -> RUNNING
        assertThat(exec.rawResponse()).contains("job-77");

        when(storageService.download(anyString(), anyString(), anyString())).thenReturn(new byte[]{9, 8, 7});
        assertThat(adapter.retrieveOutput("job-77")).containsExactly(9, 8, 7);
    }

    @Test
    void realPollMapsKnimeStates() throws Exception {
        stubUpload();
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(objectMapper.readTree("{\"id\":\"job-1\",\"state\":\"EXECUTING\"}")));

        KnimeAdapter adapter = new KnimeAdapter(realProps(), restTemplate, storageService);
        adapter.submitExecution(new byte[]{1}, "input.xlsx", "dj-1", "alice");

        when(restTemplate.exchange(anyString(), eq(HttpMethod.GET), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(objectMapper.readTree("{\"id\":\"job-1\",\"state\":\"EXECUTED\"}")),
                        ResponseEntity.ok(objectMapper.readTree("{\"id\":\"job-1\",\"state\":\"EXECUTING\"}")),
                        ResponseEntity.ok(objectMapper.readTree("{\"id\":\"job-1\",\"state\":\"EXECUTION_FAILED\"}")));

        assertThat(adapter.poll("job-1").state()).isEqualTo("COMPLETED");
        assertThat(adapter.poll("job-1").state()).isEqualTo("RUNNING");
        assertThat(adapter.poll("job-1").state()).isEqualTo("FAILED");
    }

    @Test
    void realPollUnknownExecutionReturnsFailed() {
        KnimeAdapter adapter = new KnimeAdapter(realProps(), restTemplate, storageService);
        assertThat(adapter.poll("does-not-exist").state()).isEqualTo("FAILED");
    }

    @Test
    void realSubmitFailureReturnsFailedState() {
        stubUpload();
        when(restTemplate.postForEntity(anyString(), any(), eq(JsonNode.class)))
                .thenThrow(new ResourceAccessException("KNIME unreachable"));
        KnimeAdapter adapter = new KnimeAdapter(realProps(), restTemplate, storageService);
        KnimeExecution exec = adapter.submitExecution(new byte[]{1}, "input.xlsx", "dj-1", "alice");
        assertThat(exec.state()).isEqualTo("FAILED");
        assertThat(exec.detail()).contains("KNIME Server submission failed");
    }
}
