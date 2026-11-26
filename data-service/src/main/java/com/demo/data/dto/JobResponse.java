package com.demo.data.dto;

import com.demo.data.entity.DataJob;

import java.time.LocalDateTime;

/**
 * Public view of a DataJob. Returned by every data-service endpoint so the
 * frontend always sees the same shape. status is a String (not the enum) so
 * the JSON is stable regardless of Java enum renaming.
 */
public record JobResponse(
        Long jobId,
        String fileName,
        String configName,
        String status,
        Integer recordCount,
        Double totalAmount,
        String uploadedBy,
        LocalDateTime uploadedAt,
        LocalDateTime completedAt,
        String excelFileName,
        String summary) {

    /** Map the entity to this DTO. */
    public static JobResponse from(DataJob j) {
        return new JobResponse(
                j.getId(),
                j.getFileName(),
                j.getConfigName(),
                j.getStatus().name(),
                j.getRecordCount(),
                j.getTotalAmount(),
                j.getUploadedBy(),
                j.getUploadedAt(),
                j.getCompletedAt(),
                j.getExcelFileName(),
                j.getSummary());
    }
}
