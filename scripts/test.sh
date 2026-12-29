#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
if [ ! -d AirQuickCore/Sources/AirQuickCore ]; then
  echo 'AirQuickCore submodule is missing; run: git submodule update --init --recursive' >&2
  exit 1
fi
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || printf %s "/Applications/Android Studio.app/Contents/jbr/Contents/Home")}"
./gradlew :shared:jvmTest
if command -v node >/dev/null; then
  node tests/test-safari-qr.cjs
else
  echo 'Safari QR content script tests skipped: Node.js is not installed' >&2
fi
./AirQuickCore/scripts/prepare-nearby-sdk.sh --auto
./scripts/prepare-nearby-app.sh --auto
python3 tests/test-p2p-build-audit.py
python3 tests/test-prepare-nearby-app.py
python3 tests/test-hybrid-sdk.py
python3 tests/test-ble-discovery.py
bash AirQuickCore/tests/p2p-sdk/test-ble-deallocation.sh "$PWD/.build/airquick-app/nearby-sdk-product"
python3 tests/test-discovery-fetch.py
python3 tests/test-lan-cache-wait.py
python3 tests/test-outgoing-wifi.py
python3 tests/test-wifi-aware.py
bash tests/test-logs.sh
bash tests/test-hotspot.sh
bash tests/test-transport.sh
bash tests/test-selection.sh
bash tests/test-thumbnails.sh
clang++ -std=c++17 -pthread tests/test-ble-peer-gate.cc -o /tmp/aq-test-gate && /tmp/aq-test-gate
