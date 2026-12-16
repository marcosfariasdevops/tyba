package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ComponentRegistry
import kotlinx.coroutines.CoroutineScope

// why: docs/reader.md, Skia decodes a GIF or WebP's first frame only and no AVIF or JPEG XL; these come before Coil's Skia decoder
internal actual fun ComponentRegistry.Builder.addPlatformDecoders(scope: CoroutineScope) {
    add(AnimatedSkiaDecoder.Factory(scope))
    add(JavaImageDecoder.Factory())
}
