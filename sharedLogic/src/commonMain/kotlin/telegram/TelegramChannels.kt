package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.serialization.Serializable
import okio.ByteString

/** A channel the account follows. */
public data class TelegramChannel(val id: Long, val title: String) {
    // why: which channels a person follows must not reach a log line or a crash report
    override fun toString(): String = "TelegramChannel"
}

/**
 * What a row of the picker and the channel's page add to a channel: its [subscribers] when Telegram says how many, its small picture, which
 * stays in memory, what it says [about] itself, and the [handle] of its public link when it has one.
 */
public data class TelegramChannelDetails(val subscribers: Int?, val photo: ByteString?, val about: String = "", val handle: String? = null) {
    override fun toString(): String = "TelegramChannelDetails"
}

/** What a picked channel's files are shown as; [AUTOMATIC] goes by each file. */
public enum class TelegramContent { AUTOMATIC, VIDEO, MUSIC, AUDIOBOOK, BOOK, COMICS }

/** Whether a channel shown so may have episodes or chapters to put into series. */
public val TelegramContent.hasSeries: Boolean get() = this == TelegramContent.AUTOMATIC || this == TelegramContent.VIDEO || this == TelegramContent.COMICS

/** A channel the person picked. Its [audience] says how the content limits treat it (ADR 0029). */
@Serializable
public data class TelegramPick(
    val id: Long,
    val title: String,
    val content: TelegramContent = TelegramContent.AUTOMATIC,
    val audience: Audience = Audience.MIXED,
    /** Its episodes and chapters are put into series by their names. */
    val series: Boolean = true,
    /** The oldest message that the person had read for the series; null until they ask for older ones. */
    val readTo: Long? = null,
) {
    override fun toString(): String = "TelegramPick"
}

/** The channels picked in the account [accountId]. */
@Serializable
public data class TelegramPicks(val accountId: Long, val channels: List<TelegramPick>) {
    override fun toString(): String = "TelegramPicks"
}

/** Kept through a sign-out, so the same account finds its channels again; never synced and in no backup (ADR 0029). */
public val TelegramPicksPref: Pref<TelegramPicks?> = Pref(
    "device.telegram.channels",
    PrefScope.DEVICE,
    null,
    { p -> p?.let { lenientJson.encodeToString(TelegramPicks.serializer(), it) }.orEmpty() },
) { runCatching { lenientJson.decodeFromString(TelegramPicks.serializer(), it) }.getOrNull() }
