#!/bin/sh
# The real window, player included, from the installed Tyba Flatpak on a throwaway data dir. The offscreen journey cannot show
# the window frame, tray, mpv playback or real fonts; this can. It runs the INSTALLED build: 'doctor' says which one.
# Usage: live.sh start <name>          foreground: run it from a call with a short timeout so it moves to the background
#        live.sh doctor <name>         is this instance ours, up, healthy, and which build is it?
#        live.sh shot <name> <label>   screenshot of the active window to build/verify/live-<name>/<label>.png
#        live.sh stop <name>           kills only the instance on this data dir, removes the data dir, keeps the screenshots
#        live.sh install               builds this checkout into the user's Flatpak (REPLACES their installed Tyba: ask first)
set -eu
APP=io.gitlab.marcosfariasdev.tyba
root="$(cd "$(dirname "$0")/../../../.." && pwd)"
usage() { sed -n '4,8p' "$0" >&2; exit 2; }
[ $# -ge 1 ] || usage
if [ "$1" = install ]; then
  cd "$root"
  [ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
  exec flock /tmp/tyba-gradle.lock sh scripts/package/flatpak.sh --no-run
fi
[ $# -ge 2 ] || usage
dir="$root/build/verify/live-$2"
data="$dir/data"
# why: the JVM runs inside bwrap under a launcher, so no process name is ours; the data dir in its environment is
pids() {
  for p in $(pgrep -u "$(id -u)"); do
    { tr '\0' '\n' < "/proc/$p/environ"; } 2>/dev/null | grep -qx "XDG_DATA_HOME=$data" && echo "$p"
  done
  return 0
}
case "$1" in
  start)
    [ -z "$(pids)" ] || { echo "live-$2 is already running (pids $(pids | tr '\n' ' '))" >&2; exit 3; }
    mkdir -p "$data"
    flatpak info --user "$APP" | grep -E 'Version|Date' > "$dir/build"
    echo "starting live-$2 ($(tr -s ' ' < "$dir/build" | tr '\n' ' ')), data $data"
    # why: flatpak run sets XDG_DATA_HOME to ~/.var/app/<id>/data after --env, which would open the user's real library; set it inside instead
    exec flatpak run --user --filesystem="$dir" --command=sh "$APP" -c 'XDG_DATA_HOME="$1" exec tyba' sh "$data" ;;
  doctor)
    ps="$(pids | tr '\n' ' ')"
    [ -n "$ps" ] || { echo "DOWN: nothing runs on $data"; exit 1; }
    echo "pids $ps"
    tr -s ' ' < "$dir/build"
    echo "checkout HEAD $(git -C "$root" log -1 --format='%h %ci')"
    [ -f "$data/tyba/tyba.db" ] && echo "library $data/tyba/tyba.db" || { echo "NOT READY: no library yet"; exit 1; }
    crashes="$(find "$data/tyba/crashes" -name 'crash-*' 2>/dev/null | head -5)"
    [ -z "$crashes" ] && echo "no crash reports" || { echo "CRASH REPORTS:"; echo "$crashes"; exit 1; } ;;
  shot)
    [ $# -ge 3 ] || usage
    [ -n "$(pids)" ] || { echo "DOWN: nothing to shoot" >&2; exit 1; }
    spectacle -b -n -a -o "$dir/$3.png" && echo "$dir/$3.png" ;;
  stop)
    for p in $(pids); do kill "$p" 2>/dev/null || true; done
    i=0; while [ -n "$(pids)" ] && [ $i -lt 20 ]; do sleep 0.5; i=$((i+1)); done
    rm -rf "$data"
    echo "stopped live-$2; evidence kept in $dir" ;;
  *) usage ;;
esac
