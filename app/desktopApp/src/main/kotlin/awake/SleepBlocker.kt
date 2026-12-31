package io.gitlab.marcosfariasdev.tyba.desktop.awake

import io.gitlab.marcosfariasdev.tyba.desktop.openSessionPortal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Awake
import java.util.EnumMap

/** What the system shows for why it stays awake. */
internal const val AWAKE_REASON = "Playing media or reading"

/** Holds off the idle sleep of the computer and its screen for this process. Every system lets go of it when the process ends. */
internal fun interface SleepBlocker {
    /** Keeps awake what [awake] asks for, in place of what was held before. */
    fun hold(awake: Awake)
}

/** This system's [SleepBlocker], or null where there is none. */
internal fun sleepBlocker(os: DesktopOs = DesktopOs.current()): SleepBlocker? = when (os) {
    DesktopOs.LINUX -> openSessionPortal()
    DesktopOs.MACOS -> macSleepBlocker()
    DesktopOs.WINDOWS -> windowsSleepBlocker()
    DesktopOs.OTHER -> null
}

/** One of the two things macOS and Windows are asked for one at a time. */
internal enum class IdleSleep { COMPUTER, SCREEN }

private fun idleSleeps(awake: Awake): Set<IdleSleep> = when (awake) {
    Awake.NONE -> emptySet()

    Awake.SYSTEM -> setOf(IdleSleep.COMPUTER)

    // why: a screen kept on does not keep the computer awake by itself (Windows asks for both, PowerSetRequest's documentation)
    Awake.SCREEN -> setOf(IdleSleep.COMPUTER, IdleSleep.SCREEN)
}

/** A [SleepBlocker] over a system with one hold per [IdleSleep]: [take] returns null when the system refuses, and is asked again at the next change. */
internal class HoldPerSleep<T : Any>(private val take: (IdleSleep) -> T?, private val release: (T) -> Unit) : SleepBlocker {
    private val held = EnumMap<IdleSleep, T>(IdleSleep::class.java)

    override fun hold(awake: Awake) {
        val wanted = idleSleeps(awake)
        wanted.filterNot(held::containsKey).forEach { sleep -> runCatching { take(sleep) }.getOrNull()?.let { held[sleep] = it } }
        held.keys.filterNot(wanted::contains).forEach { sleep -> held.remove(sleep)?.let { val _ = runCatching { release(it) } } }
    }
}
