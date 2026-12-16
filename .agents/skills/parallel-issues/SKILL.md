---
name: parallel-issues
description: Work several issues, tickets or tasks at once with subagents, one worktree and pull request per unit, planned so parallel units do not touch the same files and CI is not flooded. Use when the user asks to solve, implement or fix two or more issues in one go ("let's solve issues 485, 494 and 500", "do these tickets", "work through this backlog in parallel"), or to orchestrate subagents over several issues. Not for a single issue.
---

# parallel-issues

You are the coordinator. Agents write the code; you plan, ask, spawn, watch and report. All paths below are relative to this skill's directory.

The costs this skill avoids, in order: CI rounds spent on code that does not compile, CI runs on half-done work, merge conflicts between parallel branches, design questions found halfway, and every agent polling CI on its own.

## Steps

1. **Read the repo's rules.** Read `AGENTS.md`, `GEMINI.md`, `CLAUDE.md` and `CONTRIBUTING.md` where they exist, and the user's global instructions. Write a short repo card in the scratchpad (`card.md`) with:
   - the forge CLI (`gh`, `tea`, `glab`) and how an issue, a pull request and a title edit are made;
   - branch naming, the integration branch, worktree location, files to copy into a worktree (`local.properties`, `.env.example`...);
   - the gate: CI, a local command, or both; how many CI jobs run at once; how a pull request keeps CI off unfinished work (a `WIP:` title, a draft, nothing);
   - the cheap local checks allowed before a push (format, compile of the touched module, the tests changed) and any limit on local builds (a lock, a wrapper, memory);
   - the subagent model the user prefers, and the reviewer agent if the repo has one.
   Done when every line has an answer or "none".

2. **Collect the issues and existing work.** Read each issue with its comments. Search local and remote branches, worktrees, stashes and open pull requests for each number. Existing work is continued, not redone. Done when each issue is new, in progress (with its branch) or already done (skip it and say so).

3. **Size and footprint each issue.** For each issue, list the files it will most likely change and a size: `s` (one file or a few lines), `m`, `l`. Use read-only search agents in parallel for more than a few issues. An issue that is really a list of items (a follow-up batch) stays one unit unless its items touch disjoint areas. Write `units.json`:

   ```json
   {"units": [{"id": "485", "title": "context menus", "size": "m", "files": ["ui/src/Menus.kt"], "after": []}]}
   ```

   `after` lists units that must merge first. Done when every issue has files and a size.

4. **Plan.**

   ```sh
   python3 scripts/plan.py units.json [--max-parallel N] [--module-depth D] [--max-group N] [--no-group] [--shared-ok FILE] [--json]
   ```

   It groups small units that touch the same module into one pull request (one CI run instead of several), then splits the rest into waves where no two units share a file, at most `--max-parallel` per wave (default 3, fixed: set it to the CI job slots or the machine's memory when they allow fewer or more). `--max-group` caps the small units in one grouped pull request (default 3), and `--json` prints the groups and waves as JSON instead of text. Read the reasons it prints. When one hot file makes the waves serial, pick with the user: serial waves; one agent doing those units in sequence on one branch; or parallel with `--shared-ok FILE` when the edits are in separate parts of it, and the later branches merge the integration branch on a conflict. Done when you have the waves and the groups, and have dropped a group the user would want reviewed apart.

5. **Ask every design question now.** Go through each unit for choices the issue leaves open (UI layout, naming, behaviour on edge cases, "needs a design call"). Ask them all in one batch, with a recommendation for each, before any agent starts, together with the priority for the run (finish fast, or take the time each unit needs) and any real limit, which go on each brief's `Priority:` line. Agents never stop to ask. Done when every open choice has an answer, or the unit is dropped from the run.

6. **Spawn the wave.** For each unit of the first wave:
   - make the worktree and branch yourself, from the integration branch, and copy the files the card lists;
   - start one agent with the brief in `references/brief.md`, filled from the card, the issue and the user's answers.
   Start them in one message so they run in parallel. Tell the user what runs, and when you will report. Done when every agent of the wave has started.

7. **Watch, do not poll per agent.** When an agent reports its pull request ready, add it to one watcher running in the background (in Claude Code, under a Monitor):

   ```sh
   python3 scripts/watch.py <pr> [<pr> ...] [--interval 60] [--remote origin] [--settled | --once]
   ```

   It prints one line per change of a pull request's CI state or title and exits when every pull request has merged or closed (`--settled` exits once none is pending; `--once` prints the current state and exits). On `failure`: read the failing job's log as the card says, and resume the agent that owns the pull request with the failing check and its log excerpt; it fixes, runs the cheap checks, pushes once. Review before CI where the repo keeps CI off unfinished work: when an agent reports its branch pushed and still unfinished, start the reviewer on it, resume the agent with every finding (nits included) to apply in one push, and only then have it mark the pull request ready, so CI runs once with everything in it; the next review round, which checks the fixes, runs in parallel with that CI run. Where the repo has no such state, start the reviewer when the pull request is marked ready, in parallel with CI. A nit found on a pull request that is already ready and green gets no push of its own: it rides on a push that happens anyway (a CI failure, a conflict, a blocking finding), or goes to a follow-ups issue or the next pull request that touches the file. Done when every pull request of the wave is green and reviewed, or blocked with a stated reason.

8. **Next wave.** The user merges; you never merge. Start wave n+1 from the updated integration branch once the wave it overlaps with has merged. Done when every wave has run.

9. **Report.** One table: issue, pull request, CI, review, anything left undone or decided by an agent, and the harness problems the agents reported. Then one consolidated manual test list for everything that landed. Done when the user has both.

## Stopping

On "stop": stop every agent and the watcher at once, then list for each unit what exists (pull request, pushed commits, uncommitted work in its worktree). Put `WIP:` back (or turn the pull request to draft) on any open pull request that is not ready, so CI does not run half-done work.

## Rules for every agent

- Works only in its worktree; never switches branches in a shared checkout; never merges.
- Opens its pull request at the first push, marked unfinished (`WIP:` title or draft) where the repo has a way that keeps CI off.
- Before marking it ready: the repo's format command, a compile of each touched module and the tests it added or changed pass locally, through the repo's build wrapper or lock if it has one. Not the whole suite when CI is the gate.
- Pushes once per round of fixes, since a newer push usually cancels the running CI job.
- Where the repo keeps CI off unfinished work, pushes still unfinished, reports and stops; the coordinator resumes it with the review findings, it applies them in one push and marks the pull request ready. Elsewhere it marks the pull request ready, reports and stops. It never polls CI; the coordinator resumes it on a failure.
