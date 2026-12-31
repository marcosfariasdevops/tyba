@file:JvmName("BoundaryPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

// why: Arrow's NonFatal set, but a StackOverflowError is the item's (a source's data can cause it, on every launch), and a LinkageError fails the source that does not link
public actual fun Throwable.isFatal(): Boolean = this is VirtualMachineError && this !is StackOverflowError
