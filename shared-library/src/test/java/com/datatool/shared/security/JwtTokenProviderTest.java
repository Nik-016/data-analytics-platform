package com.datatool.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the core JWT contract used across all services: a token signed with
 * the RSA private key must validate with the matching public key, and every
 * kind of bad token must be rejected.
 *
 * <p>The shared library only ships the public key, so the test generates a
 * fresh RSA keypair, points {@link JwtProperties#getPublicKeyPath()} at the
 * generated public key, and signs tokens with the matching private key.
 */
class JwtTokenProviderTest {

    private static KeyPair keyPair;
    private static Path publicPem;
    private static JwtTokenProvider provider;

    @BeforeAll
    static void setup() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();

        publicPem = Files.createTempFile("jwt-public", ".pem");
        writePem(publicPem, "PUBLIC KEY", keyPair.getPublic().getEncoded());

        JwtProperties properties = new JwtProperties();
        properties.setPublicKeyPath("file:" + publicPem.toAbsolutePath());
        properties.setIssuer("data-analytics-tool");
        provider = new JwtTokenProvider(properties);
        provider.init();
    }

    @Test
    void validTokenIsAcceptedAndClaimsAreReadable() {
        String token = sign("alice", List.of("USER"));
        assertThat(provider.isValid(token)).isTrue();
        Claims claims = provider.parse(token);
        assertThat(claims.getSubject()).isEqualTo("alice");
        assertThat(claims.getIssuer()).isEqualTo("data-analytics-tool");
    }

    @Test
    void expiredTokenIsRejected() {
        String token = Jwts.builder()
                .issuer("data-analytics-tool")
                .subject("bob")
                .claim(JwtTokenProvider.CLAIM_ROLES, List.of("USER"))
                .issuedAt(new Date(System.currentTimeMillis() - 10_000))
                .expiration(new Date(System.currentTimeMillis() - 1_000))
                .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
        assertThat(provider.isValid(token)).isFalse();
        assertThatThrownBy(() -> provider.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenWithWrongIssuerIsRejected() {
        String token = Jwts.builder()
                .issuer("someone-else")
                .subject("eve")
                .claim(JwtTokenProvider.CLAIM_ROLES, List.of("USER"))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
        assertThat(provider.isValid(token)).isFalse();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = sign("alice", List.of("USER"));
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        assertThat(provider.isValid(tampered)).isFalse();
    }

    @Test
    void garbageStringIsRejected() {
        assertThat(provider.isValid("not-a-jwt")).isFalse();
        assertThat(provider.isValid("")).isFalse();
        assertThat(provider.isValid(null)).isFalse();
    }

    @Test
    void rolesAreMappedToRolePrefixedAuthorities() {
        String token = sign("admin", List.of("USER", "ADMIN"));
        var auth = provider.authenticate(token);
        assertThat(auth.getName()).isEqualTo("admin");
        assertThat(auth.getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
    }

    private String sign(String subject, List<String> roles) {
        return Jwts.builder()
                .issuer("data-analytics-tool")
                .subject(subject)
                .claim(JwtTokenProvider.CLAIM_ROLES, roles)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(keyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    private static void writePem(Path target, String type, byte[] der) throws Exception {
        String base64 = Base64.getEncoder().encodeToString(der);
        StringBuilder body = new StringBuilder("-----BEGIN " + type + "-----\n");
        for (int i = 0; i < base64.length(); i += 64) {
            body.append(base64, i, Math.min(i + 64, base64.length())).append('\n');
        }
        body.append("-----END ").append(type).append("-----\n");
        Files.writeString(target, body.toString(), StandardCharsets.UTF_8);
    }
}
