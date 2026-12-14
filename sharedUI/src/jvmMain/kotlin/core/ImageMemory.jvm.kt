package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.PlatformContext
import coil3.memory.MemoryCache

// why: the default sizes the cache from the heap, and full-size decodes filled the desktop heap (#8); tyba.imageMemoryMb lets a measurement try other sizes (#134)
internal actual fun imageMemoryCache(context: PlatformContext): MemoryCache = MemoryCache.Builder().maxSizeBytes((System.getProperty("tyba.imageMemoryMb")?.toLongOrNull() ?: 96L) * 1024 * 1024).build()
