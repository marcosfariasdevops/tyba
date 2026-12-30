package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionUsageDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** What an extension asked the app to do that the person may want to know about. The names are stored, so they do not change. */
public enum class ExtensionUse {
    /** Opened a page in the hidden browser. */
    HIDDEN_PAGE,

    /** Had the person finish a browser check in a window. */
    BROWSER_CHECK,

    /** Ran its own code before a hidden page's scripts (`initScript`). */
    INIT_SCRIPT,

    /** Read the requests a hidden page sent (`intercept`). */
    INTERCEPT,

    /** Read the answers to those requests (`captureResponseBody`). */
    RESPONSE_BODY,
}

/** Takes note of what an extension uses. */
public fun interface ExtensionUsageRecorder {
    /** Counts one of each of [uses] by [extensionId] at [host], never a URL. Returns at once; an extension that is not installed is not counted. */
    public fun record(extensionId: String, host: String, uses: Set<ExtensionUse>)
}

/** How often something was used at [host], and when it last was. */
public data class UsedHost(val host: String, val count: Int, val lastAtMillis: Long)

/** What one extension used at which hosts, the most used host first. [sinceMillis] is when this device began to count; null before that. */
public data class ExtensionUsage(val sinceMillis: Long?, val hosts: Map<ExtensionUse, List<UsedHost>>) {
    /** The day the counting began, today when it has not; null once each of the [USAGE_DAYS] days kept at [now] was counted whole. */
    public fun countedSince(now: Long): LocalDate? = localDateOf(sinceMillis ?: now, systemTimeZone()).takeIf { it >= firstDay(now) }
}

/** What each extension used on this device in the last [USAGE_DAYS] days, never synced and in no backup. The rows leave with their extension. */
public interface ExtensionUsageRepository : ExtensionUsageRecorder {
    public fun usage(extensionId: String): Flow<ExtensionUsage>

    /** Notes the start of the counting, once, and removes the days that are too old. */
    public suspend fun startAndPrune()
}

/** The local days that are kept, today among them. */
public const val USAGE_DAYS: Int = 30

/** When the counting started; 0 before it did. */
internal val UsageSincePref: Pref<Long> = Pref("device.extensionUsage.since", PrefScope.DEVICE, 0L, { it.toString() }) { it.toLongOrNull() }

/** [writes] is the queue that an uninstall waits for, so what was counted before it goes with the extension. */
internal class StoredExtensionUsage(private val dao: ExtensionUsageDao, private val prefs: PrefStore, private val writes: StoreWrites, private val clock: () -> Long) : ExtensionUsageRepository {
    override fun record(extensionId: String, host: String, uses: Set<ExtensionUse>) {
        val at = clock()
        val day = localDateOf(at, systemTimeZone()).toString()
        writes.trySend {
            // why: a background refresh on Android runs extensions before the app has started
            prefs.setIf(UsageSincePref, 0L, at)
            dao.record(extensionId, day, uses, host, at, firstDay(at).toString())
        }
    }

    // why: the first day is that of the page that opens, not of the start of the app
    override fun usage(extensionId: String): Flow<ExtensionUsage> = flow {
        emitAll(
            combine(dao.since(extensionId, firstDay(clock()).toString()), prefs.pref(UsageSincePref)) { totals, since ->
                ExtensionUsage(since.takeIf { it > 0 }, totals.groupBy({ it.kind }) { UsedHost(it.host, it.count, it.lastAtMillis) })
            },
        )
    }

    override suspend fun startAndPrune() {
        val now = clock()
        prefs.setIf(UsageSincePref, 0L, now)
        dao.deleteAllBefore(firstDay(now).toString())
    }
}

/** The oldest day kept at [now]. */
private fun firstDay(now: Long): LocalDate = localDateOf(now, systemTimeZone()).minus(USAGE_DAYS - 1, DateTimeUnit.DAY)
