@file:JvmName("MemoryProbesPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

public actual fun heapProbe(): MemoryProbe = MemoryProbe {
    val runtime = Runtime.getRuntime()
    val total = runtime.totalMemory()
    mapOf("heap" to (total - runtime.freeMemory()) / 1024, "heap-committed" to total / 1024, "heap-max" to runtime.maxMemory() / 1024)
}
