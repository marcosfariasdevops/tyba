@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import okio.FileSystem
import okio.IOException
import okio.Path
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey

public actual fun systemFileSystem(): FileSystem = FileSystem.SYSTEM

@OptIn(BetaInteropApi::class)
internal actual fun excludeFromBackup(folder: Path): Unit = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    val kept = NSURL.fileURLWithPath(folder.toString(), isDirectory = true).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = error.ptr)
    if (!kept) throw IOException("cannot keep ${folder.name} out of the backup: ${error.value?.localizedDescription}")
}
