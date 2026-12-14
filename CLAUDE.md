@AGENTS.md

# Claude Code

The rest of this file applies to Claude Code only. `AGENTS.md`, imported above, holds the rules for every tool.

## Delegation

The main session plans, coordinates and checks results. It delegates work that would fill its context with file dumps or logs, and work that can run in parallel. The table is the instruction for which agent, model and reasoning effort each kind of work gets: pass `model` and `effort` on the Agent call as listed, without asking.

| Work | Agent | Model | Effort |
|---|---|---|---|
| Find where something lives across many files; map a feature before changing it | `Explore` | its own (haiku) | its own (low) |
| Read a web page or external docs | `web-fetch`; Claude Code questions: `claude-code-guide` | default | default |
| Mechanical change from an exact spec: rename, move files to a feature package, update docs, fix a lint finding | `general-purpose` | haiku | low |
| Bounded change in one area with a known interface: a screen on an existing ViewModel, a repository over a DAO, a script fix | `general-purpose` | sonnet | medium |
| Change that needs design: across modules, concurrency and coroutines, sync, Room migrations, the player engines, security | `general-purpose` | opus | high |
| TDD red, then green | `test-writer`, then `implementer`, each in its worktree from `scripts/dev/tdd-worktree.sh` | their own (sonnet) | their own (medium) |
| Review a pushed draft pull request | the agent `sh scripts/dev/review-tier.sh --pr <n>` names (`pr.sh` prints it): `reviewer-light`, `reviewer` or `reviewer-deep`; none for `skip` | its own (sonnet; opus; opus) | its own (low; medium; xhigh) |
| Plan a feature or an ADR before writing code | `Plan` | opus | high |
| Two or more issues at once | the `parallel-issues` skill | per unit, from this table | per unit |

- Do not delegate a lookup whose file you already know, a change of a few tool calls, or an edit whose context is already in the session.
- A subagent knows only its prompt and these files. Give it the issue number, the worktree path, the files or directories in scope, what is already ruled out, how to check the result (the draft pull request's CI, `sh scripts/dev/ci.sh <n>`) and what to report back.
- An agent that writes files works in its own worktree (`sh scripts/dev/start.sh <n>`), never in a checkout another agent uses.
- Independent agents start in one message, so they run in parallel. Keep CI in mind: every push runs it, so batch a unit's fixes into one push.
- When an agent fails the same task twice, run it again one row up (sonnet to opus, effort one level higher) instead of a third try at the same level.
- A multi-agent Workflow runs only when the person asks for one.

## Long jobs

A job that takes more than about two minutes (the Flatpak build, a `tyba-gradle` compile, `sh scripts/dev/ci.sh <n>` waiting for CI) runs in the background. Say in one line what runs and when you will report, then wait for its notification with one blocking wait; never poll the same command in a loop.

## Context

- A directory's `AGENTS.md` loads when the Read, Edit or Write tool first touches a file in that directory; `cat` or `grep` through Bash does not load it. Open the first file of a module with Read.
- Read long output (Gradle, CI logs, `gh run view --log-failed`) through `grep`, `tail` or a script that prints only the answer, not whole.

## Hooks

These enforce rules instead of relying on this file. A denial is the rule working: change the approach, never work around it.

- `.claude/hooks/gradle-guard.sh`: denies a local Gradle run of `build`, tests, `check`, spotless, detekt, lint or coverage (CI is the only gate). Compile tasks through `tyba-gradle` pass.
- `.claude/hooks/agent-guard.sh`: holds the `Explore`, `reviewer` (each tier), `test-writer` and `implementer` agents to their roles.
- `.claude/hooks/session-start.sh`: lists merged branches and worktrees left on disk at the start of a session.
