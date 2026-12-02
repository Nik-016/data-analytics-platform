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
 * data-processing job. The caller's {@code Authorization} header is forwarded
 * so data-service sees the same user (owner isolation is preserved end-to-end).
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
}
