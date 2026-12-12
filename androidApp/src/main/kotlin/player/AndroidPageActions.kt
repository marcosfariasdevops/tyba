package io.gitlab.marcosfariasdev.tyba.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.PageActions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Page actions of the comic reader on Android (docs/reader.md): Save goes to Pictures/tyba through MediaStore, which needs no storage permission;
 * Share and Copy hand the image over as a content URI of the cache, through the same FileProvider the crash reports use.
 */
internal class AndroidPageActions(private val context: Context, private val io: CoroutineDispatcher) : PageActions {
    override val canSave = true
    override val canShare = true
    override val canCopy = true

    override suspend fun save(png: ByteArray, name: String): String? = withContext(io) {
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/tyba")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
            checkNotNull(resolver.openOutputStream(uri)) { "no output stream for $uri" }.use { it.write(png) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            "Pictures/tyba/$name"
        }.getOrNull()
    }

    override suspend fun share(png: ByteArray, name: String): Boolean {
        val uri = cached(png) ?: return false
        return runCatching {
            val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    override suspend fun copy(png: ByteArray, name: String): Boolean {
        val uri = cached(png) ?: return false
        return runCatching {
            val clip = ClipData.newUri(context.contentResolver, name, uri)
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        }.isSuccess
    }

    /** The page as a file under the cache's "pages" folder, as a URI other apps may read; a new file replaces the last, so the cache holds one page. */
    private suspend fun cached(png: ByteArray): Uri? = withContext(io) {
        runCatching {
            val dir = File(context.cacheDir, "pages").apply { mkdirs() }
            val file = File(dir, "page.png").apply { writeBytes(png) }
            FileProvider.getUriForFile(context, context.packageName + ".reports", file)
        }.getOrNull()
    }
}
