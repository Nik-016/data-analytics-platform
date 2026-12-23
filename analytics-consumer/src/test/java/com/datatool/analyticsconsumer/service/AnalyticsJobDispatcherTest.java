package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.enums.JobStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit test for {@link AnalyticsJobDispatcher}. Without Spring the
 * {@code @Async} annotation is inert, so {@code dispatch} runs synchronously and
 * the status transitions can be asserted directly. The dispatcher is constructed
 * manually (with a real {@link ObjectMapper}) because {@code @InjectMocks}
 * cannot inject a concrete ObjectMapper.
 *
 * <p>Updated for the end-to-end flow: GENERATE_REPORT now downloads the report
 * bytes from data-service and stores them; PUSH_TO_* exports the dataset,
 * submits it via {@code executeWithFile}, validates that a real output (or a
 * resource URL) was produced, and stores the output. A platform that returns
 * neither output nor URL is marked FAILED (never a fake success).
 */
@ExtendWith(MockitoExtension.class)
class AnalyticsJobDispatcherTest {

    @Mock private AnalyticsJobRepository repository;
    @Mock private DataServiceClient dataServiceClient;
    @Mock private IntegrationServiceClient integrationServiceClient;
    @Mock private OutputStorageService outputStorageService;

    private AnalyticsJobDispatcher dispatcher;

    private final ObjectMapper objectMapper =
            new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        dispatcher = new AnalyticsJobDispatcher(
                repository, dataServiceClient, integrationServiceClient,
                outputStorageService, objectMapper);
    }

    @Test
    void generateReportMarksCompletedWithReportResultAndStoresOutput() {
        AnalyticsJob job = new AnalyticsJob("job-1", "GENERATE_REPORT", "data-job-1", "alice");
        when(repository.findByJobId("job-1")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        ReportResponse report = new ReportResponse(1L, "data-job-1", "r.xlsx", "LOCAL",
                "/tmp/r.xlsx", 1, 2, 123L, "alice", Instant.now());
        when(dataServiceClient.generateReport("data-job-1", "Bearer x")).thenReturn(report);
        when(dataServiceClient.downloadReport(eq("data-job-1"), eq(1L), anyString()))
                .thenReturn(new byte[]{1, 2, 3});
        when(outputStorageService.store(eq("job-1"), eq("r.xlsx"), any(byte[].class)))
                .thenReturn("r.xlsx");

        dispatcher.dispatch("job-1", "data-job-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(job.getResult().get("filename").asText()).isEqualTo("r.xlsx");
        assertThat(job.getOutputFilename()).isEqualTo("r.xlsx");
        assertThat(job.getMockResult()).isFalse();
        assertThat(job.getErrorMessage()).isNull();
    }

    @Test
    void pushToPowerbiMarksCompletedWithIntegrationResultAndStoresOutput() {
        AnalyticsJob job = new AnalyticsJob("job-2", "PUSH_TO_POWERBI", "data-job-2", "alice");
        when(repository.findByJobId("job-2")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.exportDataset(eq("data-job-2"), anyString()))
                .thenReturn(new DataServiceClient.ExportedFile(new byte[]{'a', ',', 'b'}, "LOCAL", 3, 3, 0));
        IntegrationServiceClient.PlatformExecution exec =
                new IntegrationServiceClient.PlatformExecution(
                        new byte[]{'o', 'u', 't'}, "powerbi-output-1.csv", "ds-1",
                        "https://app.powerbi.com/datasets/ds-1", true,
                        "{\"platform\":\"powerbi\",\"mock\":true}");
        when(integrationServiceClient.executeWithFile(
                eq("powerbi"), eq("data-job-2"), any(byte[].class), anyString(),
                anyInt(), anyInt(), anyInt(), anyString()))
                .thenReturn(exec);
        when(outputStorageService.store(eq("job-2"), eq("powerbi-output-1.csv"), any(byte[].class)))
                .thenReturn("powerbi-output-1.csv");

        dispatcher.dispatch("job-2", "data-job-2", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(job.getResult().get("platform").asText()).isEqualTo("powerbi");
        assertThat(job.getResult().get("mock").asBoolean()).isTrue();
        assertThat(job.getOutputFilename()).isEqualTo("powerbi-output-1.csv");
        assertThat(job.getMockResult()).isTrue();
    }

    @Test
    void pushToPlatformWithNoOutputAndNoUrlMarksFailed() {
        AnalyticsJob job = new AnalyticsJob("job-5", "PUSH_TO_ACE", "data-job-5", "alice");
        when(repository.findByJobId("job-5")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.exportDataset(eq("data-job-5"), anyString()))
                .thenReturn(new DataServiceClient.ExportedFile(new byte[]{'a'}, "LOCAL", 1, 1, 0));
        IntegrationServiceClient.PlatformExecution empty =
                new IntegrationServiceClient.PlatformExecution(new byte[0], "", "r-1", "", true, "");
        when(integrationServiceClient.executeWithFile(
                eq("ace"), eq("data-job-5"), any(byte[].class), anyString(),
                anyInt(), anyInt(), anyInt(), anyString()))
                .thenReturn(empty);

        dispatcher.dispatch("job-5", "data-job-5", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("no output");
    }

    @Test
    void pushStoresDatabaseExportReferenceAndPassesItsFilenameToThePlatform() {
        AnalyticsJob job = new AnalyticsJob("job-6", "PUSH_TO_KNIME", "data-job-6", "alice");
        when(repository.findByJobId("job-6")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.exportDataset(eq("data-job-6"), anyString()))
                .thenReturn(new DataServiceClient.ExportedFile(new byte[]{'a'}, "SFTP", 4, 3, 1,
                        "/data-analytics/reports/data-job-6/export-data-job-6-1.csv",
                        "export-data-job-6-1.csv"));
        IntegrationServiceClient.PlatformExecution exec =
                new IntegrationServiceClient.PlatformExecution(
                        new byte[]{'o'}, "knime-output.csv", "x-1", "", true, "{}");
        when(integrationServiceClient.executeWithFile(
                eq("knime"), eq("data-job-6"), any(byte[].class), eq("export-data-job-6-1.csv"),
                anyInt(), anyInt(), anyInt(), anyString()))
                .thenReturn(exec);
        when(outputStorageService.store(eq("job-6"), eq("knime-output.csv"), any(byte[].class)))
                .thenReturn("knime-output.csv");

        dispatcher.dispatch("job-6", "data-job-6", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(job.getExportLocation()).isEqualTo("SFTP");
        assertThat(job.getExportPath())
                .isEqualTo("/data-analytics/reports/data-job-6/export-data-job-6-1.csv");
        assertThat(job.getExportFilename()).isEqualTo("export-data-job-6-1.csv");
    }

    @Test
    void sftpExportFailureMarksJobFailedAndNeverSubmitsToThePlatform() {
        AnalyticsJob job = new AnalyticsJob("job-7", "PUSH_TO_POWERBI", "data-job-7", "alice");
        when(repository.findByJobId("job-7")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.exportDataset(eq("data-job-7"), anyString()))
                .thenThrow(new RuntimeException("SFTP upload failed: Connection refused"));

        dispatcher.dispatch("job-7", "data-job-7", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("SFTP upload failed");
        org.mockito.Mockito.verifyNoInteractions(integrationServiceClient);
    }

    @Test
    void failureMarksFailedWithMessage() {
        AnalyticsJob job = new AnalyticsJob("job-3", "GENERATE_REPORT", "data-job-3", "alice");
        when(repository.findByJobId("job-3")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dataServiceClient.generateReport("data-job-3", "Bearer x"))
                .thenThrow(new RuntimeException("data-service down"));

        dispatcher.dispatch("job-3", "data-job-3", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("data-service down");
    }

    @Test
    void unknownTypeMarksFailed() {
        AnalyticsJob job = new AnalyticsJob("job-4", "BOGUS", "data-job-4", "alice");
        when(repository.findByJobId("job-4")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));

        dispatcher.dispatch("job-4", "data-job-4", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrorMessage()).contains("Unknown analytics job type");
    }
}
