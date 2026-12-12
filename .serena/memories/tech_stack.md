# Build and stack

- Kotlin Multiplatform, Compose Multiplatform and Material 3 Adaptive. Shared logic uses Room for persistence and QuickJS for extensions. Player engines live in the platform apps, with Media3 on Android and libmpv on desktop.
- The dependency version source is `gradle/libs.versions.toml`. Shared plugin, JVM/JDK, Android SDK and namespace settings belong to `build-logic` convention plugins: `tyba.kmp`, `tyba.kmp.library`, `tyba.jvm`, `tyba.android.application`.
- Kotlin common sources should use shared APIs. Keep Android and JVM API calls in the corresponding platform source set or app shell.