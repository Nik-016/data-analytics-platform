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
import java.time.Instant;

/**
 * One generated XLSX report for a {@link DataProcessingJob}. Records where the
 * file was published (SFTP remote path or local fallback path) plus the counts
 * captured at generation time.
 */
@Entity
@Table(name = "generated_reports")
public class GeneratedReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private DataProcessingJob job;

    @Column(nullable = false, length = 255)
    private String filename;

    /** "SFTP" or "LOCAL". */
    @Column(nullable = false, length = 16)
    private String location;

    @Column(nullable = false, length = 512)
    private String path;

    @Column(name = "valid_record_count", nullable = false)
    private int validRecordCount;

    @Column(name = "invalid_record_count", nullable = false)
    private int invalidRecordCount;

    @Column(name = "file_size", nullable = false)
    private long fileSize;

    @Column(name = "owner_username", nullable = false, length = 64)
    private String ownerUsername;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected GeneratedReport() { /* JPA */ }

    public GeneratedReport(DataProcessingJob job, String filename, String location, String path,
                           int validRecordCount, int invalidRecordCount, long fileSize, String ownerUsername) {
        this.job = job;
        this.filename = filename;
        this.location = location;
        this.path = path;
        this.validRecordCount = validRecordCount;
        this.invalidRecordCount = invalidRecordCount;
        this.fileSize = fileSize;
        this.ownerUsername = ownerUsername;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public DataProcessingJob getJob() { return job; }
    public String getFilename() { return filename; }
    public String getLocation() { return location; }
    public String getPath() { return path; }
    public int getValidRecordCount() { return validRecordCount; }
    public int getInvalidRecordCount() { return invalidRecordCount; }
    public long getFileSize() { return fileSize; }
    public String getOwnerUsername() { return ownerUsername; }
    public Instant getCreatedAt() { return createdAt; }
}
