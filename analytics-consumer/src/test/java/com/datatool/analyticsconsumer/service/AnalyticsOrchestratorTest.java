package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterOutput;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterPhase;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterSubmission;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapterSelector;
import com.datatool.analyticsconsumer.config.AnalyticsProperties;
import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.enums.AnalyticsJobStatus;
import com.datatool.shared.storage.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AnalyticsOrchestrator}: no Spring context, no database.
 * Drives the lifecycle directly with mocked data-service, adapter selector and
 * storage, and a real {@link AnalyticsProperties} (fast timeouts) +
 * {@link ObjectMapper}.
 */
@ExtendWith(MockitoExtension.class)
class AnalyticsOrchestratorTest {

    @Mock AnalyticsJobRepository repository;
    @Mock DataServiceClient dataServiceClient;
    @Mock AnalyticsAdapterSelector adapterSelector;
    @Mock StorageService storageService;

    private AnalyticsOrchestrator orchestrator;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        AnalyticsProperties props = new AnalyticsProperties();
        props.setPollIntervalMs(10);
        props.setPollTimeoutMs(200);
        props.setMaxRetries(1);
        props.setRetryBackoffMs(5);
        orchestrator = new AnalyticsOrchestrator(repository, dataServiceClient,
                adapterSelector, storageService, props, objectMapper);
    }

    private AnalyticsJob job(String type, String platform) {
        return new AnalyticsJob("aj-1", type, "data-job-1", platform, "alice");
    }

    private ReportResponse report() {
        return new ReportResponse(1L, "data-job-1", "report.xlsx", "LOCAL",
                "/tmp/r.xlsx", 2, 0, 5L, "alice", Instant.now());
    }

    @Test
    void generateReportStoresOutputAndCompletes() {
        AnalyticsJob job = job("GENERATE_REPORT", null);
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport(anyString(), anyString())).thenReturn(report());
        when(dataServiceClient.downloadReport(anyString(), any(), anyString()))
                .thenReturn(new byte[]{1, 2, 3, 4, 5});
        when(storageService.upload(any(), anyString(), any()))
                .thenReturn(new StorageService.UploadResult("LOCAL", "/tmp/o.xlsx", 5L));

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.COMPLETED);
        assertThat(job.getOutputFilename()).isEqualTo("report.xlsx");
        assertThat(job.getOutputSize()).isEqualTo(5L);
        assertThat(job.getResult().get("type").asText()).isEqualTo("GENERATE_REPORT");
        assertThat(job.getResult().has("inputReport")).isTrue();
        assertThat(job.getResult().has("output")).isTrue();
    }

    @Test
    void pushToPowerbiCompletesWithoutFileOutput() {
        AnalyticsJob job = job("PUSH_TO_POWERBI", "powerbi");
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport(anyString(), anyString())).thenReturn(report());
        when(dataServiceClient.downloadReport(anyString(), any(), anyString()))
                .thenReturn(new byte[]{1, 2, 3});
        AnalyticsAdapter adapter = fakeAdapter("powerbi", false, AdapterPhase.COMPLETED, Optional.empty());
        when(adapterSelector.forPlatform("powerbi")).thenReturn(Optional.of(adapter));

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.COMPLETED);
        assertThat(job.getExternalExecutionId()).isEqualTo("ext-1");
        assertThat(job.getResult().get("platform").asText()).isEqualTo("powerbi");
        assertThat(job.getResult().has("output")).isFalse(); // push platform, no file output
    }

    @Test
    void pushToKnimeFailsWhenOutputMissing() {
        AnalyticsJob job = job("PUSH_TO_KNIME", "knime");
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport(anyString(), anyString())).thenReturn(report());
        when(dataServiceClient.downloadReport(anyString(), any(), anyString()))
                .thenReturn(new byte[]{1, 2, 3});
        AnalyticsAdapter adapter = fakeAdapter("knime", true, AdapterPhase.COMPLETED, Optional.empty());
        when(adapterSelector.forPlatform("knime")).thenReturn(Optional.of(adapter));

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("no output");
    }

    @Test
    void pushToKnimeRetrievesRealOutputAndCompletes() {
        AnalyticsJob job = job("PUSH_TO_KNIME", "knime");
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport(anyString(), anyString())).thenReturn(report());
        when(dataServiceClient.downloadReport(anyString(), any(), anyString()))
                .thenReturn(new byte[]{1, 2, 3});
        AdapterOutput output = new AdapterOutput(new byte[]{9, 8, 7}, "workflow-output.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                objectMapper.createObjectNode().put("workflow", "sales-aggregation"));
        AnalyticsAdapter adapter = fakeAdapter("knime", true, AdapterPhase.COMPLETED, Optional.of(output));
        when(adapterSelector.forPlatform("knime")).thenReturn(Optional.of(adapter));
        when(storageService.upload(any(), anyString(), any()))
                .thenReturn(new StorageService.UploadResult("LOCAL", "/tmp/wo.xlsx", 3L));

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.COMPLETED);
        assertThat(job.getOutputFilename()).isEqualTo("workflow-output.xlsx");
        assertThat(job.getResult().get("platform").asText()).isEqualTo("knime");
        assertThat(job.getResult().get("externalExecutionId").asText()).isEqualTo("ext-1");
    }

    @Test
    void dataServiceNotFoundFailsWithOwnershipMessage() {
        AnalyticsJob job = job("GENERATE_REPORT", null);
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport(anyString(), anyString()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found",
                        HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("not found or not owned");
    }

    @Test
    void platformTimeoutMarksTimedOut() {
        AnalyticsJob job = job("PUSH_TO_POWERBI", "powerbi");
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport(anyString(), anyString())).thenReturn(report());
        when(dataServiceClient.downloadReport(anyString(), any(), anyString()))
                .thenReturn(new byte[]{1, 2, 3});
        // Poll always returns RUNNING -> the orchestrator times out.
        AnalyticsAdapter adapter = fakeAdapter("powerbi", false, AdapterPhase.RUNNING, Optional.empty());
        when(adapterSelector.forPlatform("powerbi")).thenReturn(Optional.of(adapter));

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.TIMED_OUT);
        assertThat(job.getErrorMessage()).contains("did not finish");
    }

    @Test
    void unsupportedPlatformFails() {
        AnalyticsJob job = job("PUSH_TO_ACE", "ace");
        when(repository.findByJobId("aj-1")).thenReturn(Optional.of(job));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(adapterSelector.forPlatform("ace")).thenReturn(Optional.empty());

        orchestrator.execute("aj-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(AnalyticsJobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("Unsupported");
    }

    private AnalyticsAdapter fakeAdapter(String platform, boolean expectsOutput,
                                         AdapterPhase pollPhase, Optional<AdapterOutput> output) {
        return new AnalyticsAdapter() {
            @Override public String platform() { return platform; }
            @Override public boolean expectsFileOutput() { return expectsOutput; }
            @Override public AdapterSubmission submit(AdapterRequest r, String a) {
                return new AdapterSubmission("ext-1", AdapterPhase.COMPLETED, "raw");
            }
            @Override public AdapterPhase poll(String e, String a) { return pollPhase; }
            @Override public Optional<AdapterOutput> retrieveOutput(String e, String a) { return output; }
        };
    }
}
