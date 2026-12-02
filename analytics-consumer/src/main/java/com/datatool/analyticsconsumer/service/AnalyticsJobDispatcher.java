package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.enums.IntegrationType;
import com.datatool.shared.enums.JobStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Runs an analytics job asynchronously on the {@code analyticsTaskExecutor}.
 * Kept in a separate bean from {@link AnalyticsJobService} so Spring's async
 * proxy intercepts the {@code @Async} call (self-invocation would bypass it).
 *
 * <p>Routes on the job type: {@code GENERATE_REPORT} calls data-service to
 * produce an XLSX report; {@code PUSH_TO_*} calls the matching integration
 * service to push the dataset into the platform. The result (a
 * {@link ReportResponse} or an {@link IntegrationResult}) is stored on the job
 * as JSON. On failure the job is marked FAILED with the error message; an
 * unknown type is also FAILED.
 */
@Service
public class AnalyticsJobDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsJobDispatcher.class);

    private final AnalyticsJobRepository repository;
    private final DataServiceClient dataServiceClient;
    private final IntegrationServiceClient integrationServiceClient;
    private final ObjectMapper objectMapper;

    public AnalyticsJobDispatcher(AnalyticsJobRepository repository,
                                  DataServiceClient dataServiceClient,
                                  IntegrationServiceClient integrationServiceClient,
                                  ObjectMapper objectMapper) {
        this.repository = repository;
        this.dataServiceClient = dataServiceClient;
        this.integrationServiceClient = integrationServiceClient;
        this.objectMapper = objectMapper;
    }

    @Async("analyticsTaskExecutor")
    public void dispatch(String jobId, String targetDataJobId, String authHeader) {
        AnalyticsJob job = repository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalStateException("Analytics job vanished before dispatch: " + jobId));
        job.setStatus(JobStatus.PROCESSING);
        repository.save(job);
        try {
            IntegrationType type = IntegrationType.valueOf(job.getType());
            JsonNode result = switch (type) {
                case GENERATE_REPORT -> {
                    ReportResponse report = dataServiceClient.generateReport(targetDataJobId, authHeader);
                    yield objectMapper.valueToTree(report);
                }
                case PUSH_TO_KNIME, PUSH_TO_POWERBI, PUSH_TO_TABLEAU, PUSH_TO_ACE -> {
                    IntegrationResult integration = integrationServiceClient.push(
                            type.platform(), targetDataJobId, authHeader);
                    yield objectMapper.valueToTree(integration);
                }
            };
            job.setStatus(JobStatus.COMPLETED);
            job.setResult(result);
            repository.save(job);
        } catch (IllegalArgumentException e) {
            log.warn("Analytics job {} has unknown type '{}'", jobId, job.getType());
            job.setStatus(JobStatus.FAILED);
            job.setErrorMessage("Unknown analytics job type: " + job.getType());
            repository.save(job);
        } catch (Exception e) {
            log.warn("Analytics job {} failed: {}", jobId, e.getMessage());
            job.setStatus(JobStatus.FAILED);
            job.setErrorMessage(e.getMessage());
            repository.save(job);
        }
    }
}
