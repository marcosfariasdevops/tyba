#!/bin/sh
# why: scripts/dev/hot.sh deletes a dir and kills processes, so it must touch only its own run and never the user's library (#1556)
# Usage: sh scripts/dev/tests/hot-test.sh
. "$(dirname "$0")/lib.sh"
mkdir -p "$tmp/tree/scripts/dev" "$tmp/bin"
cp "$scripts/dev/hot.sh" "$tmp/tree/scripts/dev/"
hot=$tmp/tree/scripts/dev/hot.sh
runs=$tmp/tree/build/hot
export TYBA_HOT_SETTLE=1 CALLS="$tmp/calls" FAKE_JAVA="$tmp/bin/java" XDG_DATA_HOME="$tmp/user"
# A java process that stays until killed, and a tyba-gradle that seeds a file and starts it, as hotSeed and hotRunAsync do
printf '#!/bin/sh\nwhile :; do sleep 0.2; done\n' > "$FAKE_JAVA"
cat > "$tmp/tree/scripts/dev/tyba-gradle" <<'EOF'
#!/bin/sh
printf '%s fixture=%s\n' "$*" "$TYBA_FIXTURE" >> "$CALLS"
case $* in
    *hotSeed*) [ -z "${SEED_FAILS:-}" ] || exit 1; mkdir -p "$XDG_DATA_HOME/tyba"; echo seeded > "$XDG_DATA_HOME/tyba/tyba.db" ;;
    *hotRunAsync*) [ -n "${APP_DIES:-}" ] || "$FAKE_JAVA" -Dcompose.reload.stdoutFile=x > /dev/null 2>&1 & ;;
esac
EOF
chmod +x "$FAKE_JAVA"
mkdir -p "$tmp/user/tyba"
echo mine > "$tmp/user/tyba/tyba.db"
# The user's own app: a java process on their data dir
"$FAKE_JAVA" -Dcompose.reload.stdoutFile=x > /dev/null 2>&1 &
own=$!
trap 'kill "$own" 2> /dev/null || true; sh "$hot" stop a > /dev/null 2>&1 || true; rm -rf "$tmp"' EXIT

sh "$hot" start a > /dev/null 2>&1 && code=0 || code=$?
expect "start exits 0 once the app is up" [ "$code" = 0 ]
expect "start seeds the throwaway dir" [ "$(cat "$runs/a/data/tyba/tyba.db" 2> /dev/null)" = seeded ]
expect "start turns the start-up refresh off" grep -q 'hotRunAsync.* fixture=1$' "$CALLS"
sh "$hot" start b > /dev/null 2>&1 && code=0 || code=$?
expect "a second run in the worktree is refused" [ "$code" = 3 ]
expect "a refused run leaves no dir" [ ! -e "$runs/b" ]

sh "$hot" stop a > /dev/null 2>&1 && code=0 || code=$?
expect "stop exits 0" [ "$code" = 0 ]
expect "stop deletes the dir" [ ! -e "$runs/a" ]
expect "stop leaves the user's app running" kill -0 "$own"
expect "the user's library is untouched" [ "$(cat "$tmp/user/tyba/tyba.db")" = mine ]

mkdir -p "$runs/a/data/tyba"
echo old > "$runs/a/data/tyba/left"
sh "$hot" start a > /dev/null 2>&1 || true
expect "start replaces what an earlier run left" [ ! -e "$runs/a/data/tyba/left" ]
sh "$hot" stop a > /dev/null 2>&1 || true

: > "$CALLS"
SEED_FAILS=1 sh "$hot" start a > /dev/null 2>&1 && code=0 || code=$?
expect "a failed seed fails the start" [ "$code" != 0 ]
expect "a failed seed opens no app" ! grep -q hotRunAsync "$CALLS"
APP_DIES=1 sh "$hot" start a > /dev/null 2>&1 && code=0 || code=$?
expect "an app that ends at start fails the start" [ "$code" = 1 ]

for name in ../x a/b '' .; do
    sh "$hot" stop "$name" > /dev/null 2>&1 && code=0 || code=$?
    expect "the name '$name' is refused" [ "$code" = 2 ]
done
finish_tests
