package com.demo.analytics.client;

import com.demo.analytics.config.AnalyticsProps;
import com.demo.analytics.dto.StatusUpdateRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * Calls data-service through Eureka (the @LoadBalanced RestTemplate resolves
 * the service name to a live instance). Used to report COMPLETED/FAILED back
 * to the job that produced the Excel file.
 */
@Component
public class DataServiceClient {

    private final RestTemplate restTemplate;
    private final AnalyticsProps props;

    public DataServiceClient(RestTemplate restTemplate, AnalyticsProps props) {
        this.restTemplate = restTemplate;
        this.props = props;
    }

    public void reportCompleted(Long jobId, String summary) {
        put(jobId, new StatusUpdateRequest("COMPLETED", summary));
    }

    public void reportFailed(Long jobId, String reason) {
        put(jobId, new StatusUpdateRequest("FAILED", reason));
    }

    private void put(Long jobId, StatusUpdateRequest body) {
        String url = "http://" + props.dataServiceName() + "/api/data/jobs/" + jobId + "/status";
        restTemplate.put(url, body);
    }
}
