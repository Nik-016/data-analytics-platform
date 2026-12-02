package com.datatool.gateway.security;

import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Date;
import java.util.List;

/**
 * Gateway security tests. The gateway is reactive, so we use {@link WebTestClient}.
 *
 * Assertions:
 *   - /actuator/health is public -> 200.
 *   - A protected route without a token -> 401 (filter short-circuits).
 *   - A protected route with a valid token is NOT 401 (the filter accepts the
 *     token and forwards; with no backend registered it becomes 503).
 *   - A public route (/api/auth/login) without a token is NOT 401 (filter
 *     bypasses public paths; no backend -> 503).
 *
 * <p>Eureka is disabled in tests, so lb:// routes have no instances and the
 * gateway returns 503 once a request is allowed through - which is exactly the
 * signal we use to confirm the JWT was accepted.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.gateway.discovery.locator.enabled=false"
})
class GatewaySecurityTest {

    private static final KeyPair KEY_PAIR;
    private static final Path PUBLIC_KEY_FILE;

    static {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KEY_PAIR = generator.generateKeyPair();
            PUBLIC_KEY_FILE = Files.createTempFile("gw-public", ".pem");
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

    @Autowired private WebTestClient webTestClient;

    @Test
    void healthEndpointIsPublic() {
        webTestClient.get().uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void protectedRouteWithoutTokenIsUnauthorized() {
        webTestClient.get().uri("/api/data/status")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void protectedRouteWithValidTokenIsNotUnauthorized() {
        webTestClient.get().uri("/api/data/status")
                .header("Authorization", "Bearer " + token("alice"))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void publicRouteBypassesJwtFilter() {
        webTestClient.post().uri("/api/auth/login")
                .header("Content-Type", "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    /**
     * Phase 5: a CORS preflight (OPTIONS) from the standalone frontend must be
     * answered with permissive CORS headers and short-circuited (200) before any
     * backend forwarding. No token is sent on a preflight.
     */
    @Test
    void corsPreflightReturnsAllowOrigin() {
        webTestClient.options().uri("/api/auth/login")
                .header("Origin", "http://localhost:8000")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "*")
                .expectHeader().valueMatches("Access-Control-Allow-Methods",
                        ".*POST.*");
    }

    private String token(String username) {
        return Jwts.builder()
                .issuer("data-analytics-tool")
                .subject(username)
                .claim("roles", List.of("USER"))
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
