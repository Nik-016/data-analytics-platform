package com.datatool.dataservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A CSV row that failed one or more validation rules. The raw values and the
 * list of human-readable error messages are stored as JSONB so the user can
 * see exactly what went wrong per row when reviewing a job.
 */
@Entity
@Table(name = "invalid_records")
public class InvalidRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private DataProcessingJob job;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Column(name = "raw_data", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> rawData;

    @Column(name = "errors", nullable = false, columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> errors;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InvalidRecord() { /* JPA */ }

    public InvalidRecord(DataProcessingJob job, int rowNumber, Map<String, String> rawData, List<String> errors) {
        this.job = job;
        this.rowNumber = rowNumber;
        this.rawData = rawData;
        this.errors = errors;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public DataProcessingJob getJob() { return job; }
    public int getRowNumber() { return rowNumber; }
    public Map<String, String> getRawData() { return rawData; }
    public List<String> getErrors() { return errors; }
    public Instant getCreatedAt() { return createdAt; }
}
