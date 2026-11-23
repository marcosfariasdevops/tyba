package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.core.sync.MdnsDiscovery
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncHost
import java.io.File

public fun openLibrary(dataDir: File, appVersion: String? = null): Library {
    dataDir.mkdirs()
    return Library(Room.databaseBuilder<TybaDatabase>(File(dataDir, "tyba.db").absolutePath).tyba(), cacheDir = desktopCacheDir(), syncHost = SyncHost(MdnsDiscovery(), hostName(), desktopPlatform(), appVersion)).withNetwork()
}

/** "Fedora Linux 45 · Flatpak", "Windows 11": the system's own name, and how tyba runs on it. */
private fun desktopPlatform(): String {
    // why: inside a Flatpak /etc/os-release names the runtime, and the host's file is at /run/host
    val release = listOf("/run/host/os-release", "/etc/os-release").firstNotNullOfOrNull { p ->
        runCatching { File(p).readLines() }.getOrNull()?.firstOrNull { it.startsWith("PRETTY_NAME=") }?.substringAfter('=')?.trim('"')?.takeIf { it.isNotBlank() }
    }
    val system = release ?: "${System.getProperty("os.name")} ${System.getProperty("os.version")}"
    return if (System.getenv("FLATPAK_ID") != null) "$system · Flatpak" else system
}

private fun hostName(): String =
    System.getenv("HOSTNAME")?.takeIf { it.isNotBlank() }
        ?: runCatching { File("/etc/hostname").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
        ?: "Desktop"

/** XDG_CACHE_HOME/tyba; in the Flatpak that is ~/.var/app/<id>/cache/tyba, which outlives the session, unlike its /tmp. */
public fun desktopCacheDir(): File =
    File(System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.cache", "tyba")

public fun desktopDataDir(): File =
    File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() } ?: "${System.getProperty("user.home")}/.local/share", "tyba")
