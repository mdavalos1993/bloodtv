#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="$HOME/.blood/bin:$PATH"
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
blood build core_ffi --release --emit staticlib --target macos-arm64 \
    --emit-header "$temp/bloodtv_core.h" -o "$temp/libbloodtv_core.a"
cp ios/Tests/Smoke.swift "$temp/main.swift"
xcrun swiftc -target arm64-apple-macosx15.0 -import-objc-header "$temp/bloodtv_core.h" -L "$temp" -lbloodtv_core -lz \
    ios/BloodMobile/Catalog.swift "$temp/main.swift" -o "$temp/check"
"$temp/check"
