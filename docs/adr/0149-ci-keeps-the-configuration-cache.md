# 0149: CI keeps the configuration cache between runs

Status: accepted, 2026-12-09, partly superseded. Issue #548. Amends [0146](0146-github-is-the-only-forge.md) (the configuration cache is no longer kept between jobs). The `setup-gradle` cache point is superseded by [0151](0151-ci-caches-gradle-with-actions-cache.md) (`actions/cache` keeps the configuration cache; the key stays).

## Context
The `check` job makes three Gradle calls (spotless, static, gradle) with three different task sets, so each call configured anew: the CI logs show "Calculating task graph as no cached configuration is available" in every call, about 10 s each. ADR 0146 left the configuration cache out of the Actions cache because `setup-gradle` saves it only when given an encryption key, since configuration-time values can hold secrets. Configuring reads no git state and `scripts/release/changelog.sh --no-tags` prints `CHANGELOG.md` alone, so a new commit keeps an entry valid.

## Decision
- A `GRADLE_ENCRYPTION_KEY` repository secret (16 random bytes, base64) goes to `setup-gradle`'s `cache-encryption-key` through the `encryption-key` input of `.github/actions/gradle`. The `ci` workflow passes it, and the release builds keep their empty cache.
- A Gradle call whose task set and build files an earlier run saved reuses that configuration.

## Consequences
- Full runs (pushes to `dev` and `master`, global changes) repeat the same three task sets and reuse them. A pull request's own task set is reused by its next push once [#544](https://github.com/marcosfariasdevops/tyba/issues/544) lets pull requests write the cache.
- A change to a build file or to `build-logic` invalidates the entries, as it does locally.
- Losing the secret costs nothing but the saved entries: a new key makes them unreadable, and the next run configures and saves again.
