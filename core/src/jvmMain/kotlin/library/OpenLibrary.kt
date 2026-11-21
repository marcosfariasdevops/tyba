package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.core.sync.MdnsDiscovery
import java.io.File

public fun openLibrary(dataDir: File): Library {
    dataDir.mkdirs()
    return Library(Room.databaseBuilder<TybaDatabase>(File(dataDir, "tyba.db").absolutePath).tyba()).withNetwork().apply {
        syncDiscovery = MdnsDiscovery()
        platformDeviceName = hostName()
    }
}

private fun hostName(): String =
    System.getenv("HOSTNAME")?.takeIf { it.isNotBlank() }
        ?: runCatching { File("/etc/hostname").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
        ?: "Desktop"

public fun desktopDataDir(): File =
    File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.local/share", "tyba")
