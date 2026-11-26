package com.demo.gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Gateway-side JWT verifier. Uses the SAME shared secret as auth-service,
 * so tokens issued by auth-service can be verified here without a callback.
 *
 * (In a production system you'd often use RS256 with a public key here and
 *  the private key only in auth-service; HS256 with a shared secret is the
 *  simplest correct choice for a learning demo.)
 */
@Component
public class JwtUtil {

    private final SecretKey key;
    private final String issuer;

    public JwtUtil(@Value("${jwt.secret}") String secret,
                   @Value("${jwt.issuer}") String issuer) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
    }

    /** Verify signature + expiry + issuer; throw on any failure. */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    @SuppressWarnings("unchecked")
    public List<String> roles(String token) {
        List<String> r = parse(token).get("roles", List.class);
        return r != null ? r : List.of();
    }
}
