package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Path.Companion.toPath

// why: inside the Flatpak /etc is the runtime's, and the host's os-release is mounted at /run/host
private fun readOsRelease(): String? {
    val fs = systemFileSystem()
    return listOf("/run/host/os-release", "/etc/os-release").map { it.toPath() }
        .firstOrNull { fs.metadataOrNull(it)?.isRegularFile == true }
        ?.let { runCatching { fs.read(it) { readUtf8() } }.getOrNull() }
}

internal actual fun thisHostFirewall(): HostFirewall = hostFirewall(System.getProperty("os.name").orEmpty(), System.getProperty("java.vm.name").orEmpty(), readOsRelease())
