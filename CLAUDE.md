@AGENTS.md

# Claude Code

The rest of this file applies to Claude Code only. `AGENTS.md`, imported above, holds the rules for every tool.

## Delegation

Delegate when it pays: when the work's output (file dumps, logs, a web page) would fill the session, when units can run in parallel, or when a role must not see something (TDD, review). Otherwise do it in the session: a specialist's fact-finding that the session then repeats costs more than doing it once. When you delegate, the table gives the default agent, model and effort; pass `model` and `effort` on the Agent call without asking, and pick another row when the work fits it better.

| Work | Agent | Model | Effort |
|---|---|---|---|
| Sweep many files when only the conclusion matters (where something lives, every caller of an API) | `Explore` | its own (haiku) | its own (low) |
| Read a web page or external docs | `web-fetch`; Claude Code questions: `claude-code-guide` | default | default |
| Mechanical change from an exact spec: rename, move files to a feature package, update docs, fix a lint finding | `general-purpose` | haiku | low |
| Bounded change in one area with a known interface: a screen on an existing ViewModel, a repository over a DAO, a script fix | `general-purpose` | sonnet | medium |
| Change that needs design: across modules, concurrency and coroutines, sync, Room migrations, the player engines, security | `general-purpose` | opus | high |
| TDD red, then green | `test-writer`, then `implementer`, each in its worktree from `scripts/dev/tdd-worktree.sh` | their own (sonnet) | their own (medium) |
| Review a pushed draft pull request | the agent `sh scripts/dev/review-tier.sh --pr <n>` names (`pr.sh` prints it): `reviewer-light`, `reviewer` or `reviewer-deep`; none for `skip` | its own (sonnet; opus; opus) | its own (low; medium; xhigh) |
| Plan a feature or an ADR before writing code | `Plan` | opus | high |
| Two or more issues at once | the `parallel-issues` skill | per unit, from this table | per unit |

- Keep in the session a lookup whose file you already know, mapping code you are about to change yourself, a change of a few tool calls, and an edit whose context is already in the session.
- A subagent knows only its prompt and these files. Give it the issue number, the worktree path, the files or directories in scope, what is already ruled out, how to check the result (the draft pull request's CI, `sh scripts/dev/ci.sh <n>`) and what to report back.
- An agent that writes files works in its own worktree (`sh scripts/dev/start.sh <n>`), never in a checkout another agent uses.
- Independent agents start in one message, so they run in parallel. Keep CI in mind: every push runs it, so batch a unit's fixes into one push.
- When an agent fails the same task twice, or its work looks shallow, run it again one row up (sonnet to opus, effort one level higher) instead of adding instructions or a third try at the same level.
- Tell an agent whether to finish fast or to use the time it needs, and the real limit if there is one (a CI slot, a deadline); do not invent a budget.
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
