package com.demo.analytics.dto;

/**
 * Body the consumer sends to data-service's
 * PUT /api/data/jobs/{id}/status endpoint. Mirrors the data-service DTO.
 */
public record StatusUpdateRequest(String status, String summary) {
}
