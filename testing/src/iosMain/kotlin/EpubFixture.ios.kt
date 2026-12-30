package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.testing.zipBytes

internal actual fun epubZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray = zipBytes(entries, firstStored = true)
