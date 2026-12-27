#!/usr/bin/env bash
cd "$(dirname "$0")"
source ./check-env.sh
[ "$FAIL" = 0 ] || { echo "Perbaiki komponen di atas."; exit 1; }
[ -f local.properties ] || echo "sdk.dir=$SDK" > local.properties
gradle assembleRelease -PcompileSdk="$API" -PbuildTools="$BT" \
  -Pandroid.aapt2FromMavenOverride="$AAPT2" || { echo "BUILD GAGAL (lihat error di atas)"; exit 1; }
echo "APK: $PWD/app/build/outputs/apk/release/app-release.apk"
