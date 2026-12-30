#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 || ! $1 =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
    printf 'Usage: %s vMAJOR.MINOR.PATCH OUTPUT.dmg\n' "$0" >&2
    exit 2
fi

version=${1#v}
output_dir=$(cd "$(dirname "$2")" && pwd)
output="$output_dir/$(basename "$2")"
macos_root=$(cd "$(dirname "$0")" && pwd)
build=$(mktemp -d "${TMPDIR:-/tmp}/plume-mac.XXXXXXXX")
mount="$build/mounted"
mounted=

cleanup() {
    if [[ -n "$mounted" ]]; then
        hdiutil detach "$mount" -quiet || return
    fi
    rm -rf -- "$build"
}
trap cleanup EXIT

cd "$macos_root"
swift test
swift build -c release --arch arm64 --arch x86_64

bin_path=$(swift build -c release --arch arm64 --arch x86_64 --show-bin-path)/Plume
if [[ ! -x "$bin_path" ]]; then
    printf 'Expected universal binary at %s\n' "$bin_path" >&2
    exit 1
fi

app_dir="$build/image/Plume.app"
mkdir -p "$app_dir/Contents/MacOS" "$app_dir/Contents/Resources" "$mount"
cp "$bin_path" "$app_dir/Contents/MacOS/Plume"
chmod +x "$app_dir/Contents/MacOS/Plume"
cp "$macos_root/Resources/AppIcon.icns" "$app_dir/Contents/Resources/AppIcon.icns"
cp "$macos_root/Resources/plume_logo.png" "$app_dir/Contents/Resources/plume_logo.png"

cat > "$app_dir/Contents/Info.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleDevelopmentRegion</key>
    <string>en</string>
    <key>CFBundleExecutable</key>
    <string>Plume</string>
    <key>CFBundleIconFile</key>
    <string>AppIcon</string>
    <key>CFBundleIdentifier</key>
    <string>com.xmediasaver.plume</string>
    <key>CFBundleInfoDictionaryVersion</key>
    <string>6.0</string>
    <key>CFBundleName</key>
    <string>Plume</string>
    <key>CFBundleDisplayName</key>
    <string>Plume</string>
    <key>CFBundlePackageType</key>
    <string>APPL</string>
    <key>CFBundleShortVersionString</key>
    <string>${version}</string>
    <key>CFBundleVersion</key>
    <string>${version}</string>
    <key>LSMinimumSystemVersion</key>
    <string>13.0</string>
    <key>LSUIElement</key>
    <true/>
    <key>NSHighResolutionCapable</key>
    <true/>
    <key>NSPrincipalClass</key>
    <string>NSApplication</string>
</dict>
</plist>
EOF

codesign --force --deep --sign - "$app_dir"
ln -s /Applications "$build/image/Applications"

hdiutil create -quiet -format UDZO -volname 'Plume' -srcfolder "$build/image" "$build/Plume.dmg"
hdiutil verify -quiet "$build/Plume.dmg"
hdiutil attach -quiet -nobrowse -readonly -mountpoint "$mount" "$build/Plume.dmg"
mounted=yes

mounted_app="$mount/Plume.app"
codesign --verify --deep --strict "$mounted_app"
signature=$(codesign -dv "$mounted_app" 2>&1)
grep -Fxq 'Signature=adhoc' <<< "$signature"
test "$(plutil -extract CFBundleShortVersionString raw "$mounted_app/Contents/Info.plist")" = "$version"
architectures=" $(lipo -archs "$mounted_app/Contents/MacOS/Plume") "
[[ "$architectures" == *" arm64 "* && "$architectures" == *" x86_64 "* ]]

hdiutil detach "$mount" -quiet
mounted=
mv -- "$build/Plume.dmg" "$output"
printf 'Built and verified universal macOS DMG: %s\n' "$output"
