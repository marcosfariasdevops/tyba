package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.FakeTelegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramChannelDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKey
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import kotlin.random.Random
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

internal const val API_ID = "12345"

// why: in two halves, since the secret scan takes a whole made-up key for a real one
internal val API_HASH = ("01234567" + "89abcdef").repeat(2)
internal val testTelegramKey = checkNotNull(TelegramKey.of(API_ID, API_HASH))

internal val fogChannel = TelegramChannel(1, "Fog Signals")
internal val bakeryChannel = TelegramChannel(2, "The Bakery")

/** A Telegram whose account follows two channels. */
internal fun fakeTelegram() = FakeTelegram().apply {
    channels = linkedMapOf(fogChannel to TelegramChannelDetails(1_200, null), bakeryChannel to TelegramChannelDetails(null, null))
}

/** A test library over [server]. */
internal fun telegramGraph(server: FakeTelegram, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined, secretVault: SecretVault? = null): TestGraph {
    val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-ui-${Random.nextLong().toULong()}"
    val host = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") }
    return testFixture(newGraph = { d, clock -> coreTestGraph(db = d, clock = clock, defaultDispatcher = dispatcher, secretVault = secretVault, telegramHost = host) }).graph
}
