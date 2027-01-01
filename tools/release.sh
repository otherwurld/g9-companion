#!/bin/bash
# Tests, builds and signs a version.  tools/release.sh <folder with g9-release.keystore, password.txt and lineage.bin>
set -euo pipefail
keys=$(cd "$1" && pwd); cd "$(dirname "$0")/.."
sdk=$(ls -d "$ANDROID_HOME"/build-tools/* | tail -1)
./gradlew --console=plain :protocol:test :app:testReleaseUnitTest :app:assembleRelease :app:lintRelease
apk=app/build/outputs/apk/release/app-release.apk
version=$("$sdk/aapt2" dump badging $apk | sed -n "1s/.*versionName='\([^']*\)'.*/\1/p")
out="g9-companion-$version.apk"
"$sdk/apksigner" sign --out "$out" --lineage "$keys/lineage.bin" --rotation-min-sdk-version 28 \
  --ks app/sideload.keystore --ks-key-alias g9 --ks-pass pass:android \
  --next-signer --ks "$keys/g9-release.keystore" --ks-key-alias g9 --ks-pass "file:$keys/password.txt" $apk
"$sdk/apksigner" verify --print-certs "$out"
echo "$out"
