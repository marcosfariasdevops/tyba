---
id: 001.5
title: One host allowlist check for HTTP and chat sockets
wave: 001
depends_on: []
---

## Goal
`isAllowed` (`core/src/commonMain/kotlin/extension/Http.kt:33-37`) and `isAllowedChatUrl` (`core/src/commonMain/kotlin/extension/Chat.kt:32-36`) duplicate the host match (`host.lowercase().trimEnd('.')`, then equal or a `.`-suffix of an allowed domain). Extract it once so the two can never drift.

## Scope
In scope: a new `public fun hostAllowed(host: String, domains: List<String>): Boolean` in `Http.kt`, used by both functions. Each keeps its own scheme check (`http`/`https` vs `wss`).

Not in scope: behaviour changes, test edits (existing tests cover both paths: `TrustTest` for `isAllowed`, `ChatTest` for `isAllowedChatUrl`), `RateLimit.kt` (another sibling).

## Files
- `core/src/commonMain/kotlin/extension/Http.kt`
- `core/src/commonMain/kotlin/extension/Chat.kt`

## Steps
1. In `Http.kt`, above `isAllowed`, add:
   ```kotlin
   /** True when [host] is one of [domains] or a subdomain of one; case and a trailing dot are ignored. */
   public fun hostAllowed(host: String, domains: List<String>): Boolean {
       val h = host.lowercase().trimEnd('.')
       return domains.any { h == it || h.endsWith(".$it") }
   }
   ```
2. `isAllowed` becomes: scheme check, then `return hostAllowed(url.host, domains)`.
3. `isAllowedChatUrl` in `Chat.kt` becomes: `wss` check, then `return hostAllowed(url.host, domains)`.
4. Commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*TrustTest*' --tests '*ChatTest*' --tests '*RuntimeTest*' --offline -q
```
No new test: a pure refactor; `TrustTest` (the `isAllowed` cases incl. `example.org.evil.com` and `example.org@evil.com`) and `ChatTest` (`isAllowedChatUrl`) prove behaviour is unchanged.

## Risks
- Keep the semantics byte for byte (lowercase, trim trailing dots, exact or dot-suffix match); do not add normalisation of `domains`.
