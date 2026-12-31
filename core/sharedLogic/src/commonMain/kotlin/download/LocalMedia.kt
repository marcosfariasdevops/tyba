package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle

public data class LocalMedia(val path: String, val audioOnly: Boolean, val detail: Detail?, val subtitles: List<Subtitle>)
