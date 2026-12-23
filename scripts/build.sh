#!/bin/bash
# Build và đóng gói dist/KryTrans.app. --install: chép vào ~/Applications rồi mở. --team: bản chạy cả Intel và Apple Silicon, đóng thành .dmg.
set -euo pipefail
cd "$(dirname "$0")/.."
BIN=.build/release/KryTrans
swift build -c release
if [[ "${1:-}" == "--team" ]]; then
  for T in arm64 x86_64; do swift build -c release --triple $T-apple-macosx15.0 --scratch-path .build/$T; done
  BIN=.build/KryTrans-universal
  lipo -create .build/arm64/release/KryTrans .build/x86_64/release/KryTrans -output $BIN
fi
A="dist/KryTrans.app"; rm -rf "$A"; mkdir -p "$A/Contents/MacOS" "$A/Contents/Resources"
cp $BIN "$A/Contents/MacOS/KryTrans"
cat > "$A/Contents/Info.plist" <<'P'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleIdentifier</key><string>pm.dang.krytrans</string>
<key>CFBundleName</key><string>KryTrans</string>
<key>CFBundleDisplayName</key><string>KryTrans</string>
<key>CFBundleExecutable</key><string>KryTrans</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>0.2.1</string>
<key>CFBundleVersion</key><string>5</string>
<key>LSMinimumSystemVersion</key><string>15.0</string>
<key>LSUIElement</key><true/>
<key>CFBundleIconFile</key><string>AppIcon</string>
</dict></plist>
P
cp assets/AppIcon.icns assets/mesh-dark.jpg "$A/Contents/Resources/"
KC="$HOME/Library/Keychains/quicktranslate-signing.keychain-db"
if [ -e "$KC" ]; then
  security unlock-keychain -p "$(security find-generic-password -a quicktranslate -s quicktranslate-signing -w)" "$KC"
  ID=$(security find-identity -p codesigning "$KC" | awk '/Quick Translate/{print $2; exit}')
  codesign --force --sign "$ID" --keychain "$KC" --timestamp=none "$A"
else
  echo "Chưa có chứng chỉ ký, dùng chữ ký tạm (chạy scripts/make-signing-cert.sh)."
  codesign --force --sign - "$A"
fi
codesign --verify --strict "$A"
if [[ "${1:-}" == "--install" ]]; then
  mkdir -p ~/Applications
  pkill -x KryTrans || true
  rm -rf ~/Applications/"KryTrans.app"; cp -R "$A" ~/Applications/
  open ~/Applications/"KryTrans.app"
fi
if [[ "${1:-}" == "--team" ]]; then
  V=$(defaults read "$PWD/$A/Contents/Info" CFBundleShortVersionString); D="dist/KryTrans-$V.dmg"
  R=$(mktemp -d); cp -R "$A" docs/HUONG-DAN-TEAM.txt "$R/"; ln -s /Applications "$R/Applications"
  rm -f "$D"; hdiutil create -quiet -volname "KryTrans $V" -srcfolder "$R" -format UDZO "$D"; rm -rf "$R"
  echo "$D"
fi
