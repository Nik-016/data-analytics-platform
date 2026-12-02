package com.datatool.auth.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end auth flow against the real Spring context on H2:
 *   - bootstrap admin exists and can log in,
 *   - a JWT is issued,
 *   - protected endpoints reject requests without a token (401) and accept
 *     them with a valid token (200),
 *   - the ADMIN-only user list returns 403 for a normal user,
 *   - duplicate registration and validation failures produce the right status.
 *
 * <p>This single test class proves: JWT generation, JWT validation in a
 * protected service, RBAC and error handling all work together.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void bootstrapAdminCanLoginAndReceiveToken() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content(loginBody("admin", "test-pass-123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.username").value("admin"));
    }

    @Test
    void loginWithWrongPasswordIsUnauthorized() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content(loginBody("admin", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsMissingToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsGarbageToken() throws Exception {
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void canRegisterLoginAndCallProtectedEndpoint() throws Exception {
        register("alice", "secret1", "alice@x.com");
        String token = login("alice", "secret1");

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.roles[0]").value("USER"));
    }

    @Test
    void userListIsAdminOnly() throws Exception {
        String adminToken = login("admin", "test-pass-123");
        mvc.perform(get("/api/auth/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        register("bob", "secret1", "bob@x.com");
        String userToken = login("bob", "secret1");
        mvc.perform(get("/api/auth/users").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateRegistrationIsConflict() throws Exception {
        register("dupuser", "secret1", "dup@x.com");
        mvc.perform(post("/api/auth/register").contentType(JSON)
                        .content(registerBody("dupuser", "secret1", "dup2@x.com")))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRegistrationPayloadIsBadRequest() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON)
                        .content(registerBody("ab", "x", "not-an-email")))
                .andExpect(status().isBadRequest());
    }

    // ---------- helpers ----------

    private void register(String username, String password, String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(JSON)
                        .content(registerBody(username, password, email)))
                .andExpect(status().isCreated());
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").contentType(JSON)
                        .content(loginBody(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asText();
    }

    private String loginBody(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private String registerBody(String username, String password, String email) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password
                + "\",\"email\":\"" + email + "\"}";
    }
}
