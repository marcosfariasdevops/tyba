#!/bin/sh
# Translates a sentence on Android with the translation library of each ABI, on an emulator it makes. The PC's two run in Android's own Java
# (scripts/package/TranslationSmoke.java). The image of Android 11 runs ARM's programs through a translator, but takes ARM's libraries only
# into an app, so of those two the crate's own tests run. For .github/workflows/translation-library.yml, on a Linux runner with KVM, jq, Rust,
# the SDK in ANDROID_HOME and the NDK in ANDROID_NDK_HOME; it changes the runner's KVM rights.
# Usage: sh scripts/ci/translation-android.sh <folder of translation.sh android> <folder of translation.sh models>
set -eu
[ $# -eq 2 ] || { echo "usage: $0 <libraries> <models>" >&2; exit 2; }
libraries=$(cd "$1" && pwd)
models=$(cd "$2" && pwd)
cd "$(dirname "$0")/../.."
: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}" "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to the Android NDK}"
image='system-images;android-30;google_apis;x86_64'
sdk=$ANDROID_HOME/cmdline-tools/latest/bin
adb=$ANDROID_HOME/platform-tools/adb
work=$(mktemp -d)
emulator=
trap '[ -z "$emulator" ] || { "$adb" emu kill >/dev/null 2>&1 || kill "$emulator"; wait "$emulator"; } || true; rm -rf "$work"' EXIT

echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules >/dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
"$sdk/sdkmanager" "$image" emulator platform-tools < /dev/null >/dev/null
export ANDROID_AVD_HOME="$work/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | "$sdk/avdmanager" create avd -n translation -k "$image" >/dev/null
# why: the emulator refuses to start when the disk cannot hold the data partition, 6 GB unless told
echo 'disk.dataPartition.size=2G' >> "$ANDROID_AVD_HOME/translation.avd/config.ini"
"$ANDROID_HOME/emulator/emulator" -avd translation -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 3072 > "$work/emulator.log" 2>&1 &
emulator=$!
tries=0
until [ "$("$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
    tries=$((tries + 1))
    if [ "$tries" -gt 150 ] || ! kill -0 "$emulator" 2>/dev/null; then
        echo "the emulator did not start:" >&2
        tail -30 "$work/emulator.log" >&2
        exit 1
    fi
    sleep 2
done

javac --release 17 -d "$work/classes" scripts/package/TranslationSmoke.java
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -1)
find "$work/classes" -name '*.class' -exec "$tools/d8" --min-api 29 --output "$work/smoke.jar" {} +
device=/data/local/tmp/translation
"$adb" shell mkdir -p "$device"
"$adb" push "$work/smoke.jar" "$device/smoke.jar" >/dev/null
"$adb" push "$libraries" "$device/libraries" >/dev/null
"$adb" push "$models" "$device/models" >/dev/null
main=io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.TranslationSmoke
for java in 64 32; do
    case $java in 64) abi=x86_64 ;; *) abi=x86 ;; esac
    # why: the smoke test's own last line is what shows that it ran to its end
    "$adb" shell "CLASSPATH=$device/smoke.jar timeout 600 app_process$java -Djava.io.tmpdir=$device / $main $device/libraries/$abi $device/models" 2>&1 | tee "$work/said"
    grep -q ' works on ' "$work/said" || { echo "$abi: the library did not translate" >&2; "$adb" logcat -d -b crash | tail -30 >&2; exit 1; }
done

clang=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$clang/aarch64-linux-android29-clang"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$clang/armv7a-linux-androideabi29-clang"
for target in aarch64-linux-android armv7-linux-androideabi; do
    test=$(cd sharedLogic/translation && cargo test -q --release --locked --no-run --target "$target" --test translate --message-format=json | jq -r '.executable // empty')
    "$adb" push "$test" "$device/$target" >/dev/null
    # why: the translator hands the PC's processor flags to a program that reads them as ARM's, so TinyTranslate finds instructions the
    # translator lacks; f32 keeps it from them. The arm64 runners of Linux and macOS run those
    case $target in aarch64*) kernel=f32 ;; *) kernel= ;; esac
    "$adb" shell "cd $device && chmod 755 $target && TMPDIR=$device TINYTRANSLATE_KERNEL=$kernel TYBA_TRANSLATION_MODELS=$device/models timeout 900 ./$target --include-ignored"
done
