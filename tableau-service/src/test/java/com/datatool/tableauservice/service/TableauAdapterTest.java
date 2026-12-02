package com.datatool.tableauservice.service;

import com.datatool.shared.dto.IntegrationResult;
import com.datatool.tableauservice.config.TableauProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit test for {@link TableauAdapter} in mock mode (the default). */
class TableauAdapterTest {

    @Test
    void mockPublishReturnsSimulatedResult() {
        TableauProperties properties = new TableauProperties(); // mock=true by default
        TableauAdapter adapter = new TableauAdapter(properties, new RestTemplate());

        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("tableau");
        assertThat(result.mock()).isTrue();
        assertThat(result.resourceId()).isNotBlank();
        assertThat(result.resourceUrl()).contains("/datasources/");
        assertThat(result.rawResponse()).contains("simulated");
        assertThat(result.pushedAt()).isNotNull();
    }
}
