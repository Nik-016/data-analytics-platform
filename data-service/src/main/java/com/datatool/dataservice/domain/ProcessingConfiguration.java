package com.datatool.dataservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * A named, reusable processing configuration saved by a user. The full
 * {@link ProcessingConfigDefinition} is stored as JSONB so the rule shape can
 * evolve without schema changes.
 */
@Entity
@Table(name = "processing_configurations")
public class ProcessingConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private ProcessingConfigDefinition definition;

    @Column(name = "owner_username", nullable = false, length = 64)
    private String ownerUsername;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ProcessingConfiguration() { /* JPA */ }

    public ProcessingConfiguration(String name, String description,
                                   ProcessingConfigDefinition definition, String ownerUsername) {
        this.name = name;
        this.description = description;
        this.definition = definition;
        this.ownerUsername = ownerUsername;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public ProcessingConfigDefinition getDefinition() { return definition; }
    public String getOwnerUsername() { return ownerUsername; }
    public Instant getCreatedAt() { return createdAt; }
}
