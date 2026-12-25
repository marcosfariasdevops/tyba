#!/bin/bash
# Runs the jlibtorrent half of the spike on a running emulator, as a plain program without an app, and checks its traffic.
# Usage (GitHub's Ubuntu image, after build.sh): android.sh <out folder>
set -euo pipefail
cd "$(dirname "$0")/.."
out=$1
work=/data/local/tmp/spike
mkdir -p "$out" work/seed/Pack work/dex
head -c 60000000 /dev/urandom > work/seed/Pack/one.bin
head -c 20000000 /dev/urandom > work/seed/Pack/two.bin

tools=$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -mindepth 1 | sort -V | tail -1)
"$tools/d8" --release --min-api 29 --lib "$(find "$ANDROID_HOME/platforms" -name android.jar | sort -V | tail -1)" --output work/dex/spike.jar \
    work/spike.jar tools/kotlinc/lib/kotlin-stdlib.jar libs/*.jar 2> "$out/d8.txt" || { tail -20 "$out/d8.txt"; exit 1; }
# why: the emulator's own capture file stays empty on Android 15, whose Wi-Fi goes around it, so the device records its own traffic
adb root && adb wait-for-device
adb shell mkdir -p $work/tmp
adb shell "nohup tcpdump -i any -U -w $work/net.pcap > $work/tcpdump.txt 2>&1 &"
capture=$out/net.pcap
adb push work/dex/spike.jar libs/native-android/libjlibtorrent.so work/seed/Pack/one.bin $work/

# why: 10.0.2.2 is this machine as the emulator sees it, and it reaches 127.0.0.1 here; the proxy has to reach the same address
sudo ip addr add 10.0.2.2/32 dev lo || true
python3 -I lab/tracker.py 127.0.0.1 10.0.2.2:7001 > "$out/tracker.txt" 2>&1 &
python3 -I lab/tracker.py 10.0.2.2 10.0.2.2:7001 > "$out/tracker-proxied.txt" 2>&1 &
python3 -I lab/socks.py 127.0.0.1:1080 10.0.2.2 tyba:secret noudp > "$out/proxy.txt" 2>&1 &
sh run.sh seed work/seed/Pack work/pack.torrent 127.0.0.1:7001,10.0.2.2:7001 0 http://10.0.2.2:6969/announce > "$out/seed.txt" 2>&1 &
sleep 5
hash=$(sed 's/.*btih:\([0-9a-f]*\).*/\1/' work/pack.torrent.magnet)
magnet="magnet:?xt=urn:btih:$hash&tr=http%3a%2f%2f10.0.2.2%3a6969%2fannounce&tr=udp%3a%2f%2f10.0.2.2%3a6969&tr=http%3a%2f%2ftracker.test%3a6969%2fannounce&x.pe=10.0.2.2:7001"

on_device() {
    adb shell "cd $work && CLASSPATH=$work/spike.jar LD_LIBRARY_PATH=$work timeout 90 app_process -Djava.library.path=$work -Djava.io.tmpdir=$work/tmp $work trial.MainKt $*" 2>&1
}
# packets of the engine that did not go to the proxy
outside() { adb pull $work/net.pcap "$capture" > /dev/null 2>&1; tcpdump -n -r "$capture" "(host 10.0.2.2 and (port 7001 or port 6969)) or port 53" 2> /dev/null | grep -c '10\.0\.2\.2\.\(7001\|6969\)\|\.test' || true; }

adb shell getprop ro.build.version.release
adb shell getconf PAGE_SIZE
before=$(outside)
on_device check jlibtorrent "'$magnet'" $work/one.bin socks:10.0.2.2:1080:tyba:secret | tee "$out/proxied.txt"
sleep 3
proxied=$(($(outside) - before))
on_device leak jlibtorrent "'$magnet'" 6 socks:10.0.2.2:1081 blocked | tee "$out/down.txt"
sleep 3
down=$(($(outside) - before - proxied))
on_device check jlibtorrent "'$magnet'" $work/one.bin direct | tee "$out/direct.txt"
sleep 3
direct=$(($(outside) - before - proxied - down))
echo "outside the route: proxy $proxied, proxy down $down; without a proxy $direct"
grep -q PASS "$out/proxied.txt"
grep -q PASS "$out/direct.txt"
[ "$proxied" -eq 0 ] && [ "$down" -eq 0 ] && [ "$direct" -gt 0 ]
