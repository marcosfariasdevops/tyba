---
id: 001.3
title: "#324 logic: EPUB container and package reader, refusals, fixture and fuzz target"
wave: 001
depends_on: []
---

## Goal
Read an EPUB file's structure in `:sharedLogic` (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.book`):
- the container, the OPF metadata, the manifest and the spine;
- the table of contents, from the EPUB 3 nav or the EPUB 2 NCX;
- the cover and the reading direction.

Refuse DRM, fixed-layout, oversized and broken files with a typed rejection. Give access to each resource's bytes with size caps. Add a test-fixture builder for tiny EPUBs in `:testing`, unit tests, and a Jazzer fuzz target.

The spec is ADR 0122 (`docs/adr/0122-books-and-the-epub-reader.md`, section "Reading an EPUB"). It may land in the same wave; this plan restates what you need. This plan does not turn content documents into blocks: plan 002.1 combines this reader with `htmlBlocks` from 001.2.

## Scope
In scope:
- `Epub.kt`, with `BookRejection`, `BookRejected`, `EpubPackage`, `EpubTocEntry`, `openEpubPackage(file)`, `readEpubPackage(bytes)` and `resolveHref(base, href)`.
- `EpubFixture.kt` in `:testing` (`testEpub(...)`, `TINY_PNG`).
- `EpubPackageTest`.
- A fuzz target `ParseEpubPackageFuzzTest`.
- One line in `docs/testing.md`.

Out of scope:
- blocks and rendering;
- the network;
- the library.

## Files
- `sharedLogic/src/commonMain/kotlin/book/Epub.kt` (new)
- `testing/src/commonMain/kotlin/EpubFixture.kt` (new)
- `sharedLogic/src/commonTest/kotlin/book/EpubPackageTest.kt` (new)
- `sharedLogic/src/jvmTest/kotlin/fuzz/FuzzTests.kt` (add one class)
- `docs/testing.md` (the "Fuzz tests" paragraph: add "EPUB files" to the list of readers)

## Steps
1. **Rejections.**
   ```kotlin
   public enum class BookRejection { NOT_EPUB, DRM, FIXED_LAYOUT, TOO_LARGE, BROKEN }
   public class BookRejected(public val reason: BookRejection, message: String) : Exception(message)
   ```
   Limits, as `internal const val`:
   - `MAX_EPUB_BYTES = 100L * 1024 * 1024` (the file);
   - `MAX_ENTRY_BYTES = 16L * 1024 * 1024` (one uncompressed resource read);
   - `MAX_ENTRIES = 10_000`.
2. **Zip access.** Use an internal interface `ZipSource : AutoCloseable` with `names: Set<String>`, `size(name): Long?` (uncompressed when known) and `read(name: String, max: Long = MAX_ENTRY_BYTES): ByteArray`.
   - `read` throws `BookRejected(TOO_LARGE)` past `max`, reading through a bounded loop in the style of `readLimited` in `extension/Manual.kt`, never trusting the header size.
   - It throws `BookRejected(BROKEN)` for a missing entry.
   - There are two implementations:
     - `FileZip(java.util.zip.ZipFile)`. The constructor refuses a file over `MAX_EPUB_BYTES` with `TOO_LARGE`, and maps `ZipException`/`IOException` to `NOT_EPUB`.
     - `BytesZip(ByteArray)`, which uses `ZipInputStream` and keeps the entries in a map. Total bytes are capped at `MAX_EPUB_BYTES`, and a bad stream gives `NOT_EPUB`.
   - Both refuse more than `MAX_ENTRIES` entries (`TOO_LARGE`) and ignore directory entries. Names are taken as stored. A name with `..` segments or a leading `/` is kept but can never be reached by `resolveHref`.
3. **Parsing order** (one `internal fun parse(zip: ZipSource): EpubPackage`):
   1. **Container.** Read `META-INF/container.xml` with `Ksoup.parse(xml, parser = Parser.xmlParser())`. Take the first `rootfile[full-path]` whose `media-type` is `application/oebps-package+xml`, or the first one at all. If there is none, refuse: `NOT_EPUB` when the archive has no `mimetype` entry and no container, else `BROKEN`.
   2. **DRM.** Refuse `DRM` when `META-INF/rights.xml` exists. Refuse `DRM` when `META-INF/encryption.xml` has an `EncryptionMethod` whose `Algorithm` is neither `http://www.idpf.org/2008/embedding` nor `http://ns.adobe.com/pdf/enc#RC`. Collect the obfuscated font URIs and ignore them.
   3. **OPF.** Read the OPF with the XML parser, and match element names without their namespace prefix (`dc:title` becomes `title`). From it take:
      - `version` (2 or 3);
      - `metadata`: `title` (first non-blank, else the file name without `.epub`, else "Untitled"), every `creator` in order, the first `language`, the first `description` (strip tags with `Ksoup.parse(...).text()`);
      - `manifest`: `id`, `href` resolved against the OPF folder, `media-type` and `properties`;
      - `spine`: `itemref idref` in order, each with `linear`, and its `toc` attribute for EPUB 2;
      - `page-progression-direction`.
   4. **Fixed layout.** Refuse `FIXED_LAYOUT` when the metadata has `meta[property=rendition:layout]` with text `pre-paginated`.
   5. **Spine.** An empty spine, or a spine whose idrefs are all missing from the manifest, is `BROKEN`. Spine items whose media type is not `application/xhtml+xml` or `text/html` are skipped.
   6. **TOC:**
      - EPUB 3: the manifest item with property `nav`. Read it with the HTML parser, find `nav[epub:type~=toc]` (or the first `nav`), and walk its `ol > li > a|span` into `EpubTocEntry(title, href, depth)` with each href resolved against the nav's folder.
      - EPUB 2: the item the spine's `toc` names, else the first with `application/x-dtbncx+xml`. Walk its `navMap > navPoint` recursively, taking `navLabel > text` and `content[src]`.
      - Neither: an empty list.
   7. **Cover.** The manifest item with property `cover-image`, else the one whose id is the `content` of `meta[name=cover]`, else none. Its href is resolved.
4. **Public shape.**
   ```kotlin
   public data class EpubTocEntry(val title: String, val href: String, val depth: Int)
   public class EpubPackage internal constructor(...) : AutoCloseable {
       public val version: Int; public val title: String; public val authors: List<String>; public val language: String?; public val description: String?
       public val spine: List<String>            // resolved hrefs of the content documents, in order
       public val toc: List<EpubTocEntry>
       public val coverHref: String?
       public val rightToLeft: Boolean
       public fun has(href: String): Boolean
       public fun bytes(href: String, max: Long = MAX_ENTRY_BYTES): ByteArray   // throws BookRejected
       public fun text(href: String): String                                    // UTF-8, BOM stripped
       override fun close()
   }
   public fun openEpubPackage(file: java.io.File): EpubPackage
   public fun readEpubPackage(bytes: ByteArray): EpubPackage
   /** [href] (percent-decoded, fragment kept) resolved against the folder of [base], an entry name; null when it leaves the archive or is absolute (has a scheme). */
   public fun resolveHref(base: String, href: String): String?
   ```
   `resolveHref` handles `./`, `../` and percent-encoding, and keeps a `#fragment`. It returns null for a scheme (`http:`, `mailto:`, `data:`) or a path that climbs above the root. Plan 002.1 uses it to resolve links and images inside chapters.
5. **Fixture (`testing/src/commonMain/kotlin/EpubFixture.kt`).** Use package `io.gitlab.marcosfariasdev.tyba.sharedlogic.book` (the testing module may declare the packages it serves, as `MihonFixture.kt` does).
   ```kotlin
   public enum class EpubDrm { NONE, RIGHTS, ENCRYPTED, FONT_OBFUSCATION }
   public val TINY_PNG: ByteArray  // a valid 1x1 PNG, as a literal byte array
   public fun testEpub(
       title: String = "A Test Book", authors: List<String> = listOf("Ann Author"), language: String = "en",
       chapters: List<Pair<String, String>> = listOf("c1.xhtml" to "<h1>One</h1><p>First chapter.</p>", "c2.xhtml" to "<h1>Two</h1><p>Second chapter.</p>"),
       version: Int = 3, images: Map<String, ByteArray> = emptyMap(), cover: String? = null,
       fixedLayout: Boolean = false, rightToLeft: Boolean = false, drm: EpubDrm = EpubDrm.NONE,
       opfDir: String = "OEBPS", withToc: Boolean = true,
   ): ByteArray
   ```
   The fixture writes:
   - `mimetype` first and stored (uncompressed, CRC set);
   - `META-INF/container.xml`;
   - the OPF;
   - each chapter wrapped in a full XHTML document;
   - the images;
   - `nav.xhtml` (version 3) or `toc.ncx` (version 2) when `withToc`;
   - the DRM files the `drm` value asks for.

   It uses `ZipOutputStream` over a `ByteArrayOutputStream`. Chapter hrefs and image paths are relative to `opfDir`.
6. **Tests (`EpubPackageTest`)**, all built with `testEpub`. They need a file for `openEpubPackage`: write to `kotlin.io.path.createTempFile` and delete it in a `finally`.
   - EPUB 3 metadata, spine and nav TOC with depth;
   - EPUB 2 with an NCX;
   - no TOC gives an empty list;
   - the cover from `cover-image` and from `meta name=cover`;
   - `rightToLeft`;
   - an OPF in the root (`opfDir = ""`) and in a nested folder;
   - `resolveHref` cases: `../img/a.png`, `%20`, a fragment, `http:` gives null, climbing out gives null;
   - each rejection:
     - `rights.xml` gives `DRM`;
     - encryption with another algorithm gives `DRM`;
     - font obfuscation alone opens;
     - fixed layout gives `FIXED_LAYOUT`;
     - not a zip gives `NOT_EPUB`;
     - a zip without a container gives `NOT_EPUB`;
     - an empty spine gives `BROKEN`;
     - a resource over the cap gives `TOO_LARGE` (call `bytes(href, max = 10)`);
     - more than `MAX_ENTRIES` entries gives `TOO_LARGE` (build that zip inline in the test, with empty entries);
   - `openEpubPackage` and `readEpubPackage` agree on the same bytes;
   - `close()` closes the `ZipFile` (a second `bytes` call fails).
7. **Fuzz target** in `FuzzTests.kt`:
   ```kotlin
   class ParseEpubPackageFuzzTest {
       @FuzzTest(maxDuration = FUZZ_TIME)
       fun readEpubPackage(data: FuzzedDataProvider) {
           rejecting(BookRejected::class) { readEpubPackage(data.consumeRemainingAsBytes()).use { p -> p.spine.forEach { p.text(it) } } }
       }
   }
   ```
   No seed file is needed: in a normal run Jazzer replays an empty input.
8. **`docs/testing.md`.** In the "Fuzz tests" paragraph, add "EPUB files" to the list of readers of untrusted input (after "subtitles").
9. Run `tyba-gradle spotlessApply`, then commit: `feat(book): read EPUB packages and refuse DRM and fixed layout`.

## Acceptance
```sh
tyba-gradle :sharedLogic:jvmTest --tests '*EpubPackageTest' --tests '*ParseEpubPackageFuzzTest'
tyba-gradle :testing:jvmTest --tests '*ArchitectureTest'
tyba-gradle spotlessCheck
tyba-gradle :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle :testing:detekt :testing:detektMainJvm
grep -q 'EPUB files' docs/testing.md
```

## Risks
- **`java.util.zip` in commonMain** is fine: both targets are JVMs, and `extension/Manual.kt` already does it. Do not add a zip library.
- **The fuzz target must only throw `BookRejected`.** Wrap every ksoup, zip and charset failure into `BookRejected(BROKEN)` or `NOT_EPUB`. Watch `ZipInputStream` (`ZipException`, `EOFException`, `IllegalArgumentException` for bad names), `ZipFile` and number parsing. A broad catch needs `@Suppress("TooGenericExceptionCaught")` with a `why:` comment, and rethrows `CancellationException` first (there is none here, but keep the pattern).
- **XML namespaces with ksoup's XML parser.** Element names keep their prefix (`dc:title`, `opf:item`). Compare on the local part (`substringAfter(':')`) and lowercase it.
- **Zip bombs.** Never call `readBytes()` on an entry stream. Use the bounded loop.
- **The fixture lives in `:testing`**, so the sharedUI tests of later plans can use it. Do not name a class `Fake*` outside `:testing` (`ArchitectureTest.fakesLiveInTheTestingModule`).
- **Siblings.** 001.2 creates `Blocks.kt`, `Xhtml.kt` and `Offsets.kt` in the same package. Do not create files with those names or declare `Block`, `Run` or `BookDocument` here. 001.1 owns `docs/adr/`.
