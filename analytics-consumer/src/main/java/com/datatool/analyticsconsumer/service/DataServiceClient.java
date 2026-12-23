package com.datatool.analyticsconsumer.service;

import com.datatool.shared.dto.ReportResponse;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * Calls data-service by its Eureka service name to generate a report for a
 * data-processing job, export the dataset (input for analytics platforms), and
 * download report/export bytes. The caller's {@code Authorization} header is
 * forwarded so data-service sees the same user (owner isolation is preserved
 * end-to-end).
 */
@Service
public class DataServiceClient {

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

    /** Download the bytes of a generated report (owner-scoped on data-service). */
    public byte[] downloadReport(String dataJobId, Long reportId, String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", authHeader);
        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<byte[]> response = restTemplate.exchange(
                "http://data-service/api/data/jobs/{id}/reports/{reportId}/download",
                HttpMethod.GET, entity, byte[].class, dataJobId, reportId);
        return response.getBody();
    }

    /** The exported dataset: bytes + the SFTP/LOCAL location + the dataset record counts. */
    public record ExportedFile(byte[] content, String location,
                               int totalRecords, int validRecords, int invalidRecords,
                               String path, String filename) {
        /** Counts-only form (no path/filename reference). */
        public ExportedFile(byte[] content, String location,
                            int totalRecords, int validRecords, int invalidRecords) {
            this(content, location, totalRecords, validRecords, invalidRecords, "", "");
        }
    }

    /**
     * Export a completed job's valid records as a CSV (the machine-readable
     * INPUT file for analytics platforms). data-service uploads the file via
     * {@code SftpService} (SFTP when enabled, local fallback otherwise) and
     * returns the bytes plus the transfer location and the dataset's
     * total/valid/invalid counts in response headers, so the consumer can
     * forward the dataset to a platform adapter and enrich the report with the
     * real counts in one round trip.
     */
    public ExportedFile exportDataset(String dataJobId, String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", authHeader);
        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<byte[]> response = restTemplate.exchange(
                "http://data-service/api/data/jobs/{id}/export",
                HttpMethod.POST, entity, byte[].class, dataJobId);
        HttpHeaders resp = response.getHeaders();
        byte[] body = response.getBody();
        return new ExportedFile(
                body == null ? new byte[0] : body,
                header(resp, "X-Export-Location"),
                intHeader(resp, "X-Export-Total-Records"),
                intHeader(resp, "X-Export-Record-Count"),
                intHeader(resp, "X-Export-Invalid-Records"),
                header(resp, "X-Export-Path"),
                header(resp, "X-Export-Filename"));
    }

    private String header(HttpHeaders h, String name) {
        String v = h.getFirst(name);
        return v == null ? "" : v;
    }

    private int intHeader(HttpHeaders h, String name) {
        String v = h.getFirst(name);
        if (v == null || v.isBlank()) return -1;
        try { return Integer.parseInt(v.trim()); } catch (NumberFormatException e) { return -1; }
    }
}
