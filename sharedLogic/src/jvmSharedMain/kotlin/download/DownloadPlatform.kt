package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path
import java.io.File

internal actual fun fileUri(path: Path): String = path.toFile().toURI().toString()

internal actual fun downloadPathExists(path: String): Boolean = File(path).exists()
