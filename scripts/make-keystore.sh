#!/usr/bin/env bash
# Generates the one fixed signing key. Run once, keep the output safe, add the four secrets to GitHub.
set -e
ALIAS=hybridsix
PASS=$(openssl rand -base64 24 | tr -d '/+=' | cut -c1-24)
keytool -genkeypair -v -keystore release.keystore -alias "$ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass "$PASS" -keypass "$PASS" -dname "CN=Hybrid Six, OU=Personal, O=Personal, L=London, C=GB"
cat > signing.properties <<P
KEYSTORE_PASSWORD=$PASS
KEY_ALIAS=$ALIAS
KEY_PASSWORD=$PASS
P
base64 -w0 release.keystore > release.keystore.base64
echo "Add these GitHub secrets: KEYSTORE_BASE64 (contents of release.keystore.base64), KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD (see signing.properties)"
