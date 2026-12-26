package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.isTelegramPicture
import okio.Buffer
import okio.ByteString
import okio.IOException

/** Fetches the pictures of Telegram channels and messages, whose URLs only the app knows, through [picture]. */
class TelegramPictures(private val picture: suspend (url: String) -> ByteString?) : Fetcher.Factory<Uri> {
    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        val url = data.toString()
        if (!isTelegramPicture(url)) return null
        return Fetcher { fetch(url, options) }
    }

    private suspend fun fetch(url: String, options: Options): FetchResult {
        // why: the data saver turns off this policy to keep images off the network, and only the network has these
        if (!options.networkCachePolicy.readEnabled) throw IOException("images are kept off the network")
        val bytes = picture(url) ?: throw IOException("no picture for $url")
        return SourceFetchResult(ImageSource(Buffer().write(bytes), options.fileSystem), null, DataSource.NETWORK)
    }
}
