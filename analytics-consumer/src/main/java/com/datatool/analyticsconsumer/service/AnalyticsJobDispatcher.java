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

import java.time.Instant;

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
    private final OutputStorageService outputStorageService;
    private final ObjectMapper objectMapper;

    public AnalyticsJobDispatcher(AnalyticsJobRepository repository,
                                  DataServiceClient dataServiceClient,
                                  IntegrationServiceClient integrationServiceClient,
                                  OutputStorageService outputStorageService,
                                  ObjectMapper objectMapper) {
        this.repository = repository;
        this.dataServiceClient = dataServiceClient;
        this.integrationServiceClient = integrationServiceClient;
        this.outputStorageService = outputStorageService;
        this.objectMapper = objectMapper;
    }

    @Async("analyticsTaskExecutor")
    public void dispatch(String jobId, String targetDataJobId, String authHeader) {
        AnalyticsJob job = repository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalStateException("Analytics job vanished before dispatch: " + jobId));
        transition(job, JobStatus.VALIDATING);
        try {
            IntegrationType type = IntegrationType.valueOf(job.getType());
            switch (type) {
                case GENERATE_REPORT -> {
                    transition(job, JobStatus.RUNNING);
                    ReportResponse report = dataServiceClient.generateReport(targetDataJobId, authHeader);
                    transition(job, JobStatus.RETRIEVING_OUTPUT);
                    byte[] reportBytes = dataServiceClient.downloadReport(
                            targetDataJobId, report.id(), authHeader);
                    if (reportBytes == null || reportBytes.length == 0) {
                        throw new IllegalStateException(
                                "data-service produced no report bytes for job " + targetDataJobId);
                    }
                    String stored = outputStorageService.store(jobId, report.filename(), reportBytes);
                    job.setResult(objectMapper.valueToTree(report));
                    job.setOutputFilename(stored);
                    job.setOutputLocation("LOCAL");
                    job.setMockResult(false);
                    job.setStatus(JobStatus.COMPLETED);
                    repository.save(job);
                }
                case PUSH_TO_KNIME, PUSH_TO_POWERBI, PUSH_TO_TABLEAU, PUSH_TO_ACE -> {
                    String platform = type.platform();
                    // Step 1: export the dataset (input file) via data-service SftpService.
                    transition(job, JobStatus.UPLOADING);
                    DataServiceClient.ExportedFile exported;
                    try {
                        exported = dataServiceClient.exportDataset(targetDataJobId, authHeader);
                    } catch (Exception e) {
                        throw new IllegalStateException(
                                "Analytics input export / SFTP transfer failed: " + e.getMessage(), e);
                    }
                    if (exported.content() == null || exported.content().length == 0) {
                        throw new IllegalStateException(
                                "No export dataset bytes from data-service for job " + targetDataJobId);
                    }
                    // Durable reference to the PostgreSQL-derived input file.
                    job.setExportLocation(exported.location());
                    job.setExportPath(exported.path());
                    job.setExportFilename(exported.filename());
                    repository.save(job);
                    String inputName = (exported.filename() == null || exported.filename().isBlank())
                            ? "export-" + targetDataJobId + ".csv" : exported.filename();

                    // Step 2: submit the export file to the platform /executions endpoint.
                    transition(job, JobStatus.SUBMITTED);
                    IntegrationServiceClient.PlatformExecution exec;
                    try {
                        transition(job, JobStatus.RUNNING);
                        exec = integrationServiceClient.executeWithFile(
                                platform, targetDataJobId, exported.content(),
                                inputName,
                                exported.totalRecords(), exported.validRecords(), exported.invalidRecords(),
                                authHeader);
                    } catch (Exception e) {
                        throw new IllegalStateException(
                                "Platform " + platform + " submission failed: " + e.getMessage(), e);
                    }

                    // Step 3: retrieve + validate output — never mark COMPLETED without a non-empty output file or resource URL.
                    transition(job, JobStatus.RETRIEVING_OUTPUT);
                    boolean hasOutput = exec.output() != null && exec.output().length > 0;
                    boolean hasUrl = exec.resourceUrl() != null && !exec.resourceUrl().isBlank();
                    if (!hasOutput && !hasUrl) {
                        job.setStatus(JobStatus.FAILED);
                        job.setErrorMessage("Platform " + platform
                                + " returned no output file and no resource URL");
                    } else {
                        IntegrationResult integration = new IntegrationResult(
                                platform, exec.resourceId(), exec.resourceUrl(),
                                exec.mock(), exec.summary(), Instant.now());
                        job.setResult(objectMapper.valueToTree(integration));
                        job.setMockResult(exec.mock());
                        if (hasUrl) {
                            job.setResourceUrl(exec.resourceUrl());
                        }
                        if (hasOutput) {
                            String stored = outputStorageService.store(
                                    jobId, exec.outputFilename(), exec.output());
                            job.setOutputFilename(stored);
                            job.setOutputLocation("LOCAL");
                        }
                        job.setStatus(JobStatus.COMPLETED);
                    }
                    repository.save(job);
                }
            }
        } catch (IllegalArgumentException e) {
            log.warn("Analytics job {} has unknown type '{}'", jobId, job.getType());
            fail(job, "Unknown analytics job type: " + job.getType());
        } catch (Exception e) {
            log.warn("Analytics job {} failed: {}", jobId, e.getMessage());
            fail(job, e.getMessage());
        }
    }

    /** Persist a status transition so the polling frontend sees progress. */
    private void transition(AnalyticsJob job, JobStatus status) {
        job.setStatus(status);
        repository.save(job);
    }

    private void fail(AnalyticsJob job, String message) {
        job.setStatus(JobStatus.FAILED);
        job.setErrorMessage(message);
        repository.save(job);
    }
}
