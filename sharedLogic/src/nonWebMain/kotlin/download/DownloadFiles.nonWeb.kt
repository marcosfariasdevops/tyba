package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.FileSystem
import okio.Path
import okio.openZip

/** Writes [bytes], replacing what is there. */
internal fun Path.writeBytes(bytes: ByteArray) = disk.write(this) { write(bytes) }

/** When the file last changed, in epoch milliseconds; 0 when it is not there or the platform does not say, like File.lastModified. */
internal fun Path.lastModifiedMillis(): Long = disk.metadataOrNull(this)?.lastModifiedAtMillis ?: 0L

/** The zip file at this path as a read-only file system; throws IOException when it is not one. */
internal fun Path.openZip(): FileSystem = disk.openZip(this)
