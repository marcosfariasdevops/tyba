#!/bin/sh
# Installs a built MSI on a Windows CI runner and checks that the app opens its window, starts libmpv and makes its library.
# It replaces an installed Tyba and closes a running one, so it is not for a computer someone uses.
# Usage: sh scripts/package/msi-smoke.sh <file.msi>   (needs Git Bash)
set -eu
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
MSYS2_ARG_CONV_EXCL='*' msiexec /i "$(cygpath -w "$1")" /qn /norestart

# why: a data folder of its own, so the check starts as a first start does
LOCALAPPDATA=$(cygpath -w "$tmp")
export LOCALAPPDATA
log=$tmp/app.log
# why: a start that fails leaves the launcher's error dialog open, so the process staying alive says nothing; only the app's window has this title
window() {
  powershell -NoProfile -Command '(Get-Process Tyba -ErrorAction SilentlyContinue).MainWindowTitle' | tr -d '\r' | grep -qx Tyba
}
"$PROGRAMFILES/Tyba/Tyba.exe" >"$log" 2>&1 &
ok=1
for _ in $(seq 1 60); do
  if window; then
    sleep 8
    if window; then ok=0; fi
    break
  fi
  if grep -q 'Failed to launch JVM' "$log"; then break; fi
  sleep 1
done
taskkill //F //T //IM Tyba.exe >/dev/null 2>&1 || true
wait
if [ "$ok" != 0 ]; then echo "the app opened no window" >&2; fi
if grep -E 'UnsatisfiedLinkError|VerifyError|NoClassDefFoundError|NoSuchMethodError|libmpv did not start|Exception in thread' "$log"; then ok=1; fi
if [ ! -f "$tmp/Tyba/tyba.db" ]; then
  echo "the app made no library" >&2
  ok=1
fi
if [ "$ok" != 0 ]; then
  head -n 40 "$log" >&2
  exit 1
fi
echo "the app opened its window and made its library"
