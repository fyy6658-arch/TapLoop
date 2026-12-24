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
(
  cd "$tmp"
  touch db
  echo 3101 > serial
  cat >ca.conf <<'CFG'
[ca]
default_ca = signing
[signing]
database = db
new_certs_dir = .
serial = serial
default_md = sha256
policy = identity
[identity]
commonName = supplied
CFG
  openssl req -new -key key.pem -subj '/CN=TapLoop Release' -out request
  openssl ca -config ca.conf -batch -selfsign -keyfile key.pem -in request -startdate 20261201000000Z -enddate 20761201000000Z -notext -out public.crt
)
cp "$tmp/public.crt" TapLoop.crt
export KEYSTORE="$tmp/release.p12"
openssl pkcs12 -export -inkey "$tmp/key.pem" -in TapLoop.crt -name taploop -out "$KEYSTORE" -passout env:STORE_PASS
bash build.sh
expected=$(openssl x509 -in TapLoop.crt -outform DER | sha256sum | cut -d' ' -f1)
actual=$("$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs TapLoop.apk | awk '/certificate SHA-256 digest:/ {print $NF}')
test "$expected" = "$actual"
echo "Verified release certificate $actual"
