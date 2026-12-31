#!/bin/sh
# Fetches the libmpv the iOS app links (docs/player.md): the static libraries of MPVKit 1.1.1 in their LGPL build (mpv 0.42.0, FFmpeg n9.1)
# for one Apple SDK. The first build phase of app/iosApp/Tyba.xcodeproj runs it. Every archive is pinned by its sha256, as MPVKit's Package.swift
# names it. That FFmpeg was built without the filters behind Skip silence and Normalize volume, so libTybaFilters.a is made here from FFmpeg's own
# sources.
# Downloads are unpacked and compiled, never run. Does nothing when <out dir> already holds this version. Needs Xcode, curl, unzip and shasum or
# sha256sum.
# Usage: sh scripts/ios/libmpv.sh iphoneos|iphonesimulator <out dir>
set -eu
case "${1:-}" in
    iphoneos) slice=ios-arm64 target=arm64-apple-ios17.0 ;;
    iphonesimulator) slice=ios-arm64_x86_64-simulator target=arm64-apple-ios17.0-simulator ;;
    *) echo "usage: libmpv.sh iphoneos|iphonesimulator <out dir>" >&2; exit 2 ;;
esac
out=${2:?usage: libmpv.sh iphoneos|iphonesimulator <out dir>}

# why: macOS has shasum but no sha256sum
if command -v sha256sum >/dev/null; then sha() { sha256sum "$@"; }; else sha() { shasum -a 256 "$@"; }; fi

# why: the stamp is this script's own hash, so a new pin fetches again
version=$(sha "$0" | cut -d' ' -f1)
if [ "$(cat "$out/version" 2>/dev/null || true)" = "$version" ]; then exit 0; fi
# why: a build that stops midway leaves files of two versions
rm -f "$out/version"
mkdir -p "$out/include"

fetch() { # <sha256> <url> <file>
    curl -fsSL --proto '=https' --retry 3 --retry-all-errors --connect-timeout 20 -o "$3" "$2"
    [ "$(sha "$3" | cut -d' ' -f1)" = "$1" ] || { echo "libmpv.sh: $2 is not the file that was pinned" >&2; exit 1; }
}

archive=$out/download.zip
while read -r sha256 path; do
    name=$(basename "$path" .xcframework.zip)
    # why: MoltenVK comes as a plain archive, the others as static frameworks; the linker takes one kind of name for all of them
    case $name in MoltenVK) file=libMoltenVK.a ;; *) file=$name.framework/$name ;; esac
    fetch "$sha256" "https://github.com/mpvkit/$path" "$archive"
    unzip -p "$archive" "$name.xcframework/$slice/$file" > "$out/lib$name.a"
    # why: app/iosApp/Tyba/Remux.c calls three of these and the filters below need two, and FFmpeg's headers name each other by such a folder
    case $name in
        Libavcodec | Libavfilter | Libavformat | Libavutil)
            unzip -qoj "$archive" "$name.xcframework/$slice/$name.framework/Headers/*.h" -d "$out/include/$(echo "$name" | tr L l)"
            ;;
    esac
done <<'LIBS'
593283be2a90f7fd66f6e6ed331b2f099cf403e0926fe3b4ac09a7062b793965 openssl-build/releases/download/3.3.5/Libcrypto.xcframework.zip
ff5ffd43d015d7285fd37e4a3145b25cbd8d2842740bd629a711c299a20e226a openssl-build/releases/download/3.3.5/Libssl.xcframework.zip
ad33c7a08f4cdcb9924c8f0e6d9a054dad33d7794b97667bf8b6fb2b236ae585 gnutls-build/releases/download/3.8.11/gmp.xcframework.zip
0fdf3ebf8bd7b8bc8eee837cf27261cb4c52ae520b6576a2f468656aa1691e02 gnutls-build/releases/download/3.8.11/nettle.xcframework.zip
25727c9fa67287fa0a4f4722f88bb8be669b23cd7e837e2d00870eb8a25d3f27 gnutls-build/releases/download/3.8.11/hogweed.xcframework.zip
3dbec5809339189bf9679e218c6cff387ebf8fb72745927835afc2678f5c9f4d gnutls-build/releases/download/3.8.11/gnutls.xcframework.zip
940d9833cf4477d0a260d9f2b4066125bc0ff7bbc111ac3c90e774765b77a559 libass-build/releases/download/0.17.5/Libunibreak.xcframework.zip
496ca62488530e14b1e4624d20ee2b237c0bd675cd70c19da578a5768302d02d libass-build/releases/download/0.17.5/Libfreetype.xcframework.zip
bc15e097b892f2f90424e4a27ba287070cc2f98a74a4da10e6d2481d15cf5ff9 libass-build/releases/download/0.17.5/Libfribidi.xcframework.zip
aa8e0b9ca0387dac74e3e93c86e34d11982bb013b28022d0e6966a8427a35b2e libass-build/releases/download/0.17.5/Libharfbuzz.xcframework.zip
3f4c576d2818ceb4544aa2a20e1f55846511c5e706fd19adc3ea9fd842270498 libass-build/releases/download/0.17.5/Libass.xcframework.zip
bc037d34e2b0b5ab7f202fb371f5fb298136cc66fdf406c2172185d06f53f18d libbluray-build/releases/download/1.4.0/Libbluray.xcframework.zip
bd5256081486d16c51c868d755bf70266c424b54c895269580de44ec6707f789 libuavs3d-build/releases/download/1.2.1-fix/Libuavs3d.xcframework.zip
e693e239808350868e79c5448ef9f02e2716bc822dd8632a41a368a1eae5ca7d libdovi-build/releases/download/3.3.2/Libdovi.xcframework.zip
aee189c54ad7c62bf734a3dc51eb4cfad5685d1d63b0ec519ecd1b437c332418 moltenvk-build/releases/download/1.4.2/MoltenVK.xcframework.zip
758047b615708575b580eb960a2d083f760a29dc462d6eaa360416c946ce433b libshaderc-build/releases/download/2025.5.0/Libshaderc_combined.xcframework.zip
dc0dce0606f6ab6841a8ec5a6bd4448e2f3ef00661a050460f806c9393dc6982 lcms2-build/releases/download/2.17.0/lcms2.xcframework.zip
91ac15e77a4c26e69234c0f5e6c727a900c157fdcb62504eb8ec2f800dde627f libplacebo-build/releases/download/7.387.0/Libplacebo.xcframework.zip
d1a32ae6a1f0193e9f05c44c9176844af7f6d2a58cb33843f6f1b8dfd9224083 libdav1d-build/releases/download/1.5.3/Libdav1d.xcframework.zip
e597b100ea857e45dacad62672009a6370b0964ce1c39d0af79863708934b985 MPVKit/releases/download/1.1.1/Libavcodec.xcframework.zip
dacf84b1f6f7254ed73913b7d5db6f4ee6bfae3a8f6b0c49480cd76db47749eb MPVKit/releases/download/1.1.1/Libavdevice.xcframework.zip
1cfb7753d4b22a6e16ad25e575a3ad1d6c8198bd853d5b91e41e356bd35551f9 MPVKit/releases/download/1.1.1/Libavformat.xcframework.zip
aebc37aa113344c4f153614e6f54ca605343b936f56dde4caaa4179be21a5091 MPVKit/releases/download/1.1.1/Libavfilter.xcframework.zip
116a9a04bd6b5ff806bf81bfbf9522d9574a22fe734f79b9091afc1ae3c41e36 MPVKit/releases/download/1.1.1/Libavutil.xcframework.zip
5bce241b231e006c31abb3023082b7b7474f8201bb126dfa93fc929ddf3aaef4 MPVKit/releases/download/1.1.1/Libswresample.xcframework.zip
d81d4604a1020d4748e348d5316b4ab94efa04dced90a20fdd82a31ec99cd197 MPVKit/releases/download/1.1.1/Libswscale.xcframework.zip
ea4f548a230a755e059144657cc9e2ff563c1cdeae03974c38f8b6e1a40303fb libuchardet-build/releases/download/0.0.8/Libuchardet.xcframework.zip
260b538f948e077afc1516b44ae3a4849651ceb4ee501392c54108b748398305 MPVKit/releases/download/1.1.1/Libmpv.xcframework.zip
LIBS
: > "$archive"

# The commit of FFmpeg's tag n9.1. silenceremove and dynaudnorm are compiled from there, with FFmpeg's own lookup of a filter by name
# (allfilters.c) over a list that adds the two to the library's. The app links them ahead of the library (app/iosApp/Tyba/libmpv.xcconfig), so the
# linker finds both functions of the library's allfilters.o there and leaves that object out.
ffmpeg=74e4393595cf2b5857f0da925c4e0dd74ea306e5
library=$out/libLibavfilter.a
filters=$out/filters/libavfilter
rm -rf "$out/filters"
mkdir -p "$filters"

fail() { echo "libmpv.sh: $1" >&2; exit 1; }

# why: a filter is a struct of FFmpeg's private headers, which may change with any version, so these sources fit no other library
xcrun strings -a "$library" | grep -qx 'FFmpeg version n9.1' || fail "the library's FFmpeg is not n9.1, which the filters' sources are from"

while read -r sha256 file; do
    fetch "$sha256" "https://raw.githubusercontent.com/FFmpeg/FFmpeg/$ffmpeg/libavfilter/$file" "$filters/$file"
done <<'SOURCES'
22b0e23c5f50b4d3bf8585895e88f17551587a6d42070aa301e0de064f8a49bf af_silenceremove.c
ffb46669d514f87b573ff8f9374b269bf0659a926054c1d6fe2cfd8076ae79c4 silenceremove_template.c
742d2b5d392ce2f8cbe3d3e3534144d10c8a0804a1b25614c368051190cf7c0e af_dynaudnorm.c
cbf47a51dd981a5e3d368cbdf0ecc00f4551d2b2a1be69d239bf3f3019491d14 allfilters.c
ce1c412354a5144fae34de41974119c152387c767ef5a92a7284648e1cdefb33 filters.h
31f58b63cfa0006d69c24a467fad5c68840c77b080fef70e903f571d667cca6d audio.h
044021d13ebe7e94292fddeb98fcd3554e5153b71c084cac3be25658bbd70738 bufferqueue.h
SOURCES

# The symbols of the library's allfilters.o: what it defines has three fields, and the filters of its list, which it takes from elsewhere, two
xcrun nm -arch arm64 "$library" > "$out/filters/symbols"
awk '/:$/ { inside = /allfilters\.o\)?:$/; next } inside' "$out/filters/symbols" > "$out/filters/allfilters"
# why: an object that defined more would still be linked for the rest, beside ours
defined=$(awk 'NF == 3 && $2 ~ /[A-Z]/ { print $3 }' "$out/filters/allfilters" | LC_ALL=C sort | tr '\n' ' ')
[ "$defined" = "_av_filter_iterate _avfilter_get_by_name " ] || fail "the library's allfilters.o defines $defined"
listed=$(awk 'NF == 2 && $2 ~ /^_ff_/ { sub("_", "", $2); print "    &" $2 "," }' "$out/filters/allfilters")
[ -n "$listed" ] || fail "the library's allfilters.o lists no filter"
# why: vf_lut.c defines these two one after the other, so between them lies the size of a filter as the library was compiled
size=$(awk '$3 == "_ff_vf_lutyuv" { from = $1 } $3 == "_ff_vf_lutrgb" { to = $1 } END { if (from && to) print "0x" to " - 0x" from }' "$out/filters/symbols")
[ -n "$size" ] || fail "the library has no pair of filters to measure"

cat > "$filters/filter_list.c" <<LIST
_Static_assert(sizeof(FFFilter) == $size, "a filter of these sources is not laid out as the library's");
static const FFFilter * const filter_list[] = {
    &ff_af_silenceremove,
    &ff_af_dynaudnorm,
$listed
    NULL };
LIST

# why: the public headers, and the config.h that the private ones read, are the library's own, so both sides agree on every struct in them
for file in af_silenceremove af_dynaudnorm allfilters; do
    xcrun --sdk "$1" clang -target "$target" -std=c17 -O2 -DHAVE_AV_CONFIG_H \
        -I"$out/filters" -I"$out/include" -I"$out/include/libavfilter" -c "$filters/$file.c" -o "$out/filters/$file.o"
done
rm -f "$out/libTybaFilters.a"
xcrun libtool -static -o "$out/libTybaFilters.a" "$out/filters/af_silenceremove.o" "$out/filters/af_dynaudnorm.o" "$out/filters/allfilters.o"

echo "$version" > "$out/version"
