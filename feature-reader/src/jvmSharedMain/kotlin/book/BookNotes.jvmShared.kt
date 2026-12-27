package io.gitlab.marcosfariasdev.tyba.sharedui.book

internal actual fun isSecurityFailure(error: Throwable): Boolean = error is SecurityException
