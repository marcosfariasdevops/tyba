package io.gitlab.marcosfariasdev.tyba.testing

import kotlinx.coroutines.Job

/** Holds the calling thread until this job ends, for a fake of a call that blocks. */
internal expect fun Job.awaitBlocking()
