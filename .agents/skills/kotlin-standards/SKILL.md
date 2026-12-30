---
name: kotlin-standards
description: Audit Tyba against the current official Kotlin, Kotlin Multiplatform, coroutines, Compose and Gradle guidance and report what is new since the last audit. Run before each release, on a major Kotlin release, or when asked whether the code follows the standards.
---

# Kotlin standards audit

The audit reports; it changes no code and does not block a release. CI already fails on what a rule can check ([ADR 0015](../../../docs/adr/0015-zero-findings-gate.md)): when a finding can become a rule, propose the rule.

## Scope

- **Before a release:** what changed since the commit of the last audit (`git diff <sha>..origin/dev`), plus the version check.
- **Full:** the whole tree, once a quarter or on a major Kotlin release.

The last audit is the newest closed issue whose title starts with `Kotlin standards audit: `:

```
gh api -X GET search/issues -f q='repo:marcosfariasdevops/tyba is:issue is:closed in:title "Kotlin standards audit"' -f sort=created --jq '[.items[] | select(.title | startswith("Kotlin standards audit: "))][0].title'
```

The first one checked `36e76592` in full on 2026-12-25; use that commit when there is no issue yet. Run `git fetch origin dev` before any diff.

## What to check

Read the pages each time rather than rely on memory; guidance and tested versions move.

| Area | Look for | Sources |
|---|---|---|
| Structure and build | source sets, `expect`/`actual`, platform APIs in common code, convention plugins, tested Kotlin, Gradle and AGP versions, deprecated or old dependencies | [KMP project structure](https://kotlinlang.org/docs/multiplatform/multiplatform-discover-project.html), [compatibility guide](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html), Kotlin's what's new, release notes of the dependencies |
| Coroutines and Flow | swallowed cancellation, blocking calls on the main thread, scopes without an owner, hard-coded dispatchers, shared mutable state | [coroutines](https://kotlinlang.org/docs/coroutines-guide.html), [Android best practices](https://developer.android.com/kotlin/coroutines/coroutines-best-practices) |
| Code conventions | naming and platform suffixes, very large files, public surface, KDoc on `extension-api`, suppressions without `why:` | [coding conventions](https://kotlinlang.org/docs/coding-conventions.html), [API guidelines](https://kotlinlang.org/docs/api-guidelines-introduction.html) |
| Compose and architecture | screens reading repositories, ViewModels passed down, work in composition scope, `modifier`, previews | [architecture recommendations](https://developer.android.com/topic/architecture/recommendations), [state hoisting](https://developer.android.com/develop/ui/compose/state-hoisting), `m3-compliance` |

For structure, also run `sh scripts/dev/feature-modules.sh` and read it against [when a feature moves out](../../../docs/build-performance.md#feature-modules). It only warns: tell the person which packages meet the rule, and leave the decision to them.

A documented deviation (an ADR or a topic doc) is not a finding. One agent per area may run in parallel for a full audit; a release audit of a small diff needs none.

## Report

1. Open the code behind each finding before you report it, and say which ones rest only on a search.
2. Drop what an open or closed issue already covers.
3. File one issue per new finding, with the standard's link, the evidence and the effort.
4. File `Kotlin standards audit: <sha>`, where `<sha>` is the `origin/dev` commit you audited, with the scope, the findings' issue numbers and "none" when there are none, then close it.
5. Tell the person only what is new and what you recommend fixing before the release.
