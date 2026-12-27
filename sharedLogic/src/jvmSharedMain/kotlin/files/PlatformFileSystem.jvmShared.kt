@file:JvmName("PlatformFileSystemPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileSystem

public actual fun systemFileSystem(): FileSystem = FileSystem.SYSTEM
