#!/bin/sh
# Builds the library of on-device translation (sharedLogic/translation, docs/translation.md) for one target from source: TinyTranslate at the
# pinned commit behind the app's own calls. Gradle runs it for the desktop package and the APK, and an Xcode build phase for the iOS app.
# Needs git, cargo (https://rustup.rs, which also installs the compiler version and the targets the crate names) and, for Android, the NDK in
# ANDROID_NDK_HOME or in the SDK's ndk folder.
# Usage: sh scripts/package/translation.sh desktop <out dir>                    libtybatranslation.so, .dylib or tybatranslation.dll of this machine
#        sh scripts/package/translation.sh android <out dir>                    <abi>/libtybatranslation.so for the four ABIs
#        sh scripts/package/translation.sh iphoneos|iphonesimulator <out dir>   libtybatranslation.a and its header
#        sh scripts/package/translation.sh check <folder> [<models>]            loads the desktop library somewhere in the folder into Java,
#                                                                               and translates with it when the model files are given.
#                                                                               TYBA_JAVA is the java to run instead of the PATH's
#        sh scripts/package/translation.sh source                               only fetches TinyTranslate, for a cargo command run by hand
#        sh scripts/package/translation.sh models <out dir>                     the model files the tests translate with (55 MB)
set -eu
usage="usage: translation.sh desktop|android|iphoneos|iphonesimulator|models <out dir> | check <folder> [<models>] | source"
commit=7a5531ca12c0712394664dd7dc9f94d888c9a6c5
min_sdk=29

root=$(cd "$(dirname "$0")/../.." && pwd)
crate=$root/sharedLogic/translation
work=$root/build/translation
upstream=$work/tinytranslate
# why: Xcode gives its build phases a PATH without the place rustup installs in
PATH=$PATH:$HOME/.cargo/bin:/opt/homebrew/bin

kind=${1:-}
if [ "$kind" = check ]; then
    [ -n "${2:-}" ] || { echo "$usage" >&2; exit 2; }
    # why: in the tree, since the sandbox of the Flatpak has a /tmp of its own
    mkdir -p "$work"
    classes=$(mktemp -d "$work/check.XXXXXX")
    trap 'rm -rf "$classes"' EXIT
    # why: compiled first, since java runs a source file with a package only from a folder of that name, and the library asks for the package
    javac -d "$classes" "$root/scripts/package/TranslationSmoke.java"
    # shellcheck disable=SC2086 # a command with its arguments
    ${TYBA_JAVA:-java} --enable-native-access=ALL-UNNAMED -cp "$classes" io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.TranslationSmoke "$2" ${3:+"$3"}
    exit
fi
[ "$kind" = source ] || [ -n "${2:-}" ] || { echo "$usage" >&2; exit 2; }
if [ "$kind" != source ]; then
    mkdir -p "$2"
    out=$(cd "$2" && pwd)
fi

# Whether the pinned source is there
fetched() { [ "$(cat "$upstream/commit" 2>/dev/null || true)" = "$commit" ]; }

# why: git names a tree by the hash of its files, so the commit is the check of what arrives. The repository holds 1.4 GB of model files, so
# only the files below are asked for
checkout() { # <folder> <path>...
    into=$1
    shift
    git init -q "$into"
    git -C "$into" remote add origin https://github.com/dkaraush/tinytranslate
    # why: Git Bash on Windows rewrites an argument such as /src/ into a Windows path, and leaves what comes in alone
    printf '%s\n' "$@" | git -C "$into" sparse-checkout set --no-cone --stdin
    git -C "$into" fetch -q --depth 1 --filter=blob:none origin "$commit"
    git -C "$into" -c advice.detachedHead=false checkout -q FETCH_HEAD
}

if ! fetched; then
    mkdir -p "$work"
    fresh=$(mktemp -d "$work/fetch.XXXXXX")
    trap 'rm -rf "$fresh"' EXIT
    checkout "$fresh/tinytranslate" /src/ /Cargo.toml /LICENSE
    rm -rf "$fresh/tinytranslate/.git"
    # why: cargo would also make TinyTranslate's own shared and static libraries, which nothing uses
    sed 's/^crate-type = .*/crate-type = ["rlib"]/' "$fresh/tinytranslate/Cargo.toml" > "$fresh/Cargo.toml"
    grep -q '^crate-type = \["rlib"\]$' "$fresh/Cargo.toml" || { echo "translation.sh: TinyTranslate's Cargo.toml names no crate-type" >&2; exit 1; }
    mv "$fresh/Cargo.toml" "$fresh/tinytranslate/Cargo.toml"
    echo "$commit" > "$fresh/tinytranslate/commit"
    # why: another build may have fetched it meanwhile and be compiling it
    fetched || { rm -rf "$upstream"; mv "$fresh/tinytranslate" "$upstream"; }
fi

case $kind in
    source | models) ;;
    *) command -v cargo >/dev/null || { echo "translation.sh: Rust is not installed (https://rustup.rs)" >&2; exit 1; } ;;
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
                # why: the oldest macOS the package runs on (desktopApp/build.gradle.kts)
                export MACOSX_DEPLOYMENT_TARGET=11.0
                name=libtybatranslation.dylib
                ;;
            Linux) name=libtybatranslation.so ;;
            *)
                # why: with the C runtime inside, the DLL needs no Visual C++ package on the person's computer
                export RUSTFLAGS="-C target-feature=+crt-static"
                name=tybatranslation.dll
                ;;
        esac
        build cdylib '' "$name" "$out/$name"
        ;;
    android)
        ndk=${ANDROID_NDK_HOME:-}
        if [ ! -d "$ndk" ]; then ndk=$(find "${ANDROID_HOME:-$HOME/Android/Sdk}/ndk" -mindepth 1 -maxdepth 1 2>/dev/null | sort -V | tail -1); fi
        bin=$(find "$ndk/toolchains/llvm/prebuilt" -mindepth 2 -maxdepth 2 -name bin 2>/dev/null | head -1)
        [ -n "$bin" ] || { echo "translation.sh: no Android NDK; set ANDROID_NDK_HOME or install one in the SDK (sdkmanager 'ndk;28.2.13676358')" >&2; exit 1; }
        # why: Android 15 has devices whose memory pages are 16 KB, and an NDK before 28 aligns to 4
        export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
        while read -r abi target clang; do
            linker=CARGO_TARGET_$(echo "$target" | tr a-z- A-Z_)_LINKER
            export "$linker=$bin/$clang$min_sdk-clang"
            build cdylib "$target" libtybatranslation.so "$out/$abi/libtybatranslation.so"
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
        build staticlib "$target" libtybatranslation.a "$work/$kind/whole.a"
        # why: libdovi in libmpv's build brings a Rust standard library of its own, and both export the same symbols. As one object that shows only
        # the app's calls, ours meets nobody else's
        set --
        for call in $(sed -n 's/.*[ *]\(tyba_translation_[a-z_]*\)(.*/\1/p' "$crate/include/tybatranslation.h"); do set -- "$@" "-Wl,-u,_$call" "-Wl,-exported_symbol,_$call"; done
        xcrun --sdk "$kind" clang -target "$clang" -r -nostdlib "$@" -o "$work/$kind/tybatranslation.o" "$work/$kind/whole.a"
        rm -f "$out/libtybatranslation.a"
        xcrun libtool -static -o "$out/libtybatranslation.a" "$work/$kind/tybatranslation.o"
        mkdir -p "$out/include"
        cp "$crate/include/tybatranslation.h" "$out/include/"
        ;;
    models)
        fresh=$(mktemp -d "$work/fetch.XXXXXX")
        trap 'rm -rf "$fresh"' EXIT
        checkout "$fresh/models" /models/core.ttpack.gz /models/en.ttpack.gz /models/en_in.ttpack.gz /models/pt.ttpack.gz /models/pt_out.ttpack.gz
        for file in "$fresh"/models/models/*.gz; do gunzip -c "$file" > "$out/$(basename "$file" .gz)"; done
        ;;
    *) echo "$usage" >&2; exit 2 ;;
esac
