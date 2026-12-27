package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WireproxyTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttpEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MdnsDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TdlTelegramClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramHost
import kotlinx.coroutines.CoroutineDispatcher
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

public enum class DesktopOs {
    LINUX,
    WINDOWS,
    MACOS,
    OTHER,
    ;

    public companion object {
        public fun current(): DesktopOs = desktopOsOf(System.getProperty("os.name").orEmpty())
    }
}

/** [legacyData] is where earlier versions kept the data on this system, or null where the location never changed. */
public data class DesktopDirs(val data: File, val cache: File, val legacyData: File?)

/** The desktop OS named by [name]; OTHER for anything else, which uses the Linux (XDG) paths. */
public fun desktopOsOf(name: String): DesktopOs {
    val n = name.trim().lowercase()
    return when {
        // why: "darwin" contains "win", so macOS and Linux are matched before Windows
        "mac" in n || "darwin" in n -> DesktopOs.MACOS

        "linux" in n -> DesktopOs.LINUX

        "win" in n -> DesktopOs.WINDOWS

        else -> DesktopOs.OTHER
    }
}

internal fun desktopDirs(os: DesktopOs, env: Map<String, String>, home: File): DesktopDirs {
    fun set(name: String) = env[name]?.takeIf { it.isNotEmpty() }
    val xdgData = File(set("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share"), "tyba")
    return when (os) {
        DesktopOs.LINUX, DesktopOs.OTHER -> DesktopDirs(xdgData, File(set("XDG_CACHE_HOME")?.let(::File) ?: File(home, ".cache"), "tyba"), null)

        DesktopOs.WINDOWS -> {
            val data = File(set("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local"), "Tyba")
            DesktopDirs(data, File(data, "Cache"), xdgData)
        }

        DesktopOs.MACOS -> DesktopDirs(File(home, "Library/Application Support/Tyba"), File(home, "Library/Caches/Tyba"), xdgData)
    }
}

public fun currentDesktopDirs(): DesktopDirs = desktopDirs(desktopOsOf(System.getProperty("os.name").orEmpty()), System.getenv(), File(System.getProperty("user.home")))

/** The desktop's Room entry point (ADR 0002): the builder for the database at [DatabaseFile]; `desktopModule` includes it. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val desktopDatabaseModule: Module get() = module {
    single {
        val file = get<Path>(DatabaseFile).toFile()
        Room.databaseBuilder<TybaDatabase>(file.toString())
    }
}

/** The desktop's facts for device sync: mDNS, the host's name and system, and [appVersion]. */
public fun desktopSyncHost(appVersion: suspend () -> String? = { null }): SyncHost = SyncHost(MdnsDiscovery(), hostName(), desktopPlatform(), appVersion)

/** The desktop's Telegram client (ADR 0029), with its files in [dataDir]. */
public fun desktopTelegramHost(dataDir: File, dispatcher: CoroutineDispatcher, ioDispatcher: CoroutineDispatcher, appVersion: suspend () -> String): TelegramHost {
    val clients = TdlTelegramClient.Factory(dispatcher, ioDispatcher) { it.toFile().usableSpace }
    return TelegramHost(clients, File(dataDir, "telegram").toOkioPath()) { TelegramDevice(hostName(), desktopPlatform(), appVersion()) }
}

/** The desktop's WireGuard client over wireproxy (ADR 0009), which looks its server up through [network]'s resolver. */
public fun desktopTunnel(network: AppNetwork): Tunnel = WireproxyTunnel(
    ::desktopWireproxy,
    File(desktopCacheDir(), "tunnel"),
    { network.okHttpEngine.lookupInet(it) },
    { CrashReports.errors?.tunnel?.toFile() },
)

// why: the Windows and macOS launchers set tyba.wireproxy, the Flatpak installs /app/bin/wireproxy, and the AppImage and a dev run find it on PATH (ADR 0009)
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
    return listOfNotNull(system, linuxPackage()).joinToString(" · ")
}

/** The Linux package this run comes from, or null outside one: the Flatpak's sandbox and the AppImage's runtime each set a variable of their own. */
public fun linuxPackage(env: (String) -> String? = System::getenv): String? = when {
    env("FLATPAK_ID") != null -> "Flatpak"
    env("APPIMAGE") != null -> "AppImage"
    else -> null
}

/** What this computer calls itself, "Desktop" when it does not say. */
internal fun hostName(
    os: DesktopOs = DesktopOs.current(),
    env: (String) -> String? = System::getenv,
    file: File = File("/etc/hostname"),
    command: () -> String? = { ProcessBuilder("/bin/hostname").start().inputStream.bufferedReader().use { it.readLine() } },
    lookup: () -> String? = { java.net.InetAddress.getLocalHost().hostName },
): String = env("HOSTNAME")?.takeIf { it.isNotBlank() }
    ?: runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    // why: getLocalHost also looks the name's address up, which macOS holds for about 35 s until the user
    // answers its local network permission, and the start waits for this name (#2027); the command gives the same name,
    // and gives it too on a Mac whose name has no address, where getLocalHost fails
    ?: runCatching { if (os == DesktopOs.MACOS) command() else lookup() }.getOrNull()?.takeIf { it.isNotBlank() }
    ?: "Desktop"

/** The platform cache dir (XDG_CACHE_HOME/tyba, %LOCALAPPDATA%\Tyba\Cache, ~/Library/Caches/Tyba); in the Flatpak that is ~/.var/app/<id>/cache/tyba, which outlives the session, unlike its /tmp. */
public fun desktopCacheDir(): File = currentDesktopDirs().cache

/** The platform data dir; see [desktopDirs]. */
public fun desktopDataDir(): File = desktopDataDirOverride ?: currentDesktopDirs().data

@Volatile private var desktopDataDirOverride: File? = null

/** Fixes which folder [desktopDataDir] returns for this run, after the desktop app's migration has chosen one; call before anything opens the data dir. */
public fun useDesktopDataDir(dir: File) {
    desktopDataDirOverride = dir
}
