package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import okio.Path

internal expect fun fileZipEntryCount(path: Path): Int
