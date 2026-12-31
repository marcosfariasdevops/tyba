@file:JvmName("PlatformFileSystemPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileSystem
import okio.Path

public actual fun systemFileSystem(): FileSystem = FileSystem.SYSTEM

// why: the Android app takes no part in the system's backup (allowBackup), and a desktop has none of its own
internal actual fun excludeFromBackup(folder: Path): Unit = Unit
