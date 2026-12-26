#!/bin/sh
# Builds the iOS app (spicychat-ios). See manual/developer/ios-app.md. Needs Xcode, XcodeGen and npm.
#
#   tools/build_ios.sh                 for the Simulator; prints the path of the .app
#   tools/build_ios.sh --device        for a phone, signed, installed and started on it
#   tools/build_ios.sh --skip-page     without building the page that draws her body again
#
# From the environment:
#   SPICYCHAT_IOS_TEAM     the signing team id (--device)
#   SPICYCHAT_IOS_DEVICE   the phone, by UDID or name (--device)
#   SPICYCHAT_IOS_BUILD    where the build goes; default spicychat-ios/build
set -e
root="$(cd "$(dirname "$0")/.." && pwd)"
device=0
page=1
while [ $# -gt 0 ]; do
    case "$1" in
        --device) device=1 ;;
        --skip-page) page=0 ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
    shift
done
build="${SPICYCHAT_IOS_BUILD:-$root/spicychat-ios/build}"

if [ $page = 1 ] || [ ! -f "$root/spicychat-ios/App/Renderer/index.html" ]; then
    cd "$root/joi-core/renderer"
    npm install --prefer-offline --no-audit --no-fund --silent
    npm run --silent build >/dev/null
    rsync -a --delete dist/ "$root/spicychat-ios/App/Renderer/"
fi

cd "$root/spicychat-ios"
xcodegen generate --quiet --spec project.yml

if [ $device = 0 ]; then
    xcodebuild -quiet -project SpicyChat.xcodeproj -scheme SpicyChat -configuration Debug -destination 'generic/platform=iOS Simulator' \
        -derivedDataPath "$build" ARCHS=arm64 build
    echo "$build/Build/Products/Debug-iphonesimulator/SpicyChat.app"
    exit 0
fi

: "${SPICYCHAT_IOS_TEAM:?set it to the id of your signing team}"
: "${SPICYCHAT_IOS_DEVICE:?set it to the UDID or the name of the phone (xcrun devicectl list devices)}"
xcodebuild -quiet -project SpicyChat.xcodeproj -scheme SpicyChat -configuration Debug -destination 'generic/platform=iOS' \
    -derivedDataPath "$build" -allowProvisioningUpdates DEVELOPMENT_TEAM="$SPICYCHAT_IOS_TEAM" build
app="$build/Build/Products/Debug-iphoneos/SpicyChat.app"
xcrun devicectl device install app --device "$SPICYCHAT_IOS_DEVICE" "$app"
xcrun devicectl device process launch --device "$SPICYCHAT_IOS_DEVICE" io.github.enerccio.spicychat
