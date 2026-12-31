package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAdBreaks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okio.IOException

/** Telegram's ads (docs/telegram.md): the sponsored messages that its terms ask of every app that shows a channel, and those over its videos. Only of the picked channels. */
internal class TelegramAds(private val telegram: Telegram) : AdSource {
    override fun inChannel(creatorId: String): Flow<Ad?> = inPicked(creatorId.toLongOrNull()) { client, channel -> client.ad(channel) }

    override fun inVideo(itemId: String): Flow<VideoAdBreaks?> {
        val (channel, message) = messageOf(itemId) ?: return flowOf(null)
        return inPicked(channel) { client, picked -> client.videoAds(picked, message) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T : Any> inPicked(channel: Long?, ask: suspend (client: TelegramClient, channel: Long) -> T?): Flow<T?> = telegram.picks
        .map { picks -> picks.firstOrNull { it.id == channel }?.id }
        .distinctUntilChanged()
        .flatMapLatest { picked -> if (picked == null) flowOf(null) else held { ask(it, picked) } }

    /** What [ask] answers, with the library kept running for as long as this is collected: an ad is known to Telegram only in the run it came in. */
    private fun <T : Any> held(ask: suspend (TelegramClient) -> T?): Flow<T?> = flow {
        telegram.use { client ->
            val answer = telegram.answered { listOf(ask(client)) }.single()
            emit(answer)
            if (answer != null) awaitCancellation()
        }
    }.catch { e -> if (e is IOException) emit(null) else throw e }
}

/** Whether [url] is one of Telegram's own addresses, which lead to a channel, a bot or its site. */
internal fun isTelegramPage(url: String): Boolean = url.startsWith("https://") && linkDomain(url) in TELEGRAM_DOMAINS

private val TELEGRAM_DOMAINS = setOf("t.me", "telegram.me", "telegram.org")
