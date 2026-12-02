package com.datatool.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * Verifies JWTs using the shared RSA public key and turns them into Spring
 * Security {@link Authentication} objects.
 *
 * <p>This class is intentionally framework-agnostic at its core ({@link #parse}
 * works anywhere, including the reactive Gateway). The {@link #authenticate}
 * helper is servlet-oriented because it produces a Spring Security principal,
 * which the servlet-based services use via {@link JwtAuthFilter}.
 *
 * <p>The Auth Service does NOT use this for signing - it has its own signer
 * that uses the private key. This class only verifies.
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);
    public static final String CLAIM_ROLES = "roles";

    private final JwtProperties properties;
    private PublicKey publicKey;
    private io.jsonwebtoken.JwtParser parser;

    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        this.publicKey = KeyLoader.loadPublicKey(properties.getPublicKeyPath());
        validateKeyStrength(publicKey);
        this.parser = Jwts.parser()
                .verifyWith(publicKey)
                .requireIssuer(properties.getIssuer())
                .build();
        log.info("JWT verifier initialised with public key from {}", properties.getPublicKeyPath());
    }

    /** Visible for tests. */
    PublicKey getPublicKey() { return publicKey; }

    /**
     * Parse and verify a token. Throws {@link JwtException} for any malformed,
     * expired, bad-signature or wrong-issuer token.
     */
    public Claims parse(String token) {
        Jws<Claims> jws = parser.parseSignedClaims(token);
        return jws.getPayload();
    }

    /** True when the token parses and is not expired; false otherwise. */
    public boolean isValid(String token) {
        try {
            Claims claims = parse(token);
            return claims.getExpiration().after(new Date());
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Rejected JWT: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Build a Spring Security {@link Authentication} from a verified token.
     * Principal name = subject (username). Authorities = ROLE_* from the
     * "roles" claim. Credentials are erased (we do not keep the raw token).
     */
    public Authentication authenticate(String token) {
        Claims claims = parse(token);
        String username = claims.getSubject();
        Collection<? extends GrantedAuthority> authorities = toAuthorities(claims);
        User principal = new User(username, "", authorities);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, "", authorities);
        return auth;
    }

    @SuppressWarnings("unchecked")
    private Collection<? extends GrantedAuthority> toAuthorities(Claims claims) {
        Object raw = claims.get(CLAIM_ROLES);
        if (raw instanceof List<?> list && !list.isEmpty()) {
            return list.stream()
                    .filter(o -> o instanceof String)
                    .map(o -> (String) o)
                    .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                    .map(SimpleGrantedAuthority::new)
                    .map(GrantedAuthority.class::cast)
                    .toList();
        }
        return Collections.emptyList();
    }

    private void validateKeyStrength(PublicKey key) {
        if (!(key instanceof RSAPublicKey rsaKey)) {
            throw new IllegalStateException("JWT signing key must be RSA, got " + key.getAlgorithm());
        }
        int bitLength = rsaKey.getModulus().bitLength();
        if (bitLength < properties.getKeySize()) {
            throw new IllegalStateException(
                    "JWT public key is only " + bitLength + " bits; minimum is " + properties.getKeySize());
        }
    }
}
