package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.dto.IntegrationResult;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit test for {@link AnalyticsJobDispatcher}. Without Spring the
 * {@code @Async} annotation is inert, so {@code dispatch} runs synchronously and
 * the status transitions can be asserted directly. The dispatcher is constructed
 * manually (with a real {@link ObjectMapper}) because {@code @InjectMocks}
 * cannot inject a concrete ObjectMapper.
 */
@ExtendWith(MockitoExtension.class)
class AnalyticsJobDispatcherTest {

    @Mock private AnalyticsJobRepository repository;
    @Mock private DataServiceClient dataServiceClient;
    @Mock private IntegrationServiceClient integrationServiceClient;

    private AnalyticsJobDispatcher dispatcher;

    // Constructed in @BeforeEach (after Mockito has populated the @Mock fields).
    // JavaTimeModule is required so valueToTree can serialize the Instant fields
    // on ReportResponse / IntegrationResult (Spring's ObjectMapper has it; a plain
    // new ObjectMapper() does not).
    private final ObjectMapper objectMapper =
            new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        dispatcher = new AnalyticsJobDispatcher(
                repository, dataServiceClient, integrationServiceClient, objectMapper);
    }

    @Test
    void generateReportMarksCompletedWithReportResult() {
        AnalyticsJob job = new AnalyticsJob("job-1", "GENERATE_REPORT", "data-job-1", "alice");
        when(repository.findByJobId("job-1")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        ReportResponse report = new ReportResponse(1L, "data-job-1", "r.xlsx", "LOCAL",
                "/tmp/r.xlsx", 1, 2, 123L, "alice", Instant.now());
        when(dataServiceClient.generateReport("data-job-1", "Bearer x")).thenReturn(report);

        dispatcher.dispatch("job-1", "data-job-1", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(job.getResult().get("filename").asText()).isEqualTo("r.xlsx");
        assertThat(job.getErrorMessage()).isNull();
    }

    @Test
    void pushToPowerbiMarksCompletedWithIntegrationResult() {
        AnalyticsJob job = new AnalyticsJob("job-2", "PUSH_TO_POWERBI", "data-job-2", "alice");
        when(repository.findByJobId("job-2")).thenReturn(Optional.of(job));
        when(repository.save(any(AnalyticsJob.class))).thenAnswer(inv -> inv.getArgument(0));
        IntegrationResult result = new IntegrationResult("powerbi", "ds-1",
                "https://app.powerbi.com/datasets/ds-1", true, "{}", Instant.now());
        when(integrationServiceClient.push(eq("powerbi"), eq("data-job-2"), anyString())).thenReturn(result);

        dispatcher.dispatch("job-2", "data-job-2", "Bearer x");

        assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        assertThat(job.getResult().get("platform").asText()).isEqualTo("powerbi");
        assertThat(job.getResult().get("mock").asBoolean()).isTrue();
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
