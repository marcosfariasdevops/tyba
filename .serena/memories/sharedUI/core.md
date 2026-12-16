# Shared UI

- Shared screens and navigation live in `commonMain`, using Compose Material 3 Adaptive. Put platform adaptations in `androidMain` and `jvmMain`.
- `App` takes the graph with `koinInject`, each destination its ViewModel with `koinViewModel`, and passes state and callbacks down; platform services come from the platform Koin module. Keep settings on typed Pref APIs and preserve consistent M3 patterns across screens.
- Common declarations with Android and JVM actuals include `plainTextClipEntry`, `systemTheme`, and reader bitmap operations.