#!/bin/sh
# Checks a built AppImage on a machine with no libmpv or FFmpeg of its own: the libmpv inside plays a file, ffmpeg and
# ffprobe make and read one and know the formats sources use, the app opens its window, and an extension's WebView opens a page.
# Usage: sh scripts/package/appimage-smoke.sh <file> [<screenshot.png>]   (needs xvfb-run, python3, openssl, xwininfo, java 25, WebKitGTK 6.0; import for the screenshot)
set -eu
file=$(readlink -f "$1")
webview=$(dirname "$(readlink -f "$0")")/WebViewSmoke.java
shot=${2:-}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
"$file" --appimage-extract >/dev/null
natives=$tmp/squashfs-root/natives

# why: every name libmpv asks of the system must be one the excluded list of AppImage promises on a desktop
unexpected=$(objdump -p "$natives/libmpv.so.2" "$natives/ffmpeg" "$natives/ffprobe" | awk '/NEEDED/ { print $2 }' | sort -u |
  grep -vE '^(lib(c|m|asound|fontconfig|freetype|fribidi|gcc_s|harfbuzz|pulse)\.so|ld-linux)' || true)
[ -z "$unexpected" ] || { echo "the natives want libraries a desktop may not have: $unexpected" >&2; exit 1; }

# why: mpv drops an MKV track packed with zlib (picture subtitles) when it is built without it
if grep -q 'compressed with zlib but mpv' "$natives/libmpv.so.2"; then echo "libmpv has no zlib" >&2; exit 1; fi

# why: two seconds of made-up picture and sound, since the FFmpeg inside has no test sources
head -c $((320 * 240 * 3 / 2 * 50)) /dev/urandom > video.raw
head -c $((44100 * 2 * 2)) /dev/urandom > audio.raw
"$natives/ffmpeg" -v error -f rawvideo -pix_fmt yuvj420p -s 320x240 -r 25 -i video.raw -f s16le -ar 44100 -ac 1 -i audio.raw -c:v mjpeg -c:a pcm_s16le clip.mkv
"$natives/ffprobe" -v error -show_entries stream=codec_type -of default clip.mkv | grep -c '^codec_type=' | grep -qx 2
for codec in h264 hevc vp9 libdav1d aac opus; do
  "$natives/ffmpeg" -hide_banner -decoders 2>/dev/null | grep -q " $codec " || { echo "no $codec decoder" >&2; exit 1; }
done
"$natives/ffmpeg" -hide_banner -protocols 2>/dev/null | grep -qx '  https'
# why: the certificate stands in for a system's bundle, found the way AppRun hands it over, so https is checked and not only listed
openssl req -x509 -newkey rsa:2048 -nodes -keyout key.pem -out cert.pem -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost 2>/dev/null
SSL_CERT_FILE="$tmp/cert.pem" python3 - "$natives/libmpv.so.2" clip.mkv <<'PY'
import ctypes, functools, http.server, ssl, sys, threading, time

# why: over HTTPS, since that is what the app plays and goes through the curl inside
handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=".")
http.server.SimpleHTTPRequestHandler.log_message = lambda *_: None
server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
context.load_cert_chain("cert.pem", "key.pem")
server.socket = context.wrap_socket(server.socket, server_side=True)
threading.Thread(target=server.serve_forever, daemon=True).start()

mpv = ctypes.CDLL(sys.argv[1])
mpv.mpv_create.restype = ctypes.c_void_p
mpv.mpv_get_property_string.restype = ctypes.c_char_p
player = ctypes.c_void_p(mpv.mpv_create())
for name, value in ((b"vo", b"null"), (b"ao", b"null"), (b"keep-open", b"yes"), (b"curl-max-request-size", b"10485760")):
    assert mpv.mpv_set_option_string(player, name, value) == 0, name
assert mpv.mpv_initialize(player) == 0
command = (ctypes.c_char_p * 3)(b"loadfile", f"https://localhost:{server.server_address[1]}/{sys.argv[2]}".encode(), None)
assert mpv.mpv_command(player, command) == 0
at = 0.0
for _ in range(100):
    time.sleep(0.1)
    at = float(mpv.mpv_get_property_string(player, b"time-pos") or 0)
    if at > 1:
        break
assert at > 1, "nothing played"
print(f"libmpv played to {at:.1f} s")
PY

# why: a home of its own, so the check never opens a library; extract-and-run, since a CI machine may have no FUSE
# why: Java reads the home from the user database and not from HOME, so the folders are named one by one
export HOME="$tmp/home" XDG_DATA_HOME="$tmp/home/data" XDG_CACHE_HOME="$tmp/home/cache" XDG_CONFIG_HOME="$tmp/home/config" APPIMAGE_EXTRACT_AND_RUN=1
mkdir -p "$HOME"
export FILE="$file" SHOT="$shot"
xvfb-run -a -s '-screen 0 1280x800x24' sh -c '
  # why: AWT makes a window of 1x1 with the title before the one the app draws in
  window() { xwininfo -root -tree 2>/dev/null | grep -i "\"tyba\"" | grep -qE " [0-9]{3,}x[0-9]{3,}\+"; }
  "$FILE" >app.log 2>&1 &
  app=$!
  for i in $(seq 1 60); do
    window && break
    kill -0 "$app" 2>/dev/null || break
    sleep 1
  done
  ok=1
  window && sleep 8 && kill -0 "$app" && ok=0
  [ -z "$SHOT" ] || import -window root "$SHOT" || true
  kill "$app" 2>/dev/null
  wait "$app" 2>/dev/null
  exit $ok' || { echo "the app opened no window" >&2; grep -v "^Picked up" app.log | head -n 40 >&2; exit 1; }
if grep -E 'VerifyError|NoClassDefFoundError|NoSuchMethodError|libmpv did not start|Exception in thread' app.log; then
  grep -v "^Picked up" app.log | head -n 40 >&2
  exit 1
fi
test -f "$XDG_DATA_HOME/tyba/tyba.db"
echo "the app opened its window and made its library"

# why: WebKit's own sandbox needs user namespaces, which Ubuntu's AppArmor refuses on a CI machine; the page here is the check's own
WEBKIT_DISABLE_SANDBOX_THIS_IS_DANGEROUS=1 xvfb-run -a java "$webview" "$tmp/squashfs-root/tyba" page
