---
id: 001.1
title: Extension image URLs load only over http(s) or from the app's own folders
wave: 001
depends_on: []
---

## Goal
Issue #199 (grill Q5). An extension can return `file:///home/u/...` as a thumbnail, avatar or page image, and the app then shows a local file. That breaks ADR 0003 (extension data stays on the web). The rule is checked in one place, the image loader: only http(s) URLs load, and local files load only from the app's own download folders and its cache folder. Anything else is treated as a broken image.

## Scope
In: a Coil interceptor in front of every image request (`ImageGate.kt`); the download roots passed in from `App`; the desktop screenshot and journey fixtures moved under the library's cache folder so they keep loading; an update note in ADR 0003.
Not in: rewriting URLs in core (`withPickedImages` stays as it is); Media3 notification artwork (`Selection.kt` artworkUrl, `Media3Engine.setArtworkUri`); stream and subtitle URLs (done in #198).

## Files
- `ui/src/commonMain/kotlin/ImageUrls.kt` (new)
- `ui/src/commonMain/kotlin/ImageGate.kt`
- `ui/src/commonMain/kotlin/App.kt` (only the `DataSaverImageLoader(...)` call, line ~172)
- `ui/src/jvmTest/kotlin/ImageUrlRuleTest.kt` (new)
- `desktopApp/src/test/kotlin/verify/Journey.kt`
- `desktopApp/src/test/kotlin/shots/UiShots.kt`
- `docs/adr/0003-extension-trust.md` (append an Update section)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. If the worktree has no `local.properties`, export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` first. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API.

Context: `DataSaverImageLoader(library)` in `ImageGate.kt` sets the process-wide Coil `ImageLoader` with `CacheOnlyWhileBlocked` and `KtorNetworkFetcherFactory`. Downloaded comic pages are `file://` URIs from `core/download/Offline.kt` (`localPages`), under a `DownloadHost.locations()` folder. Custom covers are `ByteArray`s (ADR 0081), not files. `ThumbnailLoad.kt` `classify(Throwable)` treats `IllegalStateException` as PERMANENT (moves to the next candidate) and anything else non-HTTP as TRANSIENT (retries).

1. Create `ImageUrls.kt`:
   - `internal class BlockedImageUrl(data: String) : IllegalStateException("image URL not allowed: $data")`. KDoc: it extends IllegalStateException so the thumbnail ladder treats it as permanent.
   - `internal fun imageAllowed(data: Any?, roots: List<File>): Boolean`:
     - `String` or `coil3.Uri` (use `toString()`): scheme `http`/`https` (case-insensitive) → true. Scheme `file` → `File(URI(s))` under a root. No scheme and an absolute path (`/...`, or a Windows drive path like `C:\` or `C:/`, which look like a one-letter scheme) → `File(s)` under a root. Any other scheme (`content:`, `data:`, `jar:`, `ftp:`, `android.resource:`) or a relative path → false.
     - `java.io.File` or `okio.Path` → under a root.
     - `null`, `ByteArray` and anything else (resource ids, `Painter`, `ImageBitmap`, `coil3.Image`) → true: app-made data, not a URL.
     - "Under a root" means `runCatching { f.canonicalFile.toPath().let { p -> roots.any { p.startsWith(it.canonicalFile.toPath()) } } }.getOrDefault(false)`. Canonical paths stop `..` and symlink escapes, as in `DownloadStore.managed`.
2. In `ImageGate.kt` add `internal class OnlyAllowedImages(private val roots: () -> List<File>) : Interceptor`. If `imageAllowed(chain.request.data, roots())`, call `chain.proceed()`; else return `ErrorResult(null, chain.request, BlockedImageUrl(chain.request.data.toString()))` (check the Coil 3.6 `coil3.request.ErrorResult` constructor). Add it FIRST in `.components { }`, with a `// why:` naming ADR 0003 and #199. Change the signature to `DataSaverImageLoader(library: Library, downloads: DownloadManager)` with `roots = { downloads.locations().map { File(it.path) } + library.cacheDir }`. KDoc: local files only from the download folders and the app cache.
3. `App.kt`: call `DataSaverImageLoader(library, player.downloads)`.
4. Audit: `rg -n "AsyncImage\(|ImageRequest.Builder|\.data\(" ui/src/commonMain`. For each image model that is not a stored URL, `ByteArray` or resource, confirm it stays allowed (for example a cover picked with FileKit is read to bytes in `CoverViewer.kt`). If a `content://` or other app-local model shows up, make sure the rule still allows it, without opening other schemes, and note it in Risks.
5. Fixtures (they seed `file://` thumbnails and comic pages):
   - `Journey.kt`: in `newLibrary = { d, clock -> Library(d, ..., chatConnector = scriptedChat) }`, also pass `cacheDir = work`. `Thumbs(File(work, "thumbs"))` and `File(work, "comic")` are then under the cache folder. The seeded chapter download under `File(out, "downloads")` is already a download location.
   - `UiShots.kt`: move `thumbs` to `Thumbs(File(work, "thumbs"))`. Declare `work` before `thumbs`, and keep the `// why: one fork per size` reasoning, since `work` is a temp dir per fork. In `env()`, pass `cacheDir = work` to `Library(...)`.
   - Do not change `ComicFixtureTest` (core only, no loader).
6. Test `ImageUrlRuleTest.kt` (`ui/src/jvmTest`, package `io.gitlab.marcosfariasdev.tyba.ui`):
   - Pure cases: http and https allowed; `file://` and a bare path under a root allowed; `file://` outside every root refused; `..` escaping a root refused; `content://x`, `data:image/png;base64,...`, `jar:file:...`, `ftp://h/x.png` and `x.png` refused; `ByteArray(1)` and `null` allowed.
   - Loader case: write a 2x2 PNG with `ImageIO` inside a temp root and another outside it. Build `ImageLoader.Builder(PlatformContext.INSTANCE).components { add(OnlyAllowedImages { listOf(root) }) }.build()`. `execute(ImageRequest.Builder(PlatformContext.INSTANCE).data("file://...").build())` is a `SuccessResult` inside and an `ErrorResult` with `BlockedImageUrl` outside.
   - `assertEquals(LoadFailure.PERMANENT, classify(BlockedImageUrl("x")))`.
7. ADR 0003: append `## Update (2026-11-26): image URLs`. The image loader accepts only http(s), and local files only under the download folders and the app cache, checked in one Coil interceptor; anything else shows as a broken image (#199).
8. Run the acceptance commands. The last commit message ends with `Closes #199`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*ImageUrlRuleTest*' --tests '*ThumbnailLoadTest*' --tests '*ThumbnailRetryUiTest*' --tests '*FeedChipsTest*' --tests '*SubscriptionsNavTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:test --tests '*ComicFixtureTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileTestKotlin
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
```

## Risks
- Windows portable: drive paths (`C:\...`) must count as paths, not as a scheme `c`.
- `library.cacheDir` also holds converted subtitles and transcripts, so an extension could show those app files. They are the app's own data, not the user's files, which ADR 0003 cares about.
- `ThumbnailRetryUiTest` replaces the singleton loader with a fake; it doesn't call `DataSaverImageLoader`, so it is unaffected.
- Media3 artwork for the Android media notification still accepts any URL. That is outside the image loader; file a follow-up if needed.
