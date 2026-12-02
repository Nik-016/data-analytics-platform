package com.datatool.shared.security;

import org.springframework.core.io.Resource;
import org.springframework.core.io.DefaultResourceLoader;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Loads RSA keys from PEM resources (classpath or file system).
 *
 * <p>Handles the two standard PEM shapes used by {@code openssl}:
 * <ul>
 *   <li>Private key  -> PKCS#8 "BEGIN PRIVATE KEY"  -> {@link PKCS8EncodedKeySpec}</li>
 *   <li>Public key   -> X.509  "BEGIN PUBLIC KEY"   -> {@link X509EncodedKeySpec}</li>
 * </ul>
 *
 * <p>This is a stateless utility; it has no Spring annotations on purpose so it
 * can be unit-tested directly.
 */
public final class KeyLoader {

    private KeyLoader() { /* no instances */ }

    /** Resolve a path like {@code classpath:keys/public-key.pem} or {@code file:/etc/keys/k.pem}. */
    public static Resource resource(String path) {
        return new DefaultResourceLoader().getResource(path);
    }

    public static PrivateKey loadPrivateKey(String path) {
        try {
            String pem = new String(resource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            byte[] der = decodePem(pem);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load RSA private key from " + path, e);
        }
    }

    public static PublicKey loadPublicKey(String path) {
        try {
            String pem = new String(resource(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            byte[] der = decodePem(pem);
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load RSA public key from " + path, e);
        }
    }

    /** Strip PEM headers/footers and whitespace, then Base64-decode the DER body. */
    private static byte[] decodePem(String pem) {
        String body = pem
                .replaceAll("-----BEGIN [^-]+-----", "")
                .replaceAll("-----END [^-]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
