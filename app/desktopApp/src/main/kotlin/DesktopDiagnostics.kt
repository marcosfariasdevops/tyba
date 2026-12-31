package io.gitlab.marcosfariasdev.tyba.desktop

import com.sun.jna.Function
import com.sun.jna.Memory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.linuxPackage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.MemoryProbe
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.THREADS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.parseNmtSummary
import okio.Path.Companion.toOkioPath
import java.io.File
import java.lang.management.BufferPoolMXBean
import java.lang.management.ManagementFactory
import javax.management.ObjectName

private val os = System.getProperty("os.name").orEmpty().lowercase()
private val linux = "linux" in os
private val windows = "windows" in os
private val mac = "mac" in os

/** HotSpot's native memory tracking summary, or null when the JVM started without `-XX:NativeMemoryTracking`. */
internal fun nativeMemorySummary(): String? = runCatching {
    val out = ManagementFactory.getPlatformMBeanServer().invoke(
        ObjectName("com.sun.management:type=DiagnosticCommand"),
        "vmNativeMemory",
        arrayOf<Any>(arrayOf("summary", "scale=KB")),
        arrayOf("[Ljava.lang.String;"),
    ) as String
    out.takeIf { "Total:" in it }
}.getOrNull()

// why: K32GetProcessMemoryInfo fills PROCESS_MEMORY_COUNTERS: on 64-bit two DWORDs, then eight SIZE_Ts
private fun windowsMemory(): Map<String, Long> {
    val counters = Memory(72).apply {
        clear()
        setInt(0, 72)
    }
    val self = Function.getFunction("kernel32", "GetCurrentProcess").invokePointer(arrayOf())
    if (Function.getFunction("kernel32", "K32GetProcessMemoryInfo").invokeInt(arrayOf(self, counters, 72)) == 0) return emptyMap()
    return mapOf("rss" to counters.getLong(16) / 1024, "peak" to counters.getLong(8) / 1024, "private" to counters.getLong(56) / 1024)
}

private fun macMemory(): Map<String, Long> {
    val p = ProcessBuilder("ps", "-o", "rss=", "-p", ProcessHandle.current().pid().toString()).redirectErrorStream(true).start()
    val rss = p.inputStream.bufferedReader().readText().trim().toLongOrNull()
    p.waitFor()
    return rss?.let { mapOf("rss" to it) }.orEmpty()
}

/** What the JVM itself knows on every desktop: memory outside the heap it manages, direct buffers, and the process size where /proc is missing. */
internal fun desktopProbe(nmt: Boolean): MemoryProbe = MemoryProbe {
    buildMap {
        if (windows) {
            val _ = runCatching { putAll(windowsMemory()) }
        }
        if (mac) {
            val _ = runCatching { putAll(macMemory()) }
        }
        if (!linux) put(THREADS, ManagementFactory.getThreadMXBean().threadCount.toLong())
        put("non-heap", ManagementFactory.getMemoryMXBean().nonHeapMemoryUsage.used / 1024)
        ManagementFactory.getPlatformMXBeans(BufferPoolMXBean::class.java).firstOrNull { it.name == "direct" }?.let { put("direct", it.memoryUsed / 1024) }
        if (nmt) nativeMemorySummary()?.let { putAll(parseNmtSummary(it)) }
    }
}

private val gpuVendors = mapOf("0x10de" to "NVIDIA", "0x1002" to "AMD", "0x8086" to "Intel", "0x1af4" to "virtio (VM)", "0x15ad" to "VMware (VM)", "0x1234" to "QEMU (VM)", "0x80ee" to "VirtualBox (VM)")

/** Linux: each DRM card's vendor and kernel driver, as /sys shows them (also inside the Flatpak sandbox). */
private fun linuxGpus(): String? = runCatching {
    File("/sys/class/drm").listFiles { f -> Regex("card\\d+").matches(f.name) }.orEmpty().sortedBy { it.name }.mapNotNull { card ->
        val dev = File(card, "device")
        val vendor = File(dev, "vendor").takeIf { it.exists() }?.readText()?.trim() ?: return@mapNotNull null
        val driver = File(dev, "uevent").takeIf { it.exists() }?.readLines()?.firstOrNull { it.startsWith("DRIVER=") }?.removePrefix("DRIVER=")
        "${gpuVendors[vendor] ?: vendor} (${driver ?: "no driver"})"
    }.joinToString(", ").ifEmpty { null }
}.getOrNull()

/** Opens the desktop's diagnostics: sampling, the platform probe, and the setup facts a memory report needs. */
internal fun openDiagnostics(dataDir: File, appVersion: () -> String, scope: kotlinx.coroutines.CoroutineScope) {
    val nmt = nativeMemorySummary() != null
    val runtime = ManagementFactory.getRuntimeMXBean()
    val ram = runCatching { (ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean).totalMemorySize / (1024 * 1024) }.getOrNull()
    val gpus = if (linux) linuxGpus() else null
    Diagnostics.open(File(dataDir, "diagnostics").toOkioPath()) {
        buildMap {
            put("app", appVersion())
            put("os", "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})")
            linuxPackage()?.let { put("package", it) }
            put("jvm", "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}")
            put("jvm flags", runtime.inputArguments.filter { it.startsWith("-X") }.joinToString(" "))
            put("cpus", Runtime.getRuntime().availableProcessors().toString())
            ram?.let { put("ram", "$it MB") }
            gpus?.let { put("gpu", it) }
            if (linux) put("display", listOfNotNull(System.getenv("XDG_SESSION_TYPE"), System.getenv("WAYLAND_DISPLAY")?.let { "wayland socket" }, System.getenv("DISPLAY")?.let { "X11 $it" }).joinToString(", "))
            put("native memory tracking", if (nmt) "on" else "off")
        }
    }
    Diagnostics.addProbe(desktopProbe(nmt))
    Diagnostics.start(scope)
}
