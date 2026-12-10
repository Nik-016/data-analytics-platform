package com.datatool.analyticsconsumer.service;

import com.datatool.shared.dto.ReportResponse;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;

/**
 * Calls data-service by its Eureka service name. {@link #generateReport} asks
 * data-service to produce (and store) an XLSX report for a data-processing job
 * and returns its metadata; {@link #downloadReport} then fetches the actual
 * bytes through the JWT-protected download endpoint. The caller's
 * {@code Authorization} header is forwarded so data-service sees the same user
 * (owner isolation is preserved end-to-end; a non-owner gets 404).
 */
@Service
public class DataServiceClient {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RestTemplate restTemplate;

    public DataServiceClient(@LoadBalanced RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public ReportResponse generateReport(String dataJobId, String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", authHeader);
        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<ReportResponse> response = restTemplate.exchange(
                "http://data-service/api/data/jobs/{id}/reports",
                HttpMethod.POST, entity, ReportResponse.class, dataJobId);
        return response.getBody();
    }

    /** Fetches the processed Excel bytes for a report (owner-scoped by data-service). */
    public byte[] downloadReport(String dataJobId, Long reportId, String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", authHeader);
        headers.setAccept(List.of(XLSX));
        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<byte[]> response = restTemplate.exchange(
                "http://data-service/api/data/jobs/{id}/reports/{reportId}/download",
                HttpMethod.GET, entity, byte[].class, dataJobId, reportId);
        return response.getBody();
    }
}
