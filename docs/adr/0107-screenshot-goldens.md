# 0107: Screen goldens with Roborazzi

Status: accepted, 2026-11-28. Issue #297. Fills the Visual row of [0099](0099-zero-findings-every-standard-rule.md).

## Context
Layout regressions at the Material 3 adaptive breakpoints (a pane that no longer fits, a rail that turns into a bar, a dark theme with an unreadable colour) passed every behaviour test. The desktop `UiShots` render the whole app to PNGs for a person to look at, but nothing compares them, they take minutes and `./gradlew :desktopApp:shots` is not part of `check`.

## Decision
- `:sharedUI` has `ScreenshotTest` (Roborazzi's Compose Desktop capture). It renders the real `App` over a seeded in-memory library (`Showcase`, a fixed clock) for Feed, Library, Browse and Subscriptions, at 411 dp (compact), 840 dp (medium) and 1440 dp (expanded, with the desktop shell), in light and dark: 24 images.
- The goldens are in `sharedUI/src/jvmTest/screenshots/golden`. `./gradlew :sharedUI:verifyScreenshots` compares and is part of `check`, so CI runs it on every pull request. `./gradlew :sharedUI:recordScreenshots` rewrites them; review the PNG diff in the pull request.
- The tests are a separate task, not part of `jvmTest`, so they stay out of the cached unit-test run.
- Determinism: density 1, a fixed clock, UTC and English, the Tyba palette, the thumbnails decoded into the image cache before the shot, the search caret's focus cleared, and a wait for ten identical frames. Fonts come from `FONTCONFIG_FILE` pointing at `screenshots/fonts.conf`, which exposes only the two bundled Liberation Sans files (SIL OFL), so no machine's installed fonts matter.
- A shot passes with up to 1% of its pixels changed, because a thumbnail decoded at its own size and not from the warmed cache differs in the anti-aliased edges of a few cards. A moved, missing or recoloured element changes far more.

## Consequences
- A change to any main screen's look fails `check` until its goldens are re-recorded. That is the point; the diff images are in `sharedUI/build/outputs/roborazzi`.
- The 24 PNGs are about 2 MB in git; each re-record adds the changed ones.
- The run takes about 90 s on this machine, which the CI job pays once per pull request.
- Skia's own rasteriser output can still differ across Skia versions or CPUs; a Skiko upgrade means a re-record.

## Alternatives
- The Roborazzi Gradle plugin: it assumes Android or the JVM target of a plain project and adds a record/verify task per test task; two plain `Test` tasks with the library's system properties do the same here.
- Reusing `UiShots`: it drives 60 screens through a scripted UI and takes minutes; the goldens need a few stable screens.
