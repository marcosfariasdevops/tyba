#!/bin/sh
# Runs an engine in its own network namespace and lists every packet that left by another way than the route it was given.
# Usage (root, after world.sh): sh leak.sh <number 1-250> <work folder> <case> <engine> <seconds> [-Dname=value ...]
# Cases: direct proxy proxyudp proxydown blocked tunnel tunneludp tunnelfar tunneldown switch
set -eu
lab=$(cd "$(dirname "$0")" && pwd)
n=$1 work=$2 case=$3 engine=$4 seconds=$5
shift 5
out=$work/leak-$engine-$case
ns=spike$n near=10.9.$n.2 far=10.9.$n.1
mkdir -p "/etc/netns/$ns"
echo "nameserver $far" > "/etc/netns/$ns/resolv.conf"
ip netns add "$ns"
ip link add "v$n" type veth peer name eth0 netns "$ns"
ip addr add "$far/24" dev "v$n"
ip link set "v$n" up
ip -n "$ns" addr add "$near/24" dev eth0
ip -n "$ns" link set lo up
ip -n "$ns" link set eth0 up
ip -n "$ns" route add default via "$far"
socks=socks:$far:1080:tyba:secret
proxy() { python3 -I "$lab/socks.py" "$far:1080" 10.10.0.1 tyba:secret "$@" > "$out.proxy" 2>&1 & helpers="$helpers $!"; }
tunnel() {
    printf '[Interface]\nPrivateKey = %s\nAddress = 10.77.0.2/32\nDNS = 10.77.0.1\n[Peer]\nPublicKey = %s\nAllowedIPs = 0.0.0.0/0\nEndpoint = %s:%s\n[Socks5]\nBindAddress = 127.0.0.1:1080\nUsername = tyba\nPassword = secret\n' \
        "$(cat "$work/client.key")" "$(cat "$work/server.pub")" "$far" "$1" > "$out.conf"
    ip netns exec "$ns" "$lab/../tools/wireproxy" -c "$out.conf" > "$out.proxy" 2>&1 & helpers="$helpers $!"
}
helpers= allowed="host $far and tcp port 1080"
case $case in
    direct) routes=direct allowed="host 0.0.0.0" ;;
    proxy) proxy noudp; routes=$socks ;;
    proxyudp) proxy udp; routes=$socks:udp allowed="host $far and (tcp port 1080 or (udp portrange 20000-65535 and not port 53) or ip[6:2] & 0x1fff != 0)" ;;
    proxydown) routes=$socks ;;
    blocked) routes=blocked ;;
    tunnel) tunnel 51820; routes=socks:127.0.0.1:1080:tyba:secret allowed="host $far and udp port 51820" ;;
    tunneludp) tunnel 51820; routes=socks:127.0.0.1:1080:tyba:secret:udp allowed="host $far and udp port 51820" ;;
    tunnelfar) tunnel 51999; routes=socks:127.0.0.1:1080:tyba:secret allowed="host $far and udp port 51999" ;;
    tunneldown) routes=socks:127.0.0.1:1080:tyba:secret ;;
    switch) proxy noudp 0 2000000; routes="$socks blocked $socks" ;;
esac
tcpdump -Z root -U -n -i "v$n" -w "$out.pcap" '(ip or (ip6 and not icmp6)) and not igmp' 2> /dev/null & dump=$!
sleep 1
(sleep $((seconds / 2 + 3)); ip netns exec "$ns" ss -H -lntup | awk '{print "    listens", $1, $5, $7}' | cut -c1-90 > "$out.ports") &
# shellcheck disable=SC2086 # the routes are words
timeout $((seconds * 4 + 30)) ip netns exec "$ns" sh "$lab/../run.sh" -Dspike.dht=dht.test:6881 "$@" leak "$engine" \
    "$(cat "$work/leak.magnet")" "$seconds" $routes > "$out.log" 2>&1 || true
sleep 1
# shellcheck disable=SC2086 # process ids
kill $dump $helpers 2> /dev/null || true
wait 2> /dev/null || true
ip netns del "$ns"
rm -r "/etc/netns/$ns"
echo "== $engine $case: $(tcpdump -r "$out.pcap" 2> /dev/null | wc -l) packets, $(tcpdump -n -r "$out.pcap" "not ($allowed)" 2> /dev/null | wc -l) outside the route"
grep '^step.*got' "$out.log" || tail -3 "$out.log"
tcpdump -n -q -r "$out.pcap" "not ($allowed) and src host $near" 2> /dev/null | awk '{sub(/:$/, "", $5); print "   ", $5, $6}' | sort | uniq -c | sort -rn | head -12
grep -v "$(printf '127\.0\.0\.1:\|\[::1\]:')" "$out.ports" || true
