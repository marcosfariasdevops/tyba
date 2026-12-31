package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupTables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmFactsPref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PrefRoutingTest {
    private fun gzip(text: String): ByteArray = gzipOf(text)

    @Test fun everyPrefLandsInAtMostOneSettingsTable() {
        val settingsTables = BackupTables.all.filter { "settings" in it.roomTables }
        for (p in AllPrefs) {
            val section = backupSectionOf(p.key)
            val n = settingsTables.count { it.section == section }
            assertEquals(if (section != null) 1 else 0, n, p.key)
        }
    }

    @Test fun eachPrefIsInTheSectionItBelongsTo() {
        val film = filmFactsPref(SAMPLE_ID, SAMPLE_ID).key
        assertEquals(BackupSection.TITLES, backupSectionOf(film))
        for (p in AllPrefs.filter { it.scope == PrefScope.SYNCED && it.key != film }) assertEquals(BackupSection.SETTINGS, backupSectionOf(p.key), p.key)
        val secrets = listOf(AppLockPref, LockTimeoutPref, LockSecretPref, LockSecretKindPref, LockRecoveryPref, ProxyUserPref, ProxyPasswordPref)
        for (p in secrets) assertEquals(BackupSection.SECRETS, backupSectionOf(p.key), p.key)
        assertEquals(BackupSection.SECRETS, backupSectionOf(extensionSecretKey(SAMPLE_ID, "password")))
        assertEquals(BackupSection.PERSONALIZATION, backupSectionOf(ThemeModePref.key))
        assertEquals(BackupSection.NETWORK, backupSectionOf(ProxyPref.key))
        assertEquals(BackupSection.NETWORK, backupSectionOf(relayRoutePref(SAMPLE_ID).key))
        val never = listOf(LockFailuresPref, LockRetryAtPref, IdentityPref, DeviceIdPref, AutoBackupFolderPref, DownloadLocationPref)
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
