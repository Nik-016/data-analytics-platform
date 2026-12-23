package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.dto.AnalyticsJobResponse;
import com.datatool.analyticsconsumer.dto.CreateAnalyticsJobRequest;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.enums.IntegrationType;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Creates analytics jobs (persisted as QUEUED), hands them to the async
 * dispatcher, and answers status/list queries. The 202 response captures the
 * job in its QUEUED state; the dispatcher then progresses it to
 * PROCESSING -> COMPLETED/FAILED.
 */
@Service
public class AnalyticsJobService {

    private static final String DEFAULT_TYPE = "GENERATE_REPORT";

    private final AnalyticsJobRepository repository;
    private final AnalyticsJobDispatcher dispatcher;
    private final OutputStorageService outputStorageService;

    public AnalyticsJobService(AnalyticsJobRepository repository,
                               AnalyticsJobDispatcher dispatcher,
                               OutputStorageService outputStorageService) {
        this.repository = repository;
        this.dispatcher = dispatcher;
        this.outputStorageService = outputStorageService;
    }

    public AnalyticsJobResponse create(CreateAnalyticsJobRequest request, String ownerUsername, String authHeader) {
        String type = (request.type() == null || request.type().isBlank())
                ? DEFAULT_TYPE : request.type().toUpperCase();
        try {
            IntegrationType.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown analytics job type: " + type);
        }
        AnalyticsJob job = repository.save(new AnalyticsJob(
                UUID.randomUUID().toString(), type, request.targetDataJobId(), ownerUsername));
        AnalyticsJobResponse response = toResponse(job); // QUEUED snapshot for the response
        dispatcher.dispatch(job.getJobId(), request.targetDataJobId(), authHeader);
        return response;
    }

    public List<AnalyticsJobResponse> list(String ownerUsername) {
        return repository.findByOwnerUsernameOrderByCreatedAtDesc(ownerUsername).stream()
                .map(this::toResponse)
                .toList();
    }

    public AnalyticsJobResponse get(String jobId, String ownerUsername, boolean isAdmin) {
        AnalyticsJob job = repository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!isAdmin && !job.getOwnerUsername().equals(ownerUsername)) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }
        return toResponse(job);
    }

    private AnalyticsJobResponse toResponse(AnalyticsJob j) {
        boolean hasOutput = j.getOutputFilename() != null && !j.getOutputFilename().isBlank();
        return new AnalyticsJobResponse(j.getJobId(), j.getType(), j.getTargetDataJobId(),
                j.getStatus().name(), j.getOwnerUsername(), j.getResult(), j.getErrorMessage(),
                j.getCreatedAt(), j.getStartedAt(), j.getCompletedAt(),
                j.getOutputFilename(), j.getOutputLocation(), j.getExportLocation(),
                j.getExportPath(), j.getExportFilename(), j.getResourceUrl(), j.getMockResult(), hasOutput);
    }

    /** A stored analytics output file ready to stream back to the owner. */
    public record DownloadedOutput(String filename, byte[] content) {
    }

    /**
     * Owner-scoped download of a completed analytics job's output file. Returns
     * 404 when the job has no stored output (e.g. a platform that returned only
     * a resource URL, or a job that did not reach COMPLETED with an output).
     */
    public DownloadedOutput downloadOutput(String jobId, String username, boolean isAdmin) {
        AnalyticsJob job = repository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!isAdmin && !job.getOwnerUsername().equals(username)) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }
        if (job.getOutputFilename() == null || job.getOutputFilename().isBlank()) {
            throw new ResourceNotFoundException("No output file for job " + jobId);
        }
        byte[] content = outputStorageService.read(job.getJobId(), job.getOutputFilename());
        return new DownloadedOutput(job.getOutputFilename(), content);
    }
}
