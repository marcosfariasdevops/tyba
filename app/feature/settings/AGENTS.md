# feature/settings

The root `AGENTS.md` and the screen rules in `app/sharedUI/AGENTS.md` apply.

- Keep the `io.gitlab.marcosfariasdev.tyba.sharedui.settings` package here. The JVM and Android share common code. Platform APIs belong in `jvmMain` and `androidMain`.
- Depend only on `ui-core`. The shell supplies other features and generated About files through `SettingsSlots`.
- Use `SettingsRes` in `io.gitlab.marcosfariasdev.tyba.featuresettings.resources` for `strings_settings_*.xml`. Shared keys belong in `ui-core`.
- Tests live in `app/sharedUI/src/*Test`. The `tyba.ui.library` plugin exposes resources to Android host tests.
