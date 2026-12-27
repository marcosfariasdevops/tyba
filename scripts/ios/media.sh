# shellcheck shell=sh
# What the proofs that need a media server share (downloads-proof.sh, tunnel-proof.sh); they read this file with `.`.
# The two files are web-platform-tests' (BSD-3-Clause), pinned by commit and sha256.
media=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media-source/mp4

fetch_media() { # <sha256> <name> <file>
    curl -fsSL --proto '=https' --retry 3 -o "$3" "$media/$2"
    echo "$1  $3" | shasum -a 256 -c -
}

await() { # <file> <pattern>: waits up to a minute for a line that a server prints
    tries=0
    until grep -q "$2" "$1"; do
        tries=$((tries + 1))
        [ "$tries" -lt 60 ] || { echo "no line $2 in $1:" >&2; cat "$1" >&2; return 1; }
        sleep 1
    done
}

# Fetches the two files and serves them with their playlists (media-server.py) over TLS on localhost, for the simulator <udid>, which trusts the
# certificate authority made here from then on. Sets $server, the process, which stops with the script.
serve_media() { # <udid> <port> <video file> <audio file> <server's log> <names of the certificate, as in subjectAltName>
    fetch_media e485ac8a4116d4c9a237b80e8decc1d0cb73c39b10feaede6cfcc30d401abdcf test-v-128k-320x240-30fps-10kfr.mp4 "$3"
    fetch_media f5ddb050c7b97b91515227b6a205491f900a2d623835779600f4c8455bd47565 test-a-128k-44100Hz-1ch.mp4 "$4"
    # why: iOS takes a server's certificate only from an authority it trusts, with a name in subjectAltName and the server's usage
    keys=$(mktemp -d)
    printf '[req]\ndistinguished_name=dn\n[dn]\n[ca]\nbasicConstraints=critical,CA:TRUE\nkeyUsage=critical,keyCertSign\nsubjectKeyIdentifier=hash\n[leaf]\nsubjectAltName=%s\nextendedKeyUsage=serverAuth\n' "$6" > "$keys/conf"
    openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 2 -subj '/CN=Tyba proof' -config "$keys/conf" -extensions ca -keyout "$keys/ca.key" -out "$keys/ca.pem" 2>/dev/null
    openssl req -newkey rsa:2048 -nodes -subj /CN=localhost -config "$keys/conf" -keyout "$keys/key" -out "$keys/request" 2>/dev/null
    openssl x509 -req -sha256 -days 2 -in "$keys/request" -CA "$keys/ca.pem" -CAkey "$keys/ca.key" -CAcreateserial -extfile "$keys/conf" -extensions leaf -out "$keys/cert" 2>/dev/null
    xcrun simctl keychain "$1" add-root-cert "$keys/ca.pem"

    python3 -I "$(dirname "$0")/media-server.py" "$2" "$keys/cert" "$keys/key" "$3" "$4" > "$5" 2>&1 &
    server=$!
    trap 'kill "$server" 2>/dev/null || true' EXIT
    await "$5" '^listening'
    curl -fsS --noproxy '*' --cacert "$keys/ca.pem" -o /dev/null "https://localhost:$2/master.m3u8"
}
