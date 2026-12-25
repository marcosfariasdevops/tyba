package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_downloaded
import org.jetbrains.compose.resources.getString

/** Title of the notification that names a finished download. */
suspend fun downloadDoneTitle(): String = getString(Res.string.notify_downloaded)
