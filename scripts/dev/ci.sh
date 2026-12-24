#!/bin/sh
# Waits for a pull request's CI and prints the result, so an agent runs one command instead of polling gh (#694).
# Exits 0 when every check passed (or was skipped), 1 when one failed or was cancelled; for each failed job it prints the job's
# name and link, then a bounded summary of its failed steps' log. Run it in the background (in Claude Code, under a Monitor) on a long run.
# Usage: sh scripts/dev/ci.sh [--full-log] [<pr>]   (default: the current branch's pull request)
#   CI_INTERVAL   seconds between polls (default 60: the GitHub API quota is shared by every agent, #1550)
#   CI_LOG_LINES  print the last N lines per job instead of a summary
set -eu
interval=${CI_INTERVAL:-60}
full_log=
if [ "${1:-}" = --full-log ]; then
    full_log=1
    shift
fi
case "${1:-}" in
    -*)
        echo "usage: sh scripts/dev/ci.sh [--full-log] [<pr>]" >&2
        exit 2 ;;
esac
pr=${1:-}
[ -n "$pr" ] || pr=$(gh pr view --json number | jq -r .number)

said=
while :; do
    # why: gh exits non-zero while a check is pending or failed, and with no JSON before the first check is reported;
    # review and review-gate run in parallel with CI and stay failing until a reviewer posts a verdict, so exclude them here
    raw=$(gh pr checks "$pr" --json name,bucket,link 2> /dev/null || true)
    checks=$(printf '%s' "$raw" | jq -c '[.[] | select(.name != "review" and .name != "review-gate")]' 2> /dev/null || true)
    # why: a gate waiting behind the one that runs on a milestone's branch reports no job, while CodeQL's checks already passed (#1546),
    # so only the required check job, which ends last, says that the gate ran
    if printf '%s' "$checks" | jq -e 'any(.[]; .name == "check") and all(.[]; .bucket != "pending")' > /dev/null 2>&1; then
        break
    fi
    [ -n "$said" ] || { echo "ci.sh: waiting for the checks of #$pr"; said=1; }
    sleep "$interval"
done

failed=$(printf '%s' "$checks" | jq -r '.[] | select(.bucket == "fail" or .bucket == "cancel") | "\(.name) \(.link)"')
# why: the required check job only sums up the others, so its log says nothing when another job failed too
[ "$(printf '%s\n' "$failed" | wc -l)" -gt 1 ] && aggregate=check || aggregate=
if [ -z "$failed" ]; then
    echo "ci.sh: #$pr passed ($(printf '%s' "$checks" | jq -r '[.[] | select(.bucket == "pass") | .name] | join(", ")'))"
    exit 0
fi
# Prefer the first distinct diagnostics, with a short tail for unfamiliar output.
format_log() {
    if [ -n "$full_log" ]; then
        cat
    elif [ -n "${CI_LOG_LINES:-}" ]; then
        tail -n "$CI_LOG_LINES"
    else
        awk '
            NF {
                line = length($0) > 400 ? substr($0, 1, 397) "..." : $0
                tail[count++ % 8] = line
                if (diagnostics < 8 && tolower($0) ~ /(^|[[:space:]])(e:|error[: ]|fatal[: ]|failed:|failure:|caused by:|execution failed for task)|[[:alnum:]_.]+(exception|error):/ && !(line in seen)) {
                    print line
                    seen[line] = 1
                    diagnostics++
                }
            }
            END {
                if (!diagnostics)
                    for (i = count > 8 ? count - 8 : 0; i < count; i++)
                        print tail[i % 8]
            }'
    fi
}

printf '%s\n' "$failed" | while read -r name link; do
    echo "FAIL $name $link"
    job=$(printf '%s' "$link" | sed -n 's|.*/job/\([0-9][0-9]*\).*|\1|p')
    # why: each log line starts with the job and step names, which repeat on every line
    [ -n "$job" ] && [ "$name" != "$aggregate" ] || continue
    esc=$(printf '\033')
    gh run view --job "$job" --log-failed 2>&1 | cut -f 3- | sed -e "s/$esc\\[[0-9;]*m//g" -e 's/\^\[\[[0-9;]*m//g' | format_log | sed 's/^/    /'
done
exit 1
