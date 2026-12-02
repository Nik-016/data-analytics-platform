package com.datatool.auth.security;

import com.datatool.auth.domain.Role;
import com.datatool.shared.security.JwtProperties;
import com.datatool.shared.security.KeyLoader;
import io.jsonwebtoken.Jwts;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateKey;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/**
 * Signs JWTs with the RSA private key. Lives ONLY inside the Auth Service - the
 * private key never leaves this service. Every other service validates tokens
 * with the matching public key bundled in shared-library.
 *
 * <p>This is the counterpart to {@code shared.JwtTokenProvider} (which verifies).
 */
@Component
public class JwtTokenSigner {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenSigner.class);

    private final JwtProperties properties;
    private PrivateKey privateKey;

    public JwtTokenSigner(JwtProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        this.privateKey = KeyLoader.loadPrivateKey(properties.getPrivateKeyPath());
        validateKeyStrength(privateKey);
        log.info("JWT signer initialised with private key from {}", properties.getPrivateKeyPath());
    }

    /**
     * Issue a signed access token for the given user.
     *
     * @param username subject (sub) claim
     * @param roles    stored as the {@code roles} claim (simple names, e.g. USER)
     * @return compact JWT string
     */
    public String issueAccessToken(String username, Collection<Role> roles) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + properties.getExpirationMs());
        List<String> roleNames = roles.stream().map(Role::name).toList();
        return Jwts.builder()
                .issuer(properties.getIssuer())
                .subject(username)
                .claim("roles", roleNames)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }

    public long getExpirationMs() {
        return properties.getExpirationMs();
    }

    private void validateKeyStrength(PrivateKey key) {
        if (!(key instanceof RSAPrivateKey rsaKey)) {
            throw new IllegalStateException("JWT signing key must be RSA, got " + key.getAlgorithm());
        }
        int bitLength = rsaKey.getModulus().bitLength();
        if (bitLength < properties.getKeySize()) {
            throw new IllegalStateException(
                    "JWT private key is only " + bitLength + " bits; minimum is " + properties.getKeySize());
        }
    }
}
