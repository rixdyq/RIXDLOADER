#!/usr/bin/env bash
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
[ -f local.properties ] && SDK="$(sed -n 's/^sdk.dir=//p' local.properties)"
PLATFORMS="$(ls "$SDK/platforms" 2>/dev/null | grep -E '^android-[0-9]+$' | sed 's/android-//' | sort -n)"
API="${COMPILE_SDK:-$(echo "$PLATFORMS" | grep -x 34 || echo "$PLATFORMS" | tail -1)}"
BT="$(ls "$SDK/build-tools" 2>/dev/null | sort -V | tail -1)"
AAPT2="$(command -v aapt2)"
FAIL=0
st(){ if [ -n "$2" ]; then echo "[OK]    $1: $2"; else echo "[GAGAL] $1"; FAIL=1; fi; }
st Java "$(java -version 2>&1 | grep -m1 -E 'version "(17|21)')"
st Gradle "$(gradle -v 2>/dev/null | grep -m1 'Gradle 8.13')"
st "Android SDK" "$([ -d "$SDK" ] && echo "$SDK")"
st "Platform (min. 34)" "$([ "${API:-0}" -ge 34 ] && echo "android-$API")"
st Build-tools "$BT"
st "aapt2 Termux (jika belum ada: pkg install aapt2)" "$AAPT2"
