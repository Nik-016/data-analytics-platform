package com.datatool.analyticsconsumer.domain;

import com.datatool.shared.enums.JobStatus;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * One analytics job. Created via {@code POST /api/analytics/jobs}, dispatched
 * asynchronously, and tracked through QUEUED -> PROCESSING -> COMPLETED/FAILED.
 * The {@code targetDataJobId} is the data-service job whose records are turned
 * into a report; {@code result} holds the {@link ReportResponse} returned by
 * data-service on success.
 */
@Entity
@Table(name = "analytics_jobs")
public class AnalyticsJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false, unique = true, length = 36)
    private String jobId;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(name = "target_data_job_id", nullable = false, length = 36)
    private String targetDataJobId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status;

    @Column(columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode result;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "owner_username", nullable = false, length = 64)
    private String ownerUsername;

    /** Filename of the stored output file (on the consumer) when one was produced. */
    @Column(name = "output_filename", length = 255)
    private String outputFilename;

    /** Where the output file lives — "LOCAL" (consumer local store) or "SFTP". */
    @Column(name = "output_location", length = 64)
    private String outputLocation;

    /** Where the INPUT (export) file was transferred by data-service — "LOCAL" fallback or "SFTP". */
    @Column(name = "export_location", length = 64)
    private String exportLocation;

    /** Path of the exported input CSV on the SFTP server (or local fallback dir). */
    @Column(name = "export_path", length = 1024)
    private String exportPath;

    /** Unique file name of the exported input CSV. */
    @Column(name = "export_filename", length = 255)
    private String exportFilename;

    /** Platform resource URL (e.g. a real Power BI / Tableau dashboard link) when no file was produced. */
    @Column(name = "resource_url", length = 1024)
    private String resourceUrl;

    /** True when the result was generated in mock mode (no real platform call). */
    @Column(name = "mock_result")
    private Boolean mockResult;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AnalyticsJob() { /* JPA */ }

    public AnalyticsJob(String jobId, String type, String targetDataJobId, String ownerUsername) {
        this.jobId = jobId;
        this.type = type;
        this.targetDataJobId = targetDataJobId;
        this.ownerUsername = ownerUsername;
        this.status = JobStatus.QUEUED;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        if (startedAt == null && status != JobStatus.QUEUED
                && status != JobStatus.COMPLETED && status != JobStatus.FAILED) {
            this.startedAt = Instant.now();
        }
        if (status == JobStatus.COMPLETED || status == JobStatus.FAILED) {
            this.completedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getJobId() { return jobId; }
    public String getType() { return type; }
    public String getTargetDataJobId() { return targetDataJobId; }
    public JobStatus getStatus() { return status; }
    public void setStatus(JobStatus status) { this.status = status; }
    public JsonNode getResult() { return result; }
    public void setResult(JsonNode result) { this.result = result; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getOwnerUsername() { return ownerUsername; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public String getOutputFilename() { return outputFilename; }
    public void setOutputFilename(String outputFilename) { this.outputFilename = outputFilename; }
    public String getOutputLocation() { return outputLocation; }
    public void setOutputLocation(String outputLocation) { this.outputLocation = outputLocation; }
    public String getExportLocation() { return exportLocation; }
    public void setExportLocation(String exportLocation) { this.exportLocation = exportLocation; }
    public String getExportPath() { return exportPath; }
    public void setExportPath(String exportPath) { this.exportPath = exportPath; }
    public String getExportFilename() { return exportFilename; }
    public void setExportFilename(String exportFilename) { this.exportFilename = exportFilename; }
    public String getResourceUrl() { return resourceUrl; }
    public void setResourceUrl(String resourceUrl) { this.resourceUrl = resourceUrl; }
    public Boolean getMockResult() { return mockResult; }
    public void setMockResult(Boolean mockResult) { this.mockResult = mockResult; }
}
