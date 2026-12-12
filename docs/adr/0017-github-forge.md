# 0017: GitHub is the only forge

Status: accepted

## Context
Running a forge and its CI on a developer's machine ties the process to that machine's memory and one runner slot, hides issues from users, and needs mirrors, pruning and a hand-built CI image. The project is public on GitHub, whose hosted runners are free for public repositories, give each job its own machine and run jobs side by side.

## Decision
- GitHub holds code, issues, pull requests, CI and releases; `gh` is the tool. There is no other forge and no mirror.
- An issue comes first, work happens on a branch from `dev`, and a draft pull request is merged on GitHub, never locally. The day-to-day workflow is in `AGENTS.md`.
- A release is a `v*` tag made by a script from the commit headers; a tag workflow builds every package and attaches it to the GitHub release.
- The reviewer posts a comment review, since GitHub refuses an approval on one's own pull request.
- The local machine only builds, one Gradle run at a time through a queue.
- Release mechanics and local setup are in [docs/testing.md](../testing.md) and [docs/build-performance.md](../build-performance.md).

## Alternatives
- A private forge with a mirror to GitHub: two places to look, and the local runner's limits stay.
- A `WIP:` mode that keeps unfinished pull requests off a scarce runner: a draft says it is not ready, and its CI runs like any other.
- The runner image's JDK and Android SDK: they change with the image; the pinned ones are what was reviewed.

## Consequences
- CI and local builds do not compete for memory, and pull requests do not wait for each other.
- CI depends on GitHub's runners and on Actions availability.
- Issue and pull request numbers kept their order across the move, so old `Refs #n` and `Closes #n` still name the right item.
