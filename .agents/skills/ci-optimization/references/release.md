# Release pipelines and code scanning

Prefix `REL-`. Workflows that run less often but take the longest, and analysis that runs beside the gate.

### REL-01: Find the release's critical chain and shorten it first.

- Applies: release
- Level: must
- Source: https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax

`timings.py --workflow release.yml` prints the chain. A wide matrix finishes with its slowest entry; a `matrix skew` line (the same step far slower on one variant) is usually setup, not build (IMG-01).

### REL-02: Run each architecture on a native runner, not under emulation.

- Applies: release
- Level: must
- Source: https://docs.github.com/en/actions/concepts/runners/github-hosted-runners

`ubuntu-24.04-arm` and its peers are many times faster than qemu for an arm64 build.

### REL-03: Verify a build in parallel with it, not after it.

- Applies: release
- Level: should
- Source: https://reproducible-builds.org/docs/recording/

See WF-07: a second build that only needs the source runs beside the first; a small job compares the two.

### REL-04: Give code scanning the triggers it needs, not every push.

- Applies: github
- Level: should
- Source: https://docs.github.com/en/code-security/code-scanning/enabling-code-scanning/configuring-default-setup-for-code-scanning

Default setup analyses every push and pull request into protected branches plus a weekly schedule. An analysis that takes longer than the gate (a compiled language, several minutes) can move to an advanced-setup workflow on pushes to the integration branch and a schedule, and analyse only the languages that have code. It is not a required check, so it does not hold a merge, but it does use runner minutes on private repositories.
