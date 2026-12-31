# feature/player

Rules for work on the player and watch together screens; the root `AGENTS.md` still applies.

- Holds the sharedUI packages `player` and `watch` (the player and watch together screens, their ViewModels and Koin modules) and the `strings_player_*.xml` Compose resources, with resource class `PlayerRes` in `io.gitlab.marcosfariasdev.tyba.featureplayer.resources`.
- Depends only on `ui-core`; never on another feature module or the app shell. `ArchitectureTest` holds that files of `sharedui.player` and `sharedui.watch` live only here, and that files here import no `sharedui` package other than `core`, `detail`, `itemdialogs`, `player` and `watch`.
- Builds for the JVM and Android: no platform APIs outside `androidMain` and `jvmMain`. Packages stay `io.gitlab.marcosfariasdev.tyba.sharedui.player` and `io.gitlab.marcosfariasdev.tyba.sharedui.watch`, laid out under `src/<sourceSet>/kotlin/player/` and `.../watch/`; declarations are public because `sharedUI` (its `App` overlays, Koin modules and tests) uses them.
- Its tests live in `app/sharedUI/src/*Test`, next to the screens they drive; the screen rules (state in a ViewModel, Material 3, previews) are in `app/sharedUI/AGENTS.md`.
- The build script applies `tyba.ui.library`, which also exposes the Compose resources to `sharedUI`'s Android host test.
