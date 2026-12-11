#!/bin/sh
# Checks that the agent setup agrees with itself, so the docs stay true:
# - every directory in .agents/skills has a SKILL.md whose name is the directory's, a symlink to it in .claude/skills,
#   and a mention in AGENTS.md; .claude/skills holds nothing else
# - every hook an agent role in .claude/agents names exists
# - permissions.deny in .claude/settings.json is exactly what .antigravityignore lists, as Read rules
# Prints one line per miss and exits 1 if there is any. With --write it rewrites permissions.deny from .antigravityignore first.
# Usage: sh scripts/check/agents.sh [--write]
set -eu
cd "$(git rev-parse --show-toplevel)"

# why: Claude Code has no ignore file, only Read deny rules; deriving them keeps the two lists from drifting
expected_deny() {
    awk '
        /^[ \t]*(#|$)/ { next }
        {
            p = $0; sub(/^\*\*\//, "", p)
            dir = (p ~ /\/$/); sub(/\/$/, "", p)
            prefix = (p ~ /\//) ? "./" : "./**/"
            print "Read(" prefix p (dir ? "/**" : "") ")"
        }' .antigravityignore | sort -u
}

if [ "${1:-}" = "--write" ]; then
    deny=$(expected_deny | jq -R . | jq -s .)
    tmp=$(mktemp)
    jq --argjson d "$deny" '.permissions.deny = $d' .claude/settings.json > "$tmp" && mv "$tmp" .claude/settings.json
fi

misses=$(mktemp)
trap 'rm -f "$misses"' EXIT
miss() { echo "$1" >> "$misses"; }

for dir in .agents/skills/*/; do
    name=$(basename "$dir")
    [ -f "$dir/SKILL.md" ] || { miss "$dir: no SKILL.md"; continue; }
    [ "$(sed -n 's/^name: *//p' "$dir/SKILL.md" | head -n 1 | tr -d "'\"")" = "$name" ] || miss "$dir/SKILL.md: name is not $name"
    [ "$(readlink ".claude/skills/$name" 2>/dev/null)" = "../../.agents/skills/$name" ] || miss ".claude/skills/$name: not a symlink to ../../.agents/skills/$name"
    grep -q "\`$name\`" AGENTS.md || miss "AGENTS.md: does not mention the skill \`$name\`"
done
for entry in .claude/skills/*; do
    [ -e "$entry" ] || [ -L "$entry" ] || continue
    [ -d ".agents/skills/$(basename "$entry")" ] || miss "$entry: no skill of that name in .agents/skills"
done

for hook in $(grep -rhoE '\.claude/hooks/[A-Za-z0-9_.-]+' .claude/agents | sort -u); do
    [ -f "$hook" ] || miss ".claude/agents: names $hook, which does not exist"
done

if ! expected_deny | cmp -s - "$(jq -r '.permissions.deny[]' .claude/settings.json | sort -u | { f=$(mktemp); cat > "$f"; echo "$f"; })"; then
    miss ".claude/settings.json: permissions.deny differs from .antigravityignore, run sh scripts/check/agents.sh --write"
fi

if [ -s "$misses" ]; then
    cat "$misses"
    echo "$(wc -l < "$misses" | tr -d ' ') problems in the agent setup" >&2
    exit 1
fi
