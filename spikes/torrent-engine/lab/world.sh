#!/bin/sh
# The outside world of the leak tests, on this machine: a WireGuard server, a tracker, a DNS server and somebody who shares.
# Usage (root): sh world.sh <work folder with a.torrent> <shared folder>
set -eu
lab=$(cd "$(dirname "$0")" && pwd)
work=$1
# why: libtorrent ties its socket to one interface, so the one who shares needs an interface that others reach
ip netns add spikeworld
ip link add vworld type veth peer name eth0 netns spikeworld
ip addr add 10.10.0.2/24 dev vworld
ip link set vworld up
ip -n spikeworld addr add 10.10.0.1/24 dev eth0
ip -n spikeworld link set lo up
ip -n spikeworld link set eth0 up
ip -n spikeworld route add default via 10.10.0.2
sysctl -qw net.ipv4.ip_forward=1
wg genkey | tee "$work/server.key" | wg pubkey > "$work/server.pub"
wg genkey | tee "$work/client.key" | wg pubkey > "$work/client.pub"
setsid -f wireguard-go -f wgspike > "$work/wg.log" 2>&1
sleep 1
wg set wgspike listen-port 51820 private-key "$work/server.key" peer "$(cat "$work/client.pub")" allowed-ips 10.77.0.2/32
ip addr add 10.77.0.1/24 dev wgspike
ip link set wgspike up
# why: the one on this side only answers DNS, for the namespaces and for the tunnel
setsid -f python3 -I "$lab/tracker.py" 0.0.0.0 10.10.0.1:7001 10.10.0.1 > "$work/world-dns.log" 2>&1
setsid -f ip netns exec spikeworld python3 -I "$lab/tracker.py" 0.0.0.0 10.10.0.1:7001 > "$work/world-tracker.log" 2>&1
setsid -f ip netns exec spikeworld sh "$lab/../run.sh" seed "$2" "$work/a.torrent" 10.10.0.1:7001 0 x > "$work/world-seed.log" 2>&1
