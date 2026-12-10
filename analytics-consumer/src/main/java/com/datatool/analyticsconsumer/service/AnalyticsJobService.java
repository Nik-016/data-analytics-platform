package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.dto.AnalyticsJobResponse;
import com.datatool.analyticsconsumer.dto.CreateAnalyticsJobRequest;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.enums.AnalyticsJobStatus;
import com.datatool.shared.enums.IntegrationType;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ConflictException;
import com.datatool.shared.exception.ResourceNotFoundException;
import com.datatool.shared.storage.StorageService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Creates analytics jobs (persisted as QUEUED), hands them to the async
 * orchestrator, and answers status/list/output queries. The 202 response
 * captures the job in its QUEUED state; the orchestrator then progresses it
 * through the {@link AnalyticsJobStatus} lifecycle.
 *
 * <p>Duplicate prevention: a new job for the same owner / data job / type is
 * rejected with 409 while a non-terminal one is already running.
 */
@Service
public class AnalyticsJobService {

    private static final String DEFAULT_TYPE = "GENERATE_REPORT";

    /** Non-terminal statuses used for duplicate detection. */
    private static final Set<AnalyticsJobStatus> ACTIVE = Set.of(
            AnalyticsJobStatus.QUEUED,
            AnalyticsJobStatus.VALIDATING,
            AnalyticsJobStatus.UPLOADING,
            AnalyticsJobStatus.SUBMITTED,
            AnalyticsJobStatus.RUNNING,
            AnalyticsJobStatus.RETRIEVING_OUTPUT);

    private final AnalyticsJobRepository repository;
    private final AnalyticsOrchestrator orchestrator;
    private final StorageService storageService;

    public AnalyticsJobService(AnalyticsJobRepository repository,
                               AnalyticsOrchestrator orchestrator,
                               StorageService storageService) {
        this.repository = repository;
        this.orchestrator = orchestrator;
        this.storageService = storageService;
    }

    public AnalyticsJobResponse create(CreateAnalyticsJobRequest request, String ownerUsername, String authHeader) {
        String type = (request.type() == null || request.type().isBlank())
                ? DEFAULT_TYPE : request.type().toUpperCase();
        try {
            IntegrationType.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown analytics job type: " + type);
        }
        String platform = platformFor(type);
        if (repository.countActiveDuplicates(ownerUsername, request.targetDataJobId(), type, ACTIVE) > 0) {
            throw new ConflictException("An analytics job is already running for data job "
                    + request.targetDataJobId() + " with type " + type);
        }
        AnalyticsJob job = repository.save(new AnalyticsJob(
                UUID.randomUUID().toString(), type, request.targetDataJobId(), platform, ownerUsername));
        AnalyticsJobResponse response = toResponse(job); // QUEUED snapshot
        orchestrator.execute(job.getJobId(), authHeader);
        return response;
    }

    public List<AnalyticsJobResponse> list(String ownerUsername) {
        return repository.findByOwnerUsernameOrderByCreatedAtDesc(ownerUsername).stream()
                .map(this::toResponse)
                .toList();
    }

    public AnalyticsJobResponse get(String jobId, String ownerUsername, boolean isAdmin) {
        return toResponse(loadOwnedJob(jobId, ownerUsername, isAdmin));
    }

    /** Downloads the stored output file for a completed job (owner-scoped). */
    public ReportDownload downloadOutput(String jobId, String ownerUsername, boolean isAdmin) {
        AnalyticsJob job = loadOwnedJob(jobId, ownerUsername, isAdmin);
        if (job.getOutputLocation() == null || job.getOutputPath() == null
                || job.getOutputFilename() == null) {
            throw new ResourceNotFoundException("No output file available for job " + jobId);
        }
        byte[] content = storageService.download(
                job.getOutputLocation(), job.getOutputPath(), job.getOutputFilename());
        return new ReportDownload(job.getOutputFilename(), content);
    }

    private AnalyticsJob loadOwnedJob(String jobId, String ownerUsername, boolean isAdmin) {
        AnalyticsJob job = repository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!isAdmin && !job.getOwnerUsername().equals(ownerUsername)) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }
        return job;
    }

    private String platformFor(String type) {
        return switch (type) {
            case "PUSH_TO_KNIME" -> "knime";
            case "PUSH_TO_POWERBI" -> "powerbi";
            case "PUSH_TO_TABLEAU" -> "tableau";
            case "PUSH_TO_ACE" -> "ace";
            default -> null; // GENERATE_REPORT
        };
    }

    private AnalyticsJobResponse toResponse(AnalyticsJob j) {
        return new AnalyticsJobResponse(
                j.getJobId(), j.getType(), j.getTargetDataJobId(), j.getPlatform(),
                j.getStatus().name(), j.getExternalExecutionId(),
                j.getOutputLocation(), j.getOutputFilename(), j.getOutputSize(),
                j.getOwnerUsername(), j.getResult(), j.getErrorMessage(),
                j.getCreatedAt(), j.getStartedAt(), j.getCompletedAt());
    }

    public record ReportDownload(String filename, byte[] content) {
    }
}
