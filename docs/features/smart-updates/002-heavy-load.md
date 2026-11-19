---
id: 002.1
title: Heavy load per source and its effects
wave: 002
depends_on: [001.1]
---

## Goal
Decisions 4 and 7: per source, heavy load is on with more than 300 subscriptions, 3+ refusals during the round, or more than 10% failed calls in the round. While on: avatar fetching and categorizing wait for the round, run slowly and only for refreshed channels; thumbnails drop one quality step; Data saver stays the ceiling. A source limit stops that source's round and shows as "Source limit", not a failure, with one retry at the time the pacer allows.

## Scope
In scope: call and refusal counters and `blockedFor` on `Pacers`, `heavyLoad(...)` pure rule, heavy flag stored per source, the effects in `Avatars.kt`, `AutoCategory.kt` and `Repos.openRuntime` (image prefs), the source-limit marker on `lastError` and `observeFailed` excluding it, avatars for channels on screen.

Not in scope: UI (004.1).

## Files
- `core/src/commonMain/kotlin/extension/RateLimit.kt`
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonMain/kotlin/extension/Images.kt`
- `core/src/commonMain/kotlin/library/HeavyLoad.kt` (new)
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonMain/kotlin/library/Avatars.kt`
- `core/src/commonMain/kotlin/library/AutoCategory.kt`
- `core/src/commonMain/kotlin/library/SubscriptionDao.kt`
- `core/src/commonTest/kotlin/library/HeavyLoadTest.kt` (new)
- `core/src/commonTest/kotlin/extension/RateLimitTest.kt`

## Steps
1. `RateLimitedHttp` counts every call and refusal per extension on `Pacers` (also with the limit Off); `Pacers.drain(extensionId): CallCount` returns and clears them; `Pacers.blockedFor(extensionId)` is the longest wait any of the extension's pacers would impose now.
2. `HeavyLoad.kt`: `HEAVY_SUBSCRIPTIONS = 300`, `heavyLoad(subscriptions, refusals, attempted, failed)`; `stepDown(ImageQuality)`; `SOURCE_LIMIT` marker helpers (`sourceLimitError(retryAt)`, `Subscription.sourceLimitRetryAt`, `Subscription.failed`).
3. Round: per source, the heavy flag at start = stored flag or size; a failed call while `blockedFor > CALL_TIMEOUT` marks that channel with the source limit and stops the source; at the end the flag is recomputed and stored with the stats (003.1 holds the store; this step writes through a small function it adds).
4. `openRuntime`: thumbnails one step down when the source is under heavy load.
5. Avatars: for heavy sources wait until no round runs, one call at a time with a 2 s pause, only channels refreshed without error. `fetchAvatarsOnScreen(keys)` for the Subscriptions screen.
6. Categorize: for heavy sources only channels refreshed in the last round, with a 1 s pause between detail calls.
7. Tests: heavy rule thresholds; step down; source-limit marker round-trip and `observeFailed` excluding it; `Pacers` counts and `blockedFor`.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*HeavyLoadTest*' --tests '*RateLimitTest*' --tests '*AvatarsTest*' --tests '*FeedTest*' --offline -q
```

## Risks
- The marker lives in `lastError` to avoid a schema change; every reader of `lastError` as "failed" must use `Subscription.failed`.
