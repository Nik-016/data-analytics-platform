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
        if (status == JobStatus.PROCESSING && startedAt == null) {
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
}
