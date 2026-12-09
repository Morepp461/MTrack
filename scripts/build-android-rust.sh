#!/usr/bin/env bash
set -euo pipefail

if ! command -v cargo-ndk >/dev/null 2>&1; then
  cargo install cargo-ndk --locked
fi

cargo ndk -t arm64-v8a -o android/app/src/main/jniLibs build --release -p mtrack-ffi
