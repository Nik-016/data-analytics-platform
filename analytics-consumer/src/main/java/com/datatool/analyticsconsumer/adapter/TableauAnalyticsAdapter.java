package com.datatool.analyticsconsumer.adapter;

import com.datatool.analyticsconsumer.service.IntegrationServiceClient;
import com.datatool.shared.dto.IntegrationResult;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Tableau adapter. Tableau is a push platform: a datasource is published, there
 * is no downloadable file output to retrieve, so {@link #expectsFileOutput()} is
 * false. The job completes when the publish succeeds; the datasource reference
 * is captured in the result.
 */
@Component
public class TableauAnalyticsAdapter implements AnalyticsAdapter {

    private final IntegrationServiceClient integrationServiceClient;

    public TableauAnalyticsAdapter(IntegrationServiceClient integrationServiceClient) {
        this.integrationServiceClient = integrationServiceClient;
    }

    @Override
    public String platform() {
        return "tableau";
    }

    @Override
    public boolean expectsFileOutput() {
        return false;
    }

    @Override
    public AdapterSubmission submit(AdapterRequest request, String authHeader) {
        IntegrationResult result = integrationServiceClient.push(
                "tableau", request.targetDataJobId(), authHeader);
        return new AdapterSubmission(result.resourceId(), AdapterPhase.COMPLETED, result.rawResponse());
    }

    @Override
    public AdapterPhase poll(String externalExecutionId, String authHeader) {
        return AdapterPhase.COMPLETED;
    }

    @Override
    public Optional<AdapterOutput> retrieveOutput(String externalExecutionId, String authHeader) {
        return Optional.empty();
    }
}
