package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.GeneratedReport;
import com.datatool.dataservice.domain.InvalidRecord;
import com.datatool.dataservice.domain.ProcessedRecord;
import com.datatool.dataservice.repository.DataProcessingJobRepository;
import com.datatool.dataservice.repository.GeneratedReportRepository;
import com.datatool.dataservice.repository.InvalidRecordRepository;
import com.datatool.dataservice.repository.ProcessedRecordRepository;
import com.datatool.shared.dto.ReportResponse;
import com.datatool.shared.enums.JobStatus;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ResourceNotFoundException;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReportService {

    public record DownloadedReport(String filename, byte[] content) {}

    private final DataProcessingJobRepository jobRepository;
    private final ProcessedRecordRepository processedRecordRepository;
    private final InvalidRecordRepository invalidRecordRepository;
    private final GeneratedReportRepository reportRepository;
    private final ExcelReportService excelReportService;
    private final StorageService storageService;

    public ReportService(DataProcessingJobRepository jobRepository,
                         ProcessedRecordRepository processedRecordRepository,
                         InvalidRecordRepository invalidRecordRepository,
                         GeneratedReportRepository reportRepository,
                         ExcelReportService excelReportService,
                         StorageService storageService) {
        this.jobRepository = jobRepository;
        this.processedRecordRepository = processedRecordRepository;
        this.invalidRecordRepository = invalidRecordRepository;
        this.reportRepository = reportRepository;
        this.excelReportService = excelReportService;
        this.storageService = storageService;
    }

    public ReportResponse generate(String jobId, String username, boolean isAdmin) {
        DataProcessingJob job = loadOwnedJob(jobId, username, isAdmin);

        if (job.getStatus() != JobStatus.COMPLETED) {
            throw new BadRequestException("Cannot generate a report for job " + jobId
                    + " with status " + job.getStatus());
        }

        List<ProcessedRecord> valid =
                processedRecordRepository.findByJobOrderByIdAsc(job);
        List<InvalidRecord> invalid =
                invalidRecordRepository.findByJobOrderByIdAsc(job);

        byte[] xlsx = excelReportService.generate(job, valid, invalid);
        String filename = "report-" + job.getJobId() + "-"
                + System.currentTimeMillis() + ".xlsx";
        StorageService.UploadResult uploaded = storageService.upload(xlsx, filename,
                StorageContext.report(username, job.getJobId()));

        DataProcessingJob jobReference = jobRepository.getReferenceById(job.getId());
        GeneratedReport saved = reportRepository.save(new GeneratedReport(
                jobReference, filename, uploaded.location(), uploaded.path(),
                job.getValidRecords(), job.getInvalidRecords(),
                uploaded.size(), username));

        return toResponse(saved, job.getJobId());
    }

    @Transactional(readOnly = true)
    public List<ReportResponse> listForJob(
            String jobId, String username, boolean isAdmin) {
        DataProcessingJob job = loadOwnedJob(jobId, username, isAdmin);

        return reportRepository.findByJobOrderByIdDesc(job).stream()
                .map(r -> toResponse(r, job.getJobId()))
                .toList();
    }

    public DownloadedReport download(
            String jobId, Long reportId, String username, boolean isAdmin) {
        DataProcessingJob job = loadOwnedJob(jobId, username, isAdmin);

        GeneratedReport report = reportRepository.findByIdAndJob(reportId, job)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Report not found: " + reportId));

        byte[] content = storageService.download(
                report.getLocation(), report.getPath(), report.getFilename());

        return new DownloadedReport(report.getFilename(), content);
    }

    private DataProcessingJob loadOwnedJob(
            String jobId, String username, boolean isAdmin) {
        DataProcessingJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Job not found: " + jobId));

        if (!isAdmin && !job.getOwnerUsername().equals(username)) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }

        return job;
    }

    private ReportResponse toResponse(GeneratedReport r, String jobId) {
        return new ReportResponse(
                r.getId(), jobId, r.getFilename(), r.getLocation(), r.getPath(),
                r.getValidRecordCount(), r.getInvalidRecordCount(),
                r.getFileSize(), r.getOwnerUsername(), r.getCreatedAt());
    }
}
