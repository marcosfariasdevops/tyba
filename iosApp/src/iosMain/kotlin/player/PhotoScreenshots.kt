@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.RawPicture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.screenshotName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.screenshot_photos
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.impl.use
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume
import kotlin.time.Clock

/** Saves what [frame] gives in Photos, with leave to add alone: the app cannot read what is there. */
internal class PhotoScreenshots(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO, private val frame: () -> RawPicture?) : Screenshots {
    override suspend fun save(): String? = if (saved()) getString(CoreRes.string.screenshot_photos) else null

    private suspend fun saved(): Boolean = withContext(ioDispatcher) {
        // why: the frame comes before iOS asks for the permission, since the video may go on meanwhile
        println("shot: asked")
        val raw = frame()
        println("shot: raw=${raw?.width}")
        val png = raw?.png()
        println("shot: png=${png?.size}")
        png != null && mayAdd().also { println("shot: may=$it") } && add(png, screenshotName(Clock.System.now().toEpochMilliseconds()))
    }

    private suspend fun mayAdd(): Boolean = suspendCancellableCoroutine { answer ->
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { answer.resume(it == PHAuthorizationStatusAuthorized || it == PHAuthorizationStatusLimited) }
    }

    private suspend fun add(png: ByteArray, name: String): Boolean = suspendCancellableCoroutine { answer ->
        PHPhotoLibrary.sharedPhotoLibrary().performChanges(
            {
                val options = PHAssetResourceCreationOptions().apply { originalFilename = name }
                PHAssetCreationRequest.creationRequestForAsset().addResourceWithType(PHAssetResourceTypePhoto, png.data(), options)
            },
        ) { saved, _ -> answer.resume(saved) }
    }
}

internal fun RawPicture.image(): Image {
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    return Image.makeRaster(info, bgra, info.minRowBytes)
}

private fun RawPicture.png(): ByteArray? = image().use { image -> image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } }

private fun ByteArray.data(): NSData = usePinned { NSData.dataWithBytes(it.addressOf(0), size.toULong()) }
