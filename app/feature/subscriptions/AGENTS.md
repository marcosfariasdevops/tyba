# feature/subscriptions

Rules for work on the subscriptions and media link screens; the root `AGENTS.md` still applies.

- Holds the sharedUI packages `subscriptions` and `medialink` (the subscriptions and media link screens, their ViewModels and Koin modules) and the `strings_subscriptions_*.xml` Compose resources, with resource class `SubscriptionsRes` in `io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources`.
- Depends only on `ui-core`; never on another feature module or the app shell. `ArchitectureTest` holds that files of `sharedui.subscriptions` and `sharedui.medialink` live only here, and that files here import no `sharedui` package other than `core`, `detail`, `filter`, `itemdialogs`, `subscriptions` and `medialink`.
- Builds for the JVM and Android: no platform APIs outside `androidMain` and `jvmMain`. Packages stay `io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions` and `io.gitlab.marcosfariasdev.tyba.sharedui.medialink`, laid out under `src/<sourceSet>/kotlin/subscriptions/` and `.../medialink/`; declarations are public because `sharedUI` (its `App`, routes, Koin modules and tests) uses them.
- Its tests live in `app/sharedUI/src/*Test`, next to the screens they drive; the screen rules (state in a ViewModel, Material 3, previews) are in `app/sharedUI/AGENTS.md`.
- The build script applies `tyba.ui.library`, which also exposes the Compose resources to `sharedUI`'s Android host test.
