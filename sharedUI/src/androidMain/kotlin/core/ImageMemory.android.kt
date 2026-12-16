package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.PlatformContext
import coil3.memory.MemoryCache

// why: a fixed 96 MB is a large share of a small phone's memory; a share of the app's memory class scales with the device (#134)
internal actual fun imageMemoryCache(context: PlatformContext): MemoryCache = MemoryCache.Builder().maxSizePercent(context, 0.15).build()
