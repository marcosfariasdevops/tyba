#!/bin/sh
# Exercise the privileged workflow's inline shell without contacting GitHub.
set -eu
cd "$(dirname "$0")/../../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

awk '/^        run: \|$/ { script=1; next }
     script && /^          / { print substr($0, 11); next }
     script && NF { exit }' .github/workflows/cache-cleanup.yml > "$tmp/cleanup"
test -s "$tmp/cleanup"

cat > "$tmp/gh" <<'EOF'
#!/bin/sh
case $* in
    'pr view 42 --json state --jq .state')
        [ "$PR_STATE" != LOOKUP_ERROR ] || exit 3
        if [ "$PR_STATE" = DELETE_ERROR ]; then
            echo MERGED
        else
            printf '%s\n' "$PR_STATE"
        fi
        ;;
    'cache delete --all --ref refs/pull/42/merge --succeed-on-no-caches')
        printf '%s\n' deleted >> "$CALLS"
        [ "$PR_STATE" != DELETE_ERROR ] || exit 4
        ;;
    *) echo "Unexpected gh invocation: $*" >&2; exit 1 ;;
esac
EOF
chmod +x "$tmp/gh"
PATH="$tmp:$PATH"
export PATH

for state in OPEN CLOSED MERGED UNKNOWN LOOKUP_ERROR DELETE_ERROR; do
    rm -f "$tmp/calls"
    result=0
    PR_NUMBER=42 PR_STATE="$state" CALLS="$tmp/calls" bash -e -o pipefail "$tmp/cleanup" || result=$?
    case $state in
        CLOSED|MERGED) [ "$result" -eq 0 ] && [ "$(cat "$tmp/calls")" = deleted ] ;;
        OPEN) [ "$result" -eq 0 ] && [ ! -e "$tmp/calls" ] ;;
        UNKNOWN) [ "$result" -eq 1 ] && [ ! -e "$tmp/calls" ] ;;
        LOOKUP_ERROR) [ "$result" -eq 3 ] && [ ! -e "$tmp/calls" ] ;;
        DELETE_ERROR) [ "$result" -eq 4 ] && [ "$(cat "$tmp/calls")" = deleted ] ;;
    esac || exit 1
done
