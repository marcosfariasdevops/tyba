# sharedLogic

Rules for work below the UI; the root `AGENTS.md` still applies.

- Builds for the JVM and Android: `commonMain` stays platform-neutral (`CommonMainJdkImportsTest` rejects `java`, `javax`, `okhttp3` and `org.bouncycastle` imports). Platform code goes to `androidMain` or `jvmMain` behind `expect`/`actual`, and an `actual` identical on both sits in `jvmSharedMain`. Local storage goes through `systemFileSystem()`.
- Package by feature ([ADR 0002](../docs/adr/0002-module-layout-and-di.md)): one package per feature holds its models, DAO, repository, Koin module and ViewModel; shared code goes in `core/`. `library/` still holds domains not yet moved: move a file to its feature package in the pull request that touches the feature.
- Each data type has its repository interface, wired in `repositoryModule` (`di/Modules.kt`); see the module table in [ARCHITECTURE.md](../ARCHITECTURE.md#modules). A class takes the repositories and services it uses as constructor parameters; no facade hands out the graph (`ArchitectureTest` fails on a production type named `Library`).
- Persisted and synced data never depends on package names: sync messages carry explicit `@SerialName`s.
- The topic doc of the area you touch says how it works: [library](../docs/library.md), [player](../docs/player.md), [extensions](../docs/extensions.md), [sync](../docs/sync.md), [downloads](../docs/downloads.md), [network](../docs/network.md), [backup](../docs/backup.md), [watch together](../docs/watch-together.md), [reader](../docs/reader.md).
- Tests sit in the package of the feature they cover (`src/commonTest/kotlin/<feature>`), build the production Koin graph with `testGraph(...)` (`TestGraph`, from `testing`) or read a repository from it with `get<T>()`, and use the fakes from `testing`; `commonTest` also runs on the Android host (`testAndroidHostTest`), so it stays platform-neutral; mutation testing and fuzzing run nightly ([docs/testing.md](../docs/testing.md)).
