package com.datatool.dataservice.service;

import com.datatool.dataservice.config.DataProcessingProperties;
import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.ProcessingConfigDefinition;
import com.datatool.dataservice.dto.InvalidRecordResponse;
import com.datatool.dataservice.dto.JobDetailResponse;
import com.datatool.dataservice.dto.ProcessedRecordResponse;
import com.datatool.dataservice.dto.UploadResponse;
import com.datatool.dataservice.repository.DataProcessingJobRepository;
import com.datatool.dataservice.repository.InvalidRecordRepository;
import com.datatool.dataservice.repository.ProcessedRecordRepository;
import com.datatool.dataservice.repository.ProcessingConfigurationRepository;
import com.datatool.dataservice.service.CsvProcessingService.InvalidRow;
import com.datatool.dataservice.service.CsvProcessingService.ProcessingResult;
import com.datatool.shared.enums.JobStatus;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Orchestrates the upload pipeline: validate the file, resolve the config,
 * process the CSV, persist the job + records and return a summary.
 *
 * <p>Transaction strategy (so a job row always survives a processing failure):
 * <ul>
 *   <li>The job is saved as PROCESSING via the repository (each repo call is
 *       its own transaction).</li>
 *   <li>Records are persisted atomically by {@link DataRecordPersistenceService}
 *       (a separate bean, so its {@code @Transactional} is honoured).</li>
 *   <li>The job is then updated to COMPLETED; on an unexpected error it is
 *       marked FAILED with a message and the error is rethrown.</li>
 * </ul>
 *
 * <p>Client errors (bad file, missing required columns, malformed CSV, bad
 * config) are detected BEFORE the job is created and surface as HTTP 400 with
 * no job row.
 */
@Service
public class DataProcessingService {

    private static final Logger log = LoggerFactory.getLogger(DataProcessingService.class);

    private final DataProcessingJobRepository jobRepository;
    private final ProcessedRecordRepository processedRecordRepository;
    private final InvalidRecordRepository invalidRecordRepository;
    private final ProcessingConfigurationRepository configurationRepository;
    private final CsvProcessingService csvProcessingService;
    private final ExcelFileReader excelFileReader;
    private final DataRecordPersistenceService persistenceService;
    private final DataProcessingProperties properties;
    private final ObjectMapper objectMapper;

    public DataProcessingService(DataProcessingJobRepository jobRepository,
                                 ProcessedRecordRepository processedRecordRepository,
                                 InvalidRecordRepository invalidRecordRepository,
                                 ProcessingConfigurationRepository configurationRepository,
                                 CsvProcessingService csvProcessingService,
                                 ExcelFileReader excelFileReader,
                                 DataRecordPersistenceService persistenceService,
                                 DataProcessingProperties properties,
                                 ObjectMapper objectMapper) {
        this.jobRepository = jobRepository;
        this.processedRecordRepository = processedRecordRepository;
        this.invalidRecordRepository = invalidRecordRepository;
        this.configurationRepository = configurationRepository;
        this.csvProcessingService = csvProcessingService;
        this.excelFileReader = excelFileReader;
        this.persistenceService = persistenceService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public UploadResponse upload(MultipartFile file, Long configId, String configJson, String username) {
        validateFile(file);
        ProcessingConfigDefinition config = resolveConfig(configId, configJson);

        // Process BEFORE creating the job: client errors -> 400 with no job row.
        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (java.io.IOException e) {
            throw new BadRequestException("Could not read uploaded file: " + e.getMessage());
        }
        ProcessingResult result = processFile(file.getOriginalFilename(), fileBytes, config);

        String jobId = UUID.randomUUID().toString();
        DataProcessingJob job = new DataProcessingJob(jobId, file.getOriginalFilename(),
                configId, config, username);
        job.setStatus(JobStatus.PROCESSING);
        job.setTotalRecords(result.totalRows());
        job.setValidRecords(result.valid().size());
        job.setInvalidRecords(result.invalid().size());

        try {
            job = jobRepository.save(job);
            persistenceService.persist(job, result.valid(), result.invalid());
            job.setStatus(JobStatus.COMPLETED);
            jobRepository.save(job);
        } catch (RuntimeException e) {
            log.error("Job {} failed during persistence: {}", jobId, e.getMessage(), e);
            markFailed(jobId, "Processing failed: " + e.getMessage());
            throw e;
        }
        return toSummary(job, result.invalid());
    }

    public List<UploadResponse> listJobs(String username) {
        return jobRepository.findByOwnerUsernameOrderByCreatedAtDesc(username).stream()
                .map(j -> new UploadResponse(j.getJobId(), j.getOriginalFilename(), j.getStatus().name(),
                        j.getTotalRecords(), j.getValidRecords(), j.getInvalidRecords(),
                        j.getCreatedAt(), j.getCompletedAt(), List.of()))
                .toList();
    }

    public JobDetailResponse getJob(String jobId, String username, boolean isAdmin) {
        DataProcessingJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!isAdmin && !job.getOwnerUsername().equals(username)) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }
        List<InvalidRecordResponse> invalid = invalidRecordRepository.findByJobOrderByIdAsc(job).stream()
                .map(i -> new InvalidRecordResponse(i.getRowNumber(), i.getRawData(), i.getErrors()))
                .toList();
        List<ProcessedRecordResponse> sample = processedRecordRepository.findTop20ByJobOrderByIdAsc(job).stream()
                .map(p -> new ProcessedRecordResponse(p.getRowNumber(), p.getData()))
                .toList();
        return new JobDetailResponse(job.getJobId(), job.getOriginalFilename(), job.getStatus().name(),
                job.getOwnerUsername(), job.getTotalRecords(), job.getValidRecords(), job.getInvalidRecords(),
                job.getCreatedAt(), job.getCompletedAt(), job.getErrorMessage(), job.getConfigSnapshot(),
                invalid, sample);
    }

    // ---------- internals ----------

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("A CSV or Excel file is required");
        }
        long maxBytes = properties.getMaxFileSize().toBytes();
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("File size exceeds the maximum of " + properties.getMaxFileSize());
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !hasAllowedExtension(filename)) {
            throw new BadRequestException("Only files with extension " + properties.getAllowedExtensions()
                    + " are allowed");
        }
    }

    private boolean hasAllowedExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return false;
        }
        String ext = filename.substring(dot + 1).toLowerCase();
        return properties.getAllowedExtensions().stream()
                .map(String::toLowerCase)
                .anyMatch(allowed -> allowed.equals(ext));
    }

    /**
     * Dispatch parsing on the file extension: XLSX is read by
     * {@link ExcelFileReader} and fed through the shared
     * {@code processRecords} core; everything else (CSV) is parsed by
     * {@link CsvProcessingService#process}. Both paths share the same
     * validation and transform logic, so CSV and Excel uploads behave
     * identically downstream.
     */
    private ProcessingResult processFile(String filename, byte[] fileBytes, ProcessingConfigDefinition config) {
        if (filename != null && filename.toLowerCase().endsWith(".xlsx")) {
            ExcelFileReader.SheetData sheet = excelFileReader.read(fileBytes);
            return csvProcessingService.processRecords(sheet.headers(), sheet.rows(), config);
        }
        return csvProcessingService.process(fileBytes, config);
    }

    private ProcessingConfigDefinition resolveConfig(Long configId, String configJson) {
        if (configId != null && configJson != null && !configJson.isBlank()) {
            throw new BadRequestException("Provide either 'configId' or 'config', not both");
        }
        if (configId != null) {
            ProcessingConfigDefinition def = configurationRepository.findById(configId)
                    .orElseThrow(() -> new ResourceNotFoundException("Configuration not found: " + configId))
                    .getDefinition();
            csvProcessingService.validateDefinition(def);
            return def;
        }
        if (configJson != null && !configJson.isBlank()) {
            ProcessingConfigDefinition def;
            try {
                def = objectMapper.readValue(configJson, ProcessingConfigDefinition.class);
            } catch (Exception e) {
                throw new BadRequestException("Invalid 'config' JSON: " + e.getMessage());
            }
            csvProcessingService.validateDefinition(def);
            return def;
        }
        throw new BadRequestException("Either 'configId' or 'config' must be provided");
    }

    private void markFailed(String jobId, String message) {
        jobRepository.findByJobId(jobId).ifPresent(j -> {
            j.setStatus(JobStatus.FAILED);
            j.setErrorMessage(message);
            jobRepository.save(j);
        });
    }

    private UploadResponse toSummary(DataProcessingJob job, List<InvalidRow> invalidRows) {
        List<InvalidRecordResponse> invalid = invalidRows.stream()
                .map(i -> new InvalidRecordResponse(i.rowNumber(), i.rawData(), i.errors()))
                .toList();
        return new UploadResponse(job.getJobId(), job.getOriginalFilename(), job.getStatus().name(),
                job.getTotalRecords(), job.getValidRecords(), job.getInvalidRecords(),
                job.getCreatedAt(), job.getCompletedAt(), invalid);
    }
}
