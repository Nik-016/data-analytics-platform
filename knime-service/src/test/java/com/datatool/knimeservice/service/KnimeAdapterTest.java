package com.datatool.knimeservice.service;

import com.datatool.knimeservice.config.KnimeProperties;
import com.datatool.shared.dto.IntegrationResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit test for {@link KnimeAdapter} in mock mode (the default). */
class KnimeAdapterTest {

    @Test
    void mockExecuteReturnsSimulatedResult() {
        KnimeProperties properties = new KnimeProperties(); // mock=true by default
        KnimeAdapter adapter = new KnimeAdapter(properties, new RestTemplate());

        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("knime");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceId()).isNotBlank();
        assertThat(result.resourceUrl()).contains("/rest/v4/jobs/");
        assertThat(result.rawResponse()).contains("simulated");
        assertThat(result.pushedAt()).isNotNull();
    }
}
