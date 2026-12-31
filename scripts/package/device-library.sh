#!/bin/sh
# Builds a library that works on the device alone, for one target, from source: a project at its pinned commit behind the app's own calls.
#   translation   TinyTranslate, behind core/sharedLogic/translation (docs/translation.md)
#   speech        TinyASR, behind core/sharedLogic/speech (docs/speech-recognition.md)
#   device        both in one, for iOS (core/sharedLogic/device-libraries)
# Gradle runs it for the desktop package and the APK, and an Xcode build phase for the iOS app. Needs git, cargo (https://rustup.rs, which also
# installs the compiler version and the targets the crate names) and, for Android, the NDK in ANDROID_NDK_HOME or in the SDK's ndk folder.
# Usage: sh scripts/package/device-library.sh <library> desktop <out dir>    libtyba<library>.so, .dylib or tyba<library>.dll of this machine
#        ... <library> android <out dir>                    <abi>/libtyba<library>.so for the four ABIs
#        ... device iphoneos|iphonesimulator <out dir>      libtybadevice.a and the headers of both
#        ... <library> check <folder> [<models>]            loads the desktop library somewhere in the folder into Java, and works with it when
#                                                           the model files are given. TYBA_JAVA is the java to run instead of the PATH's
#        ... <library> source                               only fetches the project, for a cargo command run by hand
#        ... <library> models <out dir>                     the files the tests work with (55 MB for translation, 40 MB for speech)
set -eu
usage="usage: device-library.sh translation|speech desktop|android|models <out dir> | check <folder> [<models>] | source, or device iphoneos|iphonesimulator <out dir>"
library=${1:-}
kind=${2:-}
case $library in
    translation)
        project=tinytranslate
        commit=7a5531ca12c0712394664dd7dc9f94d888c9a6c5
        smoke=io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.TranslationSmoke
        ;;
    speech)
        project=tinyasr
        commit=c2e03f26442ab2e4b9e14c3919a85eede2f86d84
        smoke=io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechSmoke
        ;;
    device) ;;
    *) echo "$usage" >&2; exit 2 ;;
esac
case $library:$kind in
    device:iphoneos | device:iphonesimulator) ;;
    device:* | *:iphoneos | *:iphonesimulator) echo "$usage" >&2; exit 2 ;;
esac
min_sdk=29

root=$(cd "$(dirname "$0")/../.." && pwd)
crate=$root/core/sharedLogic/$library
[ "$library" != device ] || crate=$root/core/sharedLogic/device-libraries
name=tyba$library
work=$root/build/$library
upstream=$work/${project:-}
# why: Xcode gives its build phases a PATH without the place rustup installs in
PATH=$PATH:$HOME/.cargo/bin:/opt/homebrew/bin

if [ "$kind" = check ]; then
    [ -n "${3:-}" ] || { echo "$usage" >&2; exit 2; }
    # why: in the tree, since the sandbox of the Flatpak has a /tmp of its own
    mkdir -p "$work"
    classes=$(mktemp -d "$work/check.XXXXXX")
    trap 'rm -rf "$classes"' EXIT
    # why: compiled first, since java runs a source file with a package only from a folder of that name, and the library asks for the package
    javac -d "$classes" "$root/scripts/package/${smoke##*.}.java"
    # shellcheck disable=SC2086 # a command with its arguments
    ${TYBA_JAVA:-java} --enable-native-access=ALL-UNNAMED -cp "$classes" "$smoke" "$3" ${4:+"$4"}
    exit
fi
[ "$kind" = source ] || [ -n "${3:-}" ] || { echo "$usage" >&2; exit 2; }
if [ "$kind" != source ]; then
    mkdir -p "$3"
    out=$(cd "$3" && pwd)
fi

# Whether the pinned source is there
fetched() { [ "$(cat "$upstream/commit" 2>/dev/null || true)" = "$commit" ]; }

# why: git names a tree by the hash of its files, so the commit is the check of what arrives. The repositories hold up to
# 1.4 GB of model files, so only the files named are asked for
checkout() { # <folder> <GitHub repository> <commit> <path>...
    into=$1 from=$2 at=$3
    shift 3
    git init -q "$into"
    git -C "$into" remote add origin "https://github.com/$from"
    # why: Git Bash on Windows rewrites an argument such as /src/ into a Windows path, and leaves what comes in alone
    printf '%s\n' "$@" | git -C "$into" sparse-checkout set --no-cone --stdin
    git -C "$into" fetch -q --depth 1 --filter=blob:none origin "$at"
    git -C "$into" -c advice.detachedHead=false checkout -q FETCH_HEAD
}

if [ "$library" = device ]; then
    mkdir -p "$work"
    for one in translation speech; do sh "$root/scripts/package/device-library.sh" "$one" source; done
elif ! fetched; then
    mkdir -p "$work"
    fresh=$(mktemp -d "$work/fetch.XXXXXX")
    trap 'rm -rf "$fresh"' EXIT
    checkout "$fresh/$project" "dkaraush/$project" "$commit" /src/ /Cargo.toml /LICENSE
    rm -rf "$fresh/$project/.git"
    # why: cargo would also make the project's own shared and static libraries, which nothing uses
    sed 's/^crate-type = .*/crate-type = ["rlib"]/' "$fresh/$project/Cargo.toml" > "$fresh/Cargo.toml"
    grep -q '^crate-type = \["rlib"\]$' "$fresh/Cargo.toml" || { echo "device-library.sh: the Cargo.toml of $project names no crate-type" >&2; exit 1; }
    mv "$fresh/Cargo.toml" "$fresh/$project/Cargo.toml"
    echo "$commit" > "$fresh/$project/commit"
    # why: another build may have fetched it meanwhile and be compiling it
    fetched || { rm -rf "$upstream"; mv "$fresh/$project" "$upstream"; }
fi

case $kind in
    source | models) ;;
    *) command -v cargo >/dev/null || { echo "device-library.sh: Rust is not installed (https://rustup.rs)" >&2; exit 1; } ;;
esac

build() { # <kind of crate> <target, or nothing for this machine> <file> <out file>
    if [ -n "$2" ] && command -v rustup >/dev/null; then (cd "$crate" && rustup -q target add "$2"); fi
    # why: cargo reads rust-toolchain.toml and .cargo from the folder it runs in
    (cd "$crate" && cargo rustc -q --release --locked --lib --crate-type "$1" ${2:+--target "$2"})
    mkdir -p "$(dirname "$4")"
    cp "$work/cargo/${2:+$2/}release/$3" "$4"
}

case $kind in
    source) ;;
    desktop)
        case $(uname -s) in
            Darwin)
                # why: the oldest macOS the package runs on (app/desktopApp/build.gradle.kts)
                export MACOSX_DEPLOYMENT_TARGET=11.0
                file=lib$name.dylib
                ;;
            Linux) file=lib$name.so ;;
            *)
                # why: with the C runtime inside, the DLL needs no Visual C++ package on the person's computer
                export RUSTFLAGS="-C target-feature=+crt-static"
                file=$name.dll
                ;;
        esac
        build cdylib '' "$file" "$out/$file"
        ;;
    android)
        ndk=${ANDROID_NDK_HOME:-}
        if [ ! -d "$ndk" ]; then ndk=$(find "${ANDROID_HOME:-$HOME/Android/Sdk}/ndk" -mindepth 1 -maxdepth 1 2>/dev/null | sort -V | tail -1); fi
        bin=$(find "$ndk/toolchains/llvm/prebuilt" -mindepth 2 -maxdepth 2 -name bin 2>/dev/null | head -1)
        [ -n "$bin" ] || { echo "device-library.sh: no Android NDK; set ANDROID_NDK_HOME or install one in the SDK (sdkmanager 'ndk;28.2.13676358')" >&2; exit 1; }
        # why: Android 15 has devices whose memory pages are 16 KB, and an NDK before 28 aligns to 4
        flags="-C link-arg=-Wl,-z,max-page-size=16384"
        # why: RUSTFLAGS would replace what the crate's .cargo/config.toml asks for a target, and the variable of the target adds to it
        unset RUSTFLAGS
        while read -r abi target clang; do
            variable=CARGO_TARGET_$(echo "$target" | tr a-z- A-Z_)
            export "${variable}_LINKER=$bin/$clang$min_sdk-clang" "${variable}_RUSTFLAGS=$flags"
            build cdylib "$target" "lib$name.so" "$out/$abi/lib$name.so"
        done <<'ABIS'
arm64-v8a aarch64-linux-android aarch64-linux-android
armeabi-v7a armv7-linux-androideabi armv7a-linux-androideabi
x86_64 x86_64-linux-android x86_64-linux-android
x86 i686-linux-android i686-linux-android
ABIS
        ;;
    iphoneos | iphonesimulator)
        # why: Xcode sets this for the app's SDK, and cargo would build the crate's own tools for it too
        unset SDKROOT
        export IPHONEOS_DEPLOYMENT_TARGET=17.0
        case $kind in iphoneos) target=aarch64-apple-ios clang=arm64-apple-ios17.0 ;; *) target=aarch64-apple-ios-sim clang=arm64-apple-ios17.0-simulator ;; esac
        build staticlib "$target" "lib$name.a" "$work/$kind/whole.a"
        # why: libdovi in libmpv's build brings a Rust standard library of its own, and both export the same symbols. As one object that shows only
        # the app's calls, ours meets nobody else's
        set --
        for call in $(sed -n 's/.*[ *]\(tyba_[a-z_]*\)(.*/\1/p' "$root"/core/sharedLogic/*/include/tyba*.h); do set -- "$@" "-Wl,-u,_$call" "-Wl,-exported_symbol,_$call"; done
        xcrun --sdk "$kind" clang -target "$clang" -r -nostdlib "$@" -o "$work/$kind/$name.o" "$work/$kind/whole.a"
        rm -f "$out/lib$name.a"
        xcrun libtool -static -o "$out/lib$name.a" "$work/$kind/$name.o"
        mkdir -p "$out/include"
        cp "$root"/core/sharedLogic/*/include/tyba*.h "$out/include/"
        ;;
    models)
        fresh=$(mktemp -d "$work/fetch.XXXXXX")
        trap 'rm -rf "$fresh"' EXIT
        case $library in
            translation) set -- core.ttpack en.ttpack en_in.ttpack pt.ttpack pt_out.ttpack ;;
            speech) set -- en-es-it-pt.tzf silero_vad.onnx ;;
        esac
        for file in "$@"; do set -- "$@" "/models/$file.gz"; shift; done
        checkout "$fresh/models" "dkaraush/$project" "$commit" "$@"
        for file in "$fresh"/models/models/*.gz; do gunzip -c "$file" > "$out/$(basename "$file" .gz)"; done
        if [ "$library" = speech ]; then
            # why: something to recognize: Kennedy's "ask not what your country can do for you", in the public domain, as whisper.cpp keeps it for
            # its own tests. After 78 bytes of header it is 16-bit samples, one channel, 16 kHz
            checkout "$fresh/recording" ggml-org/whisper.cpp 41fc9dea6a4fe056424be86f61164413903fcff4 /samples/jfk.wav
            tail -c +79 "$fresh/recording/samples/jfk.wav" > "$out/english.pcm"
        fi
        ;;
    *) echo "$usage" >&2; exit 2 ;;
esac
