#!/usr/bin/env bash
# Checks that the secrets of a release fit together, by signing something with them. The key is only on
# the disk while this runs.
# Usage: check-key.sh, with the four SIGNING_ variables from docs/RELEASING.md
set -euo pipefail

fail() {
  echo "::error::$1 docs/RELEASING.md explains how to set the secrets."
  exit 1
}

umask 077
folder=$(mktemp -d)
trap 'rm -rf "$folder"' EXIT
keystore=$folder/release.keystore

base64 --decode <<< "$SIGNING_KEYSTORE_B64" > "$keystore" 2> /dev/null ||
  fail "SIGNING_KEYSTORE_B64 is not valid Base64."
keytool -list -keystore "$keystore" -storepass:env SIGNING_STORE_PASSWORD > /dev/null 2>&1 ||
  fail "The text in SIGNING_KEYSTORE_B64 is no keystore, or it does not open with SIGNING_STORE_PASSWORD."
keytool -list -keystore "$keystore" -storepass:env SIGNING_STORE_PASSWORD -alias "$SIGNING_KEY_ALIAS" \
  > /dev/null 2>&1 || fail "The keystore has no key with the name in SIGNING_KEY_ALIAS."

echo "test" > "$folder/test.txt"
jar --create --file "$folder/test.jar" -C "$folder" test.txt
jarsigner -keystore "$keystore" -storepass:env SIGNING_STORE_PASSWORD -keypass:env SIGNING_KEY_PASSWORD \
  "$folder/test.jar" "$SIGNING_KEY_ALIAS" > /dev/null 2>&1 ||
  fail "The key cannot be used with SIGNING_KEY_PASSWORD. Usually it is the same as SIGNING_STORE_PASSWORD."
echo "The four secrets fit together."
