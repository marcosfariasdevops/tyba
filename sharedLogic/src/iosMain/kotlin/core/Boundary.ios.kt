package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

// why: Kotlin/Native has no VirtualMachineError; running out of memory is the one failure it throws that leaves the process unable to go on
public actual fun Throwable.isFatal(): Boolean = this is OutOfMemoryError
