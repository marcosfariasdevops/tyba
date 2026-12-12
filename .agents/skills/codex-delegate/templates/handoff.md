# Task: <one-line goal>

## Context
<Why this unit exists, in two or three sentences. Link the issue if there is one.>

## Scope
- Write only in: <the run's --write paths>
- Read besides those: <the run's --read paths>
- Everything else in the repository is outside this unit; this run cannot read or write it. Do not look for it elsewhere.
- Interface to keep or implement: <signatures, types, errors>

## Done when
<The check that proves it: a test command and its expected result, a behaviour to observe, a file that must exist.>
<With --check: "Verify with the run_check tool: it runs this unit's build and tests and returns the result. Do not run the build yourself.">

## Rules
- Follow the repository's AGENTS.md.
- <Rules from CLAUDE.md or the user's instructions that Codex would not see.>
- Do not commit, push, merge or open a pull request: leave the changes in the working tree. Your sandbox keeps the repository's .git read-only; Claude commits after review.

## Report
List the files changed, the result of the done-when check, and anything left undone or uncertain.
