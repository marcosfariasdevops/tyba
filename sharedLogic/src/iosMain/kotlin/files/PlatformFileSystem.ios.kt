@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import okio.FileMetadata
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey

public actual fun systemFileSystem(): FileSystem = LenientMetadata

/** The disk, where a path under a file has no metadata, as on the JVM. Okio throws there on iOS, so asking whether such a path exists would fail. */
private object LenientMetadata : ForwardingFileSystem(SYSTEM) {
    override fun metadataOrNull(path: Path): FileMetadata? = try {
        super.metadataOrNull(path)
    } catch (_: IOException) {
        null
    }
}

@OptIn(BetaInteropApi::class)
internal actual fun excludeFromBackup(folder: Path): Unit = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    val kept = NSURL.fileURLWithPath(folder.toString(), isDirectory = true).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = error.ptr)
    if (!kept) throw IOException("cannot keep ${folder.name} out of the backup: ${error.value?.localizedDescription}")
}
