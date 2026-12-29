#!/bin/sh
# Translates a sentence with the translation library of each Android ABI in Android's own Java, on an emulator it makes. The image of
# Android 11 runs all four: x86_64 and x86 as they are, and the two of ARM through its translator. For .github/workflows/translation-library.yml,
# on a Linux runner with KVM and the Android SDK in ANDROID_HOME; it changes the runner's KVM rights.
# Usage: sh scripts/ci/translation-android.sh <folder of translation.sh android> <folder of translation.sh models>
set -eu
[ $# -eq 2 ] || { echo "usage: $0 <libraries> <models>" >&2; exit 2; }
libraries=$(cd "$1" && pwd)
models=$(cd "$2" && pwd)
cd "$(dirname "$0")/../.."
: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
image='system-images;android-30;google_apis;x86_64'
sdk=$ANDROID_HOME/cmdline-tools/latest/bin
adb=$ANDROID_HOME/platform-tools/adb
work=$(mktemp -d)
emulator=
trap '[ -z "$emulator" ] || kill "$emulator" 2>/dev/null || true; rm -rf "$work"' EXIT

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
for abi in x86_64 x86; do
    case $abi in *64*) java=app_process64 ;; *) java=app_process32 ;; esac
    # why: adb gives the exit status of the last command, and the smoke test's own line is what shows that it ran
    "$adb" shell "CLASSPATH=$device/smoke.jar timeout 600 $java -Djava.io.tmpdir=$device / $main $device/libraries/$abi $device/models" 2>&1 | tee "$work/said"
    grep -q ' works on ' "$work/said" || { echo "$abi: the library did not translate" >&2; exit 1; }
done

set +e
"$adb" shell 'getprop | grep -i -E "bridge|abilist"; ls /system/bin | grep -i -E "ndk_trans|arm|houdini"; mount | grep binfmt; ls /proc/sys/fs/binfmt_misc'
bin=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=$bin/aarch64-linux-android29-clang CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER=$bin/armv7a-linux-androideabi29-clang
cd sharedLogic/translation
rustup target add aarch64-linux-android armv7-linux-androideabi
for t in aarch64-linux-android armv7-linux-androideabi; do
    f=$(cargo test --release --locked --no-run --target $t --test translate --message-format=json | jq -r 'select(.executable) | .executable' | tail -1); echo "$f"
    "$adb" push "$f" "$device/$t"; "$adb" shell "cd $device && chmod 755 $t && time TMPDIR=$device TYBA_TRANSLATION_MODELS=$device/models timeout 900 ./$t --include-ignored"; echo "exit $?"
done
"$adb" logcat -d | grep -iE 'DEBUG|tybatrans|nativebridge|ndk_transl' | tail -60
