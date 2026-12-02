package com.datatool.analyticsconsumer.service;

import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Calls a Phase 4 integration service by its Eureka service name to push a
 * dataset into the platform. {@code platform} is {@code knime}/{@code powerbi}/
 * {@code tableau}/{@code ace}, mapped to {@code http://{platform}-service/...}.
 * The caller's {@code Authorization} header is forwarded so the integration
 * service sees the same user (owner isolation end-to-end).
 */
@Service
public class IntegrationServiceClient {

    private final RestTemplate restTemplate;

    public IntegrationServiceClient(@LoadBalanced RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public IntegrationResult push(String platform, String targetDataJobId, String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", authHeader);
        CreateIntegrationJobRequest body = new CreateIntegrationJobRequest(targetDataJobId, null, null);
        Map<String, String> uriVars = Map.of("platform", platform);
        ResponseEntity<IntegrationResult> response = restTemplate.exchange(
                "http://{platform}-service/api/{platform}/jobs",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(body, headers),
                IntegrationResult.class,
                uriVars);
        return response.getBody();
    }
}
