package com.datatool.dataservice.web;

import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 3 report-generation flow on H2: upload a CSV, generate an XLSX report
 * (local fallback, no SFTP server), verify the file exists and list the job's
 * reports. A fresh RSA keypair is generated so the data-service JWT verifier
 * accepts tokens signed in the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportGenerationIntegrationTest {

    private static final KeyPair KEY_PAIR;
    private static final Path PUBLIC_KEY_FILE;

    static {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KEY_PAIR = generator.generateKeyPair();
            PUBLIC_KEY_FILE = Files.createTempFile("data-pub-report", ".pem");
            Files.writeString(PUBLIC_KEY_FILE, toPem("PUBLIC KEY", KEY_PAIR.getPublic().getEncoded()),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Could not generate test RSA keypair", e);
        }
    }

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.public-key-path", () -> "file:" + PUBLIC_KEY_FILE.toAbsolutePath());
    }

    private static final String CSV = "order_id,amount,customer\n"
            + "1,100.50,Alice\n"
            + "2,,Bob\n"
            + "3,notanumber,Carol\n";

    private static final String CONFIG_JSON =
            "{\"requiredColumns\":[\"order_id\",\"amount\",\"customer\"],"
            + "\"columnMappings\":{\"order_id\":\"orderId\",\"amount\":\"amount\",\"customer\":\"customerName\"},"
            + "\"validations\":[{\"column\":\"orderId\",\"type\":\"NOT_BLANK\"},"
            + "{\"column\":\"amount\",\"type\":\"DECIMAL\",\"min\":0},"
            + "{\"column\":\"customerName\",\"type\":\"NOT_BLANK\"}],"
            + "\"outputColumns\":[\"orderId\",\"amount\",\"customerName\"]}";

    @Autowired private MockMvc mvc;

    @Test
    void generateReportWritesLocalFileAndListsIt() throws Exception {
        String token = token("alice", List.of("USER"));

        // upload a CSV so we have a completed job to report on
        MockMultipartFile file = new MockMultipartFile("file", "sample.csv",
                MediaType.TEXT_PLAIN_VALUE, CSV.getBytes(StandardCharsets.UTF_8));
        MvcResult uploadResult = mvc.perform(multipart("/api/data/uploads")
                        .file(file)
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                uploadResult.getResponse().getContentAsString(), "$.jobId");

        // generate the report
        MvcResult reportResult = mvc.perform(post("/api/data/jobs/" + jobId + "/reports")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(jobId))
                .andExpect(jsonPath("$.location").value("LOCAL"))
                .andExpect(jsonPath("$.filename").value(org.hamcrest.Matchers.endsWith(".xlsx")))
                .andExpect(jsonPath("$.fileSize").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.validRecordCount").value(1))
                .andExpect(jsonPath("$.invalidRecordCount").value(2))
                .andReturn();
        String path = com.jayway.jsonpath.JsonPath.read(
                reportResult.getResponse().getContentAsString(), "$.path");
        assertThatFileExists(path);

        // list the job's reports
        mvc.perform(get("/api/data/jobs/" + jobId + "/reports")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].filename").value(org.hamcrest.Matchers.endsWith(".xlsx")));
    }

    @Test
    void reportForUnknownJobIsNotFound() throws Exception {
        mvc.perform(post("/api/data/jobs/does-not-exist/reports")
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void reportForAnotherUsersJobIsNotFound() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "sample.csv",
                MediaType.TEXT_PLAIN_VALUE, CSV.getBytes(StandardCharsets.UTF_8));
        MvcResult uploadResult = mvc.perform(multipart("/api/data/uploads")
                        .file(file)
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                uploadResult.getResponse().getContentAsString(), "$.jobId");

        mvc.perform(post("/api/data/jobs/" + jobId + "/reports")
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void generatedReportCanBeDownloaded() throws Exception {
        String token = token("alice", List.of("USER"));

        MockMultipartFile file = new MockMultipartFile("file", "sample.csv",
                MediaType.TEXT_PLAIN_VALUE, CSV.getBytes(StandardCharsets.UTF_8));
        MvcResult uploadResult = mvc.perform(multipart("/api/data/uploads")
                        .file(file)
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                uploadResult.getResponse().getContentAsString(), "$.jobId");

        MvcResult reportResult = mvc.perform(post("/api/data/jobs/" + jobId + "/reports")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        Long reportId = ((Number) com.jayway.jsonpath.JsonPath.read(
                reportResult.getResponse().getContentAsString(), "$.id")).longValue();

        // Download the generated file: secure, owner-scoped, real xlsx bytes.
        MvcResult download = mvc.perform(get("/api/data/jobs/" + jobId + "/reports/" + reportId + "/download")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn();

        byte[] body = download.getResponse().getContentAsByteArray();
        if (body.length == 0) {
            throw new AssertionError("Downloaded report body must not be empty");
        }
        // A real XLSX starts with the ZIP local-file-header signature PK\x03\x04.
        if (body.length < 4 || body[0] != 'P' || body[1] != 'K') {
            throw new AssertionError("Downloaded body is not a valid XLSX (missing PK signature)");
        }

        // cross-user download is rejected
        mvc.perform(get("/api/data/jobs/" + jobId + "/reports/" + reportId + "/download")
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void downloadReportWithoutTokenIsUnauthorized() throws Exception {
        // The report download endpoint requires authentication (anyRequest().authenticated()).
        mvc.perform(get("/api/data/jobs/any-job/reports/1/download"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossUserListReportsIsNotFound() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "sample.csv",
                MediaType.TEXT_PLAIN_VALUE, CSV.getBytes(StandardCharsets.UTF_8));
        MvcResult uploadResult = mvc.perform(multipart("/api/data/uploads")
                        .file(file)
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andReturn();
        String jobId = com.jayway.jsonpath.JsonPath.read(
                uploadResult.getResponse().getContentAsString(), "$.jobId");

        // bob cannot even LIST reports for alice's job -> 404 (no existence leak).
        mvc.perform(get("/api/data/jobs/" + jobId + "/reports")
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isNotFound());
    }

    private static void assertThatFileExists(String path) throws java.io.IOException {
        Path file = Paths.get(path);
        if (!Files.exists(file) || Files.size(file) <= 0) {
            throw new AssertionError("Expected report file to exist and be non-empty: " + path);
        }
    }

    private String token(String username, List<String> roles) {
        return Jwts.builder()
                .issuer("data-analytics-tool")
                .subject(username)
                .claim("roles", roles)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(KEY_PAIR.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private static String toPem(String type, byte[] der) {
        String base64 = Base64.getEncoder().encodeToString(der);
        StringBuilder body = new StringBuilder("-----BEGIN " + type + "-----\n");
        for (int i = 0; i < base64.length(); i += 64) {
            body.append(base64, i, Math.min(i + 64, base64.length())).append('\n');
        }
        body.append("-----END ").append(type).append("-----\n");
        return body.toString();
    }
}
