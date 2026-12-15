#!/bin/bash
# Package a device Release build, without provisioning profiles or signing keys.
set -euo pipefail
cd "$(dirname "$0")/.."
app=${1:?Usage: package-ipa.sh PATH_TO_AirQuickApp.app OUTPUT_DIR}
out=${2:?Missing output directory}
version=$(plutil -extract CFBundleShortVersionString raw iosApp/AirQuickApp/Info.plist)
build=$(plutil -extract CFBundleVersion raw iosApp/AirQuickApp/Info.plist)
for bundle in "$app" "$app"/PlugIns/{AirQuickShareExtension,AirQuickControls,AirQuickSafari}.appex; do
  info="$bundle/Info.plist"
  binary="$bundle/$(plutil -extract CFBundleExecutable raw "$info")"
  [[ $(plutil -extract CFBundleShortVersionString raw "$info") == "$version" &&
     $(plutil -extract CFBundleVersion raw "$info") == "$build" &&
     $(plutil -extract DTPlatformName raw "$info") == iphoneos &&
     ! -e "$bundle/embedded.mobileprovision" && ! -e "$bundle/_CodeSignature" ]] || {
    echo "Expected an unsigned iOS bundle at $version ($build): $bundle" >&2
    exit 1
  }
  xcrun lipo -verify_arch arm64 "$binary"
done

stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT
mkdir -p "$out" "$stage/Payload"
ditto "$app" "$stage/Payload/AirQuickApp.app"
ipa="AirQuickApp-$version-unsigned.ipa"
ditto -c -k --norsrc --keepParent "$stage/Payload" "$out/$ipa"
(cd "$out" && unzip -tq "$ipa" && shasum -a 256 "$ipa" > "$ipa.sha256")
echo "IPA: $out/$ipa"
