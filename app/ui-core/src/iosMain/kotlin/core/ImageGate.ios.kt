package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.PlatformContext
import coil3.memory.MemoryCache

// why: Coil's default is a share of 512 MB outside Android, which iOS may not leave an app; the desktop's size was measured (#134)
actual fun imageMemoryCache(context: PlatformContext): MemoryCache = MemoryCache.Builder().maxSizeBytes(96L * 1024 * 1024).build()
