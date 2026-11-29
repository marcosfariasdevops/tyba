---
id: 002.1
title: "#324 logic: open a book entry from a source, the cache, a download or this device"
wave: 002
depends_on: [001.2, 001.3, 001.4]
---

## Goal
Add one function the reader calls to get a ready document for any book entry: `Library.openBook(source, itemId)`. Its sources, in order (ADR 0122, "Downloads" and "Books on this device"):
1. a finished download;
2. for the local source `@device`, the copy in app storage;
3. the app's file cache;
4. the extension's `book(itemId)`, as an EPUB URL fetched to the cache or an HTML fragment.

The result is a `BookDocument` (001.2) plus a way to load its images. This plan also adds `Library.booksDir`, the folder for local copies, wired on desktop and Android.

## Scope
In scope:
- `book/Document.kt`: `readEpub(pkg)` turns an `EpubPackage` (001.3) into a `BookDocument`.
- `book/Load.kt`: `LOCAL_SOURCE`, `OpenedBook`, `BookImage`, `BookUnsupported`, `BookNotOnDevice`, `Library.openBook`, and `Library.localBookFile(hash)`.
- `download/BookFiles.kt`: the downloaded-book layout constants and the read side `Library.localBook(...)`.
- `Offline.kt`: `localMedia` returns null for every `readable` type.
- `Library.kt`, with a `booksDir` constructor parameter; both `OpenLibrary.kt` files; `testLibrary(booksDir = …)`.
- Tests.

Out of scope:
- writing downloads (003.2);
- importing local files (003.3);
- the UI.

## Files
- `sharedLogic/src/commonMain/kotlin/book/Document.kt` (new)
- `sharedLogic/src/commonMain/kotlin/book/Load.kt` (new)
- `sharedLogic/src/commonMain/kotlin/download/BookFiles.kt` (new)
- `sharedLogic/src/commonMain/kotlin/download/Offline.kt`
- `sharedLogic/src/commonMain/kotlin/library/Library.kt` (constructor parameter only)
- `sharedLogic/src/jvmMain/kotlin/library/OpenLibrary.kt`
- `sharedLogic/src/androidMain/kotlin/library/OpenLibrary.kt`
- `testing/src/commonMain/kotlin/TestLibrary.kt`
- `sharedLogic/src/commonTest/kotlin/book/ReadEpubTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/BookLoadTest.kt` (new)

## Steps
1. **`booksDir`.**
   - Add `public val booksDir: java.io.File = java.io.File(System.getProperty("java.io.tmpdir"), "tyba-books")` to the `Library` constructor, after `cacheDir`, with the KDoc "The app's own copies of books opened from this device (ADR 0122); never a downloads location".
   - Desktop `openLibrary`: `booksDir = File(dataDir, "books")`.
   - Android: `booksDir = File(app.filesDir, "books")`.
   - `testLibrary`: add a `booksDir: File = kotlin.io.path.createTempDirectory("tyba-books").toFile()` parameter and pass it through.
2. **EPUB to document (`Document.kt`).**
   ```kotlin
   /** The document of an opened EPUB: each spine item through htmlBlocks, the TOC mapped to chapters and blocks (ADR 0122). */
   public fun readEpub(pkg: EpubPackage): BookDocument
   ```
   - For each spine href, call `htmlBlocks(pkg.text(href)) { raw -> … }`. The resolver:
     - an http(s) href stays as it is (a web link);
     - any other scheme gives null;
     - otherwise `resolveHref(href, raw)`, which is kept only when `pkg.has(it.substringBefore('#'))`, or when it is a link to another spine item (check without the fragment).
     Images keep the resolved entry name as `src`.
   - Links are stored as `"<href>#<frag>"`.
   - The chapter title is the TOC title of that href if there is one, else `ChapterBlocks.title`.
   - Map each TOC entry to `TocEntry(title, chapter = spine index of href, block = anchors[frag] ?: 0, depth)`. Drop entries whose href is not in the spine. An empty TOC falls back to one entry per chapter with a title.
   - Copy the title, authors, language, description and `rightToLeft`.
   - A spine item whose text fails with `BookRejected(TOO_LARGE)` propagates. Any other per-chapter `BookRejected` keeps the chapter with no blocks.
3. **`Load.kt`.**
   ```kotlin
   /** The built-in source of books opened from this device (ADR 0122); no extension id can take it. */
   public const val LOCAL_SOURCE: String = "@device"
   public class BookUnsupported(public val source: String) : IllegalStateException("$source cannot open books")
   public class BookNotOnDevice(public val itemId: String) : IllegalStateException("this book is not on this device")
   public sealed interface BookImage { public data class Bytes(val bytes: ByteArray) : BookImage; public data class Url(val url: String, val headers: Map<String, String>) : BookImage }
   public class OpenedBook internal constructor(public val document: BookDocument, private val images: (String) -> BookImage?, private val onClose: () -> Unit) : AutoCloseable {
       /** The image of a block's src, or null when it cannot be read; reads from the file on the caller's thread, so call it off the main thread. */
       public fun image(src: String): BookImage? = images(src)
       override fun close(): Unit = onClose()
   }
   public fun Library.localBookFile(hash: String): java.io.File = java.io.File(booksDir, "$hash.epub")
   public suspend fun Library.openBook(source: String, itemId: String): OpenedBook
   ```
   The order inside `openBook` (all file work under `withContext(ioDispatcher)`):
   1. `localBook(source, itemId)` from `BookFiles.kt`. When it is non-null, return it.
   2. `source == LOCAL_SOURCE`: `localBookFile(itemId)` exists? Then `openEpubPackage(file)`, `readEpub`, images as `Bytes(pkg.bytes(src))`, and close the package on close. Otherwise throw `BookNotOnDevice(itemId)`.
   3. **Cache.** The folder is `File(cacheDir, "books")`, and the key is `sha256Hex("$source\u0000$itemId")` (use `java.security.MessageDigest`).
      - If `<key>.epub` exists, open it as in 2.
      - If `<key>.html` and `<key>.json` exist (the JSON is a small `@Serializable` record of `baseUrl` and `headers`), build the HTML document as in 4 without calling the source.
   4. **The source:** `callSource(source) { rt -> if (!rt.hasBook()) throw BookUnsupported(source) else rt.book(itemId) }`.
      - **EPUB:** `fetchTo(http, epub, headers, part)` (from `download/Fetch.kt`) into `<key>.epub.part`, aborting with `BookRejected(TOO_LARGE)` past `MAX_EPUB_BYTES` through the `onProgress` callback; delete `totalFile(part)` and rename to `<key>.epub`; then open it as in 2. Use `sourceRelay.proxyFor(source)?.http ?: http`, the way `DownloadManager.processChapter` does.
      - **HTML:** write `<key>.html` and `<key>.json`, then build a document with one chapter: `htmlBlocks(html) { raw -> resolve against baseUrl }`. Resolve with `io.ktor.http.URLBuilder(baseUrl).takeFrom(raw)`. Keep http(s) only, and null for other schemes; with no `baseUrl` keep only absolute http(s). Images are `Url(src, headers)`. The title is the entry's title when the caller knows it: add an optional `title: String? = null` parameter and use `title ?: blocks.title ?: itemId`.
4. **`BookFiles.kt` (read side).**
   ```kotlin
   internal const val BOOK_INDEX = "book.json"         // marks a downloaded HTML-chapter folder (ADR 0122)
   internal const val BOOK_HTML = "chapter.html"
   @Serializable internal data class BookIndex(val html: String = BOOK_HTML, val baseUrl: String? = null, val images: Map<String, String> = emptyMap())  // image URL -> file name
   internal fun java.io.File.isBookDir(): Boolean = isDirectory && java.io.File(this, BOOK_INDEX).isFile
   internal fun java.io.File.isBookFile(): Boolean = isFile && name.endsWith(".epub")
   /** A finished book download opened from disk, or null unless the row is DONE, of type BOOK and its file or folder is there. */
   public suspend fun Library.localBook(source: String, itemId: String): OpenedBook?
   ```
   - For an `.epub` file, open it with `openEpubPackage`.
   - For a book folder, read the index and `chapter.html`, and build the HTML document as in step 3.4. Images whose URL is in `images` become `Bytes(File(dir, name).readBytes())`. Others stay `Url`; a download keeps every image, so this is only a fallback.
   - Expose `writeBookIndex`/`readBookIndex` as `internal`, because plan 003.2 writes them.
5. **`Offline.kt`.** In `localMedia`, change `if (e.type.paged) return null` to `if (e.type.readable) return null` (import `library.readable`). Leave `localPages` as it is.
6. **Tests.**
   - **`ReadEpubTest`**, with `testEpub` from `:testing` written to a temp file:
     - chapters in spine order with blocks;
     - TOC entries mapped to chapter and anchor block;
     - an internal link stored as `href#frag`;
     - an external link kept;
     - an image `src` resolved and its bytes readable through `OpenedBook.image`;
     - a TOC entry to a non-spine href dropped;
     - an empty TOC falls back to chapters;
     - the RTL flag.
   - **`BookLoadTest`.** Build a library as `ComicTest` does (a `manifest()` with minApi 1.34.0 and a JS bundle). Use `testLibrary(http = HttpClient(MockEngine { … }))`, which serves `testEpub()` bytes for the EPUB URL and counts the calls. Cases:
     - the HTML shape gives blocks, relative images resolved against `baseUrl` with headers, and a second `openBook` hits the cache (bundle calls counted with a JS global or an http counter);
     - the EPUB shape is fetched once, and a second open reads the cache;
     - a bundle without `book` throws `BookUnsupported`;
     - `@device` with a file in `booksDir` opens it, and without one throws `BookNotOnDevice`;
     - a DONE download row (insert a `DownloadEntry` with `path` = an `.epub` written in a temp dir, `type = BOOK`, `status = DONE`; see `ChapterTest` for building rows) is read first without calling the source;
     - a DONE folder row with `book.json` reads its local images as `Bytes`;
     - an EPUB over the cap, served with a `Content-Length` above `MAX_EPUB_BYTES`, is refused with `TOO_LARGE`.
     Keep the files tiny: lower the cap with an `internal` parameter `maxBytes: Long = MAX_EPUB_BYTES` on the fetch helper instead of serving 100 MB.
7. Run `tyba-gradle spotlessApply`, then commit: `feat(book): open a book entry from a download, this device, the cache or the source`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*ReadEpubTest' --tests '*BookLoadTest' --tests '*ChapterTest' --tests '*ComicTest' --tests '*ManagerTest'
tyba-gradle :sharedUI:jvmTest --tests '*ReaderRoutingTest'
tyba-gradle :desktopApp:compileKotlin
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm :sharedLogic:detektMainAndroid
tyba-gradle :testing:detekt :testing:detektMainJvm
tyba-gradle :sharedLogic:lintAndroidMain
```

## Risks
- **Do not put book content in the synced source cache.** `SourceCache` (`channel_cache`) syncs with the feed cache. Use files under `cacheDir/books`, as ADR 0122 says.
- **Blocking IO.** `ZipFile`, `fetchTo` and file reads run on `ioDispatcher`. Detekt's `InjectDispatcher` rule wants an injected dispatcher, so use `Library.ioDispatcher`, which already exists.
- **Cancellation.** `callSource` already rethrows `CancellationException`. Leave the `.part` file on cancel so a retry resumes.
- **The `Library` constructor is positional in places.** Add `booksDir` after `cacheDir` as a named parameter with a default. Check that every `Library(` call in the tests, the `testing` module and both `OpenLibrary` files still compiles (`grep -rn "Library(" --include=*.kt`).
- **Siblings in wave 002.**
  - 002.2 edits `library/History.kt`, `library/Reader.kt` and `PrefRegistry.kt`, and adds `book/BookPrefs.kt`.
  - 002.3 adds `book/Paginate.kt`.
  - 002.4 edits `ItemActions.kt`, `Bookmarks.kt`, `LinkSuggestions.kt` and sharedUI files.
  Do not touch any of those.
