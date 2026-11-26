package com.demo.auth.service;

import com.demo.auth.config.JwtProps;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/**
 * Creates and parses HS256 JWTs using jjwt 0.12.x.
 *
 * Token payload (Claims):
 *   sub      = username
 *   roles    = ["USER"] or ["USER","ADMIN"]
 *   iss      = configured issuer
 *   iat/exp  = issued / expiry timestamps
 *
 * The same JWT_SECRET is shared with api-gateway, so the gateway can verify
 * tokens issued here without calling back to auth-service.
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMs;
    private final String issuer;

    public JwtService(JwtProps props) {
        // HMAC-SHA key needs >= 32 bytes; our base64 secret is well above that.
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
        this.expirationMs = props.expirationMs();
        this.issuer = props.issuer();
    }

    /** Build a signed token for the given user + roles. */
    public String generateToken(String username, List<String> roles) {
        Date now = new Date();
        return Jwts.builder()
                .subject(username)
                .claim("roles", roles)
                .issuer(issuer)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
    }

    /** Verify signature + expiry + issuer and return the claims. Throws on invalid. */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractUsername(String token) {
        return parse(token).getSubject();
    }

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        List<String> roles = parse(token).get("roles", List.class);
        return roles != null ? roles : List.of();
    }
}
