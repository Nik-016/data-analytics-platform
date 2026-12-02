package com.datatool.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Centralised JWT configuration read from application.yml / environment.
 *
 * <p>Every service loads these (via {@link SharedAutoConfiguration}). The Auth
 * Service uses {@code privateKeyPath} to <em>sign</em> tokens; all other
 * services use {@code publicKeyPath} to <em>verify</em> tokens. This is
 * asymmetric (RS256) signing: the private key never leaves the Auth Service,
 * the public key is bundled inside this shared library and is safe to share.
 *
 * <p>Defaults point at the classpath keys committed for local development. In
 * production override {@code privateKeyPath} / {@code publicKeyPath} with
 * {@code file:} locations injected by your secret manager.
 */
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** Public key resource used to verify tokens (every service). */
    private String publicKeyPath = "classpath:keys/public-key.pem";

    /** Private key resource used to sign tokens (Auth Service only). */
    private String privateKeyPath = "classpath:keys/private-key.pem";

    /** Token issuer claim ("iss"). Verified on every parse. */
    private String issuer = "data-analytics-tool";

    /** Access-token lifetime in milliseconds. Default 1 hour. */
    private long expirationMs = 3_600_000L;

    /** Minimum acceptable RSA key length. RS256 requires at least 2048. */
    private int keySize = 2048;

    public String getPublicKeyPath() { return publicKeyPath; }
    public void setPublicKeyPath(String publicKeyPath) { this.publicKeyPath = publicKeyPath; }

    public String getPrivateKeyPath() { return privateKeyPath; }
    public void setPrivateKeyPath(String privateKeyPath) { this.privateKeyPath = privateKeyPath; }

    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }

    public long getExpirationMs() { return expirationMs; }
    public void setExpirationMs(long expirationMs) { this.expirationMs = expirationMs; }

    public int getKeySize() { return keySize; }
    public void setKeySize(int keySize) { this.keySize = keySize; }
}
