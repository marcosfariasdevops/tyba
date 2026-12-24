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

/** What one row of the picker adds to a channel: its [subscribers] when Telegram says how many, and its small picture, which stays in memory. */
public data class TelegramChannelDetails(val subscribers: Int?, val photo: ByteString?) {
    override fun toString(): String = "TelegramChannelDetails"
}

/** What a picked channel's files are shown as; [AUTOMATIC] goes by each file. */
public enum class TelegramContent { AUTOMATIC, VIDEO, MUSIC, AUDIOBOOK, BOOK, COMICS }

/** A channel the person picked. Its [audience] says how the content limits treat it (ADR 0029). */
@Serializable
public data class TelegramPick(val id: Long, val title: String, val content: TelegramContent = TelegramContent.AUTOMATIC, val audience: Audience = Audience.MIXED) {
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
