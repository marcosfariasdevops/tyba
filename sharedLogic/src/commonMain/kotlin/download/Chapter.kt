package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.ktor.client.HttpClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

// why: the index also marks a folder as one this app made, so a restored backup's odd path is never deleted or moved (ADR 0079)
internal const val CHAPTER_INDEX = "pages.json"

private const val IMAGE_EXTENSIONS = "jpg jpeg png webp gif avif jxl bmp heic heif"

@Serializable
internal data class ChapterPage(val file: String, val width: Int? = null, val height: Int? = null)

@Serializable
internal data class ChapterIndex(val pages: List<ChapterPage>)

private val indexJson = Json { ignoreUnknownKeys = true }

internal fun chapterTempDir(location: File, base: String): File = File(location, "$base.chapter.part")

internal fun File.isChapterDir(): Boolean = isDirectory && File(this, CHAPTER_INDEX).isFile

internal fun readChapterIndex(dir: File): ChapterIndex? = try {
    indexJson.decodeFromString(ChapterIndex.serializer(), File(dir, CHAPTER_INDEX).readText())
} catch (ignored: Exception) {
    null
}

// why: zero-padded names sort in reading order; the extension comes from the URL when it is an image one, else `img`
internal fun pageFileName(index: Int, count: Int, url: String): String {
    val width = maxOf(3, count.toString().length)
    val ext = url.substringBefore('#').substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        .takeIf { it in IMAGE_EXTENSIONS.split(' ') } ?: "img"
    return "${(index + 1).toString().padStart(width, '0')}.$ext"
}

internal fun writeChapterIndex(dir: File, images: List<PageImage>, names: List<String>) {
    val index = ChapterIndex(images.mapIndexed { i, p -> ChapterPage(names[i], p.width, p.height) })
    File(dir, CHAPTER_INDEX).writeText(indexJson.encodeToString(ChapterIndex.serializer(), index))
}

// why: a page already in the folder is finished (a part file is renamed only when complete), so a resume fetches only the rest
internal suspend fun fetchChapter(http: HttpClient, pages: Pages, temp: File, onPage: suspend (done: Int) -> Unit): List<String> {
    val names = pages.images.mapIndexed { i, p -> pageFileName(i, pages.images.size, p.url) }
    var done = 0
    pages.images.forEachIndexed { i, page ->
        val file = File(temp, names[i])
        if (!file.exists()) {
            val part = File(temp, names[i] + ".part")
            fetchTo(http, page.url, pages.headers, part)
            totalFile(part).delete()
            check(part.renameTo(file)) { "cannot write ${file.name}" }
        }
        onPage(++done)
    }
    return names
}
