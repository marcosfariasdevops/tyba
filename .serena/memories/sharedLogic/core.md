# Shared logic

- `commonMain` owns Library and Room persistence, extension trust/runtime, player controller, download, sync, trackers and network policy.
- `Library` is passed from app shells to UI. UI observes Library flows and calls its APIs. The player controller delegates playback to the injected platform engine and writes history and progress through Library.
- Use target-specific source sets for platform APIs. Shared test fixtures and architecture checks live in `testing`.