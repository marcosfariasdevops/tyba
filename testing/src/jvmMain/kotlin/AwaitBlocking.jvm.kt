package io.gitlab.marcosfariasdev.tyba.testing

import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking

internal actual fun Job.awaitBlocking(): Unit = runBlocking { join() }
