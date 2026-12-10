package com.datatool.analyticsconsumer.adapter;

import com.datatool.analyticsconsumer.service.IntegrationServiceClient;
import com.datatool.shared.dto.IntegrationResult;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * KNIME adapter. KNIME workflows produce a file output, so
 * {@link #expectsFileOutput()} is true.
 *
 * <p><b>Phase 4:</b> the KNIME microservice runs in mock mode, so {@code submit}
 * is a push-by-id (the Excel bytes are not yet consumed) and
 * {@code retrieveOutput} returns empty — mock mode produces no real output, so a
 * KNIME job honestly cannot reach COMPLETED here. <b>Phase 5</b> replaces
 * {@code submit}/{@code poll}/{@code retrieveOutput} with a real KNIME workflow
 * execution that consumes {@link AdapterRequest#excelBytes()} and returns the
 * workflow's actual output.
 */
@Component
public class KnimeAnalyticsAdapter implements AnalyticsAdapter {

    private final IntegrationServiceClient integrationServiceClient;

    public KnimeAnalyticsAdapter(IntegrationServiceClient integrationServiceClient) {
        this.integrationServiceClient = integrationServiceClient;
    }

    @Override
    public String platform() {
        return "knime";
    }

    @Override
    public boolean expectsFileOutput() {
        return true;
    }

    @Override
    public AdapterSubmission submit(AdapterRequest request, String authHeader) {
        IntegrationResult result = integrationServiceClient.push(
                "knime", request.targetDataJobId(), authHeader);
        return new AdapterSubmission(result.resourceId(), AdapterPhase.COMPLETED, result.rawResponse());
    }

    @Override
    public AdapterPhase poll(String externalExecutionId, String authHeader) {
        return AdapterPhase.COMPLETED;
    }

    @Override
    public Optional<AdapterOutput> retrieveOutput(String externalExecutionId, String authHeader) {
        // Mock mode produces no real output; Phase 5 retrieves the workflow output.
        return Optional.empty();
    }
}
