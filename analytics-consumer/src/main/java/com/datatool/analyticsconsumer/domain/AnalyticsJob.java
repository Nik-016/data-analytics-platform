package com.datatool.analyticsconsumer.domain;

import com.datatool.shared.enums.AnalyticsJobStatus;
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
 * One analytics job: the central coordinator's record of an execution against a
 * data-service job's processed Excel. Created via {@code POST /api/analytics/jobs}
 * as QUEUED, then driven asynchronously through the {@link AnalyticsJobStatus}
 * lifecycle by the orchestrator.
 *
 * <p>Tracks the selected platform, the platform's external execution id, and the
 * stored output file (location/path/filename/size) when one was retrieved.
 * {@code result} is generic JSON holding the final result snapshot (a
 * {@code ReportResponse} or {@code IntegrationResult} plus output metadata).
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

    /** Selected platform (KNIME/POWERBI/TABLEAU/ACE); null for GENERATE_REPORT. */
    @Column(length = 20)
    private String platform;

    /** External execution id returned by the platform adapter, if any. */
    @Column(name = "external_execution_id", length = 128)
    private String externalExecutionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AnalyticsJobStatus status;

    @Column(columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode result;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "owner_username", nullable = false, length = 64)
    private String ownerUsername;

    /** Stored output file handle (SFTP/LOCAL). Null when no file output was retrieved. */
    @Column(name = "output_location", length = 16)
    private String outputLocation;

    @Column(name = "output_path", length = 512)
    private String outputPath;

    @Column(name = "output_filename", length = 255)
    private String outputFilename;

    @Column(name = "output_size")
    private Long outputSize;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AnalyticsJob() { /* JPA */ }

    public AnalyticsJob(String jobId, String type, String targetDataJobId,
                        String platform, String ownerUsername) {
        this.jobId = jobId;
        this.type = type;
        this.targetDataJobId = targetDataJobId;
        this.platform = platform;
        this.ownerUsername = ownerUsername;
        this.status = AnalyticsJobStatus.QUEUED;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        if (status != AnalyticsJobStatus.QUEUED && startedAt == null) {
            this.startedAt = Instant.now();
        }
        if (status == AnalyticsJobStatus.COMPLETED
                || status == AnalyticsJobStatus.FAILED
                || status == AnalyticsJobStatus.TIMED_OUT) {
            this.completedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getJobId() { return jobId; }
    public String getType() { return type; }
    public String getTargetDataJobId() { return targetDataJobId; }
    public String getPlatform() { return platform; }
    public String getExternalExecutionId() { return externalExecutionId; }
    public void setExternalExecutionId(String externalExecutionId) { this.externalExecutionId = externalExecutionId; }
    public AnalyticsJobStatus getStatus() { return status; }
    public void setStatus(AnalyticsJobStatus status) { this.status = status; }
    public JsonNode getResult() { return result; }
    public void setResult(JsonNode result) { this.result = result; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getOwnerUsername() { return ownerUsername; }
    public String getOutputLocation() { return outputLocation; }
    public void setOutputLocation(String outputLocation) { this.outputLocation = outputLocation; }
    public String getOutputPath() { return outputPath; }
    public void setOutputPath(String outputPath) { this.outputPath = outputPath; }
    public String getOutputFilename() { return outputFilename; }
    public void setOutputFilename(String outputFilename) { this.outputFilename = outputFilename; }
    public Long getOutputSize() { return outputSize; }
    public void setOutputSize(Long outputSize) { this.outputSize = outputSize; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
