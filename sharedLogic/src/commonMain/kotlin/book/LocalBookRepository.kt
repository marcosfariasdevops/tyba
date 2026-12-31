package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CACHE_KEEP_MILLIS
import okio.Path
import okio.Source

/** A book file brought in from this device: its content [hash] (the series id), its [title], and whether the same bytes were already imported. */
public data class ImportedBook(val hash: String, val title: String, val alreadyThere: Boolean)

/** A line of a local book's table of contents. [offset] is where it starts in the book's text, which is also where the reader opens. */
public data class BookContentsEntry(val title: String, val depth: Int, val offset: Int)

/** What the page of a local book shows: its [series] and the [contents] its file lists, empty when it lists none. */
public data class LocalBook(val series: Series, val contents: List<BookContentsEntry> = emptyList())

/**
 * Books opened from this device and the reader's files (docs/reader.md): the copies of local books in [BooksDir], the book file
 * cache, opening any book entry, and the fonts imported for the reader. A local book's work is a tracked row of [LOCAL_SOURCE].
 */
public interface LocalBookRepository {
    /**
     * Copies an EPUB, FB2, Markdown or text file into [BooksDir] named by the SHA-256 of its bytes with the extension of its format
     * (found from the content; [fileName] only settles text against Markdown), checks it opens, and adds its work to the library as a tracked
     * work (Planned) of [LOCAL_SOURCE] (docs/reader.md). The app keeps no reference to where it came from. Throws [BookRejected] for DRM, fixed
     * layout or a broken file, leaving nothing behind.
     */
    public suspend fun importBook(input: Source, fileName: String? = null): ImportedBook

    /** The page of a local book: from the copy when it is there, else from the tracked row's title with no sections and no contents. */
    public suspend fun work(hash: String): LocalBook

    /** The one entry of a local book. */
    public suspend fun entry(hash: String): Item

    /** Whether the copy of the local book [hash] is in app storage. */
    public fun hasCopy(hash: String): Boolean

    /** Deletes the copy of [hash]; the tracked row and the history stay. */
    public suspend fun removeCopy(hash: String)

    /**
     * Deletes the copies whose work left the library, the import leftovers older than a day and the reading copies of an earlier run, touching
     * nothing else in [BooksDir]; and the cached books of sources not opened for [CACHE_KEEP_MILLIS].
     */
    public suspend fun prune()

    /** The stored copy of the local book [hash], whatever its format; the path an EPUB copy would have when there is none. */
    public fun file(hash: String): Path

    /**
     * Opens the entry as a ready book: a finished download, for [LOCAL_SOURCE] the copy in app storage, the file cache, then the extension's book() (docs/reader.md).
     * [title] names a one-chapter HTML book when its markup has no heading.
     */
    public suspend fun open(source: String, itemId: String, title: String? = null): OpenedBook

    /** Where the imported fonts live: beside [BooksDir], never inside it, so pruning books cannot touch them. */
    public val fontsDir: Path

    /** The stored file of [ref], or null when [ref] is not a [customFontRef] or this device does not have the file (it was imported elsewhere). */
    public fun fontFile(ref: String): Path?

    /**
     * Copies [bytes] into [fontsDir] named by their SHA-256 and returns the [customFontRef]; the same file twice is stored once. [loads] is the
     * platform's check that the stored file really loads as a font; a file that fails it is removed again. Throws [InvalidFont] for either failure.
     */
    public suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String
}
