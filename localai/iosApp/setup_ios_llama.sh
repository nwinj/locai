#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VENDOR_DIR="${SCRIPT_DIR}/vendor/llama.cpp"
FRAMEWORKS_DIR="${SCRIPT_DIR}/Frameworks"

mkdir -p "${SCRIPT_DIR}/vendor" "${FRAMEWORKS_DIR}"

if [ ! -d "${VENDOR_DIR}/.git" ]; then
  echo "Cloning ggml-org/llama.cpp (v1.1.1)..."
  git clone --depth 1 --branch v1.1.1 https://github.com/ggml-org/llama.cpp.git "${VENDOR_DIR}"
fi

echo "Building llama.xcframework for iOS device (Metal) and iOS Simulator..."
pushd "${VENDOR_DIR}" >/dev/null
./build-xcframework.sh ios-device ios-sim
popd >/dev/null

rm -rf "${FRAMEWORKS_DIR}/llama.xcframework"
cp -R "${VENDOR_DIR}/build-apple/llama.xcframework" "${FRAMEWORKS_DIR}/llama.xcframework"

echo "Done! llama.xcframework placed at: ${FRAMEWORKS_DIR}/llama.xcframework"
