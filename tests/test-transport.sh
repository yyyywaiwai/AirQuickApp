#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
output="$(mktemp -d "${TMPDIR:-/tmp}/airquick-transport.XXXXXX")"
trap 'rm -rf "$output"' EXIT
swiftc -D AIRQUICK_APP_PUBLIC_TRANSPORT AirQuickCore/Sources/AirQuickCore/EndpointInfo.swift \
  AirQuickCore/Sources/AirQuickCore/Data+Extensions.swift AirQuickCore/Sources/AirQuickCore/AQQRPairing.swift \
  iosApp/AirQuickApp/AirQuickQR.swift \
  iosApp/AirQuickApp/Intents/AirQuickNavigation.swift \
  iosApp/AirQuickApp/Intents/AirQuickScreenIntents.swift \
  iosApp/AirQuickApp/Transport/AirQuickCommand.swift \
  iosApp/AirQuickApp/Transport/AirQuickDownloads.swift \
  iosApp/AirQuickApp/Transport/AirQuickBackgroundTask.swift \
  iosApp/AirQuickApp/Transport/AirQuickTransport.swift \
  iosApp/TransportTests/MockCore.swift iosApp/TransportTests/main.swift -o "$output/transport-tests"
"$output/transport-tests"
