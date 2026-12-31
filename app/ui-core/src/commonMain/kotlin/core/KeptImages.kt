package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.ImageRequest
import coil3.request.Options
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import okio.Buffer
import okio.IOException

/** The Coil model for [image]: its bytes are read when it is drawn, and the decoded copy stays in the memory cache until another image takes its place. */
fun keptImageModel(context: PlatformContext, image: KeptImage): ImageRequest = ImageRequest.Builder(context).data(image).memoryCacheKey(image.key).fetcherFactory(KeptImages).build()

// why: it goes with the request and not with the app's loader, so an image the user keeps draws through any loader
private object KeptImages : Fetcher.Factory<KeptImage> {
    override fun create(data: KeptImage, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        val bytes = data.read() ?: throw IOException("the image is gone")
        SourceFetchResult(ImageSource(Buffer().write(bytes), options.fileSystem), null, DataSource.DISK)
    }
}
