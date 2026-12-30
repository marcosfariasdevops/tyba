package io.gitlab.marcosfariasdev.tyba.sharedlogic.files

import okio.FileMetadata
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path

public actual fun systemFileSystem(): FileSystem = LenientMetadata

/** The disk, where a path under a file has no metadata, as on the JVM. Okio throws there on iOS, so asking whether such a path exists would fail. */
private object LenientMetadata : ForwardingFileSystem(SYSTEM) {
    override fun metadataOrNull(path: Path): FileMetadata? = try {
        super.metadataOrNull(path)
    } catch (_: IOException) {
        null
    }
}
