#!/usr/bin/env bash
# 重新构建 app/libs/openhongguo-core.aar（openhongguo v0.4.1 + PR #30 补丁）。
# 需要：Go ≥1.22、JDK 17、Android SDK（platforms/android-35、build-tools 35.0.1）、NDK r27c、gomobile。
#   go install golang.org/x/mobile/cmd/gomobile@latest
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${WORK:-$ROOT/third_party}"
: "${ANDROID_HOME:?set ANDROID_HOME}"
: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
: "${JAVA_HOME:?set JAVA_HOME}"

mkdir -p "$WORK"
if [ ! -d "$WORK/openhongguo" ]; then
  git clone --depth 1 -b hongguo-tv-p30 https://github.com/bobvane/openhongguo "$WORK/openhongguo"
fi

export PATH="$JAVA_HOME/bin:$(go env GOPATH)/bin:$PATH"
cd "$WORK/openhongguo/bindings/mobile/core"
go mod download
gomobile bind -target android -androidapi 21 -javapkg dev.openhongguo -trimpath -ldflags="-s -w" \
  -o "$WORK/openhongguo-core.aar" .
cp "$WORK/openhongguo-core.aar" "$ROOT/app/libs/openhongguo-core.aar"
echo "built $ROOT/app/libs/openhongguo-core.aar"
