#!/bin/sh
# Checks that the agent setup agrees with itself, so the docs stay true. Every line it prints says what is out of step and
# what to run or edit to fix it, so an agent can act on the output alone.
# - every directory in .agents/skills has a SKILL.md whose name is the directory's, a symlink to it in .claude/skills,
#   and a mention in AGENTS.md; .claude/skills holds nothing else
# - every role in .agents/roles has its Claude Code agent in .claude/agents, generated from it, and nothing else is there
# - every hook an agent role in .claude/agents names exists
# - permissions.deny in .claude/settings.json is exactly what .antigravityignore lists, as Read rules
# - every role also has its Codex agent in .codex/agents/<name>.toml and its Antigravity subagent in .agents/agents/<name>.md,
#   generated from it, and nothing else is there
# - every nested AGENTS.md has an Antigravity glob rule in .agents/rules that includes it, generated, and nothing else is there
# - CLAUDE.md starts by importing AGENTS.md, since Claude Code reads AGENTS.md on its own only when there is no CLAUDE.md
# Usage: sh scripts/check/agents.sh [--write]
# --write fixes what a script can: the skill symlinks, permissions.deny (rebuilt from .antigravityignore), .claude/agents,
# .codex/agents, .agents/agents and .agents/rules
# (rebuilt from .agents/roles).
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

# why: a role is a plain prompt any tool can follow; Claude Code needs its own front matter (model, effort, tools, hook), added here
claude_agent() {
    awk '
        NR == 1 && $0 == "---" { infront = 1; next }
        infront && $0 == "---" { infront = 0; body = 1
            print "---"; print name; print description; print model; if (effort != "") print effort; print tools
            matcher = (guard == "read-only" || guard == "reviewer") ? "Bash|Write|Edit|MultiEdit|NotebookEdit" : "Read|Grep|Glob|Edit|Write|MultiEdit|NotebookEdit|Bash"
            print "hooks:"; print "  PreToolUse:"; print "    - matcher: \"" matcher "\""; print "      hooks:"; print "        - type: command"
            print "          command: sh \"$CLAUDE_PROJECT_DIR/.claude/hooks/agent-guard.sh\" " guard
            print "---"; next }
        infront && /^name:/ { name = $0 }
        infront && /^description:/ { description = $0 }
        infront && /^model:/ { model = $0 }
        infront && /^effort:/ { effort = $0 }
        infront && /^tools:/ { tools = $0 }
        infront && /^guard:/ { guard = $2 }
        body { print }
    ' "$1"
}

# why: Codex reads its custom agents from .codex/agents as TOML; it takes the role's prompt and effort, and keeps the person's own
# model, since a role's model names a Claude model
codex_agent() {
    awk '
        NR == 1 && $0 == "---" { infront = 1; next }
        infront && $0 == "---" { infront = 0; body = 1
            print "# Generated from .agents/roles by scripts/check/agents.sh --write: edit the role, not this file."
            print "name = \"" name "\""; print "description = \"" description "\""
            if (effort != "") print "model_reasoning_effort = \"" effort "\""
            print "developer_instructions = \x27\x27\x27"; next }
        infront && /^name:/ { sub(/^name: */, ""); name = $0 }
        infront && /^description:/ { sub(/^description: */, ""); gsub(/\\/, "\\\\"); gsub(/"/, "\\\""); description = $0 }
        infront && /^effort:/ { sub(/^effort: */, ""); effort = $0 }
        body { print }
        END { print "\x27\x27\x27" }
    ' "$1"
}

# why: Antigravity reads subagents from .agents/agents. Tool names are only those its subagents page documents, since an unknown one
# can hang the subagent; a read-only role gets no edit tools, the reviewer only write_file for its review body, and haiku maps to its flash tier, the rest inherit the main model
antigravity_agent() {
    awk '
        NR == 1 && $0 == "---" { infront = 1; next }
        infront && $0 == "---" { infront = 0; body = 1
            print "---"; print name; print "description: \"" description "\""
            if (model == "haiku") print "model: flash"
            if (guard == "read-only") print "tools: [read_file, send_message]"
            else if (guard == "reviewer") print "tools: [read_file, write_file, run_command, send_message]"
            else print "tools: [read_file, edit_file, write_file, run_command, send_message]"
            print "---"
            print "<!-- Generated from .agents/roles by scripts/check/agents.sh --write: edit the role, not this file. -->"; next }
        infront && /^name:/ { name = $0 }
        infront && /^description:/ { sub(/^description: */, ""); gsub(/\\/, "\\\\"); gsub(/"/, "\\\""); description = $0 }
        infront && /^model:/ { model = $2 }
        infront && /^guard:/ { guard = $2 }
        body { print }
    ' "$1"
}

# why: Antigravity reads no rules below the workspace folder, so each nested AGENTS.md reaches it as a glob rule that includes the file
# why: tracked files only, so build outputs and worktrees never count; git add a new nested AGENTS.md before --write
nested_agents() { git ls-files '*/AGENTS.md' | grep -v '^\.agents/'; }
rule_name() { printf '%s' "${1%/AGENTS.md}" | sed 's|^\.||; s|/|-|g'; }
antigravity_rule() {
    dir=${1%/AGENTS.md}
    printf -- '---\ntrigger: glob\nglobs: "%s/**"\n---\n' "$dir"
    printf '<!-- Generated from %s by scripts/check/agents.sh --write: edit that file, not this one. -->\n' "$1"
    printf '@[%s](../../%s)\n' "$1" "$1"
}

if [ "${1:-}" = "--write" ]; then
    for role in .agents/roles/*.md; do
        agent=$(sed -n 's/^name: *//p' "$role" | head -n 1)
        claude_agent "$role" > ".claude/agents/$agent.md"
        mkdir -p .codex/agents
        codex_agent "$role" > ".codex/agents/$agent.toml"
        mkdir -p .agents/agents
        antigravity_agent "$role" > ".agents/agents/$agent.md"
    done
    mkdir -p .agents/rules
    for file in $(nested_agents); do
        antigravity_rule "$file" > ".agents/rules/$(rule_name "$file").md"
    done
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

for role in .agents/roles/*.md; do
    agent=$(sed -n 's/^name: *//p' "$role" | head -n 1)
    [ -n "$agent" ] && grep -q '^guard: ' "$role" || { miss "$role: the front matter needs name: and guard: (read-only, reviewer, test-writer or implementer)."; continue; }
    claude_agent "$role" | cmp -s - ".claude/agents/$agent.md" ||
        miss ".claude/agents/$agent.md: out of step with $role (edit the role, never the agent file). Run: sh scripts/check/agents.sh --write"
done
for role in .agents/roles/*.md; do
    agent=$(sed -n 's/^name: *//p' "$role" | head -n 1)
    codex_agent "$role" | cmp -s - ".codex/agents/$agent.toml" ||
        miss ".codex/agents/$agent.toml: out of step with $role (edit the role, never the agent file). Run: sh scripts/check/agents.sh --write"
done
for role in .agents/roles/*.md; do
    agent=$(sed -n 's/^name: *//p' "$role" | head -n 1)
    antigravity_agent "$role" | cmp -s - ".agents/agents/$agent.md" ||
        miss ".agents/agents/$agent.md: out of step with $role (edit the role, never the agent file). Run: sh scripts/check/agents.sh --write"
done
for agent in .agents/agents/*.md; do
    [ -e "$agent" ] || continue
    grep -qx "name: $(basename "$agent" .md)" .agents/roles/*.md || miss "$agent: no role in .agents/roles has this name. Delete $agent, or add the role and run: sh scripts/check/agents.sh --write"
done
for agent in .codex/agents/*.toml; do
    [ -e "$agent" ] || continue
    grep -qx "name: $(basename "$agent" .toml)" .agents/roles/*.md || miss "$agent: no role in .agents/roles has this name. Delete $agent, or add the role and run: sh scripts/check/agents.sh --write"
done
for file in $(nested_agents); do
    antigravity_rule "$file" | cmp -s - ".agents/rules/$(rule_name "$file").md" ||
        miss ".agents/rules/$(rule_name "$file").md: missing or out of step with $file. Run: sh scripts/check/agents.sh --write"
done
for rule in .agents/rules/*.md; do
    [ -e "$rule" ] || continue
    nested_agents | grep -q . && for file in $(nested_agents); do [ "$rule" = ".agents/rules/$(rule_name "$file").md" ] && continue 2; done
    miss "$rule: no nested AGENTS.md generates it. Delete it, or put the rule in the directory's AGENTS.md."
done
for agent in .claude/agents/*.md; do
    [ -e "$agent" ] || continue
    name=$(basename "$agent" .md)
    grep -qx "name: $name" .agents/roles/*.md || miss "$agent: no role in .agents/roles has this name. Move its prompt to .agents/roles/ and run: sh scripts/check/agents.sh --write, or delete $agent."
done

for hook in $(grep -rhoE '\.claude/hooks/[A-Za-z0-9_.-]+' .claude/agents | sort -u); do
    [ -f "$hook" ] || miss ".claude/agents: names the hook $hook, which does not exist. Create it, or remove the reference from the agent file."
done

[ "$(head -n 1 CLAUDE.md 2>/dev/null)" = "@AGENTS.md" ] ||
    miss "CLAUDE.md: its first line must be @AGENTS.md, or Claude Code stops reading AGENTS.md. Put the import back on line 1."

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
