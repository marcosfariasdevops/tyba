# Shared logic

- `commonMain` owns the Room database and the repositories, extension trust/runtime, player controller, download, sync, trackers and network policy.
- Koin builds the graph; each class takes the repositories and services it uses as constructor parameters, and no facade hands out the graph. ViewModels observe repository flows. The player controller delegates playback to the injected platform engine and writes history and progress through `HistoryRepository`.
- Use target-specific source sets for platform APIs. Shared test fixtures (fakes) live in `testing`; architecture checks (Konsist) live in `architecture`.