#!/usr/bin/env bash
#
# Generate the RSA keypair used to sign and verify JWTs (RS256).
# Run ONCE before the first build. Produces a fresh matching pair:
#
#   auth-service/src/main/resources/keys/private-key.pem   (signing key — git-ignored, NEVER commit)
#   shared-library/src/main/resources/keys/public-key.pem  (verification key — bundled into every service via shared-library)
#
# After generating, rebuild all services (mvn -DskipTests package) so the public
# key is bundled into each service's classpath.
#
set -e

KEY_SIZE="${JWT_KEY_SIZE:-2048}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
AUTH_KEYS="$ROOT/auth-service/src/main/resources/keys"
SHARED_KEYS="$ROOT/shared-library/src/main/resources/keys"

mkdir -p "$AUTH_KEYS" "$SHARED_KEYS"

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

# PKCS#8 private key (jjwt expects -----BEGIN PRIVATE KEY-----).
openssl genpkey -algorithm RSA -out "$TMP/private-key.pem" -pkeyopt "rsa_keygen_bits:$KEY_SIZE"
# Matching public key (SubjectPublicKeyInfo / -----BEGIN PUBLIC KEY-----).
openssl rsa -in "$TMP/private-key.pem" -pubout -out "$TMP/public-key.pem" 2>/dev/null

mv "$TMP/private-key.pem" "$AUTH_KEYS/private-key.pem"
mv "$TMP/public-key.pem"  "$SHARED_KEYS/public-key.pem"

echo "✓ RSA keypair generated ($KEY_SIZE-bit, PKCS#8):"
echo "    $AUTH_KEYS/private-key.pem  (keep secret)"
echo "    $SHARED_KEYS/public-key.pem (bundled into every service)"
echo "  Rebuild:  mvn -DskipTests package"
