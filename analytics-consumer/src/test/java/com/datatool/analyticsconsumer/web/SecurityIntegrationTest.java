package com.datatool.analyticsconsumer.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 1 security test for the Analytics Consumer (DB service). Asserts the
 * service context boots (JPA/H2) and that its protected endpoint enforces JWT.
 * The valid-token success path is identical across all skeletons (shared
 * BaseSecurityConfig + JwtAuthFilter) and is covered by the Data Service test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {

    @Autowired private MockMvc mvc;

    @Test
    void statusWithoutTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/analytics/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void statusWithGarbageTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/api/analytics/status").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
