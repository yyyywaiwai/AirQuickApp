#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || printf %s "/Applications/Android Studio.app/Contents/jbr/Contents/Home")}"
./scripts/generate-project.sh
packages="$PWD/.build/airquick-app/SourcePackages"
xcodebuild -project iosApp/AirQuickApp.xcodeproj -scheme AirQuickApp \
  -clonedSourcePackagesDirPath "$packages" -onlyUsePackageVersionsFromResolvedFile -resolvePackageDependencies
./AirQuickCore/scripts/verify-swiftpm-lock.sh "$packages"
destination="${DESTINATION:-generic/platform=iOS Simulator}"
if [ "$destination" = 'generic/platform=iOS Simulator' ]; then
  set -- CODE_SIGNING_ALLOWED=NO "$@"
fi
xcodebuild -project iosApp/AirQuickApp.xcodeproj -scheme AirQuickApp -configuration "${AQ_CONFIGURATION:-Debug}" \
  -clonedSourcePackagesDirPath "$packages" -disableAutomaticPackageResolution -onlyUsePackageVersionsFromResolvedFile \
  -destination "$destination" \
  build "$@"
