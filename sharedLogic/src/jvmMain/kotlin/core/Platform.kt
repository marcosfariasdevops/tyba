package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WireproxyTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttpEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MdnsDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import okio.Path
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

/** The desktop's Room entry point (ADR 0002): the builder for the database at [DatabaseFile]; `desktopModule` includes it. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val desktopDatabaseModule: Module get() = module {
    single {
        val file = get<Path>(DatabaseFile).toFile()
        prepareDataDir(file.parentFile)
        Room.databaseBuilder<TybaDatabase>(file.toString())
    }
}

/** The desktop's facts for device sync: mDNS, the host's name and system, and [appVersion]. */
public fun desktopSyncHost(appVersion: suspend () -> String? = { null }): SyncHost = SyncHost(MdnsDiscovery(), hostName(), desktopPlatform(), appVersion)

/** The desktop's WireGuard client over wireproxy (ADR 0009), which looks its server up through [network]'s resolver. */
public fun desktopTunnel(network: AppNetwork): Tunnel = WireproxyTunnel(::desktopWireproxy, File(desktopCacheDir(), "tunnel"), { network.okHttpEngine.lookupInet(it) })

// why: the Windows and macOS launchers set tyba.wireproxy, the Flatpak installs /app/bin/wireproxy, and a dev run finds it on PATH (ADR 0009)
private fun desktopWireproxy(): File? {
    val names = listOf("wireproxy", "wireproxy.exe")
    val onPath = System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotEmpty() }.flatMap { d -> names.map { File(d, it) } }
    return (listOfNotNull(System.getProperty("tyba.wireproxy")?.let(::File), File("/app/bin/wireproxy")) + onPath).firstOrNull { it.isFile && it.canExecute() }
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

private fun hostName(): String = System.getenv("HOSTNAME")?.takeIf { it.isNotBlank() }
    ?: runCatching { File("/etc/hostname").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
    ?: "Desktop"

/** The platform cache dir (XDG_CACHE_HOME/tyba, %LOCALAPPDATA%\Tyba\Cache, ~/Library/Caches/Tyba); in the Flatpak that is ~/.var/app/<id>/cache/tyba, which outlives the session, unlike its /tmp. */
public fun desktopCacheDir(): File = currentDesktopDirs().cache

/** The platform data dir; see [desktopDirs]. */
public fun desktopDataDir(): File = chosenDataDir ?: currentDesktopDirs().data

/** Moves data kept by an earlier version into the platform data dir, once, and fixes which folder [desktopDataDir] returns (the old one if the move failed); call before anything opens the data dir. A no-op on Linux. */
public fun migrateDesktopData() {
    val dirs = currentDesktopDirs()
    chosenDataDir = dataDirToUse(dirs.legacyData, dirs.data)
}
