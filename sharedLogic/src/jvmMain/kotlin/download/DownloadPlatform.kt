package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path

internal actual fun fileUri(path: Path): String = path.toFile().toURI().toString()
