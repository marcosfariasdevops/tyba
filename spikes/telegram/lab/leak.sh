#!/bin/sh
# Lists every address the spike tries to reach, by watching its system calls. No root, no sign-in. Needs strace.
# Usage: sh leak.sh <case> [seconds]   (cases: direct proxy proxydown blocked switch unguarded)
set -eu
lab=$(cd "$(dirname "$0")" && pwd)
case=$1 seconds=${2:-8}
mkdir -p "$lab/../work"
out=$(cd "$lab/../work" && pwd)/leak-$case
# why: a port per case, so the cases can run at the same time
case $case in proxy) port=1981 ;; proxydown) port=1982 ;; switch) port=1983 ;; *) port=1984 ;; esac
socks=socks:127.0.0.1:$port:tyba:secret helper= define=
proxy() { python3 -I "$lab/socks.py" "127.0.0.1:$port" 127.0.0.1 tyba:secret noudp > "$out.proxy" 2>&1 & helper=$!; sleep 1; }
case $case in
    direct) routes=direct ;;
    proxy) proxy; routes=$socks ;;
    proxydown) routes=$socks ;;
    blocked) routes=blocked ;;
    switch) proxy; routes="$socks blocked $socks" ;;
    unguarded) proxy; routes=$socks define=-Dspike.guarded=false ;;
esac
# shellcheck disable=SC2086 # the routes are words
timeout 90 strace -f -qq -e trace=connect,sendto,sendmsg,sendmmsg -e signal=none -o "$out.trace" sh "$lab/../run.sh" $define offline "$seconds" $routes > "$out.log" 2>&1 || true
[ -z "$helper" ] || kill "$helper"
echo "== $case"
grep -E 'link|_ms|route|refused|rror' "$out.log" | sed 's/^/   /'
echo "   addresses reached for:"
grep -oE 'sin6?_port=htons\([0-9]+\).*(inet_addr\("[^"]*"\)|inet_pton\(AF_INET6, "[^"]*")' "$out.trace" | sed -E 's/sin6?_port=htons\(([0-9]+)\).*"([^"]*)".*/\2 \1/' | sort | uniq -c | sort -rn | head -12 | sed 's/^/   /'
[ -z "$helper" ] || { echo "   asked of the proxy:"; sort "$out.proxy" | uniq -c | sort -rn | head -5 | sed 's/^/   /'; }
