package io.gitlab.marcosfariasdev.tyba.sharedui.book

// why: Foundation reports a refused file as an I/O error, and Kotlin/Native has no SecurityException
internal actual fun isSecurityFailure(error: Throwable): Boolean = false
