package io.gitlab.marcosfariasdev.tyba.sharedui.core

import android.os.Build
import coil3.ComponentRegistry
import coil3.gif.AnimatedImageDecoder
import kotlinx.coroutines.CoroutineScope

// why: docs/reader.md, the platform's ImageDecoder animates GIF and WebP through Coil's decoder for it, reads AVIF from Android 12 and no JPEG XL
internal actual fun ComponentRegistry.Builder.addPlatformDecoders(scope: CoroutineScope) {
    add(RefuseFormats(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setOf(ImageFormat.JXL) else setOf(ImageFormat.JXL, ImageFormat.AVIF)))
    add(AnimatedImageDecoder.Factory())
}
