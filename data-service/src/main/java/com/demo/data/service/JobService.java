package com.demo.data.service;

import com.demo.data.config.StorageProps;
import com.demo.data.dto.JobResponse;
import com.demo.data.dto.ProcessingConfig;
import com.demo.data.dto.StatusUpdateRequest;
import com.demo.data.entity.DataJob;
import com.demo.data.entity.DataRecord;
import com.demo.data.entity.JobStatus;
import com.demo.data.exception.ApiException;
import com.demo.data.repository.DataJobRepository;
import com.demo.data.repository.DataRecordRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Orchestrates the full pipeline for one upload:
 *   UPLOADED -> PROCESSED -> SENT_TO_SFTP
 * and exposes read/update operations the frontend and analytics-consumer use.
 *
 * No @Transactional on upload(): Excel/SFTP are not transactional, and we want
 * each repo.save() to commit immediately so a FAILED status is persisted even
 * when a later step throws.
 */
@Service
public class JobService {

    private final DataJobRepository jobRepo;
    private final DataRecordRepository recordRepo;
    private final ConfigLoader configLoader;
    private final CsvProcessingService csvService;
    private final ExcelService excelService;
    private final SftpService sftpService;
    private final StorageProps storage;

    public JobService(DataJobRepository jobRepo, DataRecordRepository recordRepo,
                      ConfigLoader configLoader, CsvProcessingService csvService,
                      ExcelService excelService, SftpService sftpService, StorageProps storage) {
        this.jobRepo = jobRepo;
        this.recordRepo = recordRepo;
        this.configLoader = configLoader;
        this.csvService = csvService;
        this.excelService = excelService;
        this.sftpService = sftpService;
        this.storage = storage;
    }

    /** Run the whole pipeline synchronously and return the resulting job. */
    public JobResponse upload(String fileName, String configName, InputStream csv, String uploadedBy) {
        DataJob job = new DataJob();
        job.setFileName(fileName);
        job.setConfigName(configName);
        job.setStatus(JobStatus.UPLOADED);
        job.setUploadedBy(uploadedBy);
        job.setUploadedAt(LocalDateTime.now());
        job = jobRepo.save(job);

        try {
            ProcessingConfig config = configLoader.get(configName);

            List<DataRecord> records = csvService.process(csv, config, job.getId());
            job.setRecordCount(records.size());
            job.setTotalAmount(sumTotal(records));
            job.setStatus(JobStatus.PROCESSED);
            job = jobRepo.save(job);

            String excelName = excelService.generate(job.getId(), records);
            job.setExcelFileName(excelName);

            Path excelPath = Paths.get(storage.localDir()).resolve(excelName);
            sftpService.upload(excelPath, excelName);
            job.setStatus(JobStatus.SENT_TO_SFTP);
            job = jobRepo.save(job);

        } catch (RuntimeException e) {
            job.setStatus(JobStatus.FAILED);
            job.setSummary(e.getMessage());
            jobRepo.save(job);
            throw e;                       // let GlobalExceptionHandler return the error
        }
        return JobResponse.from(job);
    }

    /** Users see only their own jobs; admins see all. */
    public List<JobResponse> list(String username, boolean isAdmin) {
        List<DataJob> jobs = isAdmin
                ? jobRepo.findAll(Sort.by(Sort.Direction.DESC, "id"))
                : jobRepo.findByUploadedByOrderByIdDesc(username);
        return jobs.stream().map(JobResponse::from).toList();
    }

    public JobResponse get(Long id, String username, boolean isAdmin) {
        DataJob job = jobRepo.findById(id)
                .orElseThrow(() -> new ApiException("Job not found: " + id));
        if (!isAdmin && !job.getUploadedBy().equals(username)) {
            throw new ApiException("You are not allowed to view this job");
        }
        return JobResponse.from(job);
    }

    public String status(Long id) {
        return jobRepo.findById(id)
                .orElseThrow(() -> new ApiException("Job not found: " + id))
                .getStatus().name();
    }

    /** Internal endpoint called by analytics-consumer-service to set COMPLETED/FAILED. */
    public JobResponse updateStatus(Long id, StatusUpdateRequest req) {
        DataJob job = jobRepo.findById(id)
                .orElseThrow(() -> new ApiException("Job not found: " + id));
        JobStatus next;
        try {
            next = JobStatus.valueOf(req.status().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException("Invalid status: " + req.status());
        }
        job.setStatus(next);
        if (req.summary() != null) {
            job.setSummary(req.summary());
        }
        if (next == JobStatus.COMPLETED || next == JobStatus.FAILED) {
            job.setCompletedAt(LocalDateTime.now());
        }
        return JobResponse.from(jobRepo.save(job));
    }

    private double sumTotal(List<DataRecord> records) {
        return records.stream()
                .mapToDouble(r -> r.getTotalAmount() != null ? r.getTotalAmount() : 0.0)
                .sum();
    }
}
