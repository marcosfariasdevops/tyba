# 0111: Drop mstack

Status: accepted, 2026-11-28. Issue #402. Amends [0110](0110-one-gate-for-every-module.md) (stages and the `mstack check` part of the gate). Amended by [0122](0122-ci-skips-gradle-on-wip-and-master-pushes.md) (no push run on `master`, so gitleaks scans pull request commits only). The `tea`, GitLab mirror and Forgejo release points are superseded by [0146](0146-github-is-the-only-forge.md): GitHub and `gh`.

## Context
mstack ran the repo's process: a stage per module, `mstack check` in the hooks and CI, `mstack release` for tags and notes, the generated module tables in `STATE.md` and `ARCHITECTURE.md`, the issue, branch and pull request commands, and the hooks that keep the agent roles apart. Since ADR 0110 every stage ran the same checks, so a stage only named the release channel. Most checks already had a counterpart in Gradle: ktlint through spotless, the module layers and the no-mocks rule in Konsist's `ArchitectureTest`, coverage in `coverageRatchet`. What mstack added on top was a second build of the same tree in CI, a comment policy that needed a 1,200-entry baseline (which ADR 0099 rules out), and a Rust toolchain in every CI job.

## Decision
- CI runs `.forgejo/workflows/ci.yml`: the Conventional Commits lint over the pull request's commits (`scripts/check/commits.sh`), gitleaks over the same commits (the whole tree on `master`), `scripts/check/docs.sh`, then `./gradlew --continue check coverageRatchet`. The required check on `dev` and `master` is `ci / check (pull_request)`.
- Releases come from `scripts/release/tag.sh`: the same version rule and notes format as `mstack release` (feat minor, fix and perf patch, breaking major, `-alpha.N` while the channel is alpha), as an annotated tag on `master`. An upload script made the Forgejo release from the tag's notes.
- Hooks live in `scripts/hooks` (`git config core.hooksPath scripts/hooks`): commit-msg checks the header and adds `Refs #n` from the branch name, pre-commit runs gitleaks on the staged change.
- Issues and pull requests go through `tea`, the Gitea and Forgejo CLI. A sync script kept `master`, `dev` and the tags in step with the GitLab mirror.
- The agent roles in `.claude/agents` keep their limits through `.claude/hooks/agent-guard.sh`.
- Dropped with no replacement: stages, the `imports`, `flags` and `docs` checks, the comment policy check and its baseline, the plans job, and the generated tables (now plain text). The `why:` convention for comments that explain a choice stays a writing rule (ADRs 0099, 0108 and 0109 ask for it on suppressions), without a tool to enforce it.

## Consequences
- A CI run builds the tree once, and the job installs no Rust or mstack.
- Nothing keeps the module tables in `STATE.md` and `ARCHITECTURE.md` current: a change that adds a module or a module dependency updates them by hand.
- A comment that is not a `why:` can land; review catches it.

## Alternatives
- Keep mstack only for releases: the release script is short, and mstack would still need its manifest and toolchain.
- A Forgejo push mirror to GitLab: it mirrors every branch and deletes the GitLab-only ones, where the sync script only fast-forwards `master` and `dev`.
