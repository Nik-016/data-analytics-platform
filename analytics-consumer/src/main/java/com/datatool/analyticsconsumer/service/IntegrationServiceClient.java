package com.datatool.analyticsconsumer.service;

import com.datatool.shared.dto.CreateIntegrationJobRequest;
import com.datatool.shared.dto.IntegrationResult;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Calls a Phase 4 integration service by its Eureka service name.
 *
 * <p>{@code push} is the legacy push-by-ID call ({@code POST /jobs}). {@code
 * executeWithFile} is the file-based execution call ({@code POST /executions})
 * used by the dispatcher: it submits the exported dataset as a multipart file
 * and returns the platform's output bytes plus the metadata the dispatcher
 * needs (resource id, resource URL, mock flag, output filename). The caller's
 * {@code Authorization} header is forwarded so the integration service sees the
 * same user (owner isolation end-to-end).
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
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                IntegrationResult.class,
                uriVars);
        return response.getBody();
    }

    /** Outcome of a file-based platform execution: output bytes + metadata. */
    public record PlatformExecution(
            byte[] output, String outputFilename, String resourceId,
            String resourceUrl, boolean mock, String summary) {
    }

    /**
     * Submit the exported dataset (multipart {@code file}) to a platform's
     * {@code /executions} endpoint and return the output bytes + metadata read
     * from the response headers.
     */
    public PlatformExecution executeWithFile(String platform, String targetDataJobId,
                                             byte[] fileBytes, String filename,
                                             int totalRecords, int validRecords, int invalidRecords,
                                             String authHeader) {
        ByteArrayResource fileResource = new ByteArrayResource(fileBytes) {
            @Override
            public String getFilename() {
                return filename == null ? "dataset.csv" : filename;
            }
        };
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", fileResource);
        parts.add("targetDataJobId", targetDataJobId);
        parts.add("totalRecords", String.valueOf(totalRecords));
        parts.add("validRecords", String.valueOf(validRecords));
        parts.add("invalidRecords", String.valueOf(invalidRecords));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Authorization", authHeader);

        Map<String, String> uriVars = Map.of("platform", platform);
        ResponseEntity<byte[]> response = restTemplate.exchange(
                "http://{platform}-service/api/{platform}/executions",
                HttpMethod.POST,
                new HttpEntity<>(parts, headers),
                byte[].class,
                uriVars);

        HttpHeaders respHeaders = response.getHeaders();
        byte[] output = response.getBody();
        return new PlatformExecution(
                output == null ? new byte[0] : output,
                header(respHeaders, "X-Output-Filename"),
                header(respHeaders, "X-Resource-Id"),
                header(respHeaders, "X-Resource-Url"),
                Boolean.parseBoolean(header(respHeaders, "X-Mock")),
                header(respHeaders, "X-Summary"));
    }

    private String header(HttpHeaders headers, String name) {
        String value = headers.getFirst(name);
        return value == null ? "" : value;
    }
}
