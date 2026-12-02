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
import java.util.Map;

/**
 * A single successfully-transformed CSV row, stored as JSONB so the column
 * shape follows the configuration rather than a fixed schema.
 */
@Entity
@Table(name = "processed_records")
public class ProcessedRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private DataProcessingJob job;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Column(name = "record_data", nullable = false, columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> data;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ProcessedRecord() { /* JPA */ }

    public ProcessedRecord(DataProcessingJob job, int rowNumber, Map<String, String> data) {
        this.job = job;
        this.rowNumber = rowNumber;
        this.data = data;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public DataProcessingJob getJob() { return job; }
    public int getRowNumber() { return rowNumber; }
    public Map<String, String> getData() { return data; }
    public Instant getCreatedAt() { return createdAt; }
}
