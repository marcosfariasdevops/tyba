@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.WrongBackupPassword
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.koin.core.Koin
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.io.encoding.Base64
import kotlin.time.TimeSource

private const val PASSWORD = "correct horse battery"
private const val MADE_AT = 1796L

/** A backup with [PASSWORD] at the cost every platform uses, made at [MADE_AT] outside this code with Python (argon2-cffi, then cryptography's AESGCM). */
private const val BACKUP =
    "VFlCQS1FTkMBAQAAAAMAAQAABAABAgMEBQYHCAkKCwwNDg9kZWZnaGlqa2xtbm9Osh8JphkmnuB8F0JUvWL816U4MGhxfRhhuByXVSTQMrjYcsLok4CCcR/a/ExLlqM1mjc5YBf9Havm" +
        "6aIPWlrG+XEAo/4anh+NXGi7EvYna6EC21pc7FUlbwXyYrE3E53xCoOFilc="

/** Proves that a backup with a password opens here, whoever made it, for the simulator job of `ios.yml`, which reads the lines it prints. */
internal fun accountsProofScreen(koin: Koin): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves the accounts" }
    return ComposeUIViewController {
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) { prove("backup") { proveBackup(koin.get()) } }
            println("proof: done")
        }
    }
}

private suspend fun proveBackup(backups: BackupRepository) {
    val asked = TimeSource.Monotonic.markNow()
    val foreign = backups.previewRestore(Base64.decode(BACKUP), PASSWORD)
    println("proof: opened a backup in ${asked.elapsedNow()}")
    check(foreign.createdAtMillis == MADE_AT) { "made at ${foreign.createdAtMillis}" }
    val own = backups.export(setOf(BackupSection.TITLES, BackupSection.SECRETS), PASSWORD)
    check(BackupSection.SECRETS in backups.previewRestore(own, PASSWORD).sections) { "its secrets section is missing" }
    val refusal = refusalOf { backups.previewRestore(own, PASSWORD + "x") }
    check(refusal is WrongBackupPassword) { "a wrong password gave $refusal" }
}
