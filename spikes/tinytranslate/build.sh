#!/bin/sh
# Builds the unsigned .ipa of the TinyTranslate timing app; needs macOS with Xcode and rustup.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
commit=7a5531ca12c0712394664dd7dc9f94d888c9a6c5
work=$here/build
rm -rf "$work" "$here/dist"
mkdir -p "$work/Payload/TinyTranslateTest.app" "$here/dist"
app=$work/Payload/TinyTranslateTest.app

git clone -q --filter=blob:none --no-checkout https://github.com/dkaraush/tinytranslate "$work/src"
git -C "$work/src" checkout -q "$commit"
rustup target add aarch64-apple-ios
(cd "$work/src" && IPHONEOS_DEPLOYMENT_TARGET=17.0 cargo build --release --locked --features c-api --target aarch64-apple-ios)

for pack in core en en_in ja ja_in pt pt_out; do
  gunzip -c "$work/src/models/$pack.ttpack.gz" > "$app/$pack.ttpack"
done
cp "$work/src/LICENSE" "$app/TinyTranslate-LICENSE.txt"
cp "$here/Info.plist" "$app/"

xcrun --sdk iphoneos swiftc -O -parse-as-library -target arm64-apple-ios17.0 \
  -import-objc-header "$work/src/include/tinytranslate.h" \
  "$here/App.swift" "$work/src/target/aarch64-apple-ios/release/libtinytranslate.a" \
  -o "$app/TinyTranslateTest"

(cd "$work" && zip -qry "$here/dist/tinytranslate-test.ipa" Payload)
ls -l "$here/dist/tinytranslate-test.ipa"
