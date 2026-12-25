package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.ktor.client.HttpClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString
import okio.Path

// why: the index also marks a folder as one this app made, so a restored backup's odd path is never deleted or moved (ADR 0010)
internal const val CHAPTER_INDEX = "pages.json"

internal val IMAGE_EXTENSIONS: Set<String> = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "jxl", "bmp", "heic", "heif")

@Serializable
internal data class ChapterPage(
    val file: String,
    val width: Int? = null,
    val height: Int? = null,
    val descramble: PageDescramble? = null,
)

@Serializable
internal data class ChapterIndex(val pages: List<ChapterPage>)

private val indexJson = Json { ignoreUnknownKeys = true }

internal fun chapterTempDir(location: Path, base: String): Path = location / "$base.chapter.part"

internal fun Path.isChapterDir(): Boolean = isDirectory() && (this / CHAPTER_INDEX).isFile()

internal fun readChapterIndex(dir: Path): ChapterIndex? = readStoredOrNull { indexJson.decodeFromString(ChapterIndex.serializer(), (dir / CHAPTER_INDEX).readText()) }

// why: zero-padded names sort in reading order; the extension comes from the URL when it is an image one, else `img`
internal fun pageFileName(index: Int, count: Int, url: String): String {
    val width = maxOf(3, count.toString().length)
    val ext = url.substringBefore('#').substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        .takeIf { it in IMAGE_EXTENSIONS } ?: "img"
    return "${(index + 1).toString().padStart(width, '0')}.$ext"
}

internal fun writeChapterIndex(dir: Path, images: List<PageImage>, names: List<String>) {
    val index = ChapterIndex(images.mapIndexed { i, p -> ChapterPage(names[i], p.width, p.height, p.descramble) })
    (dir / CHAPTER_INDEX).writeText(indexJson.encodeToString(ChapterIndex.serializer(), index))
}

// why: a page already in the folder is finished (a part file is renamed only when complete), so a resume fetches only the rest. [own] has the pages no address leads to
internal suspend fun fetchChapter(http: HttpClient, pages: Pages, temp: Path, own: suspend (url: String) -> ByteString?, onPage: suspend (done: Int) -> Unit): List<String> {
    val names = pages.images.mapIndexed { i, p -> pageFileName(i, pages.images.size, p.url) }
    var done = 0
    pages.images.forEachIndexed { i, page ->
        val file = temp / names[i]
        if (!file.exists()) {
            val part = temp / (names[i] + ".part")
            val bytes = own(page.url)
            if (bytes == null) fetchTo(http, page.url, pages.headers, part) else systemFileSystem().write(part) { write(bytes) }
            totalFile(part).deleteQuietly()
            check(part.renameOver(file)) { "cannot write ${file.name}" }
        }
        onPage(++done)
    }
    return names
}
