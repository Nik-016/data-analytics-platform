package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.ProcessedRecord;
import com.datatool.dataservice.repository.DataProcessingJobRepository;
import com.datatool.dataservice.repository.ProcessedRecordRepository;
import com.datatool.shared.enums.JobStatus;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ResourceNotFoundException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the dataset export file (CSV) that feeds the analytics platforms.
 *
 * <p>This is distinct from {@link ExcelReportService}, which produces a
 * human-readable report (Summary / Valid / Invalid sheets). The export is
 * machine input: a clean RFC-4180 CSV of a completed job's valid records, using
 * the configuration's output columns as the header. The bytes are uploaded via
 * {@link SftpService} (SFTP when enabled, local fallback otherwise) so the
 * transfer is tracked and auditable, and the same bytes are returned to the
 * caller so the Analytics Consumer can forward them to a platform adapter in
 * one round trip.
 */
@Service
public class ExportService {

    public record ExportedDataset(
            byte[] content, String filename, String location, String path,
            long size, int recordCount, int totalRecords, int invalidRecords) {
    }

    private final DataProcessingJobRepository jobRepository;
    private final ProcessedRecordRepository processedRecordRepository;
    private final SftpService sftpService;

    public ExportService(DataProcessingJobRepository jobRepository,
                         ProcessedRecordRepository processedRecordRepository,
                         SftpService sftpService) {
        this.jobRepository = jobRepository;
        this.processedRecordRepository = processedRecordRepository;
        this.sftpService = sftpService;
    }

    public ExportedDataset export(String jobId, String username, boolean isAdmin) {
        DataProcessingJob job = loadOwnedJob(jobId, username, isAdmin);
        if (job.getStatus() != JobStatus.COMPLETED) {
            throw new BadRequestException("Cannot export a dataset for job " + jobId
                    + " with status " + job.getStatus());
        }

        List<ProcessedRecord> valid = processedRecordRepository.findByJobOrderByIdAsc(job);
        byte[] csv = buildCsv(job, valid);
        // Unique per export, and kept in a job-specific directory on the SFTP server.
        String filename = "export-" + job.getJobId() + "-"
                + System.currentTimeMillis() + ".csv";
        SftpService.UploadResult uploaded = sftpService.upload(csv, filename, job.getJobId());

        return new ExportedDataset(csv, filename, uploaded.location(),
                uploaded.path(), uploaded.size(), valid.size(),
                job.getTotalRecords(), job.getInvalidRecords());
    }

    private byte[] buildCsv(DataProcessingJob job, List<ProcessedRecord> valid) {
        List<String> columns = outputColumns(job, valid);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             CSVPrinter printer = new CSVPrinter(
                     new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8)),
                     CSVFormat.RFC4180.builder().setAutoFlush(true).build())) {
            printer.printRecord(columns);
            for (ProcessedRecord record : valid) {
                List<String> values = new ArrayList<>(columns.size());
                for (String c : columns) {
                    values.add(record.getData().getOrDefault(c, ""));
                }
                printer.printRecord(values);
            }
            printer.flush();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not build export CSV: " + e.getMessage(), e);
        }
    }

    private List<String> outputColumns(DataProcessingJob job, List<ProcessedRecord> records) {
        if (job.getConfigSnapshot() != null && !job.getConfigSnapshot().outputColumns().isEmpty()) {
            return job.getConfigSnapshot().outputColumns();
        }
        if (!records.isEmpty()) {
            return new ArrayList<>(records.get(0).getData().keySet());
        }
        return List.of();
    }

    private DataProcessingJob loadOwnedJob(String jobId, String username, boolean isAdmin) {
        DataProcessingJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (!isAdmin && !job.getOwnerUsername().equals(username)) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }
        return job;
    }
}
