# 0017: GitHub is the only forge

Status: accepted

## Context
Running a forge and its CI on a developer's machine ties the process to that machine's memory and one runner slot, hides issues from users, and needs mirrors, pruning and a hand-built CI image. The project is public on GitHub, whose hosted runners are free for public repositories, give each job its own machine (4 cores, 16 GB) and run jobs side by side.

## Decision
- **GitHub holds everything**: code, issues, pull requests, CI and releases, at https://github.com/marcosfariasdevops/tyba. `origin` points there and `gh` is the tool for issues, pull requests, reviews, CI logs and releases. There is no other forge and no mirror. The extension repositories stay where they are.
- **Workflow.** An issue comes first (`gh issue create`). Branches are `<type>/<n>-<slug>` from `dev`; parallel work uses a worktree. Commits follow Conventional Commits, with `Refs #n` added from the branch name by the `scripts/hooks/commit-msg` hook, and the `pre-commit` hook scans the staged change with gitleaks. A pull request is opened as a draft into `dev` (`Closes #n` in the body) and merged on GitHub with a merge commit, never locally. Merging `dev` into `master` happens only when asked.
- **Releases** come from `scripts/release/tag.sh`: the version and notes follow the commit headers (feat minor, fix and perf patch, breaking major, `-alpha.N` while the channel is alpha), as an annotated tag on `master`. A `v*` tag runs `.github/workflows/release.yml`: it checks the tag name and that the commit is on `master`, waits for `ci.yml` to pass on that commit, builds the signed APKs and the portable Windows and macOS packages in one job and the Flatpak bundle in a privileged Fedora container in another, and attaches the files to the tag's GitHub release with `scripts/release/github.sh` (pre-release for alpha and beta). Release builds use no caches. Releases are not pruned.
- **Review.** The reviewer posts a comment review with `gh` whose first line is the verdict, because GitHub refuses an approval or change request on one's own pull request.
- **The local machine only builds.** `tyba-gradle` queues local Gradle runs (a lock and a 20-minute timeout), since parallel agents share the machine's memory. `scripts/dev/setup.sh` checks that `gh` is installed and logged in, enables the hooks and installs `tyba-gradle`.
- The CI itself is described in [CI is the only gate](0016-ci-pipeline.md).

## Alternatives
- A private forge with a mirror to GitHub: two places to look, and the local runner's limits stay.
- A `WIP:` mode that keeps unfinished pull requests off a scarce runner: a draft pull request says it is not ready, and its CI runs like any other.
- `actions/setup-java`'s Temurin distribution: it cannot name a respin such as 25.0.5.1+2, and jlink refuses jmods of another build, so the exact build is installed from a file.
- The Android SDK the runner image carries: it changes with the image; the pinned one is what was reviewed.

## Consequences
- CI and local builds do not compete for memory, and pull requests do not wait for each other.
- CI depends on GitHub's runners and on Actions availability.
- Issue and pull request numbers before the move to GitHub were imported in order, so old `Refs #n` and `Closes #n` still name the right item.
