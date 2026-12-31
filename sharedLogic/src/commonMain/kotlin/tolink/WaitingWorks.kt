package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork

private const val ID_LENGTH = 32

/** The id of the [PendingWork] that [app] calls [parts]. */
internal fun waitingId(app: String, vararg parts: String): String = sha256Of((listOf(app) + parts).joinToString("\n").encodeToByteArray()).toHexString().take(ID_LENGTH)
