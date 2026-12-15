@file:JvmName("BoundaryPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

// why: the same set as Arrow's NonFatal, minus what Kotlin code never throws (ThreadDeath, an interrupt, a control-flow Throwable)
public actual fun Throwable.isFatal(): Boolean = this is VirtualMachineError || this is LinkageError
