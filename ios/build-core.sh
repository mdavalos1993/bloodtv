#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export PATH="$HOME/.blood/bin:$PATH"
for platform in iphoneos iphonesimulator; do
  target=ios-arm64
  if [[ "$platform" = iphonesimulator ]]; then target=ios-sim-arm64; fi
  dest="$PWD/ios/build/$platform"
  mkdir -p "$dest"
  blood build core_ffi --release --emit staticlib --target "$target" \
    --emit-header "$dest/bloodtv_core.h" -o "$dest/libbloodtv_core.a"
done
