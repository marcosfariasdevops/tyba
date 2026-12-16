package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.platform.UriHandler
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl

// why: opens url in the system browser only when it is a web address (isWebUrl); anything else is ignored. Returns whether it opened
internal fun UriHandler.openWeb(url: String): Boolean = isWebUrl(url) && runCatching { openUri(url) }.isSuccess
