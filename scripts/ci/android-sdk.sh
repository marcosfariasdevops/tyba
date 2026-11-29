#!/bin/sh
set -eu
sdk=${ANDROID_HOME:?set ANDROID_HOME to where the SDK lives}
tools=commandlinetools-linux-15859902_latest.zip
# why: the SDK tools run with the job's rights, so the download must be the exact file that was reviewed
tools_sha256=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583
if [ ! -d "$sdk/platforms/android-37.0" ]; then
  if ! command -v unzip >/dev/null || ! command -v curl >/dev/null; then
    apt-get update -qq && apt-get install -y -qq unzip curl >/dev/null
  fi
  rm -rf /tmp/ct "$sdk/cmdline-tools/latest"
  mkdir -p "$sdk/cmdline-tools"
  curl -fsSL --retry 3 --retry-all-errors --connect-timeout 20 --speed-limit 1024 --speed-time 60 -o /tmp/ct.zip "https://dl.google.com/android/repository/$tools"
  echo "$tools_sha256  /tmp/ct.zip" | sha256sum -c -
  unzip -q /tmp/ct.zip -d /tmp/ct
  mv /tmp/ct/cmdline-tools "$sdk/cmdline-tools/latest"
  # why: yes dies of SIGPIPE once sdkmanager stops reading, which set -e would treat as a failure
  (yes || true) | "$sdk/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null
  "$sdk/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-37.0" "build-tools;36.0.0" >/dev/null
fi
echo "sdk.dir=$sdk" > local.properties
