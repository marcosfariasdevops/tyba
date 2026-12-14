package io.gitlab.marcosfariasdev.tyba

import io.gitlab.marcosfariasdev.tyba.secrets.KeystoreVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.test.assertIs

/** Android's platform module declares every type the shared modules take from it (ADR 0002), checked without a device. */
class AndroidModuleTest {
    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun thePlatformModuleCompletesTheSharedOnes() {
        module { includes(listOf(androidModule) + sharedLogicModules + uiModule) }.verify(
            // why: the plain values the definitions supply themselves, not from the graph: Library's db (openLibrary opens it) and
            // TrackerConfig's clients (from the build's ids) and loopback (the literal false). AndroidPlayerPlatform's constructor is
            // internal, which verify() does not check; DownloadManager, PlayerController and PlayerUi take only graph types, the
            // interface definitions have no constructor, and parameters with defaults are skipped.
            extraTypes = listOf(TybaDatabase::class, TrackerClient::class, Boolean::class),
        )
    }

    @Test
    fun thePlatformModuleSealsSecretsWithTheKeystore() {
        // why: ADR 0023, wiring the vault is what turns sealing on; building it must not touch the Keystore, which only a device has
        assertIs<KeystoreVault>(koinApplication { modules(androidModule) }.koin.get<SecretVault>())
    }
}
