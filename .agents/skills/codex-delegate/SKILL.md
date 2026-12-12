---
name: codex-delegate
description: Hand bounded coding tasks from Claude Code to OpenAI Codex through codex exec, held to a file scope it may write and read, at a model and reasoning effort picked from the task's tier (easy, medium, hard), with Claude planning, writing the handoff, and reviewing the result, and every run recorded in a ledger in the repository so the same task can be rerun with other settings and compared. Use when the user wants Claude as planner or orchestrator and Codex as implementer, asks to "delegate to Codex", "send this to Codex", "let Codex implement it", or to split work between Claude and Codex by difficulty. Not for a second opinion on a diff (use /codex:review or /codex:adversarial-review).
---

# codex-delegate

Claude plans, writes the handoff and reviews; Codex writes the code. Codex is the implementer only: reasoning, design and diagnosis stay with Claude, so no tier uses Codex's top reasoning model, and a hard task reaches Codex as an implementation plan, not as an open question. Paths below are relative to this skill's directory. Needs the Codex CLI (`codex` on `PATH`, logged in) and Python 3.11 or later; a `--background` run also needs the Codex plugin for Claude Code (`openai/codex-plugin-cc`, checked with `/codex:setup`) and Node.

## Tiers

| Tier | Task | Default model, effort |
| --- | --- | --- |
| `easy` | Mechanical, one or two files, the change is spelled out: rename, typo, string, format, a constant, a small fix with its line known. | `gpt-6.2-sol`, `low` |
| `medium` | One module, the behaviour and interface are given, tests exist or are named: a feature slice, a bug with a known cause, a refactor inside a module. | `gpt-6.2-sol`, `medium` |
| `hard` | Several modules, concurrency, data migration, security, a public API, or a change where a wrong step is costly to undo, with its design and cause already settled by Claude. | `gpt-6.2-sol`, `high` |

Pick the lowest tier that fits every line of the row; one doubt moves it up. A task too vague to write a done-when check for, or whose cause is still unknown, is not ready to delegate: Claude plans or diagnoses it first, or splits it.

The defaults come from the benchmark readings in `references/benchmarks.md`; recheck them there when a new model ships, and add the new readings as a dated section. Model names change: `python3 scripts/delegate.py --show-tiers` prints the table in effect. Override a tier in `~/.config/codex-delegate/tiers.json` (or `$CODEX_DELEGATE_TIERS`, or `--tiers`), for example `{"hard": {"model": "<model>", "effort": "xhigh"}}`; keep every tier on an implementation model. Efforts: `low`, `medium`, `high`, `xhigh`, `max`; `ultra` (hands work on to sub-agents) and `persistent` (open-ended runs) are refused, since a delegated unit is bounded. `~/.codex/models_cache.json` lists the models the account has.

## Scope, check and ledger

A writing unit should get a scope: the paths it may write and the paths it may read besides them, directories or files relative to the repository root. Give them inline (`--write <path>`, `--read <path>`, both repeatable) or by name (`--scope <name>`) from `.agent-scopes.toml` at the repository root:

```toml
[scope.android]
write = ["androidApp"]
read = ["sharedLogic", "sharedUI"]
check = "./gradlew :androidApp:compileDebugKotlin --offline -q"
```

The scope is enforced, not only asked for: the handoff states it, and the run also holds Codex to it. A permission profile (`default_permissions`, `[permissions.delegate.filesystem]`) makes only the write paths writable in the worktree, at the OS level, `apply_patch` included. Every tracked path outside `write` and `read` is denied to reads as well, so a weaker model cannot wander through the repository; top-level files stay readable, and `--no-read-block` lifts the read limit. Build outputs that already exist next to a Gradle, Node, Cargo or Python manifest stay writable. No scope keeps the plain sandbox below.

Hiding files breaks builds, so the build does not run in Codex's sandbox. `--check <cmd>` (or the scope's `check`) offers the unit's check to Codex as the `run_check` tool, an MCP server that runs that one command outside the sandbox, with no arguments from the model, and returns its exit code and last lines. Name it in the handoff as the way to verify the unit, not as a way around the scope: a model told it bypasses a limit refuses it.

After the run the script checks the result: a change outside `write` fails the unit (exit 4), and the check runs once more (exit 5 when it fails). Changes already uncommitted before the run do not count unless the run touches them again.

Every foreground run is recorded in `.agent-delegate/ledger.jsonl` in the repository: harness, model, effort, scope, read block, base commit, the handoff's hash, tokens, time, tool calls, and the guard's and the check's verdicts. The handoff itself is kept in `.agent-delegate/handoffs/<sha256>.md` (`--no-handoff` records the run without it; the repository may be public). Commit both with the unit. To compare settings on the same task:

```sh
python3 scripts/delegate.py --replay <id> [--model <m>] [--effort <e>] [--no-read-block] [--setup "npm ci"]
python3 scripts/ledger.py compare <id>
python3 scripts/ledger.py list
```

`--replay` runs the recorded handoff again in a temporary worktree at its base commit, with the top-level ignored files (`local.properties`, `.env.local`) copied in and `--setup` run first, and records the new run with `replay_of`. The other delegate skill writes the same ledger, so `compare` lines up both harnesses on one task.

## Steps

1. **Read the repo's rules.** `AGENTS.md`, `CLAUDE.md`, the user's global instructions: branches and worktrees, commit format and trailers, what must not run locally, the gate. Codex reads `AGENTS.md` itself; the handoff repeats only what it would miss (`CLAUDE.md`-only rules, the user's instructions). Done when you know where the work goes and how it is committed.

2. **Plan and split.** Break the work into units one Codex run can finish, each with the paths it writes, the paths it needs to read, and a check that proves it done (a command, for `--check`). Keep design decisions, cross-module contracts and anything the user must decide on Claude's side. Done when every unit has a tier from the table, a scope and a done-when check.

3. **Give each unit a worktree.** A unit that edits files runs in its own worktree on its own branch, made the way the repo's rules say, so parallel units and the user's checkout stay apart. Read-only units (diagnosis, research) can share one. Done when each writing unit has a path.

4. **Write the handoff.** Copy `templates/handoff.md` to the scratchpad and fill it in: goal, scope (the same write and read paths the run gets), interface, done-when check, rules, what to report. Done when someone with no access to this conversation could do the unit from the file alone.

5. **Run.**

   ```sh
   python3 scripts/delegate.py <easy|medium|hard> --prompt-file <scratchpad>/<unit>.md --cwd <worktree> \
     [--scope <name> | --write <path>... --read <path>...] [--check "<cmd>"] [--no-read-block] \
     [--model <m>] [--effort <e>] [--read-only] [--json] [--no-ledger] [--no-handoff] [--background] [--dry-run]
   ```

   This runs `codex exec` with the tier's model and effort and `approval_policy="never"`, and prints Codex's final message. Writes are allowed unless `--read-only`. Without a scope Codex runs in its `workspace-write` sandbox; with one, in the profile above. Either way it writes only the worktree (or its scope) and temp, has no network, and cannot write the repository's `.git`, so it cannot commit; it leaves its changes uncommitted. Exit 4 means a change outside the scope, exit 5 a failed check. A unit likely to run over two minutes runs in a background shell of your own, so the ledger still gets its line; tell the user what runs. `--background` hands the unit to the Codex plugin instead (follow it with `/codex:status` and `/codex:result`): the plugin cannot take a permission profile (issue #76), so it refuses a scope and records nothing. Independent units can run at once, one worktree each. Done when every run finished or was stopped.

6. **Review.** Read the uncommitted diff in the worktree (`git diff`, `git status` for new files) against the done-when check and the repo's rules; run the checks the repo allows locally. Codex's report is a claim; the diff, the guard and the check are the evidence (`python3 scripts/ledger.py show <id>`). Done when each unit is accepted or has a named failure.

7. **Escalate or fix.** A failed unit with a small, clear fix: Claude fixes it, or resumes the thread (`codex exec resume <session_id> "<fix>"` in the worktree, the id from the ledger entry). A unit that failed on understanding: rerun it fresh one tier up (`python3 scripts/delegate.py --next <tier>`) with the failure added to the handoff. Escalate once per tier; a `hard` unit that fails goes back to Claude. Done when every unit is accepted.

8. **Land and report.** Commit each accepted unit as the repo's rules say, with the trailer it asks for naming the Codex model that wrote the code, and with its `.agent-delegate/` changes (the ledger line and the handoff). Open pull requests as the rules say. Tell the user, per unit, the tier and model that did it, any escalation, and what still needs a person.

## Rules

- Never hand Codex a decision the user has not made, credentials, or a push, merge or release.
- One unit, one worktree, one Codex thread. Do not let two runs write the same files.
- Do not send Codex anything the user asked to keep private beyond what the repo already holds.
