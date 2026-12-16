# Agent brief

Fill every `<...>` from the repo card, the issue and the user's answers, and drop the lines that do not apply. Keep it a brief: the agent reads the repo's own rules itself.

```
Solve issue #<n> "<title>" in <repo>.

Issue: <the issue text, or the part of a batch this unit owns>
Decisions already made by the user: <answers from the design questions; "none">
Priority: <"finish fast: the smallest change that closes the issue" or "take the time it needs: cover the edge cases">; limits: <real ones only, a CI slot or a deadline; "none">
Also in this pull request: <grouped issues, each with its own Closes line; "none">
Likely files: <footprint from units.json>. Other agents are working in parallel on <their files>: do not edit those; if you must, say so in your report.

Worktree: <path> (branch <branch>, from <integration branch>). Work only there.
Read <AGENTS.md / GEMINI.md / CLAUDE.md / CONTRIBUTING.md> first and follow them; they win over this brief.

Steps:
1. Implement with tests where the behaviour is testable. Commit per step, <commit convention>, <attribution line>.
2. At the first push, open the pull request: <forge command>, title "<WIP: prefix or draft flag> <conventional title>", body with "Closes #<n>", what changed and how to test it by hand, ending with <PR attribution line>.
3. Ready check, after the last commit: <format command>; <compile command for each touched module>; <command to run only the tests you added or changed>. Fix until they pass. Do not run the whole suite<, and run local builds only through <wrapper>>.
4. Push once (<push command>). Where the pull request has an unfinished state that keeps CI off, leave it unfinished: the coordinator runs the review first. Otherwise mark it ready now (<title edit removing WIP: / undraft command>).
5. Stop and report: pull request number, commits, the ready-check output (last lines), any decision you made that the issue did not settle, anything left undone, and harness problems (a missing file or command, a failing credential, a tool that failed silently, a denial of an action the task or `AGENTS.md` told you to take; a denial of what the rules forbid is no problem). Do not wait for CI; you will be resumed if it fails.

When resumed with review findings: apply every one, nits included, rerun the ready check, push once, mark the pull request ready (<title edit removing WIP: / undraft command>), report.
When resumed with a CI failure: reproduce only the failing test or check locally if the rules allow, fix, rerun the ready check, push once, report.
```
