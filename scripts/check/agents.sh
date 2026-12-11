#!/bin/sh
# Checks that the agent setup agrees with itself, so the docs stay true. Every line it prints says what is out of step and
# what to run or edit to fix it, so an agent can act on the output alone.
# - every directory in .agents/skills has a SKILL.md whose name is the directory's, a symlink to it in .claude/skills,
#   and a mention in AGENTS.md; .claude/skills holds nothing else
# - every hook an agent role in .claude/agents names exists
# - permissions.deny in .claude/settings.json is exactly what .antigravityignore lists, as Read rules
# Usage: sh scripts/check/agents.sh [--write]
# --write fixes what a script can: the skill symlinks and permissions.deny (rebuilt from .antigravityignore).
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
    mkdir -p .claude/skills
    for dir in .agents/skills/*/; do
        name=$(basename "$dir")
        ln -sfn "../../.agents/skills/$name" ".claude/skills/$name"
    done
fi

misses=$(mktemp)
want=$(mktemp)
have=$(mktemp)
trap 'rm -f "$misses" "$want" "$have"' EXIT
miss() { echo "$1" >> "$misses"; }

for dir in .agents/skills/*/; do
    dir=${dir%/}
    name=$(basename "$dir")
    if [ ! -f "$dir/SKILL.md" ]; then
        miss "$dir: no SKILL.md. Add one that starts with front matter (name: $name, description: ...), or delete the directory."
        continue
    fi
    found=$(sed -n 's/^name: *//p' "$dir/SKILL.md" | head -n 1 | tr -d "'\"")
    [ "$found" = "$name" ] || miss "$dir/SKILL.md: front matter name is '$found', the directory is '$name'. Make them equal (edit 'name:' or rename the directory)."
    [ "$(readlink ".claude/skills/$name" 2>/dev/null)" = "../../.agents/skills/$name" ] ||
        miss ".claude/skills/$name: must be a symlink to ../../.agents/skills/$name. Run: sh scripts/check/agents.sh --write"
    grep -q "\`$name\`" AGENTS.md ||
        miss "AGENTS.md: the skill \`$name\` is not listed. Add \`$name\` to the 'Skills and roles' bullet."
done
for entry in .claude/skills/*; do
    [ -e "$entry" ] || [ -L "$entry" ] || continue
    [ -d ".agents/skills/$(basename "$entry")" ] ||
        miss "$entry: has no skill of that name in .agents/skills. Skills live in .agents/skills and .claude/skills holds only symlinks to them: move the content there, or delete $entry."
done

for hook in $(grep -rhoE '\.claude/hooks/[A-Za-z0-9_.-]+' .claude/agents | sort -u); do
    [ -f "$hook" ] || miss ".claude/agents: names the hook $hook, which does not exist. Create it, or remove the reference from the agent file."
done

expected_deny > "$want"
jq -r '.permissions.deny[]' .claude/settings.json | sort -u > "$have"
if ! cmp -s "$want" "$have"; then
    miss ".claude/settings.json: permissions.deny is out of step with .antigravityignore (the lines below: '<' only in the ignore file, '>' only in the settings). Run: sh scripts/check/agents.sh --write"
    diff "$want" "$have" | sed -n 's/^\([<>]\)/    \1/p' >> "$misses" || true
fi

if [ -s "$misses" ]; then
    cat "$misses"
    echo "agents.sh: the agent setup is out of step (see above)" >&2
    exit 1
fi
