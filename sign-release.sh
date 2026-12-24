#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${TAPLOOP_KEY:?Missing signing key}" "${STORE_PASS:?Missing signing password}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
printf %s "$TAPLOOP_KEY" | base64 --decode > "$tmp/key.p8"
unset TAPLOOP_KEY
openssl pkey -inform DER -in "$tmp/key.p8" -out "$tmp/key.pem"
hash=$(openssl pkey -in "$tmp/key.pem" -pubout -outform DER | sha256sum | cut -d' ' -f1)
test "$hash" = c6892e639f773a9367adff7fec5b810f64a3d1e574450ce941b445f0f7e21c06
pinned=f2ad0bd8864422d5023d89c5e7db38f36b35d05e01a202d2b50ac1753b5f24d2
test "$(openssl x509 -in TapLoop.crt -outform DER | sha256sum | cut -d' ' -f1)" = "$pinned"
export KEYSTORE="$tmp/release.p12"
openssl pkcs12 -export -inkey "$tmp/key.pem" -in TapLoop.crt -name taploop -out "$KEYSTORE" -passout env:STORE_PASS
bash build.sh
expected=$(openssl x509 -in TapLoop.crt -outform DER | sha256sum | cut -d' ' -f1)
actual=$("$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs TapLoop.apk | awk '/certificate SHA-256 digest:/ {print $NF}')
test "$expected" = "$actual"
echo "Verified release certificate $actual"
