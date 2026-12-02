package com.datatool.dataservice.domain;

import com.datatool.shared.enums.JobStatus;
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
 * One CSV-processing job. Created at upload time; progressed through
 * QUEUED -> PROCESSING -> COMPLETED/FAILED. The configuration used is captured
 * as a JSONB snapshot so later edits to a saved config do not change history.
 */
@Entity
@Table(name = "data_processing_jobs")
public class DataProcessingJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Public identifier (UUID) shown to the client and used in URLs. */
    @Column(name = "job_id", nullable = false, unique = true, length = 36)
    private String jobId;

    @Column(name = "original_filename", length = 255)
    private String originalFilename;

    /** Optional reference to a saved {@link ProcessingConfiguration}. */
    @Column(name = "config_id")
    private Long configId;

    /** Immutable copy of the config used for this job. */
    @Column(name = "config_snapshot", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private ProcessingConfigDefinition configSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status;

    @Column(name = "total_records", nullable = false)
    private int totalRecords;

    @Column(name = "valid_records", nullable = false)
    private int validRecords;

    @Column(name = "invalid_records", nullable = false)
    private int invalidRecords;

    @Column(name = "owner_username", nullable = false, length = 64)
    private String ownerUsername;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected DataProcessingJob() { /* JPA */ }

    public DataProcessingJob(String jobId, String originalFilename, Long configId,
                             ProcessingConfigDefinition configSnapshot, String ownerUsername) {
        this.jobId = jobId;
        this.originalFilename = originalFilename;
        this.configId = configId;
        this.configSnapshot = configSnapshot;
        this.ownerUsername = ownerUsername;
        this.status = JobStatus.QUEUED;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        if (status == JobStatus.COMPLETED || status == JobStatus.FAILED) {
            this.completedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getJobId() { return jobId; }
    public String getOriginalFilename() { return originalFilename; }
    public Long getConfigId() { return configId; }
    public ProcessingConfigDefinition getConfigSnapshot() { return configSnapshot; }
    public JobStatus getStatus() { return status; }
    public void setStatus(JobStatus status) { this.status = status; }
    public int getTotalRecords() { return totalRecords; }
    public void setTotalRecords(int totalRecords) { this.totalRecords = totalRecords; }
    public int getValidRecords() { return validRecords; }
    public void setValidRecords(int validRecords) { this.validRecords = validRecords; }
    public int getInvalidRecords() { return invalidRecords; }
    public void setInvalidRecords(int invalidRecords) { this.invalidRecords = invalidRecords; }
    public String getOwnerUsername() { return ownerUsername; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
}
