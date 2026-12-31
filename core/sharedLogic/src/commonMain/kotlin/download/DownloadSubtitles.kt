package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle

/** The subtitles of a finished download: those [kept] beside it and those its source [offered] besides, fetched with [headers]; [original] is the work's language when known. */
public data class DownloadSubtitles(val kept: List<Subtitle>, val offered: List<Subtitle>, val original: String? = null, val headers: Map<String, String> = emptyMap())
