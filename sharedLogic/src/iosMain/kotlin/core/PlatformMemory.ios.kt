package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import platform.Foundation.NSProcessInfo

// why: Kotlin/Native's heap has no cap of its own; iOS ends an app that passes about half of the device's memory, so that is the cap here
internal actual fun maxMemoryBytes(): Long = NSProcessInfo.processInfo.physicalMemory.toLong() / 2
