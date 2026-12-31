package io.gitlab.marcosfariasdev.tyba

import io.gitlab.marcosfariasdev.tyba.secrets.KeystoreVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramClient
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import io.gitlab.marcosfariasdev.tyba.sharedui.uiParameterTypes
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.flow.Flow
import okio.FileSystem
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Android's platform module declares every type the shared modules take from it (ADR 0002), checked without a device. */
class AndroidModuleTest {
    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun thePlatformModuleCompletesTheSharedOnes() {
        module { includes(listOf(androidModule) + sharedLogicModules + uiModule) }.verify(
            // why: the plain values the definitions supply themselves, not from the graph: the HttpClient's engine (AppNetwork.httpClient
            // picks it), Torrents' file system, and TelegramHost's clients and
            // device (a suspend function, so a Function1), and PlayerParts' content gate (a Flow of ContentGatekeeper). AndroidPlayerPlatform's
            // and AndroidStart's constructors are internal, which verify() does not check;
            // DownloadManager, PlayerController and PlayerUi take only graph types, the interface definitions have no constructor, and parameters with defaults are skipped.
            // uiParameterTypes are what the shared destinations pass to Koin.
            extraTypes = listOf(HttpClientEngine::class, FileSystem::class, TelegramClient.Factory::class, Function1::class, Flow::class) + uiParameterTypes,
        )
    }

    @Test
    fun theSystemChecksTheOwnerForTheLock() {
        val application = koinApplication { modules(androidModule) }
        try {
            assertEquals(LockCheck.SYSTEM, application.koin.get<LockCheck>())
        } finally {
            application.close()
        }
    }

    @Test
    fun thePlatformModuleSealsSecretsWithTheKeystore() {
        // why: ADR 0023, wiring the vault is what turns sealing on; building it must not touch the Keystore, which only a device has
        val application = koinApplication { modules(androidModule) }
        try {
            assertIs<KeystoreVault>(application.koin.get<SecretVault>())
        } finally {
            application.close()
        }
    }
}
