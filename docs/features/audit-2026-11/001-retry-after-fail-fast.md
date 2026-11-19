---
id: 001.4
title: Long Retry-After fails fast with a clear message
wave: 001
depends_on: []
---

## Goal
When a host answers 429/503 with a long `Retry-After` (e.g. 3600 s), `Pacer` pushes `nextAt` an hour ahead and every later extension call waits in `acquire` until the 30 s call timeout kills it, so the user sees "timed out". Instead, a call whose wait would exceed `CALL_TIMEOUT_MILLIS` must fail at once with `ExtensionRejected("rate limited by <host>; try again in N min")`.

## Scope
In scope: `Pacer.acquire` and `RateLimitedHttp` in `RateLimit.kt`, `RateLimitTest`.

Not in scope: the retry policy itself (`MAX_RETRY_WAIT_MILLIS`, `RETRIES`), `RateLimit.Off` (never waits), localising the message (core exception text, same as the other `ExtensionRejected` messages), `Http.kt`/`Chat.kt` (another sibling).

## Files
- `core/src/commonMain/kotlin/extension/RateLimit.kt`
- `core/src/commonTest/kotlin/extension/RateLimitTest.kt`

## Steps
1. `Pacer.acquire(limit, host: String)`: inside the lock compute `t = maxOf(now(), nextAt)` and `wait = t - now()`. If `wait > CALL_TIMEOUT_MILLIS` (constant in `Runtime.kt`, same package), do **not** advance `nextAt` (the call is not taking a slot) and, after leaving the lock, throw `ExtensionRejected("rate limited by $host; try again in $min min")` with `min = ((wait + 59_999) / 60_000).coerceAtLeast(1)`. Otherwise reserve the slot and delay as today.
2. `RateLimitedHttp.fetchWithoutRedirects`: pass the host it already computes (`Url(request.url).host.lowercase()`) to `acquire`; keep it in a local.
3. `RateLimitTest` new `longRetryAfterFailsFast`: `http(RateLimit.Auto, mutableListOf(429), starts, mapOf("retry-after" to "3600"))`; the first call returns 429 (as in `autoGivesUpOnLongWaits`); the second call throws `ExtensionRejected` whose message contains `"a.example"` and `"60 min"`; `starts.size == 1` and `currentTime == 0` (no wait happened).
4. Also a `Fixed` case: `RateLimit.Fixed(1)`, two calls in sequence: the first starts at 0, the second would wait 60 s and now throws `ExtensionRejected` at once (`assertFailsWith`); `starts.size == 1`. This pins down the behaviour change. (A wait of 30 s or less still waits, e.g. `Fixed(60)` in `fixedSpacesCallsToOneHost`.) If you launch calls concurrently, wrap them in `async { runCatching { ... } }`, since an exception thrown inside `launch` fails `runTest`.
5. Existing tests stay green; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*RateLimitTest*' --tests '*RuntimeTest*' --offline -q
```
`RateLimitTest.longRetryAfterFailsFast` proves the fix.

## Risks
- `Fixed(n)` with `n < 2` (or many concurrent calls) now rejects queued calls whose wait exceeds 30 s instead of letting them time out: same outcome, clearer message. Mention it in the commit body.
- `ExtensionRejected` is the right type: the runtime surfaces its message to the user via `errorText()`; check that `RuntimeTest` still passes.
