# 0027: Outside tools and services sit behind an interface of our own

Status: accepted

## Context
[ADR 0002](0002-module-layout-and-di.md) puts a service that differs per platform behind a `commonMain` interface. Nothing asked the same for a tool or web service that is the same on every platform but may be replaced, or gain a sibling, so knowledge of one spreads through the code that uses it.

## Decision
- A new integration with an engine, protocol or web service has an interface in the app's own terms: no type, word or error of the tool appears in it.
- Only the adapter behind it imports the tool or knows the service's addresses and formats. Koin builds it, and the tests can put a fake in its place.
- When a second adapter exists or is planned, one set of contract tests runs on every adapter and on the fake (`EngineContract` for the player).
- `ArchitectureTest` lists every outside library with the files that may use it, and fails on one it does not know.
- Foundations are used directly: Compose, AndroidX's app libraries, Room, Ktor, Coil, Koin, Okio and kotlinx.
- A library used in a few files behind a function or class of ours needs no interface: its list of files keeps it there.
- Existing code moves when it is next changed for another reason, not in a rewrite.

## Alternatives
- **Wrap the foundations too:** the wrapper would repeat the library, and replacing one would still be a project of its own.
- **Rewrite every integration now:** risk and time, with nothing the user sees.
- **A rule in prose only:** the next integration spreads before a review notices.

## Consequences
- Replacing a tool changes its adapter and its line in the list.
- A new integration costs an interface up front, and a new library a line in the list that a reviewer reads.
- A feature only one tool has is named in the app's terms or left out.
