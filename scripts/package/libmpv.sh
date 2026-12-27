#!/bin/sh
# Builds what the AppImage takes along and the Flatpak gets from its modules and its runtime: libmpv.so.2, ffmpeg, ffprobe and wireproxy.
# Usage: sh scripts/package/libmpv.sh <out>   (Ubuntu 24.04 with the packages scripts/package/appimage.sh lists)
# why: one libmpv with FFmpeg, libass, libplacebo and dav1d inside. The app loads the system's WebKitGTK into the same kind of process, so a
# second glib or FFmpeg beside it would clash; what is left to the system is what every desktop has (glibc, fontconfig, PulseAudio, ALSA)
set -eu
self=$(readlink -f "$0")
out=$(mkdir -p "$1" && cd "$1" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
prefix=$work/prefix
export PKG_CONFIG_PATH="$prefix/lib/pkgconfig"
export CFLAGS="-O2 -fPIC" CXXFLAGS="-O2 -fPIC"

# why: a tag can move and a commit cannot; mpv, libass and libplacebo are the versions of the Flatpak manifest
fetch() {
  git init -q "$work/$1"
  git -C "$work/$1" fetch -q --depth 1 "https://github.com/$2" "$3"
  git -C "$work/$1" checkout -q FETCH_HEAD
}
archive() {
  curl -fsSL --retry 5 -o "$work/$1.tar" "$2"
  echo "$3  $work/$1.tar" | sha256sum -c --quiet
  mkdir -p "$work/$1"
  tar -xf "$work/$1.tar" -C "$work/$1" ${4:-}
}
build() {
  name=$1
  shift
  # why: static and in lib/ (Debian's meson picks a directory per architecture), so mpv links the archives and nothing else
  meson setup "$work/$name/build" "$work/$name" --prefix="$prefix" --libdir=lib --buildtype=release "$@" >"$work/$name.log" 2>&1 \
    && ninja -C "$work/$name/build" install >>"$work/$name.log" 2>&1 || { tail -n 60 "$work/$name.log" >&2; exit 1; }
}

cmake_build() {
  name=$1
  shift
  cmake -S "$work/$name" -B "$work/$name/build" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_INSTALL_PREFIX="$prefix" -DCMAKE_INSTALL_LIBDIR=lib \
    -DCMAKE_PREFIX_PATH="$prefix" -DBUILD_SHARED_LIBS=OFF "$@" >"$work/$name.log" 2>&1 \
    && ninja -C "$work/$name/build" install >>"$work/$name.log" 2>&1 || { tail -n 60 "$work/$name.log" >&2; exit 1; }
}

fetch dav1d videolan/dav1d b546257f770768b2c88258c533da38b91a06f737 # 1.5.3
fetch libxml2 GNOME/libxml2 96498992efa48d52b0e8b83058bd88dbdaf153c1 # 2.15.4
fetch nghttp2 nghttp2/nghttp2 68cb6900fde14c77f0cd7add0e094a862960eb99 # 1.69.0
fetch curl curl/curl e84766b621302deca6061aa5687a24e73bfaabbe # 8.24.0
fetch ffmpeg FFmpeg/FFmpeg b591b1fc0f69af869a2462963b96ef8aeeb456b6 # n8.1.4
fetch libplacebo haasn/libplacebo 275f7dea27924cdd34ab2e6c20e448b6bc4fab65 # v7.387.0
archive libass https://github.com/libass/libass/releases/download/0.17.5/libass-0.17.5.tar.xz \
  2dca25c0e0c837ddf00b52011b3f82cac1e4ddd3ad018227806b0c2288864acc --strip-components=1
archive mpv https://github.com/mpv-player/mpv/archive/refs/tags/v0.42.0.tar.gz \
  bcfebbfa2b65a6d88dc97ea18117831072373e38b5785a2afb874ed4df5070dd --strip-components=1
case $(uname -m) in
  aarch64) set -- arm64 370e00bd2167960d1ecd1c3c1439715bbaa94a0a110a2040468670c9af6021b6 ;;
  *) set -- amd64 e88c1d090740373fc606c1bafd81d9a5eadc642cce5667616e20e9d7a444f51c ;;
esac
archive wireproxy "https://github.com/windtf/wireproxy/releases/download/v1.1.3/wireproxy_linux_$1.tar.gz" "$2"
curl -fsSL --retry 5 -o "$work/wireproxy/LICENSE" https://raw.githubusercontent.com/windtf/wireproxy/v1.1.3/LICENSE
echo "12e05cf70e2876d0cfd1c649e1c0032f82a370b365dcccd7d5a03feee17f2625  $work/wireproxy/LICENSE" | sha256sum -c --quiet

build dav1d --default-library=static -Denable_tools=false -Denable_tests=false
# why: the distribution's libxml2.a wants ICU and its 30 MB of tables, which a DASH manifest never needs
build libxml2 --default-library=static --auto-features=disabled
# why: the linker takes the archive over the shared library only where the directory it looks in first has no shared one
for lib in ssl crypto z; do ln -s "$(cc -print-file-name="lib$lib.a")" "$prefix/lib/"; done
cmake_build nghttp2 -DENABLE_LIB_ONLY=ON -DBUILD_STATIC_LIBS=ON -DBUILD_TESTING=OFF -DENABLE_DOC=OFF
# why: the player asks mpv for curl's request size (MpvPort.kt), which an mpv without curl refuses, and then nothing plays. No CA path of the
# build machine: OpenSSL reads SSL_CERT_FILE, which AppRun sets to the bundle of the system it runs on
cmake_build curl -DHTTP_ONLY=ON -DBUILD_CURL_EXE=OFF -DBUILD_TESTING=OFF -DBUILD_LIBCURL_DOCS=OFF -DBUILD_MISC_DOCS=OFF -DENABLE_CURL_MANUAL=OFF \
  -DCURL_USE_OPENSSL=ON -DOPENSSL_USE_STATIC_LIBS=TRUE -DZLIB_LIBRARY="$prefix/lib/libz.a" -DUSE_NGHTTP2=ON -DCURL_USE_LIBPSL=OFF -DUSE_LIBIDN2=OFF \
  -DCURL_USE_LIBSSH2=OFF -DCURL_BROTLI=OFF -DCURL_ZSTD=OFF -DCURL_CA_BUNDLE=none -DCURL_CA_PATH=none -DCURL_CA_FALLBACK=ON
# why: the encoders, devices and hardware paths the app never asks for stay out; downloads are remuxed with stream copy and frames are drawn
# by the CPU (docs/platforms.md)
(
  cd "$work/ffmpeg"
  ./configure --prefix="$prefix" --enable-static --disable-shared --enable-pic --disable-debug --disable-doc --disable-autodetect \
    --disable-programs --enable-ffmpeg --enable-ffprobe --disable-devices --disable-encoders --enable-encoder=png,mjpeg,pcm_s16le \
    --enable-gpl --enable-version3 --enable-openssl --enable-libxml2 --enable-zlib --enable-libdav1d --extra-ldflags="-L$prefix/lib" \
    && make -j"$(nproc)" && make install
) >"$work/ffmpeg.log" 2>&1 || { tail -n 60 "$work/ffmpeg.log" >&2; exit 1; }
build libass --default-library=static -Dtest=disabled -Dcompare=disabled -Dprofile=disabled -Dfuzz=disabled -Dcheckasm=disabled -Dlibunibreak=disabled
build libplacebo --default-library=static -Dvulkan=disabled -Dopengl=disabled -Dd3d11=disabled -Dlcms=disabled -Dshaderc=disabled \
  -Dglslang=disabled -Dlibdovi=disabled -Dxxhash=disabled -Dunwind=disabled -Ddemos=false -Dtests=false -Dbench=false -Dfuzz=false
# why: libplacebo has C++ inside, which mpv, linked as C, would leave out
ln -s "$(c++ -print-file-name=libstdc++.a)" "$prefix/lib/"
sed -i 's/^Libs:.*/& -lstdc++/' "$prefix/lib/pkgconfig/libplacebo.pc"
# why: the libraries inside keep their names to themselves, so another FFmpeg in the process (a system plugin's) can neither take nor give any,
# and a name nothing gives fails the build here and not when the app loads it
build mpv --auto-features=disabled -Dgl=disabled -Dlibmpv=true -Dlibcurl=enabled -Dcplayer=false -Dpulse=enabled -Dalsa=enabled -Diconv=enabled -Dzlib=enabled -Dvector=enabled \
  -Dc_link_args='-Wl,-Bsymbolic -Wl,--exclude-libs,ALL -Wl,-z,defs'

install -m 755 "$(readlink -f "$prefix/lib/libmpv.so.2")" "$out/libmpv.so.2"
install -m 755 "$prefix/bin/ffmpeg" "$prefix/bin/ffprobe" "$work/wireproxy/wireproxy" "$out/"
strip --strip-unneeded "$out/libmpv.so.2" "$out/ffmpeg" "$out/ffprobe"
ln -sf libmpv.so.2 "$out/libmpv.so"

# why: these are linked in or copied, and their licences ask for the text beside the binary; this script names the exact sources
for name in dav1d libxml2 nghttp2 curl ffmpeg libplacebo libass mpv wireproxy; do
  mkdir -p "$out/licenses/$name"
  find "$work/$name" -maxdepth 1 -type f \( -iname 'copying*' -o -iname 'license*' -o -iname 'copyright' \) -exec cp {} "$out/licenses/$name/" \;
  [ -n "$(ls "$out/licenses/$name")" ] || { echo "$name has no licence text" >&2; exit 1; }
done
for name in libssl-dev zlib1g-dev libstdc++6; do
  mkdir -p "$out/licenses/$name"
  cp -L "/usr/share/doc/$name/copyright" "$out/licenses/$name/"
done
# why: Ubuntu's OpenSSL notice names this file and does not hold its text
cp /usr/share/common-licenses/Apache-2.0 "$out/licenses/libssl-dev/"
cp "$self" "$out/licenses/libmpv.sh"
