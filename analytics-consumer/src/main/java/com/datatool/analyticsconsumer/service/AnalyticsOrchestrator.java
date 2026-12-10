package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterOutput;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterPhase;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterRequest;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapter.AdapterSubmission;
import com.datatool.analyticsconsumer.adapter.AnalyticsAdapterSelector;
import com.datatool.analyticsconsumer.config.AnalyticsProperties;
import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.enums.AnalyticsJobStatus;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageException;
import com.datatool.shared.storage.StorageService;
import com.datatool.shared.storage.StorageService.UploadResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Drives one analytics job asynchronously through the full
 * {@link AnalyticsJobStatus} lifecycle. Platform-agnostic: it validates, fetches
 * the processed Excel from data-service, routes it to the resolved
 * {@link AnalyticsAdapter}, polls the platform, retrieves + stores the output,
 * and records report metadata.
 *
 * <p>A job reaches COMPLETED only when the platform operation succeeded and its
 * available output was retrieved and saved. Accepting the request never marks
 * the job COMPLETED. Timeouts -> TIMED_OUT; missing output (for file-output
 * platforms) / connection / auth / external errors -> FAILED with a detailed
 * reason. Transient adapter/storage failures are retried (auth/config errors are
 * not).
 */
@Service
public class AnalyticsOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsOrchestrator.class);

    private final AnalyticsJobRepository repository;
    private final DataServiceClient dataServiceClient;
    private final AnalyticsAdapterSelector adapterSelector;
    private final StorageService storageService;
    private final AnalyticsProperties properties;
    private final ObjectMapper objectMapper;

    public AnalyticsOrchestrator(AnalyticsJobRepository repository,
                                 DataServiceClient dataServiceClient,
                                 AnalyticsAdapterSelector adapterSelector,
                                 StorageService storageService,
                                 AnalyticsProperties properties,
                                 ObjectMapper objectMapper) {
        this.repository = repository;
        this.dataServiceClient = dataServiceClient;
        this.adapterSelector = adapterSelector;
        this.storageService = storageService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Async("analyticsTaskExecutor")
    public void execute(String jobId, String authHeader) {
        AnalyticsJob job = repository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalStateException(
                        "Analytics job vanished before execution: " + jobId));
        try {
            run(job, authHeader);
        } catch (AnalyticsExecutionException e) {
            log.warn("Analytics job {} failed: {}", jobId, e.getMessage());
            fail(job, e.getMessage());
        } catch (Exception e) {
            log.warn("Analytics job {} failed: {}", jobId, e.getMessage(), e);
            fail(job, describe(e));
        }
    }

    private void run(AnalyticsJob job, String authHeader) {
        transition(job, AnalyticsJobStatus.VALIDATING);
        AnalyticsAdapter adapter = resolveAdapter(job);

        transition(job, AnalyticsJobStatus.UPLOADING);
        ExcelInput input = retrieveExcel(job, authHeader);

        if (adapter == null) {
            // GENERATE_REPORT: the report itself is the (only) output.
            UploadResult stored = storeOutput(job, input.bytes, input.report.filename());
            complete(job, buildResult(job, null, null, input.report, stored, null));
            return;
        }

        AdapterSubmission submission = retryTransient(() -> adapter.submit(
                new AdapterRequest(job.getJobId(), job.getOwnerUsername(),
                        job.getTargetDataJobId(), input.bytes, input.report.filename()),
                authHeader));
        job.setExternalExecutionId(submission.externalExecutionId());
        if (submission.phase() == AdapterPhase.FAILED) {
            fail(job, "Platform rejected the submission: " + submission.detail());
            return;
        }
        transition(job, AnalyticsJobStatus.SUBMITTED);

        AdapterPhase phase = pollUntilDone(job, adapter, submission.externalExecutionId(), authHeader);
        if (phase != AdapterPhase.COMPLETED) {
            return; // FAILED / TIMED_OUT already recorded
        }

        transition(job, AnalyticsJobStatus.RETRIEVING_OUTPUT);
        Optional<AdapterOutput> output = retryTransient(() ->
                adapter.retrieveOutput(submission.externalExecutionId(), authHeader));
        if (adapter.expectsFileOutput() && output.isEmpty()) {
            fail(job, "Platform completed but no output was available");
            return;
        }
        UploadResult storedOutput = null;
        if (output.isPresent()) {
            storedOutput = storeOutput(job, output.get().bytes(), output.get().filename());
        }
        complete(job, buildResult(job, adapter.platform(), submission.externalExecutionId(),
                input.report, storedOutput, submission.detail()));
    }

    private AnalyticsAdapter resolveAdapter(AnalyticsJob job) {
        String platform = job.getPlatform();
        if (platform == null || platform.isBlank()) {
            return null; // GENERATE_REPORT
        }
        return adapterSelector.forPlatform(platform.toLowerCase())
                .orElseThrow(() -> new AnalyticsExecutionException(
                        "Unsupported analytics platform: " + platform));
    }

    private ExcelInput retrieveExcel(AnalyticsJob job, String authHeader) {
        ReportResponse report;
        byte[] bytes;
        try {
            report = dataServiceClient.generateReport(job.getTargetDataJobId(), authHeader);
            bytes = dataServiceClient.downloadReport(job.getTargetDataJobId(), report.id(), authHeader);
        } catch (HttpClientErrorException.NotFound e) {
            throw new AnalyticsExecutionException("Processed Excel not available: data job "
                    + job.getTargetDataJobId() + " not found or not owned by " + job.getOwnerUsername());
        } catch (HttpClientErrorException.BadRequest e) {
            throw new AnalyticsExecutionException("Processed Excel not available: data job "
                    + job.getTargetDataJobId() + " has not completed");
        } catch (ResourceAccessException e) {
            throw new AnalyticsExecutionException("Could not reach data-service: " + e.getMessage());
        }
        if (bytes == null || bytes.length == 0) {
            throw new AnalyticsExecutionException("Processed Excel not available: empty file from data-service");
        }
        return new ExcelInput(report, bytes);
    }

    private AdapterPhase pollUntilDone(AnalyticsJob job, AnalyticsAdapter adapter,
                                       String externalExecutionId, String authHeader) {
        long deadline = System.currentTimeMillis() + properties.getPollTimeoutMs();
        while (System.currentTimeMillis() < deadline) {
            AdapterPhase phase;
            try {
                phase = adapter.poll(externalExecutionId, authHeader);
            } catch (RuntimeException e) {
                fail(job, "Platform status poll failed: " + e.getMessage());
                return AdapterPhase.FAILED;
            }
            if (phase == AdapterPhase.COMPLETED) {
                return AdapterPhase.COMPLETED;
            }
            if (phase == AdapterPhase.FAILED) {
                fail(job, "Platform execution failed");
                return AdapterPhase.FAILED;
            }
            transitionIfNotTerminal(job, AnalyticsJobStatus.RUNNING);
            sleep(properties.getPollIntervalMs());
        }
        timeout(job, "Platform execution did not finish within " + properties.getPollTimeoutMs() + " ms");
        return null;
    }

    private UploadResult storeOutput(AnalyticsJob job, byte[] bytes, String filename) {
        try {
            String name = (filename == null || filename.isBlank())
                    ? "analytics-" + job.getJobId() + ".bin" : filename;
            UploadResult stored = storageService.upload(bytes, name,
                    StorageContext.analyticsOutput(job.getOwnerUsername(),
                            job.getPlatform() == null ? "report" : job.getPlatform(),
                            job.getJobId()));
            job.setOutputLocation(stored.location());
            job.setOutputPath(stored.path());
            job.setOutputFilename(name);
            job.setOutputSize((long) bytes.length);
            return stored;
        } catch (StorageException e) {
            throw new AnalyticsExecutionException("Could not store analytics output: " + e.getMessage());
        }
    }

    private JsonNode buildResult(AnalyticsJob job, String platform, String externalExecutionId,
                                 ReportResponse inputReport, UploadResult output, String detail) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("type", job.getType());
        if (platform != null) {
            root.put("platform", platform);
        }
        if (externalExecutionId != null) {
            root.put("externalExecutionId", externalExecutionId);
        }
        root.set("inputReport", objectMapper.valueToTree(inputReport));
        if (output != null) {
            ObjectNode out = objectMapper.createObjectNode();
            out.put("location", output.location());
            out.put("path", output.path());
            out.put("size", output.size());
            root.set("output", out);
        }
        if (detail != null) {
            root.put("detail", detail);
        }
        return root;
    }

    // ---- state transitions ----

    private void transition(AnalyticsJob job, AnalyticsJobStatus status) {
        job.setStatus(status);
        repository.save(job);
    }

    private void transitionIfNotTerminal(AnalyticsJob job, AnalyticsJobStatus status) {
        AnalyticsJobStatus s = job.getStatus();
        if (s != AnalyticsJobStatus.FAILED && s != AnalyticsJobStatus.TIMED_OUT
                && s != AnalyticsJobStatus.COMPLETED) {
            transition(job, status);
        }
    }

    private void complete(AnalyticsJob job, JsonNode result) {
        job.setStatus(AnalyticsJobStatus.COMPLETED);
        job.setResult(result);
        repository.save(job);
    }

    private void fail(AnalyticsJob job, String reason) {
        job.setStatus(AnalyticsJobStatus.FAILED);
        job.setErrorMessage(reason);
        repository.save(job);
    }

    private void timeout(AnalyticsJob job, String reason) {
        job.setStatus(AnalyticsJobStatus.TIMED_OUT);
        job.setErrorMessage(reason);
        repository.save(job);
    }

    // ---- retry / errors ----

    private <T> T retryTransient(Supplier<T> action) {
        int attempts = Math.max(1, properties.getMaxRetries() + 1);
        RuntimeException last = null;
        for (int a = 1; a <= attempts; a++) {
            try {
                return action.get();
            } catch (StorageException e) {
                if (e.getReason() == StorageException.Reason.AUTH
                        || e.getReason() == StorageException.Reason.CONFIG) {
                    throw new AnalyticsExecutionException(e.getMessage());
                }
                last = e;
            } catch (RuntimeException e) {
                last = e;
            }
            if (a < attempts) {
                sleep(properties.getRetryBackoffMs() * a);
            }
        }
        throw new AnalyticsExecutionException("Transient failure exhausted retries: "
                + (last == null ? "unknown" : last.getMessage()));
    }

    private String describe(Throwable e) {
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(Math.max(0, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private record ExcelInput(ReportResponse report, byte[] bytes) {
    }

    /** Carries a clear, user-facing failure reason raised at a known stage. */
    public static class AnalyticsExecutionException extends RuntimeException {
        public AnalyticsExecutionException(String message) {
            super(message);
        }
    }
}
