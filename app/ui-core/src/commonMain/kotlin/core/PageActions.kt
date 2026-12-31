package io.gitlab.marcosfariasdev.tyba.sharedui.core

/**
 * What an app module lets the reader do with a page image (docs/reader.md), the way [io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform]
 * gives the player its window and screenshots. Every action is optional: a platform that cannot do one says so and the menu leaves it out.
 */
interface PageActions {
    val canSave: Boolean get() = false
    val canShare: Boolean get() = false
    val canCopy: Boolean get() = false

    /** Writes the PNG [png] as [name] in the user's pictures; where it went (shown to the user), or null on failure. */
    suspend fun save(png: ByteArray, name: String): String? = null

    /** Hands the PNG to the system share sheet; false on failure. */
    suspend fun share(png: ByteArray, name: String): Boolean = false

    /** Puts the image on the clipboard; false on failure. */
    suspend fun copy(png: ByteArray, name: String): Boolean = false

    /** A platform with no page actions. */
    object None : PageActions
}

private val UNSAFE_IN_NAMES = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

/** A file name for page [page] (1-based) of [chapter] of [work]: "Work - Chapter - p. 7.png", without characters a file system refuses. */
fun pageFileName(work: String, chapter: String, page: Int): String = fileStem(work, chapter).ifBlank { "page" } + " - p. $page.png"

/** A file name for the picture [id] that [creator] published: "Creator - 42.png", without characters a file system refuses. */
fun pictureFileName(creator: String, id: String): String = fileStem(creator, id).ifBlank { "picture" } + ".png"

private fun fileStem(vararg names: String) = names.filter { it.isNotBlank() }.joinToString(" - ") { UNSAFE_IN_NAMES.replace(it, "_").trim() }.take(MAX_STEM).trimEnd()

private const val MAX_STEM = 120
