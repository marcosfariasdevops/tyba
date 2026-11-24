# 0078: No dependency-injection framework; the Library is passed down

Status: accepted, 2026-11-24. Supersedes the Koin bullet of ADR 0001.

## Context
ADR 0001 listed Koin. It was never added: the plan that first wired the database chose to pass `Library` down (docs/features/library/002-ui-shell.md), and every screen since takes it as a parameter. What the platform must provide (player engine, camera scanner, OS auth, background reach) is an interface built in the entry point (`MainActivity`, `Main.kt`) and handed to `App` beside the `Library`.

## Decision
- No DI container. Entry points build the graph once; `App`, its screens and the platform interfaces take what they need as parameters or, for the whole tree, through a `CompositionLocal` (`LocalPlayerUi`, `LocalDesktop`).
- Tests build the same graph with `testLibrary(...)` / `AppFixture` from `:testing`.

## Alternatives
- **Add Koin now.** A service locator over a graph of one `Library`, with runtime resolution the compiler cannot check, plus a dependency to keep current.

## Consequences
- `App` carries the union of what the entry points can provide (12 parameters today); defaults keep tests and the two entry points calling it.
- What a screen uses is in its signature, not in a module-level graph.
