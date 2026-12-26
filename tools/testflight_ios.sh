#!/bin/sh
# Builds the iOS app (spicychat-ios) for the App Store and, with --upload, sends it to App Store Connect for TestFlight.
# See manual/developer/ios-app.md. Needs Xcode, signed in to the Apple ID of the team, XcodeGen and npm.
#
#   tools/testflight_ios.sh                     archive and export a signed .ipa: nothing is uploaded
#   tools/testflight_ios.sh --upload            the same, then the upload; CURRENT_PROJECT_VERSION of project.yml is set to the build
#   tools/testflight_ios.sh --no-build ...      export (or upload) the archive that is already there
#   tools/testflight_ios.sh --build-number N    this build number instead of the next one
#
# The version is MARKETING_VERSION of project.yml. The build number is the date and a counter, YYYYMMDDnn: App Store Connect refuses one it has.
#
# From the environment:
#   SPICYCHAT_IOS_TEAM     the signing team id; default: the only team of Xcode's accounts
#   SPICYCHAT_IOS_OUT      where the archive and the .ipa go; default spicychat-ios/build/testflight
set -e
root="$(cd "$(dirname "$0")/.." && pwd)"
spec="$root/spicychat-ios/project.yml"
out="${SPICYCHAT_IOS_OUT:-$root/spicychat-ios/build/testflight}"
archive="$out/SpicyChat.xcarchive"
build=1
upload=0
number=""
while [ $# -gt 0 ]; do
    case "$1" in
        --no-build) build=0 ;;
        --upload) upload=1 ;;
        --build-number) shift; number="$1" ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
    shift
done
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

setting() {
    sed -n "s/^ *$1: *\"\([^\"]*\)\".*/\1/p" "$spec" | head -1
}

team="$SPICYCHAT_IOS_TEAM"
if [ -z "$team" ]; then
    defaults export com.apple.dt.Xcode - 2>/dev/null >"$tmp/xcode.plist" || true
    /usr/bin/python3 -I - "$tmp/xcode.plist" >"$tmp/teams" <<'PY' || true
import plistlib, sys
accounts = plistlib.load(open(sys.argv[1], "rb")).get("IDEProvisioningTeamByIdentifier", {})
for team in sorted({t["teamID"] for account in accounts.values() for t in account if t.get("teamID")}):
    print(team)
PY
    case "$(wc -l <"$tmp/teams" | tr -d ' ')" in
        1) team="$(cat "$tmp/teams")" ;;
        0) echo "no signing team: sign in to the Apple ID of the team in Xcode, Settings, Accounts (or set SPICYCHAT_IOS_TEAM)" >&2; exit 1 ;;
        *) echo "several teams, set SPICYCHAT_IOS_TEAM to one of:" >&2; cat "$tmp/teams" >&2; exit 1 ;;
    esac
fi

if [ $build = 1 ]; then
    version="$(setting MARKETING_VERSION)"
    if [ -z "$number" ]; then
        last="$(setting CURRENT_PROJECT_VERSION)"
        number="$(date +%Y%m%d)01"
        if [ "${last:-0}" -ge "$number" ]; then
            number=$((last + 1))
        fi
    fi
    echo "SpicyChat $version ($number), team $team"
    # the page that draws her body
    cd "$root/joi-core/renderer"
    npm install --prefer-offline --no-audit --no-fund --silent
    npm run --silent build >/dev/null
    rsync -a --delete dist/ "$root/spicychat-ios/App/Renderer/"
    cd "$root/spicychat-ios"
    xcodegen generate --quiet --spec project.yml
    rm -rf "$archive"
    xcodebuild -quiet -project SpicyChat.xcodeproj -scheme SpicyChat -configuration Release -destination 'generic/platform=iOS' \
        -derivedDataPath "$out/DerivedData" -archivePath "$archive" -allowProvisioningUpdates \
        DEVELOPMENT_TEAM="$team" MARKETING_VERSION="$version" CURRENT_PROJECT_VERSION="$number" archive
fi
[ -d "$archive" ] || { echo "no $archive: build first (without --no-build)" >&2; exit 1; }
number="$(/usr/libexec/PlistBuddy -c 'Print :ApplicationProperties:CFBundleVersion' "$archive/Info.plist")"
version="$(/usr/libexec/PlistBuddy -c 'Print :ApplicationProperties:CFBundleShortVersionString' "$archive/Info.plist")"

# signed with the certificate Apple keeps for the team, so none has to be in the keychain
destination=export
[ $upload = 0 ] || destination=upload
cat >"$tmp/ExportOptions.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key><string>app-store-connect</string>
  <key>destination</key><string>$destination</string>
  <key>signingStyle</key><string>automatic</string>
  <key>teamID</key><string>$team</string>
  <key>manageAppVersionAndBuildNumber</key><false/>
  <key>uploadSymbols</key><true/>
</dict>
</plist>
PLIST
rm -rf "$out/export"
xcodebuild -quiet -exportArchive -archivePath "$archive" -exportOptionsPlist "$tmp/ExportOptions.plist" -exportPath "$out/export" -allowProvisioningUpdates

if [ $upload = 1 ]; then
    /usr/bin/python3 -I - "$spec" "$number" <<'PY'
import re, sys
text = open(sys.argv[1]).read()
open(sys.argv[1], "w").write(re.sub(r'(CURRENT_PROJECT_VERSION: )"[^"]*"', r'\g<1>"%s"' % sys.argv[2], text, count=1))
PY
    echo "Uploaded SpicyChat $version ($number). After some minutes it is in TestFlight. Commit project.yml: it has the build number now."
else
    echo "$out/export/SpicyChat.ipa is SpicyChat $version ($number), not uploaded. --no-build --upload sends it."
fi
