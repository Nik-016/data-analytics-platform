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
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end Phase 2 flow on H2: save a config, upload a CSV (inline config and
 * by configId), inspect job detail, and verify owner isolation + file/config
 * validation errors. A fresh RSA keypair is generated so the data-service JWT
 * verifier accepts tokens we sign in the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DataProcessingIntegrationTest {

    private static final KeyPair KEY_PAIR;
    private static final java.nio.file.Path PUBLIC_KEY_FILE;

    static {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KEY_PAIR = generator.generateKeyPair();
            PUBLIC_KEY_FILE = java.nio.file.Files.createTempFile("data-pub", ".pem");
            java.nio.file.Files.writeString(PUBLIC_KEY_FILE, toPem("PUBLIC KEY", KEY_PAIR.getPublic().getEncoded()),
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
    void uploadWithInlineConfigCompletesAndReportsInvalidRows() throws Exception {
        MockMultipartFile file = csvFile("sample.csv", CSV);

        mvc.perform(multipart("/api/data/uploads")
                        .file(file)
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.totalRecords").value(3))
                .andExpect(jsonPath("$.validRecords").value(1))
                .andExpect(jsonPath("$.invalidRecords").value(2))
                .andExpect(jsonPath("$.invalidRows[0].rowNumber").exists())
                .andExpect(jsonPath("$.jobId").isNotEmpty());
    }

    @Test
    void uploadWithoutTokenIsUnauthorized() throws Exception {
        mvc.perform(multipart("/api/data/uploads").file(csvFile("sample.csv", CSV)).param("config", CONFIG_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void uploadWithWrongExtensionIsRejected() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "not_a_csv.txt",
                MediaType.TEXT_PLAIN_VALUE, CSV.getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/data/uploads")
                        .file(file)
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("extension")));
    }

    @Test
    void uploadWithoutConfigIsRejected() throws Exception {
        mvc.perform(multipart("/api/data/uploads")
                        .file(csvFile("sample.csv", CSV))
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadWithMissingRequiredColumnIsRejected() throws Exception {
        String csvMissingColumn = "order_id,amount\n1,10\n";
        mvc.perform(multipart("/api/data/uploads")
                        .file(csvFile("sample.csv", csvMissingColumn))
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("required CSV columns")));
    }

    @Test
    void saveConfigThenUploadByConfigIdAndInspectJobDetail() throws Exception {
        String adminToken = token("admin", List.of("ADMIN", "USER"));

        // 1) save a named config
        MvcResult saveResult = mvc.perform(post("/api/data/configs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + adminToken)
                        .content("{\"name\":\"sales-config\",\"description\":\"demo\",\"definition\":" + CONFIG_JSON + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        Long configId = jsonLong(saveResult);

        // 2) list configs
        mvc.perform(get("/api/data/configs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("sales-config"));

        // 3) upload by configId
        MvcResult uploadResult = mvc.perform(multipart("/api/data/uploads")
                        .file(csvFile("byconfig.csv", CSV))
                        .param("configId", String.valueOf(configId))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andReturn();
        String jobId = jsonString(uploadResult, "$.jobId");

        // 4) job detail shows sample valid record + invalid rows
        mvc.perform(get("/api/data/jobs/" + jobId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(jobId))
                .andExpect(jsonPath("$.invalidRows", org.hamcrest.Matchers.hasSize(2)))
                .andExpect(jsonPath("$.sampleValidRecords", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$.sampleValidRecords[0].data.orderId").value("1"));

        // 5) jobs list contains it
        mvc.perform(get("/api/data/jobs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobId").value(jobId));

        // 6) delete the config
        mvc.perform(delete("/api/data/configs/" + configId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void jobIsolatedByOwner() throws Exception {
        MvcResult aliceUpload = mvc.perform(multipart("/api/data/uploads")
                        .file(csvFile("alice.csv", CSV))
                        .param("config", CONFIG_JSON)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andReturn();
        String aliceJobId = jsonString(aliceUpload, "$.jobId");

        // bob cannot see alice's job (404, not 403, so existence is not leaked)
        mvc.perform(get("/api/data/jobs/" + aliceJobId)
                        .header("Authorization", "Bearer " + token("bob", List.of("USER"))))
                .andExpect(status().isNotFound());

        // alice sees her own job
        mvc.perform(get("/api/data/jobs/" + aliceJobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void salesCsvWithDateValidationProcessesMixedValidAndInvalidRows() throws Exception {
        String salesConfig =
                "{\"requiredColumns\":[\"region\",\"product\",\"category\",\"quantity\","
                        + "\"unit_price\",\"total_amount\",\"sale_date\",\"customer\"],"
                        + "\"columnMappings\":{\"region\":\"region\",\"product\":\"product\","
                        + "\"category\":\"category\",\"quantity\":\"quantity\","
                        + "\"unit_price\":\"unitPrice\",\"total_amount\":\"totalAmount\","
                        + "\"sale_date\":\"saleDate\",\"customer\":\"customer\"},"
                        + "\"validations\":[{\"column\":\"region\",\"type\":\"NOT_BLANK\"},"
                        + "{\"column\":\"quantity\",\"type\":\"INTEGER\",\"min\":0},"
                        + "{\"column\":\"unitPrice\",\"type\":\"DECIMAL\",\"min\":0},"
                        + "{\"column\":\"totalAmount\",\"type\":\"DECIMAL\",\"min\":0},"
                        + "{\"column\":\"saleDate\",\"type\":\"DATE\",\"pattern\":\"yyyy-MM-dd\"},"
                        + "{\"column\":\"customer\",\"type\":\"NOT_BLANK\"}],"
                        + "\"outputColumns\":[\"region\",\"product\",\"category\",\"quantity\","
                        + "\"unitPrice\",\"totalAmount\",\"saleDate\",\"customer\"]}";

        String sales = "region,product,category,quantity,unit_price,total_amount,sale_date,customer\n"
                + "North,Widget,Tools,5,9.99,49.95,2024-03-01,Alice\n"      // valid
                + "South,Gadget,Gear,notanint,12.50,25.00,2024-03-02,Bob\n"  // invalid quantity
                + "East,Doohickey,Misc,3,abc,9.00,2024-03-03,Carol\n"       // invalid unit price
                + "West,Thing,Tools,2,5.00,10.00,03-15-2024,Dave\n"         // invalid date (format)
                + "North,Widget,Tools,1,4.00,4.00,2024-03-05,Eve\n";        // valid

        MvcResult uploadResult = mvc.perform(multipart("/api/data/uploads")
                        .file(csvFile("sales.csv", sales))
                        .param("config", salesConfig)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.totalRecords").value(5))
                .andExpect(jsonPath("$.validRecords").value(2))
                .andExpect(jsonPath("$.invalidRecords").value(3))
                .andReturn();

        String jobId = jsonString(uploadResult, "$.jobId");

        // job detail exposes the three invalid rows (number + date errors)
        mvc.perform(get("/api/data/jobs/" + jobId)
                        .header("Authorization", "Bearer " + token("alice", List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invalidRows", org.hamcrest.Matchers.hasSize(3)));
    }

    // ---------- helpers ----------

    private MockMultipartFile csvFile(String name, String content) {
        return new MockMultipartFile("file", name, MediaType.TEXT_PLAIN_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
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

    private static Long jsonLong(MvcResult result) throws Exception {
        return ((Number) com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static String jsonString(MvcResult result, String path) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), path);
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
