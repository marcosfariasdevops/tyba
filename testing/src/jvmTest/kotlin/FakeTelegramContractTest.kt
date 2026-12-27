package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

class FakeTelegramContractTest : TelegramClientContract() {
    override fun client(): TelegramClient = FakeTelegram().create()
}
