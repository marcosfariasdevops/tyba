# Architecture

Kotlin Multiplatform with Compose Multiplatform ([ADR 0001](docs/adr/0001-stack-and-platforms.md)), in the module layout of [ADR 0002](docs/adr/0002-module-layout-and-di.md). The shared modules build for the JVM (the desktop) and Android; the Gradle setup they share is in the `build-logic` convention plugins.

## Modules

The entry points and the client's shared modules are in `app/`, with the feature modules in `app/feature/`. `sharedLogic` is in `core/`, which a server will use too. The rest are at the root. A module's Gradle path is its folder: `:app:sharedUI`, `:app:feature:reader`, `:core:sharedLogic`. Below, a module goes by its name without `app/` or `core/`.

| Module | What it holds |
|---|---|
| `extension-api` | The contract between the app and an extension (`Api.kt`): capabilities, models, API versions. Apache-2.0, so extensions can depend on it. |
| `sharedLogic` | Everything below the UI. `database` is the Room database: `TybaDatabase` and every entity, DAO, type converter and migration, sync's tables included. They form one package because `@Database` names every entity, so entities in feature packages would make `database` and each feature depend on each other, and one package can later become a module of its own; `database` still imports a few value types from feature packages (rules, prefs, the sync callback). Each feature package holds its models and its repository, which Koin builds from its own dependencies: `artwork` (`ArtworkRepository`), `tracking` (`TrackingRepository`), `updates` (new-upload notifications and the background refresh prefs), `bookmarks` (`BookmarkRepository`), `queue` (`QueueRepository`), `book` (`LocalBookRepository`, with the local book formats and reading), `series` (`SeriesRepository`, with `SeriesFeed` and `WorkLanguages`), `medialink` (`MediaLinkRepository`, with `Copies`), `backup` (`BackupRepository`), `extension` (`ExtensionRepository`), `browse` (`BrowseRepository`), `stream` (`StreamRepository`), `history` (`HistoryRepository`), `channels` (`ChannelRepository`), `subscriptions` (`SubscriptionRepository`), `feed` (`FeedRepository`, with `FeedWrites`, `FeedReads` and `RssFeeds`), `upcoming` (`UpcomingRepository`, with the forecast and `ReleaseDates`), `groups` (`GroupRepository`), `playlists` (`PlaylistRepository`) and `work` (`WorkSourceRepository`, with the matching of entries); `settings` is `PrefStore`, which reads and writes every `Pref` over the Room `settings` table, not a DataStore file, so settings sync and restore in the same transactions as the other tables ([ADR 0025](docs/adr/0025-settings-are-room-rows.md)), and seals the secret ones; `extension` runs extensions in QuickJS, checks signatures and trust, fetches repos, and opens the app's built-in sources; `player` is the controller, queue, navigation and shortcuts over a platform engine; `download`, `sync` (device sync, pairing, relay), `watch` (watch together session transport), `network` (proxy, DNS-over-HTTPS, WireGuard), `trackers` (AniList, MyAnimeList), `integrations` (SponsorBlock, DeArrow, Return YouTube Dislike), `subtitle`, `lock`, `crash` and `diagnostics`. The other packages: `appearance` (theme, density and accessibility prefs), `reader`, `item` (the shared item row, status and actions), `titles` (title reloads), `distractions` (hidden words), `startup` (`AppStartup`), `secrets` (`SecretVault`), `devicemodels` (`ModelStore`, the checked download of the models that `translation` and `voice` run on this device), `locale`, `time`, `crypto`, `files` and `concurrent` (platform wrappers), `di` (`sharedLogicModules`) and `core`, which holds only what several features share (the Koin `coreModule`, `Autoload`, `NetworkPolicy`, `DeviceState`, `DataSaver`, `HeavyLoad`, `PagePuller`, `SafeRegex`, `SourceCache`, `WriteBatch`) and the platform wiring the apps call (`Platform.android.kt` and `Platform.jvm.kt`, with Room's builder in `androidDatabaseModule` and `desktopDatabaseModule`). |
| `ui-core` | The shared UI core split from `sharedUI`, in the `core`, `detail`, `itemdialogs` and `filter` packages: the components, theme, layout and accessibility helpers, the use cases several features share (`ItemStatusUseCase`, `LinkTrustUseCase`, ...), navigation state and routes (`NavState`, `Navigator`, `Routes`, `PushedRoutes`) with `coreUiModule` (which also provides `ItemActions` from `sharedLogic`), and the item dialogs (`ThumbnailVariantsViewModel`, `ChannelListViewModel`, `SaveToPlaylistViewModel`) with `itemDialogsModule`, the layout every detail page shares (`DetailPage` over a `DetailModel`, [docs/ui.md](docs/ui.md#detail-pages)), the facet filters and their controls (`FacetSelection`, `FilterQuickRow`, `AppliedFilters`, `FilterEditorSheet`), the series body (`SeriesBody`, `SeriesShelf`) and the watch time helper (`WatchTime`), plus their `strings_core_*.xml` resources and flag drawables behind `CoreRes` (`...uicore.resources`). It depends only on `sharedLogic` and never imports a feature or the shell. |
| `feature/reader` | The comic and book readers split from `sharedUI`, in the `reader` and `book` packages: the screens, ViewModels and Koin modules, plus their `strings_reader_*.xml` resources and reading fonts behind `ReaderRes` (`...featurereader.resources`). It depends only on `ui-core` and never imports another feature or the shell. |
| `feature/player` | The player and watch together screens split from `sharedUI`, in the `player` and `watch` packages: the screens, ViewModels and Koin modules, plus their `strings_player_*.xml` resources behind `PlayerRes` (`...featureplayer.resources`). It depends only on `ui-core` and never imports another feature or the shell. |
| `feature/subscriptions` | The subscriptions and media link screens split from `sharedUI`, in the `subscriptions` and `medialink` packages: the screens, ViewModels and Koin modules, plus their `strings_subscriptions_*.xml` resources behind `SubscriptionsRes` (`...featuresubscriptions.resources`). It depends only on `ui-core` and never imports another feature or the shell. |
| `feature/settings` | The settings screens split from `sharedUI`, in the `settings` package: the screens, ViewModels and Koin modules, plus their `strings_settings_*.xml` resources behind `SettingsRes` (`...featuresettings.resources`). It depends only on `ui-core` and never imports another feature or the shell; the shell supplies the other features' pages and rows and the About files through `SettingsSlots`. |
| `sharedUI` | Every screen besides the comic and book readers, the player and watch together screens, the subscriptions and media link screens and the settings screens, in Compose with Material 3 Adaptive, in one package per feature over `ui-core`, `feature/reader`, `feature/player`, `feature/subscriptions` and `feature/settings`. A destination keeps its state in a ViewModel over the repositories Koin builds (`HistoryViewModel`, [docs/ui.md](docs/ui.md#screen-state)) and passes the composables below it state and callbacks. The feature packages are `bookmarks`, `browse`, `devices`, `downloads`, `extension`, `feed`, `history`, `library`, `lock`, `mihon`, `playlists`, `queue`, `remoteplaylist`, `series`, `tag`, `tracking` and `updates`, plus `shell` (what only the app frame uses). Navigation is Navigation 3: `App`'s `NavDisplay` shows the app's own back stacks (`NavState`, one per top-level place), which only the `Navigator` (`core/Navigator.kt` in `ui-core`) moves; routes are `@Serializable` `NavKey`s, `PlaceRoute` objects in `core/Routes.kt` for the places and their fixed sub-pages, and a `PushedRoute` in `core/PushedRoutes.kt`, listed in `pushedKinds` (`core/PushedRoute.kt`; `PushedRoutesTest` compares it with a list of its own, so a new route goes in both), for a pushed page ([docs/ui.md](docs/ui.md#destinations-and-navigation)). |
| `androidApp` | The Android shell: activity, Media3 player engine, foreground services, notifications, QR scanner, background work. |
| `desktop-webview` | The web engines of the desktop (WebKitGTK, WebView2, WKWebView) behind `WebViewBackend`: the drivers, the helper process they run in and its protocol. `desktopApp` and `harness` share it. It depends only on `sharedLogic`. |
| `desktopApp` | The desktop shell: window frame, libmpv player engine, tray, notifications, picture-in-picture, packaging for Flatpak, AppImage, Windows and macOS. |
| `iosApp` | The iOS shell, which only a build with `-Pios` includes: the `TybaKit` framework over `sharedUI`, what iOS binds in Koin, and the Swift app and Xcode project that hold it. |
| `testing` | Fakes shared by the tests: a fake player engine and a fake torrent engine, each with its contract, `TestGraph` (the production Koin graph over an in-memory database), `AppFixture`, a fake tunnel, fixtures. |
| `architecture` | The Konsist rules (`ArchitectureTest`) that hold the module layering and source conventions over every module's Kotlin files; the repo-wide input of its test task lives here. |
| `harness` | `tyba-harness`, a CLI that records and replays an extension's HTTP traffic and WebView pages and signs a repo's `index.json`. |
| `baselineprofile` | Generates and measures the Android baseline profile. |

Extensions themselves live in the `tyba-official-extensions` repo, never here ([ADR 0004](docs/adr/0004-extension-trust.md)); the sandbox, signing and integrations are in [docs/extensions.md](docs/extensions.md).

## Conventions

- `desktopApp` and `desktop-webview` are plain `kotlin("jvm")` modules with `src/main` and `src/test`.
- Layout by feature ([ADR 0002](docs/adr/0002-module-layout-and-di.md)): inside `sharedLogic` and `sharedUI`, one package per feature (`history/`, `feed/`, `subscriptions/`, ...) holds its models, repository, Koin module, ViewModel and screens; the UI code several features share (the `core`, `detail`, `itemdialogs` and `filter` packages) lives in `ui-core`, the comic and book readers (`reader` and `book`) live in `feature/reader`, the player and watch together screens (`player` and `watch`) live in `feature/player`, the subscriptions and media link screens (`subscriptions` and `medialink`) live in `feature/subscriptions`, the settings screens (`settings`) live in `feature/settings`, and the Room entities, DAOs, database, type converters, migrations and views of every feature go in `sharedLogic`'s `database/`. The root of `sharedUI` holds only the app entry (`App`, `AppViewModel`, `AppModule`, `UiModule`), `ui-core` holds only `core`, `detail`, `itemdialogs` and `filter`, `feature/reader` holds only `reader` and `book`, `feature/player` holds only `player` and `watch`, `feature/subscriptions` holds only `subscriptions` and `medialink`, and `feature/settings` holds only `settings`. `ArchitectureTest` holds this: nothing sits in the `sharedui` root but the app entry, files of `sharedui.core`, `sharedui.detail`, `sharedui.itemdialogs` and `sharedui.filter` live only in `ui-core` and `ui-core` imports no feature or `shell`, files of `sharedui.reader` and `sharedui.book` live only in `feature/reader` and `feature/reader` imports no other feature or `shell`, files of `sharedui.player` and `sharedui.watch` live only in `feature/player` and `feature/player` imports no other feature or `shell`, files of `sharedui.subscriptions` and `sharedui.medialink` live only in `feature/subscriptions` and `feature/subscriptions` imports no other feature or `shell`, files of `sharedui.settings` live only in `feature/settings` and `feature/settings` imports no other feature or `shell`, there is no `sharedlogic.library`, those Room declarations are only in `database/` (the sync open callback and the database builders are Room types that live elsewhere by design), and a file of `core/` or a subpackage, in any main source set, is used by at least two features (a Koin module and the `Platform.*.kt` platform wiring are exempt) and is never a ViewModel. `sharedLogic` stays one module, since every domain shares one Room `TybaDatabase`; the UI splits into `ui-core`, feature modules over it (`feature/reader`, `feature/player`, `feature/subscriptions` and `feature/settings`) and the `sharedUI` shell, which moves its largest features out as their edits grow costly.
- Packages: `io.gitlab.marcosfariasdev.tyba.sharedlogic`, `...sharedui` (sharedUI resources in `...sharedui.resources`, ui-core's in `...uicore.resources`, feature/reader's in `...featurereader.resources`, feature/player's in `...featureplayer.resources`, feature/subscriptions' in `...featuresubscriptions.resources`, feature/settings' in `...featuresettings.resources`), `io.gitlab.marcosfariasdev.tyba` for `androidApp`, `...tyba.desktop` for `desktopApp` and `...tyba.desktop.webview` for `desktop-webview`. A source file's directory is its package relative to the module's base package (`core/sharedLogic/src/commonMain/kotlin/database/FeedDao.kt`), never the full `io/gitlab/...` chain.
- The shared modules target `jvm()` and Android, and iOS in a build with `-Pios`, and `commonMain` is platform-neutral: `CommonMainJdkImportsTest` rejects JVM imports and APIs from `java`, `javax`, `okhttp3`, `org.bouncycastle`, `com.google.zxing` and `kotlin.jvm` (except `JvmInline`), fully qualified references, bare `@Volatile` without `kotlin.concurrent.Volatile`, and `System`, `Runtime`, `Charsets`, `platformLocale` and JVM exception types, as well as `synchronized(` and `@Synchronized`. Platform code goes to `androidMain` or `jvmMain`, and code identical on both targets to `jvmSharedMain`, the intermediate source set of the JVM and Android targets ([ADR 0002](docs/adr/0002-module-layout-and-di.md)). What needs a library with no web artifact (`room-runtime`, `sqlite-bundled`, `quickjs-kt`, and Okio's gzip and zip) goes to `nonWebMain` of `sharedLogic`, above `jvmSharedMain` and `nativeMain`, with the code over it: `TybaDatabase` and its migrations, the repository implementations, sync, backup, downloads, torrents, the extension runtime (`QuickJsRuntime`) and the Koin modules. It is held to the same platform-neutral rule, since iOS compiles it too, and `CommonMainJdkImportsTest` keeps those libraries out of `commonMain`. `commonMain` keeps the repository interfaces, the models, the entities and the DAO interfaces (`room-common` has a web artifact). Three interfaces are the seams between them: `SettingsStorage` (what `PrefStore` needs of the database: `RoomSettingsStorage`), `ExtensionRuntime` (`QuickJsRuntime`) and `ExtensionRepository`, which opens one. `FeedRepository.kt` has the interface and `RoomFeedRepository.nonWeb.kt` the class over the database; a file split between the two with more than one class keeps its name (`Series.kt`, `Series.nonWeb.kt`). `ui-core` and `feature/reader` keep their code over Skia's own API in `skiaMain` (`skiaSourceSet()` in `build-logic`), which the JVM shares with iOS and which is held to `commonMain`'s rule. A small stateless function is an `expect`/`actual` function: the formatting in `time`, the `crypto` primitives, URI, address and zip parsing, the `concurrent` collections, `systemFileSystem()`, and the composables and Compose helpers of `sharedUI`. A platform service with state or dependencies is an interface in `commonMain` whose implementation the platform module binds in Koin, with a fake in `testing`: `SyncSockets` (`JsseSyncSockets`, `FakeSyncSockets`), `LoopbackRedirects` (`SocketLoopbackRedirects`, `FakeLoopbackRedirects`), the network engine under the one `AppNetwork` of `networkModule` (`NetworkEngine.Factory`: `OkHttpNetworkEngine`, `FakeNetworkEngine`), the loopback proxies and relay clients (`LoopbackProxies`: `SocketLoopbackProxies`, `FakeLoopbackProxies`), the torrent engine (`TorrentEngine`: `JlibtorrentEngine`, `FakeTorrentEngine`, [ADR 0028](docs/adr/0028-torrents-opt-in.md)), the loopback SOCKS5 server (`LoopbackSocks`: `SocketLoopbackSocks`, `FakeLoopbackSocks`) and Room's builder (`androidDatabaseModule`, `desktopDatabaseModule`), like the `SyncHost`, the `Tunnel`, the `PlayerEngine` and the `DownloadHost`. `ArchitectureTest` rejects an `expect` class, interface or object (Room's generated `TybaDatabaseConstructor` aside), an `expect` function that reads the Koin graph, and one that returns a service, an interface a class in `testing` fakes.
- Convention plugins in the included build `build-logic`: `tyba.kmp`, `tyba.kmp.library` (adds the Android library target, SDK levels from the catalog, namespace `io.gitlab.marcosfariasdev.tyba.` and the module's path without `app` or `core`, in lowercase letters: `featurereader`), `tyba.jvm`, `tyba.android.application` and `tyba.android.test` (the Android test module of `baselineprofile`; each with `tyba.detekt`, `tyba.spotless` and the app version from `-PappVersion`), `tyba.kover` (the modules the root coverage report measures), `tyba.pitest` (PIT over a multiplatform module's jvm target, `:core:sharedLogic:pitest`), `tyba.compose` (the Compose compiler and JetBrains Compose plugins, the stability configuration and, in a multiplatform module, the Material 3 opt-ins, for a module that draws UI: `ui-core`, `feature/reader`, `feature/player`, `feature/subscriptions`, `feature/settings`, `sharedUI`, `androidApp`, `desktopApp`), and `tyba.ui.library` (a UI module the `sharedUI` shell builds on, `ui-core` and each feature module: `tyba.kmp.library`, `tyba.kover` and `tyba.compose`, Android resources, and the copy of its Compose resources that `sharedUI`'s Android host test reads through `hostTestComposeResourcesOf`). A new shared module is `plugins { id("tyba.kmp.library") }` and nothing else; a new UI feature module is `plugins { id("tyba.ui.library") }`, included in `settings.gradle.kts`, listed in `sharedUI`'s `hostTestComposeResourcesOf` and in the root `build.gradle.kts` Kover report, whose resource-package excludes take its resource package. The JDK and SDK levels are catalog versions, Compose libraries come from the catalog, and modules depend on each other through type-safe project accessors (`projects.core.sharedLogic`).
- Koin builds the graph ([ADR 0002](docs/adr/0002-module-layout-and-di.md)): `sharedLogicModules` (`di/Modules.nonWeb.kt`: `coreModule` from `core/CoreModule.nonWeb.kt` with the app's infrastructure and the settings (`PrefStore`), then one module per domain: the repositories in `repositoryModule`, each service's in its feature package (`syncModule`, `watchModule`, `networkModule`, `trackersModule`, `integrationsModule`, `titlesModule`, `readerModule`, `telegramModule`, `torrentModule`) and `startupModule` with `AppStartup`, the start-up `App` runs and the notices it reports, `lockModule` with the lock's `LockSecrets`, `downloadModule` with `DownloadManager` and `playerModule` with `PlayerParts` and `PlayerController`; each class takes the repositories and services it uses as constructor parameters, and no facade hands out the graph), `uiModule` in `sharedUI` (`UiModule.kt`; it includes `appModule` for `AppViewModel`, `coreUiModule` for the shared use cases, `itemDialogsModule` and one module per feature with its ViewModels, `historyModule`, `feedModule`, `browseModule`, `subscriptionsModule`, `settingsModule`, `playerModule` and the rest of the feature packages; the `watchModule` and `playerModule` there are the UI's, apart from `sharedLogic`'s of the same name), and a platform module in each app (`androidModule`, `desktopModule`) for what differs per platform: the database file and Room's builder over it (`androidDatabaseModule`, `desktopDatabaseModule`) and the cache and books directories `coreModule` names, the `SyncHost` and the WireGuard `Tunnel` (`androidSyncHost` and `androidTunnel`, `desktopSyncHost` and `desktopTunnel`), the device sync and watch together sockets (`JsseSyncSockets`) and the tracker sign-in's loopback receivers (`SocketLoopbackRedirects`), the network engine (`OkHttpNetworkEngine`), the loopback proxies (`SocketLoopbackProxies`) and the loopback SOCKS5 server (`SocketLoopbackSocks`), the torrent engine (`JlibtorrentEngine`), the translation library (`TinyTranslateAdapter`), the speech recognition library (`TinyAsrAdapter`), what Telegram runs on (`TelegramHost`), who opens the app lock (`LockCheck`), the player engine and platform (on the desktop with the `ProxyBridge` for mpv and ffmpeg), the download host and the app scope. Each app sets the core module's `DeviceState` (the metered network, the battery, the WebView engine, where new uploads are posted), and `NetworkPolicy` reads it with the settings (heavy load, network images, the device sync verdict). Before the first request each app calls `startAppNetwork` (`Main.kt` on the desktop; on Android `AndroidStart`, which Koin builds once, every entry point gets first and which also attaches the platform's hooks). `TybaApp` and `Main.kt` call `startKoin`; Android components take what they need with `get()` or `inject()`. `App` takes the graph with `koinInject` and passes it down as parameters; a `CompositionLocal` carries only a value or a platform service the whole tree reads (`LocalDesktop`, `LocalFloatingLift`), never a dependency; a destination takes its ViewModel with `koinViewModel` (declared with `viewModelOf` in the feature's module, its `SavedStateHandle` from the back stack entry); `ArchitectureTest` holds `koinInject` and `koinViewModel` to destinations and keeps every other composable away from the container. Tests build the same graph by hand with `testGraph(...)` and `TestGraph(db, ...)` (`TestGraph` in `testing`: its own Koin application over the shared modules with the core module's values as defaults, and `get<T>()` for a part); the UI tests wrap it in an `AppFixture` from `testing`, which adds the player and the download queue over fakes, and hand its parts to `App` on an isolated Koin application (`TestApp`).
- Outside tools and services sit behind an interface of the app's own ([ADR 0027](docs/adr/0027-outside-tools-behind-adapters.md)); `outsideLibraries` in `ArchitectureTest` lists each library and the files that may use it.
- Shared code accesses local storage through the `systemFileSystem()` accessor in `sharedLogic`, backed by Okio in `jvmSharedMain`.
- Tests: `commonTest` of `sharedLogic` and `sharedUI` runs on the JVM (`:core:sharedLogic:jvmTest`, `:app:sharedUI:jvmTest`) and on the Android host (`:core:sharedLogic:testAndroidHostTest`, `:app:sharedUI:testAndroidHostTest`, enabled by `enableAndroidHostTest()` in `build-logic`; `sharedUI`'s runs on Robolectric), and those of `sharedLogic` and `extension-api` on an iOS simulator ([testing](docs/testing.md#common-tests-on-the-ios-simulator)), with the test's own actuals in `iosTest`; the tests of `ui-core` and the feature modules live in `sharedUI`'s test source sets, next to the screens they drive; `jvmSharedTest` (`sharedLogic`) tests the `jvmSharedMain` actuals on both targets; `jvmTest` holds what needs the desktop JVM (desktop UI fixtures, Roborazzi goldens, Jazzer fuzzing). Nothing persisted depends on package names: sync messages carry explicit `@SerialName`s.

## How data moves

1. A repo's signed `index.json` lists extensions; an installed extension is a JS bundle run in QuickJS, and its HTTP goes through the app's own client, limited to the hosts it declares or the user grants ([ADR 0003](docs/adr/0003-extensions-are-sandboxed-scripts.md), [ADR 0004](docs/adr/0004-extension-trust.md)).
2. `FeedRepository` runs the refresh rounds that call extensions (and RSS feeds directly) for the subscriptions' uploads, `BrowseRepository` calls them to search and to page through their sections, and `StreamRepository` calls them to resolve streams; they keep the results in the database. A [built-in source](docs/extensions.md#built-in-sources), written in Kotlin, answers the same calls.
3. The UI observes the repositories' flows (history through `HistoryRepository`, groups and categories through `GroupRepository`, subscriptions through `SubscriptionRepository`, the feed and its refresh through `FeedRepository`, Browse and search through `BrowseRepository`); each destination's ViewModel takes the repositories it reads from Koin, which builds one of each ([ADR 0002](docs/adr/0002-module-layout-and-di.md)).
4. The player controller in `sharedLogic` drives a platform engine (Media3 or libmpv) and writes history and progress through `HistoryRepository`.
5. Device sync exchanges database changes with the other paired devices directly, by table and with the device's choices of what it syncs ([ADR 0007](docs/adr/0007-device-sync.md)).

The flowchart follows those steps: extensions and built-in sources fill the database, the UI reads it through flows, the player writes history back, and sync copies tables between devices.

```mermaid
flowchart LR
    index["Signed repo index.json"] --> runtime["QuickJsRuntime"]
    runtime --> calls["SourceCalls and the repositories"]
    builtIn["BuiltInSources<br/>in Kotlin"] --> calls
    rss["RSS feeds"] --> calls
    calls --> room[("Room TybaDatabase<br/>table history and others")]
    history["HistoryRepository"] --> room
    calls --> history
    room --> flows["Repository flows"]
    flows --> ui["sharedUI App"]
    ui --> controller["PlayerController"]
    controller --> engine["PlayerEngine<br/>Media3 or libmpv"]
    controller --> history
    room <--> sync["SyncService<br/>SyncStore"]
    sync <--> other[("Database of a paired device")]
```

## Koin graph

The graph shows which Koin modules `startKoin` loads and what each provides; the platform module is the only one that differs per app.

```mermaid
flowchart LR
    tyba["TybaApp (Android)"] --> androidModule
    main["Main.kt (desktop)"] --> desktopModule
    tyba --> sharedLogicModules
    main --> sharedLogicModules
    tyba --> uiModule
    main --> uiModule
    sharedLogicModules --> coreModule["coreModule<br/>TybaDatabase and its DAOs, HttpClient, HttpFetcher,<br/>BackgroundScope, Clock, IoDispatcher, DefaultDispatcher,<br/>Pacers, ChatConnector, StoreWrites,<br/>DeviceState, NetworkPolicy"]
    sharedLogicModules --> repositoryModule["repositoryModule<br/>built from their dependencies: ArtworkRepository,<br/>TrackingRepository, BookmarkRepository,<br/>QueueRepository, LocalBookRepository,<br/>SeriesRepository, MediaLinkRepository,<br/>WorkSourceRepository, WorkRepository, BackupRepository,<br/>ExtensionRepository, BuiltInSourceRegistry, BrowseRepository, StreamRepository,<br/>HistoryRepository, Copies, SeriesFeed, WorkLanguages,<br/>ChannelRepository, SubscriptionRepository, FeedRepository,<br/>UpcomingRepository, ReleaseDates, GroupRepository, PlaylistRepository, FeedWrites, FeedReads, RssFeeds, Refresh,<br/>SourceCalls, ContentGatekeeper, LinkResolver"]
    sharedLogicModules --> services["syncModule, watchModule, networkModule,<br/>trackersModule, integrationsModule, titlesModule, readerModule<br/>SyncService, SourceRelay, WatchTogether, TunnelControl,<br/>Trackers, TrackerLogin, TrackerSignIns, SponsorBlock, AniSkip, VoteProvider, BrandingCache, TitlesReload, WorkReaderSettings,<br/>ThisDevice, NetworkPreferences, TrackerPush"]
    sharedLogicModules --> startupModule["startupModule<br/>AppStartup"]
    sharedLogicModules --> lockModule["lockModule<br/>LockSecrets"]
    sharedLogicModules --> downloadModule["downloadModule<br/>DownloadManager"]
    sharedLogicModules --> playerModule["playerModule<br/>PlayerParts, PlayerController"]
    uiModule --> playerUi["PlayerUi"]
    uiModule --> appModule["appModule<br/>AppViewModel, HandoffParts, ShellImages"]
    uiModule --> coreUiModule["coreUiModule<br/>ItemStatusUseCase, ItemActions and the other shared use cases"]
    uiModule --> itemDialogsModule["itemDialogsModule<br/>ThumbnailVariantsViewModel, ChannelListViewModel, SaveToPlaylistViewModel"]
    uiModule --> featureModules["one module per feature<br/>historyModule, feedModule, browseModule, subscriptionsModule,<br/>settingsModule, playerModule and the rest, each with its ViewModels"]
    repositoryModule --> featureModules
    featureModules --> screen["HistoryScreen takes HistoryViewModel with koinViewModel"]
    androidModule --> platform["SyncHost, SyncSockets, Tunnel, PlayerEngine, PlayerPlatform,<br/>DownloadHost, LoopbackRedirects, LockCheck, AppScope,<br/>VoiceRecorder"]
    desktopModule --> platform
    androidModule --> paths["DatabaseFile and its Room builder, CacheDir, BooksDir"]
    desktopModule --> paths
    paths --> coreModule
    coreModule --> repositoryModule
    platform -->|"SyncHost, SyncSockets, Tunnel, LoopbackRedirects"| services
    platform -->|"DownloadHost"| downloadModule
    platform -->|"PlayerEngine, AppScope"| playerModule
    platform -->|"PlayerPlatform"| playerUi
    repositoryModule <--> services
    services --> startupModule
    repositoryModule --> startupModule
    startupModule --> app["App takes PlayerUi, AppStartup and the services it reads with koinInject"]
    playerUi --> app
```

## Module dependencies

The graph shows each module's direct dependencies in the Gradle build files (an arrow points to the module it uses). Solid arrows are production dependencies; dotted arrows are test-only (`feature/player`, `feature/subscriptions` and `feature/settings` from `desktopApp`'s test source set, and `testing` from `sharedLogic`, `sharedUI` and `desktopApp` test source sets, which is why production code has no `sharedLogic` and `testing` cycle) or build-time (`androidApp` takes `baselineprofile` as its baseline profile producer, not as an import). The table lists everything a module can import, including what comes through `api` dependencies, so it has no row for `baselineprofile`.

```mermaid
flowchart LR
    androidApp --> sharedUI
    androidApp -.-> baselineprofile
    desktopApp --> sharedUI
    desktopApp --> desktopWebview["desktop-webview"]
    desktopWebview --> sharedLogic
    desktopApp -.-> testing
    desktopApp -.-> featurePlayer["feature/player"]
    desktopApp -.-> featureSubscriptions["feature/subscriptions"]
    desktopApp -.-> featureSettings["feature/settings"]
    iosApp --> sharedUI
    sharedUI --> featureReader["feature/reader"]
    sharedUI --> featurePlayer
    sharedUI --> featureSubscriptions
    sharedUI --> featureSettings
    sharedUI --> uiCore["ui-core"]
    sharedUI --> sharedLogic
    sharedUI -.-> testing
    featureReader --> uiCore
    featurePlayer --> uiCore
    featureSubscriptions --> uiCore
    featureSettings --> uiCore
    uiCore --> sharedLogic
    harness --> sharedLogic
    harness --> desktopWebview
    sharedLogic --> extensionApi["extension-api"]
    sharedLogic -.-> testing
    testing --> sharedLogic
    architecture
```

| module | imports |
|---|---|
| `extension-api` | - |
| `sharedLogic` | `extension-api`, `testing` |
| `testing` | `extension-api`, `sharedLogic` |
| `architecture` | - |
| `ui-core` | `extension-api`, `sharedLogic` |
| `feature/reader` | `extension-api`, `sharedLogic`, `ui-core` |
| `feature/player` | `extension-api`, `sharedLogic`, `ui-core` |
| `feature/subscriptions` | `extension-api`, `sharedLogic`, `ui-core` |
| `feature/settings` | `extension-api`, `sharedLogic`, `ui-core` |
| `sharedUI` | `extension-api`, `sharedLogic`, `ui-core`, `feature/reader`, `feature/player`, `feature/subscriptions`, `feature/settings`, `testing` |
| `androidApp` | `extension-api`, `sharedLogic`, `ui-core`, `sharedUI` |
| `desktop-webview` | `extension-api`, `sharedLogic` |
| `desktopApp` | `extension-api`, `sharedLogic`, `desktop-webview`, `ui-core`, `feature/player`, `feature/subscriptions`, `feature/settings`, `sharedUI`, `testing` |
| `iosApp` | `extension-api`, `sharedLogic`, `ui-core`, `sharedUI` |
| `harness` | `extension-api`, `sharedLogic`, `desktop-webview` |
