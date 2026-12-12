# Shared UI

- Shared screens and navigation live in `commonMain`, using Compose Material 3 Adaptive. Put platform adaptations in `androidMain` and `jvmMain`.
- App shells pass the Library and platform services down. Keep settings on typed Pref APIs and preserve consistent M3 patterns across screens.
- Common declarations with Android and JVM actuals include `plainTextClipEntry`, `systemTheme`, and reader bitmap operations.