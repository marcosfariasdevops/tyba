# feature/reader

Rules for work on the comic and book readers; the root `AGENTS.md` still applies.

- Holds the sharedUI packages `reader` and `book` (the comic reader and the book reader, their screens, ViewModels and Koin modules), the `strings_reader_*.xml` Compose resources and the reading fonts, with resource class `ReaderRes` in `io.gitlab.marcosfariasdev.tyba.featurereader.resources`.
- Depends only on `ui-core`; never on another feature module or the app shell. `ArchitectureTest` holds that files of `sharedui.reader` and `sharedui.book` live only here, and that files here import no `sharedui` package other than `core`, `detail`, `itemdialogs`, `reader` and `book`.
- Builds for the JVM and Android: no platform APIs outside `androidMain` and `jvmMain`, except Skia's (`org.jetbrains.skia`) in `skiaMain`, as in `ui-core`. Packages stay `io.gitlab.marcosfariasdev.tyba.sharedui.reader` and `io.gitlab.marcosfariasdev.tyba.sharedui.book`, laid out under `src/<sourceSet>/kotlin/reader/` and `.../book/`; declarations are public because `sharedUI` (its `App` overlays, Koin modules and tests) uses them.
- Its tests live in `app/sharedUI/src/*Test`, next to the screens they drive; the screen rules (state in a ViewModel, Material 3, previews) are in `app/sharedUI/AGENTS.md`.
- The build script applies `tyba.ui.library`, which also exposes the Compose resources to `sharedUI`'s Android host test.
