#!/bin/bash
# Prepare the pinned Nearby tree with app-only transport overlays.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CORE="$ROOT/AirQuickCore"
APP="$ROOT/scripts/nearby-app"
OUTPUT="$ROOT/.build/airquick-app"
TARGET="$OUTPUT/nearby-sdk-product"
STATE="$OUTPUT/nearby-app-overlays.sha256"
SAVED_FILES="$OUTPUT/nearby-app-tree.sha256"
SAVED_LINKS="$OUTPUT/nearby-app-tree-symlinks.tsv"
FILES="$CORE/vendor/google-nearby/source-files.sha256"
LINKS="$CORE/vendor/google-nearby/source-symlinks.tsv"
HOTSPOT='./internal/platform/implementation/apple/Mediums/Hotspot/GNCHotspotMedium.m'
WIFI='./internal/platform/implementation/apple/wifi_hotspot.mm'
BWU='./connections/implementation/mediums/wifi_hotspot/wifi_hotspot_bwu_handler.cc'
PEER_CHANNEL='./connections/implementation/endpoint_channel.h'
PEER_BASE_HEADER='./connections/implementation/base_endpoint_channel.h'
PEER_BASE_SOURCE='./connections/implementation/base_endpoint_channel.cc'
PEER_PCP='./connections/implementation/base_pcp_handler.cc'
DISCOVERY_PCP='./connections/implementation/p2p_cluster_pcp_handler.cc'
NW_FRAMEWORK='./internal/platform/implementation/apple/Mediums/WiFiCommon/GNCNWFramework.m'
PEER_GATE='./connections/implementation/aq_ble_peer_ready_gate.h'
L2CAP_BLE='./connections/implementation/mediums/ble.cc'
L2CAP_BRIDGE='./internal/platform/implementation/apple/ble_medium.mm'
L2CAP_MEDIUM_HEADER='./internal/platform/implementation/apple/Mediums/BLE/GNCBLEMedium.h'
L2CAP_MEDIUM='./internal/platform/implementation/apple/Mediums/BLE/GNCBLEMedium.m'
PAYLOAD_MANAGER='./connections/implementation/payload_manager.cc'
BWU_MANAGER='./connections/implementation/bwu_manager.cc'
PLATFORM='./internal/platform/implementation/apple/platform.mm'
AWARE='./internal/platform/implementation/apple/wifi_aware.mm'
AWARE_SWIFT='./internal/platform/implementation/apple/Mediums/Aware/WiFiAwareMedium.swift'
GRANT='./connections/implementation/aq_ingress_policy.h'
CONTROLLER='./connections/implementation/offline_service_controller.cc'
NW_PARAMS='./internal/platform/implementation/apple/Mediums/WiFiCommon/GNCNWParameters.m'
WAIT_DISCOVERER='./connections/swift/NearbyConnections/Sources/Discoverer.swift'
PACKAGE='./Package.swift'
TRACKER='./connections/implementation/mediums/ble/discovered_peripheral_tracker'
OLD_OVERLAYS=("$HOTSPOT" "$WIFI" "$BWU" "$PEER_CHANNEL" "$PEER_BASE_HEADER" "$PEER_BASE_SOURCE" "$PEER_PCP" "$PEER_GATE" "$L2CAP_BLE" "$L2CAP_BRIDGE" "$L2CAP_MEDIUM_HEADER" "$L2CAP_MEDIUM")
OVERLAYS=("${OLD_OVERLAYS[@]}" "$NW_PARAMS" "$WAIT_DISCOVERER" "$PACKAGE" "$TRACKER.cc" "$TRACKER.h" "$PAYLOAD_MANAGER" "$DISCOVERY_PCP" "$NW_FRAMEWORK" "$PLATFORM" "$AWARE" "$AWARE_SWIFT" "$BWU_MANAGER" "$GRANT" "$CONTROLLER")
LEGACY_HOTSPOT=440c6a388a8a579f9f6218a42439972aee5cc5fff7c06f77e810f9aa8608d601
XCODE_USER_SCHEME='^\./\.swiftpm/xcode/xcuserdata/[^/]+\.xcuserdatad/xcschemes/xcschememanagement\.plist$'
MODE="${1:---auto}"
case "$MODE" in --auto|--offline|--online) ;; *) echo 'Usage: prepare-nearby-app.sh [--auto|--offline|--online]' >&2; exit 2;; esac
[[ $# -le 1 ]] || { echo 'Too many arguments' >&2; exit 2; }
[[ "$(shasum -a 256 "$FILES" | awk '{print $1}')" == 21353e5330dd4b905919e40296a4eb64c9a7b234dffce683c8ab8c8f0774c0a0 ]]
[[ "$(shasum -a 256 "$LINKS" | awk '{print $1}')" == 3ead27cda666a395fafcd05f7b070ab3347f092a2a74d7a5e0adc14efc3c34be ]]
mkdir -p "$OUTPUT"
LOCK="$OUTPUT/.nearby-app.lock"
mkdir "$LOCK" || { echo 'Nearby app preparation already running or lock left by interruption' >&2; exit 1; }
TMP="$(mktemp -d "$OUTPUT/.nearby-app.XXXXXX")" || { rmdir "$LOCK"; exit 1; }
UPDATING=0
CREATED_NEW=0
HAD_STATE=0
STALE=0
cleanup() {
  if [[ "$UPDATING" == 1 && -d "$TMP/old" ]]; then
    [[ ! -e "$TARGET" && ! -L "$TARGET" ]] || rm -rf -- "$TARGET"
    mv "$TMP/old" "$TARGET" || echo "Could not restore old SDK from $TMP/old" >&2
  elif [[ "$UPDATING" == 1 && "$CREATED_NEW" == 1 ]]; then
    rm -rf -- "$TARGET"
  fi
  if [[ "$UPDATING" == 1 ]]; then
    if [[ "$HAD_STATE" == 1 ]]; then cp "$TMP/old-state" "$STATE" || echo "Could not restore overlay state from $TMP/old-state" >&2
    else rm -f -- "$STATE"; fi
  fi
  [[ ! -d "$TMP/old" ]] && rm -rf -- "$TMP"
  rmdir "$LOCK" 2>/dev/null || true
}
trap cleanup EXIT
trap 'exit 1' HUP INT TERM

printf '%s\n' "${OVERLAYS[@]}" | LC_ALL=C sort -u > "$TMP/overlay.paths"
manifest() {
  local hashes="$1" dest="$2"
  awk -v discovery="$DISCOVERY_PCP" -v bonjour="$NW_FRAMEWORK" \
      -v platform="$PLATFORM" -v aware="$AWARE" -v subscriber="$AWARE_SWIFT" -v grant="$GRANT" -v controller="$CONTROLLER" \
      -v a="$HOTSPOT" -v b="$WIFI" -v c="$BWU" -v p="$PEER_PCP" -v m="$BWU_MANAGER" -v n="$NW_PARAMS" -v d="$WAIT_DISCOVERER" -v q="$PACKAGE" -v t="$TRACKER.cc" -v h="$TRACKER.h" -v f="$PAYLOAD_MANAGER" -v added="$PEER_GATE" '
    FILENAME==ARGV[1] { if (allowed[$0]++) bad=1; total++; next }
    FILENAME==ARGV[2] {
      if (length($1)!=64 || $1 ~ /[^0-9a-f]/ || NF!=2 || !($2 in allowed) || seen[$2]++) bad=1
      hash[$2]=$1; count++; next
    }
    { path=substr($0,67); if (path==added) bad=1; if (path in hash) { print hash[path] "  " path; found[path]++ } else print }
    END {
      if (bad) exit 1
      # Older app builds tracked only a subset of the current overlays.
      if (count != total) {
        if ((platform in hash) || (aware in hash) || (subscriber in hash) || (grant in hash) || (controller in hash)) exit 1
        if ((discovery in hash) || (bonjour in hash)) {
          if (count!=20 || !(discovery in hash) || !(bonjour in hash) || !(f in hash)) exit 1
          count-=2
        }
        if (f in hash) {
          if (count!=18 || !(t in hash) || !(h in hash)) exit 1
          count--
        }
        if ((t in hash) || (h in hash)) {
          if (count!=17 || !(t in hash) || !(h in hash)) exit 1
          count-=2
        }
        if (!((count==3 && (a in hash) && (b in hash) && (c in hash)) || (count==12 && (a in hash) && (b in hash) && (c in hash) && (added in hash) && !(m in hash) && !(n in hash) && !(d in hash) && !(q in hash)) || (count==4 && (a in hash) && (p in hash) && (m in hash) && (n in hash)) || (count==13 && (a in hash) && (b in hash) && (c in hash) && (added in hash) && (n in hash) && !(m in hash) && !(d in hash) && !(q in hash)) || (count==14 && (a in hash) && (added in hash) && (n in hash) && (d in hash) && !(m in hash) && !(q in hash)) || (count==15 && (a in hash) && (added in hash) && (n in hash) && (d in hash) && (q in hash) && !(m in hash)))) exit 1
      }
      for (path in hash) if (path!=added && found[path]!=1) exit 1
      if (added in hash) print hash[added] "  " added
    }
  ' "$TMP/overlay.paths" "$hashes" "$FILES" > "$dest"
}
verify_tree() {
  local tree="$1" manifest="$2" links="${3:-$LINKS}"
  (cd "$tree" && shasum -a 256 -c "$manifest" > "$TMP/checked.log") || { echo "Nearby app source verification failed: $tree" >&2; return 1; }
  (cd "$tree" && find -E . -type f ! -name .DS_Store ! -regex "$XCODE_USER_SCHEME" -print0 | LC_ALL=C sort -z | tr '\0' '\n') > "$TMP/files.actual"
  sed 's/^................................................................  //' "$manifest" | LC_ALL=C sort > "$TMP/files.expected"
  cmp -s "$TMP/files.expected" "$TMP/files.actual" || { echo "Unexpected or missing Nearby app files: $tree" >&2; return 1; }
  (cd "$tree" && find . -type l -print0 | LC_ALL=C sort -z | while IFS= read -r -d '' f; do printf '%s\t%s\n' "$f" "$(readlink "$f")"; done) > "$TMP/links.actual"
  cmp -s "$links" "$TMP/links.actual" || { echo "Nearby app symlink mismatch: $tree" >&2; return 1; }
}
if [[ -e "$TARGET" || -L "$TARGET" ]]; then
  [[ -d "$TARGET" && ! -L "$TARGET" ]] || { echo "Unexpected Nearby app target: $TARGET" >&2; exit 1; }
  if [[ -e "$STATE" || -L "$STATE" ]]; then
    [[ -f "$STATE" && ! -L "$STATE" ]] || { echo 'Unexpected overlay state' >&2; exit 1; }
    cp "$STATE" "$TMP/previous.sha256"
    cp "$STATE" "$TMP/old-state"
    HAD_STATE=1
  else
    # One-time migration of the known, unmodified BLE/LAN-only app build.
    printf '%s  %s\n' "$LEGACY_HOTSPOT" "$HOTSPOT" > "$TMP/previous.sha256"
    awk -v a="$WIFI" -v b="$BWU" 'substr($0,67)==a || substr($0,67)==b {print}' "$FILES" >> "$TMP/previous.sha256"
  fi
  if ! { manifest "$TMP/previous.sha256" "$TMP/previous.manifest" && verify_tree "$TARGET" "$TMP/previous.manifest" 2> "$TMP/verify.err"; }; then
    if [[ -f "$SAVED_FILES" && -f "$SAVED_LINKS" ]] && verify_tree "$TARGET" "$SAVED_FILES" "$SAVED_LINKS" 2> "$TMP/verify-stamp.err"; then
      STALE=1
      printf 'Pinned Nearby app source changed; rebuilding: %s\n' "$TARGET"
    else
      [[ ! -f "$TMP/verify.err" ]] || cat "$TMP/verify.err" >&2
      printf 'Remove it to rebuild: %s %s\n' "$TARGET" "$STATE" >&2
      exit 1
    fi
  fi
elif [[ -e "$STATE" || -L "$STATE" ]]; then
  echo 'Overlay state exists without its SDK tree; resolve the interrupted preparation first' >&2; exit 1
fi
# Run the pinned verifier/patch pipeline in an isolated temporary root.
mkdir -p "$TMP/root/scripts"
cp "$CORE/scripts/prepare-nearby-sdk.sh" "$TMP/root/scripts/"
ln -s "$CORE/vendor" "$TMP/root/vendor"
AQ_NEARBY_SOURCE="${AQ_NEARBY_SOURCE:-$CORE/.build/nearby-p2p-prototype/nearby}" \
  bash "$TMP/root/scripts/prepare-nearby-sdk.sh" "$MODE"
TREE="$TMP/root/.build/nearby-sdk-product"
cp "$APP/GNCHotspotMedium.m" "$TREE/$HOTSPOT"
(cd "$TREE" && patch -s -p1 < "$APP/peer-recovered.patch")
(cd "$TREE" && patch -s -p1 < "$APP/ble-peripheral-lifecycle.patch")
(cd "$TREE" && patch -s -F 0 -p1 < "$APP/discovery-diagnostics.patch")
(cd "$TREE" && patch -s -p1 < "$APP/parallel-ble-discovery.patch")
(cd "$TREE" && patch -s -F 0 -p1 < "$APP/wait-for-file-wifi.patch")
cp "$APP/aq_ble_peer_ready_gate.h" "$TREE/$PEER_GATE"
python3 "$APP/redact-hotspot.py" "$TREE"
python3 "$APP/patch-ble-discovery.py" "$TREE"
python3 "$APP/patch-lan-cache-wait.py" "$TREE"
python3 "$APP/patch-network.py" "$TREE"
(cd "$TREE" && patch -s -F 0 -p1 < "$APP/wifi-aware.patch")
python3 "$APP/patch-aware.py" "$TREE"
python3 "$APP/patch-package.py" "$TREE"
if [[ -d "$TARGET" ]]; then
  # Preserve only Xcode's user scheme metadata; other .swiftpm files fail verification.
  while IFS= read -r -d '' file; do
    mkdir -p "$TREE/$(dirname "$file")"
    cp -p "$TARGET/$file" "$TREE/$file"
    echo 'Preserved Xcode user scheme metadata'
  done < <(cd "$TARGET" && find -E . -type f -regex "$XCODE_USER_SCHEME" -print0)
  # Finder metadata is not source; retain it rather than silently discarding it.
  while IFS= read -r -d '' file; do
    [[ -d "$TREE/$(dirname "$file")" ]] || { echo "Unexpected metadata directory: $file" >&2; exit 1; }
    cp -p "$TARGET/$file" "$TREE/$file"
    printf 'Preserved Finder metadata: %s\n' "$file"
  done < <(cd "$TARGET" && find . -type f -name .DS_Store -print0)
fi
(cd "$TREE" && shasum -a 256 "${OVERLAYS[@]}") > "$TMP/current.sha256"
manifest "$TMP/current.sha256" "$TMP/current.manifest"
verify_tree "$TREE" "$TMP/current.manifest"
if [[ -d "$TARGET" ]] && [[ "$STALE" == 0 ]] && cmp -s "$TMP/previous.sha256" "$TMP/current.sha256"; then
  cp "$TMP/current.manifest" "$SAVED_FILES"
  cp "$LINKS" "$SAVED_LINKS"
  echo "Verified pinned Nearby app source: $TARGET"
  exit 0
fi
# Do not replace a modified tree, and roll back ordinary failures after rename.
UPDATING=1
if [[ -d "$TARGET" ]]; then mv "$TARGET" "$TMP/old"; fi
mv "$TREE" "$TARGET"
CREATED_NEW=1
cp "$TMP/current.sha256" "$TMP/new-state"
mv -f "$TMP/new-state" "$STATE"
UPDATING=0
cp "$TMP/current.manifest" "$SAVED_FILES"
cp "$LINKS" "$SAVED_LINKS"
rm -rf -- "$TMP/old"
echo "Prepared pinned Nearby app source: $TARGET"
