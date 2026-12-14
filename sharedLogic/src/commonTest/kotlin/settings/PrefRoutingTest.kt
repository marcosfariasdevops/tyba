package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupTables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SAMPLE_ID
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockFailuresPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRetryAtPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PrefRoutingTest {
    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

    @Test fun everyPrefLandsInAtMostOneSettingsTable() {
        val settingsTables = BackupTables.all.filter { "settings" in it.roomTables }
        for (p in AllPrefs) {
            val section = backupSectionOf(p.key)
            val n = settingsTables.count { it.section == section }
            assertEquals(if (section != null) 1 else 0, n, p.key)
        }
    }

    @Test fun eachPrefIsInTheSectionItBelongsTo() {
        for (p in AllPrefs.filter { it.scope == PrefScope.SYNCED }) assertEquals(BackupSection.SETTINGS, backupSectionOf(p.key), p.key)
        val secrets = listOf(AppLockPref, LockTimeoutPref, LockSecretPref, LockSecretKindPref, LockRecoveryPref, ProxyUserPref, ProxyPasswordPref)
        for (p in secrets) assertEquals(BackupSection.SECRETS, backupSectionOf(p.key), p.key)
        assertEquals(BackupSection.SECRETS, backupSectionOf(extensionSecretKey(SAMPLE_ID, "password")))
        assertEquals(BackupSection.PERSONALIZATION, backupSectionOf(ThemeModePref.key))
        assertEquals(BackupSection.NETWORK, backupSectionOf(ProxyPref.key))
        assertEquals(BackupSection.NETWORK, backupSectionOf(relayRoutePref(SAMPLE_ID).key))
        val never = listOf(LockFailuresPref, LockRetryAtPref, IdentityPref, AutoBackupFolderPref, DownloadLocationPref)
        for (p in never) assertNull(backupSectionOf(p.key), p.key)
    }

    @Test fun restoreRefusesKeysOutsideTheirSection() = runTest {
        val lib = testGraph()
        lib.backup.restore(
            gzip(
                """{"version":5,"createdAtMillis":1,"sections":["SETTINGS","PERSONALIZATION","NETWORK"],"tables":{
                "settings":{"device.theme.mode":"\"DARK\"","a.synced":"1"},
                "personalization":{"device.lock.secret":"x","${IdentityPref.key}":"y","theme":"z","device.theme.mode":"\"DARK\""},
                "network":{"device.net.proxy.user":"u"}}}""",
            ),
        )
        assertEquals("1", lib.db.settings().get("a.synced"))
        assertEquals("\"DARK\"", lib.db.settings().get(ThemeModePref.key))
        assertNull(lib.db.settings().get(LockSecretPref.key))
        assertNull(lib.db.settings().get(IdentityPref.key))
        assertNull(lib.db.settings().get("theme"))
        assertNull(lib.db.settings().get(ProxyUserPref.key))
    }
}
