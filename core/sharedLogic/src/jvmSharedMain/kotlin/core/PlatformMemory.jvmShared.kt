package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

internal actual fun maxMemoryBytes(): Long = Runtime.getRuntime().maxMemory()
