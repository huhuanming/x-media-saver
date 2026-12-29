#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
    printf 'Usage: %s APK\n' "$0" >&2
    exit 2
fi

: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK root}"

apk=$1
build_tools="$ANDROID_HOME/build-tools/36.0.0"
expected_signer=b77bb3b4e67f0cb7719ef0dc83b909ebfe580c590915c1353ffc286a329e6587

signature_info=$("$build_tools/apksigner" verify --print-certs "$apk")
signer=$(sed -n 's/^Signer #[0-9][0-9]* certificate SHA-256 digest: //p' <<< "$signature_info")
if [[ "$signer" != "$expected_signer" ]]; then
    printf 'Expected the XMediaSaver release signer, got %s\n' "$signer" >&2
    exit 1
fi

manifest=$("$build_tools/aapt2" dump badging "$apk")
if ! grep -q "^package: name='com\.xmediasaver\.app' " <<< "$manifest" ||
    grep -q '^application-debuggable$' <<< "$manifest"; then
    printf 'Expected a non-debuggable com.xmediasaver.app APK\n' >&2
    exit 1
fi

"$build_tools/zipalign" -c -P 16 4 "$apk"
printf 'Verified release signing certificate SHA-256 %s\n' "$signer"
