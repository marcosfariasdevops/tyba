package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.graphics.ImageBitmap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import org.jetbrains.compose.resources.decodeToImageBitmap

// why: null when there is no code to read (#224).
expect fun decodeQr(width: Int, height: Int, argb: IntArray): String?

// why: null when the bytes are no image or hold no code; PNG, JPEG and WebP decode.
fun decodeQrImage(bytes: ByteArray): String? {
    val image: ImageBitmap = runCatchingExceptions { bytes.decodeToImageBitmap() }.getOrElse { return null }
    val pixels = IntArray(image.width * image.height)
    image.readPixels(pixels)
    return decodeQr(image.width, image.height, pixels)
}
