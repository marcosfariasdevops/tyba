# sharedUI

Rules for work on screens and navigation; the root `AGENTS.md` still applies.

- Material 3 adaptive and Expressive, standard components, the same pattern on every screen: follow `.agents/skills/m3-compliance` ([ADR 0014](../docs/adr/0014-material3-adaptive.md), [UI rules](../docs/ui.md#rules-for-new-screens)).
- Builds for the JVM and Android: no platform APIs outside `androidMain` and `jvmMain`. Package `io.gitlab.marcosfariasdev.tyba.sharedui`, resources in `...sharedui.resources`, laid out by feature like `sharedLogic`.
- One package per feature holds its screens, ViewModel and Koin module (`<feature>Module`, included by `uiModule` in `UiModule.kt`); the use cases several ViewModels share are in `core/` (`coreUiModule`). Navigation is one `NavHost` in `App`: string `Routes` (`core/Navigator.kt`) for the top-level places and for the fixed sub-pages under a place's route (`feed/subscriptions`, `settings/failed`, ...), whose prefix keeps the place selected in the nav, and a typed `@Serializable` `PushedRoute` in the feature's package, registered with `composable<T>` and listed in `pushedKinds` (`core/PushedRoute.kt`, checked by `PushedRoutesTest`), for a pushed page; a new fixed sub-page of a place gets a string route under it, a new pushed page a typed route.
- Only destinations take the graph (`koinInject`, `koinViewModel`); every other composable gets what it needs as parameters or through a `CompositionLocal`. `ArchitectureTest` holds this.
- Settings: `pref`, `set` or `rememberPref` on the `Pref`.
- Screenshot goldens live in `sharedUI/src/jvmTest/screenshots/golden`: after an intended change to a covered screen, run `./gradlew :sharedUI:recordScreenshots`, look at the changed PNGs and commit them ([golden workflow](../docs/testing.md#screen-goldens)). To see a change in the real app, use `.agents/skills/verify-tyba`.
