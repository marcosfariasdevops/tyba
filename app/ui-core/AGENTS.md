# ui-core

Rules for work on the shared UI core; the root `AGENTS.md` still applies.

- Holds the sharedUI packages `core`, `detail`, `itemdialogs` and `filter` (shared components, theme, use cases, navigation state and routes, the detail page layout, item dialogs, the facet filters and their controls), the `strings_core_*.xml` Compose resources and the flag drawables, with resource class `CoreRes` in `io.gitlab.marcosfariasdev.tyba.uicore.resources`.
- Depends only on `sharedLogic`; never on a feature module or the app shell. `ArchitectureTest` holds that files of `sharedui.core`, `sharedui.detail`, `sharedui.itemdialogs` and `sharedui.filter` live only here, and that files here import no `sharedui` package other than those.
- Builds for the JVM and Android: no platform APIs outside `androidMain` and `jvmMain`, except Skia's (`org.jetbrains.skia`) in `skiaMain`, which `-Pios` also compiles for iOS (#1625), so keep JDK types out of it. Packages stay `io.gitlab.marcosfariasdev.tyba.sharedui.core`, `...sharedui.detail`, `...sharedui.itemdialogs` and `...sharedui.filter`, laid out under `src/<sourceSet>/kotlin/core/`, `.../detail/`, `.../itemdialogs/` and `.../filter/`; declarations are public because `sharedUI` and feature modules use them.
- Its tests live in `app/sharedUI/src/*Test`, next to the screens they drive; the screen rules (state in a ViewModel, Material 3, previews) are in `app/sharedUI/AGENTS.md`.
- A detail page (a work, creator, playlist or publication) is a `DetailModel` drawn by `DetailPage` ([UI](../../docs/ui.md#detail-pages)): add what a surface needs to the model rather than a second header.
- The build script applies `tyba.ui.library`, which also exposes the Compose resources to `sharedUI`'s Android host test.
