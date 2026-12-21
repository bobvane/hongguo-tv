#!/usr/bin/env bash
# 重新构建 app/libs/openhongguo-core.aar
# 源码在 sdk/openhongguo（上游 beilunyang/openhongguo + sdk/patches/hongguo-tv-sdk.patch 补丁）。
# 需要：Go ≥1.22、JDK 17、Android SDK（platforms/android-35、build-tools 35.0.1）、NDK r27c、gomobile。
#   go install golang.org/x/mobile/cmd/gomobile@latest
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_HOME:?set ANDROID_HOME}"
: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
: "${JAVA_HOME:?set JAVA_HOME}"

SRC="$ROOT/sdk/openhongguo"
OUT="${OUT:-$ROOT/app/libs/openhongguo-core.aar}"

export PATH="$JAVA_HOME/bin:$(go env GOPATH)/bin:$PATH"
# 固定 Go 工具链：Go 1.26.0 运行时在 Android 9 armeabi-v7a 会调用 futex_waitv(422) 被 seccomp SIGSYS 杀死；固定用已验证的 1.27.5
export GOTOOLCHAIN="${GOTOOLCHAIN:-go1.27.5}"
cd "$SRC/bindings/mobile/core"
go mod download
gomobile bind -target android -androidapi 21 -javapkg dev.openhongguo -trimpath -ldflags="-s -w" \
  -o "$OUT" .
echo "built $OUT"
