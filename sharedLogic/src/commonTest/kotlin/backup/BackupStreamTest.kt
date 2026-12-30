package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gunzipText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.Buffer
import okio.ForwardingSink
import okio.ForwardingSource
import okio.IOException
import okio.Source
import okio.blackholeSink
import okio.buffer
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val PASSWORD = "correct horse"
private const val NO_LIMIT = Long.MAX_VALUE

/** Tables are read and written a chunk of rows at a time: what a file holds and what a restore does must not show it. */
class BackupStreamTest {
    private val fast = KdfParams(iterations = 1, memoryKiB = 8, parallelism = 1)
    private val all = BackupSection.entries.toSet()

    // why: made by the code of 0.18.0 and 0.19.0 (one JSON tree of the whole library, on dev at 2b28378d) from a library with two rows in every table but
    // `extensions`, names with a quote and an accent among them; the encrypted one holds the Secrets section too, sealed with a cheap key derivation
    private val releasedPlain = Base64.decode(
        "H4sIAAAAAAAAAO1a3XbbNhJ+F17bskTbcVbn9EKRZVu1IjmikjTt+uwBSUjEigIYELSt5vhp+ij7YjsACP7KlJLI2U2a5qLCEARmvvkwMxj6k3WHeUwYtbqnB5bHMRLY74nXJAxJbHU7Z+38vwMrxp" +
            "6AufDgD2s2nI0GjnVgXQ2d2WT6AX7djHofRjCS0sFvs8HYGU7GcuAMZrPh+FL+vBlMncm4Nxr+3pvBU5CMB7P3k+m1dXtgCeSGGFb/ZMWJG3ucRGY7kLCEe9jqWjyOrVRVxoc+SLyODRKKVvKxk7hq" +
            "mPDQ6tIkDA8sdIcE4tnI90smgiS8R+u4x72A3GGHUA+bh/oND0BZML42Y8oEmcNI8ASb0Wvmy93PBxe9t6MZ7L8kVOrWv+qNx4ORVCgKGfIvUVRefI5WJMyW9nFmthEJtIDJFqwQB+x+SIfUZQ9688" +
            "eDLbj8569/Wp0yNkb0t8NnzRKRuLiKkV3mjv053LF/dGzq/LE/lz/fNUYQk+YsDNm9I0DHHQPRAlPMkd7i+MByUYxDQnGfraIQC2zsMvIcqtOdz/NXbAEmrbBP0IjQpTYode7ItrZngIjjOeYc+06q" +
            "ZpkBNfVrXoL3M6gepSorFxLQJmAbX62F+zIHC+QU6yhV8wnGP73PptCwyz63cieDqnHZN0RWb/nF6DYkjWdBuSHI7IY2UHrBWRKV6HwpvRWxmOhT0tHvyCkwXSuYDlAY9gNEKQ5BMEdhjBuRqx54uT" +
            "1KBOtXoxjoMcN8le7CkxBfEBz6hfEMPwgdeuRoihf4IdPAlRr5ZQWeTmFSCfzghYlvrCod8iIjLw24zw9OSsT/PUC5Io0gqecCc4rCoa/tC5mHwmu81hZ2deyJvQArLBElcJYFiIjcSKLKOFkQwNR6" +
            "6wymUhFG54SvpKYm7dbWNB75mnVl+cyRt6xCov0SY05wrNCIzW76DMFCK+LJIRGhHM9KGd7SRAFQjNtiSIWJzJhQ7sNZPld6M55FrIizBcewaxeimmACZYeW0QUjdGGGHEfgIz0PFuUQHSdZVp4TSu" +
            "KgKIE6AKeJul6iJpFfjq6neWLfkFWLcNgNUNg/EgzAEC+JBVu9Y2Gy2lzNbOKJouBdxpoUm3f1MAIGzDlbjRMZHrJIzcpjIvBqaM54Xd8dnKX1sYu62PvX49ZsfClTi/LXbnC5cLyXDvkTZnUAfgYX" +
            "bJPSdVX2RUZ/yapgQoSpD7rfZGTczQYvQBFw/a2i/pF3pNJzCl+ndZoj35dPDEmNKhFaYFWXVgj6srODoc+2dRYg+RTDQfV3BgNkd8Qrh2WOV3AO1Txu5oXE5YivpbCg5iwLIYEQUffoSL5ugoedBY" +
            "0zaVpqezzFCBbp2C0TOvrpAzCtHCUsu223D9udw7ZtlaOFfALi48P2ibWBHS/tHXyxzXL7O7QaaBCAJaoOqftfRwWpdiEt3BEfs0K4uaoaF1QKjsDLBWNddQVULhAAkSki+tVCzMouyxDD/UTf7DIZ" +
            "wBWiWLxHAsqD4s36eBP/uVAqRFY6oL6smWw96rOECnU+5Ci+1kU5jkjMZE0k78fS4WoF+JkJUiPOcbwEWTo/i6zGqjSYQmUiMBVTsCLPcmn9rwquTRk5B75SnvwEf9/g32oFmnJC3Rtl2yrIHW9A7t" +
            "iuA1Q7j8fHjVSwn3NjgOFeetUBDJ7qMn8WK3chYRrECjw6AZfScsfsNNUM+5noxU7s2Arm/7f24BEim2+DO2Bwsz+IbW1qvZV17jc4bFgNI0SeLSr4Or+YqU3ixHUqWTJx+41NP0VAHgsHY5oDI0Eg" +
            "kPegcpMbnPdm6tJQCEtpizLlswNVCvWzPmaUuKHidL6ifvDVAQGKJW+Zr3qmxhNz3Xzdm17/yxkMxo3sIqU2V61fuWe/ZJXZdt9s6pj+qP6B1Xx2T2UbvPn0+Fui2XnVCX7Fs349QPjVHOvLHFsD66" +
            "STWdeb9q+G7wbSvsQnbELDrOcfYLKAHN09s2VnlOhGj0myIsju4HAferVW9+ETWxf/8TmjWF0B5ShNuab3L0CzX+O89Q9sUSbHRWGtUXvyQnpJd9b34l3ph+td6yG/IW7/9NM39pP+HuSb5mfaUb14" +
            "ssd/1ik0Xi82fmA5UzfTKERrecEqrXuTtRQSEgrytOWnWtfmQx+RLaf+phZ7I1LmU2F7w6cKnNuCZLFHU29f7aW21RfU8leU/NKaEmpNvTpH9Kx+1d6SuGh16UGv9KlCtqvzT5AZZdp5B9qvtOVv7P" +
            "05uiFk/HTyszu5U3UyjF3GlivEl82ec7ec0FdV37nP5LoC32S/+Uk+fpE7m7Kd20DdH8T6lA1XkDlDmT01JVRTOzCyw6zCfQonWCGbI29lk/k8xkLrRH0zgoz4MVEmpP+XKoUMGGx9GIxGk/dW0UTp" +
            "mIoe9hYd7L3ufyun4wQ3HpKPWw7JmypNPu6ZJl7COZblSvoh8lnbYR8bDsR3aKlqwiexkH/QwDEcOOXq3IgYrJDyQ/uIyOZZ69+y4ktvV56+AvZ6g37v/s3Fq4U37L9ho/Nee3L+0JsOgtdvL6Yffr" +
            "t8tUSXD/f+VfDyF4XthuUVh/a1hfr7A6RbFpDS1TdkanpK6juSkIjE6q84Wpq++qNu3LLVr0f5pYaDHigkf6a31E9pi6Ql5Efh1rL4XvlJtgbF4p7xZeFdjqGwbG14VT+wy0J4vxVx9iAhcCb9a6fb" +
            "sc9abfjX6f6jfdq2Hh8f/wsfvoiQMioAAA==",
    )
    private val releasedEncrypted = Base64.decode(
        "VFlCQS1FTkMBAQAAAAEAAAAgBMLc4OaobqAHvz4rzB4MXVRFHg2J2jdb40ofIFlMFrdJCwL2/JCgC4pfBAC79D/7sIM36QOuUK14tanxv9ZL1PjeT8VhtJ57TgtkJ9JhN0BTLEYO5viTrPcyavkmON" +
            "ZtYIYlE5HsGHq+ghRo68JlgjISnVbAImXXVkRxLeHj5W/1ApgBGbcnbTev5toXXoTuZjZ5jCrPIu+9pC3xsNr6BwhEDHrTnsq1r+TrWYcjEpl37DvIgtT8MY3j8Xqp4F5xKj85x/V9owi2CwGBDrts" +
            "2nDnWNM5RzQrjU19ow5Nw5uaF4UlOtqxpzRK9PgevbCN697Z+GVORHKlGEaKHZO6wpJRPUBPxmfuDiUPFENkMpJECGDXJJ682JvR6/SOemVewVE2rr9jsiFo5FL3Mh02LSJEimiEMUCaMhRX57wx6o" +
            "/kGkRLC6hx1qudbruWxoaLahD1fKiJjtodfXaUHsxV3+wTqwYVNcMsnxOXCTkpHjxOYv7LlTwmvJ8gc8EAU6JVJ+tZYQcFa/+/3QVwohOckHD//OdsOV7LEOZH0qiHPJlLhysYO5nIbhDgMID17tZW" +
            "PjdCFAASXBQ3YMqUKK1f7UQuzTEgK07mYkA3z6IJirG6g1y3hOd4FRh5bkeD6O9kOj1RVaTMt/1UjXliXh4DZZpy0wJcn1IOZSQ6HXrTOjGW7cBg/KIB1Lnr2fKU4YBFDz+ydUY4zWN40oJqutEZhT" +
            "gisI+kT7Ro/vxj4AyilS5LaX+xsiWgO8nlFA5rEoeZC262M5zXbRx1A64vMK4ZDcTChT/Zjoi1L7uEnlZxW+4Gyj8mucyMRbZcvOXvcC8q2iijTY6z8gWDoUAb3kLQoEtRIr78XUMSZBht2yYHbqyR" +
            "PDFbbrY/HJMcNDkZPQlU7QoINJC0I0iOdCv6jbGY27y4ENKiSE1EUCK4hPf8IBwgX3veLEfRlsqbgWhxB5YonbwlWzU7tuiPpMix8hT7BnyZhrAcMXtSR3jbIAldcKO0SoMgEmQAfJkmjDbHhAnKrL" +
            "i1CHyDM6Clho+TubiG8w7rkyVM/3L0sd5i1y/CjAwbLcLTpLp0FbGViMCZrjI+Q6GNzYwAM3qxSY1OES5qCdKfNetX2BB5R5Odh+KKfv738esEdu/wggUY8TmEtsIkeyC5QznntbxkkpF7g+ZIUqJy" +
            "IAIoGfK+X3vGnLAxZZzyrBa10Gt/KjH1uBS8CD3XKLAYHpxvcZhPEjT3wLQavpZgd8igHnRRnl91rb7ZVjRlfwR2GyFaPWbRxsiNprg+r/Nr1AlLr1S4rLgqQWz7PTjLN+GQQSrDsgQaoSqsfcKYRX" +
            "vVDsUmCq5UwJxBt4GLHqhJYYWHZzzyVgCu2cQYr9/FJEJEF/l32jQm+tzaBJ4pq/cxnEuWXqb5BrbPPwBjo7M/KJk6OHyepkt7rEHxy/5MQYcDjg2AuN//Z5rbTNlPHTsyzprqFO4hDqwAVJDhuxlY" +
            "o5U6gH0NBJjsUNm27KJfN6ap7IfrsHxobvIGHcHCnGoEPaGEBvGekvZn4CD1A3/F5CXjHfe7IWBLA17xMvoYJLSoiTibfNIzR03rr8gHUmiBQJwW+tMeT6bZxVHsFazKfmT3ch+A3IIZO3mhcBU39c" +
            "N+upJaJ+sVzIsBMHaLBJY6pNDPK6Us28ErFgpwSY9vm8IiAnC5OTg1TttbgCSeoYyaGeZT4gdOosfZwUzQdTxndgtyJjEoC1dzYrGQLpZr44Wm7K2tW49ix6vSsn4aYPponTWifGVroRB26dmjhOWv" +
            "exKgLfhfsx1u+dbc0jpw35HeSqbMKlawS6QaczfAPbXolHv4URwq3A5vd9gr4L4FP3tUazjeGqaS94EaG3ep9TxmumO4s7g9kDhVx6DtWrdMhycEyGPapjV/BPyeInVojYSTUuhjQzymwUGXaYrpcd" +
            "zAc93eWYr/E498o2E8t0N88AtmxlP8Lf4wk5YiJGG91tguUzHQnx1ENH6vTVblC+zapTeTR4vHBUdljxjpq79b+8lborPs0FI3j0a5dSd0ZyRVF/upuHJgbJkjRFuIikYjsckXoWD0S/tRa7lWkP9N" +
            "X9ylDxd6WoDYBvFL/U/TVjuZ7+BGlyN39q4qYzO+NaHUQ00AbjpWvfh1yWm5duDYIbNhtXc1RZhB0HLABtPwnYswopSUsHi7wCFQgf5zwC5ll0+LfUAi6KYrd4lvJmESlW4+9gSd9qIuCAc6l/hHhO" +
            "qG+n8lOhu4g+S3imFgkT4zFFSYI/+1cE/ROILVmZmBiZAieOJ0NXZxOo6cjEUHZwVxEnKmYnB078nbPLBlMxANUYPKW7vXdvw1d/BnBswEupjZhvgs4VaqzKhoEoF+FMYxnhtDOHA4XL3T970PHb6v" +
            "yl+hRFkimuP/6Wn8i3Rffizwx4mok3BXOoG6Tvlt0sfQhakQozXKLSNCN+9ovvMLEglHIyJzX4bdP7qZzQWpnb49QmXI/HZJc75pPwLF1VoiVSCF+QSUZE5Q7MPS4jd0W5t07mWAa9/9y9baxgzGyB" +
            "Hx36T805Ndxy+xahQPsIny4Aoq9rxh8cWbuhub4H/+Xz5Z7BNxI3P3ysTaMexboyId9+T50BirrNzAtBeT3QKWbckEtjtuDCp76+4SRWvzT0yrYLh5hfNEhWMJTTfb/SFT2/qXKjG26nUDxzxhEqOo" +
            "mTHpMWdqoSCxSpo6mc25EF4fRuB3io9A1aMqkrtFko0tsxm7lTuRIT759qL0g15QixM/tNguVvB0Y/ZfT3iPgLUMJqklTObJZ5br9dEduwTL4i4iNqioRCM8XIQd0rLqwv3Ct6GsB6NG1yywIa0WUI" +
            "9KXua+bJwifYzU9KIktTT6TDJlhvmjcb91v5xTW/rR2mJHQ9b4eN50VhEUBGQ=",
    )

    /** Everything a backup of this library holds, by table. */
    private suspend fun TestGraph.carried(): Map<String, JsonElement> = releasedDecode((backup as RoomBackupRepository).export(all, PASSWORD, fast), PASSWORD).tables

    // why: a later version may add a field, so the file needs to be in what was restored, not equal to it
    private fun holds(actual: JsonElement?, expected: JsonElement): Boolean = when (expected) {
        is JsonObject -> actual is JsonObject && expected.all { (k, v) -> holds(actual[k], v) }
        is JsonArray -> actual is JsonArray && actual.size == expected.size && expected.all { e -> actual.any { holds(it, e) } }
        is JsonPrimitive -> actual == expected
    }

    /** Fails unless this library holds what the released [file] does. A restore starts the baselines of follows again, and local rows such as built-in playlists stay. */
    private suspend fun TestGraph.assertHolds(file: ReleasedBackup) {
        val now = carried()
        for ((name, expected) in file.tables) {
            when (name) {
                "followStates" -> assertEquals((expected as JsonArray).size, (now.getValue(name) as JsonArray).size)

                // why: folders of one time go by their ids, which a restore gives anew, so their indexes may change places
                "playlists" -> assertTrue((expected as JsonArray).all { e -> (now.getValue(name) as JsonArray).any { holds(it, JsonObject(e.jsonObject - "folders")) } }, name)

                else -> assertTrue(holds(now[name], expected), "$name: ${now[name]} does not hold $expected")
            }
        }
    }

    @Test fun aFileOfAReleasedVersionRestoresWhole() = runTest {
        for (mode in RestoreMode.entries) {
            val dst = testGraph()
            dst.restoreTrustingRepos(releasedPlain, mode)
            dst.assertHolds(releasedDecode(releasedPlain))
        }
    }

    @Test fun anEncryptedFileOfAReleasedVersionRestoresWhole() = runTest {
        val dst = testGraph()
        dst.db.settings().put(Setting("device.net.proxy", "SOCKS:127.0.0.1:9050"))
        val preview = dst.backup.previewRestore(releasedEncrypted, PASSWORD)
        assertEquals(all, preview.sections)
        dst.backup.restore(preview, trusted = preview.repos.map { it.url }.toSet())
        dst.assertHolds(releasedDecode(releasedEncrypted, PASSWORD))
        assertEquals("p", dst.db.settings().get("device.net.proxy.password"))
    }

    @Test fun aReleasedVersionReadsWhatAnExportWritesNow() = runTest {
        val src = testGraph().also { it.seedEveryTable("a\"é\u2028") }
        val bytes = src.backup.export()
        val read = releasedDecode(bytes)
        assertEquals(BACKUP_VERSION to DEFAULT_BACKUP_SECTIONS, read.version to read.sections)
        assertEquals(BackupTables.all.filter { it.section != BackupSection.SECRETS }.map { it.name }, read.tables.keys.toList())
        assertEquals(read.text(), gunzipText(bytes), "the text is what those versions write for the same tables")
    }

    @Test fun anEmptyLibraryAndNoSectionAtAllTravel() = runTest {
        assertEquals(DEFAULT_BACKUP_SECTIONS, testGraph().backup.previewRestore(testGraph().backup.export()).sections)
        val none = testGraph().backup.export(emptySet())
        assertEquals(emptySet(), testGraph().backup.previewRestore(none).sections)
        assertEquals(emptyMap(), releasedDecode(none).tables)
    }

    private fun entry(id: String, at: Long, title: String = id) = HistoryEntry("rss", id, ContentType.VIDEO, title, "http://$id", lastWatchedAtMillis = at)

    private suspend fun TestGraph.watched(): Map<String, HistoryEntry> = db.history().list().associateBy { it.itemId }

    /** How many rows a run of the property puts in a table: around one chunk and two, where a page or a chunk ends. */
    private val sizes = Arb.element(0, 1, BACKUP_CHUNK_ROWS - 1, BACKUP_CHUNK_ROWS, BACKUP_CHUNK_ROWS + 1, 2 * BACKUP_CHUNK_ROWS + 7)

    @Test fun rowsOfAnyNumberAndTextSurviveAnExportAndARestore() = runTest {
        checkAll(props(12), sizes, Arb.list(Arb.string(0..40), 1..20), Arb.long(0..1_000_000L), Arb.boolean()) { n, texts, at, replace ->
            fun text(i: Int) = texts[i % texts.size]
            val src = testGraph()
            src.db.history().insertAll((0 until n).map { entry("h$it", at + it, text(it)) })
            src.db.partProgress().insertAll((0 until n).map { PartProgress("rss", "h${it / 3}", "p$it", it.toLong(), null, it % 2 == 0, at + it) })
            src.db.watchSessions().insertAll((0 until n).map { WatchSession("rss", "h$it", ContentType.VIDEO, text(it), startedAtMillis = at + it, endedAtMillis = at + it + 1, watchedMillis = 1) })
            src.db.inbox().upsertAll((0 until n).map { inboxEvent("i$it", title = text(it)).copy(ackAtMillis = at + it, ackOrigin = InboxAckOrigin.CONSUMED) })
            src.db.bookmarks().insertAll((0 until n).map { Bookmark(source = "s${it % 3}", itemId = "b$it", type = ContentType.VIDEO, title = text(it), url = "u", positionMillis = it.toLong(), createdAtMillis = at) })
            val list = src.playlistRepository.createPlaylist("Long")
            src.db.playlists().insertEntries((0 until n).map { PlaylistEntry(list, "rss", "p$it", ContentType.VIDEO, text(it), "u", position = it, addedAtMillis = at) })
            val file = src.backup.export()
            assertEquals(releasedDecode(file).text(), gunzipText(file))

            val dst = testGraph()
            dst.db.history().upsert(entry("local", 1))
            dst.backup.restore(file, if (replace) RestoreMode.REPLACE else RestoreMode.MERGE)
            assertEquals(src.watched(), dst.watched() - "local")
            assertEquals(!replace, "local" in dst.watched())
            assertEquals(src.db.partProgress().list().toSet(), dst.db.partProgress().list().toSet())
            assertEquals(src.db.watchSessions().list().toSet(), dst.db.watchSessions().list().toSet())
            assertEquals(src.db.inbox().list(), dst.db.inbox().list())
            assertEquals(src.db.bookmarks().list().map { it.copy(id = 0) }.toSet(), dst.db.bookmarks().list().map { it.copy(id = 0) }.toSet())
            val copy = dst.db.playlists().list().single { it.name == "Long" }.id
            assertEquals(src.db.playlists().entries(list).map { it.copy(playlistId = 0) }, dst.db.playlists().entries(copy).map { it.copy(playlistId = 0) })

            val once = dst.carried()
            dst.backup.restore(file, RestoreMode.MERGE)
            assertEquals(once, dst.carried(), "a second merge changes nothing")
        }
    }

    @Test fun aMergeKeepsTheNewerRowOfEachPairWhateverItsChunk() = runTest {
        checkAll(props(12), sizes, sizes, Arb.long()) { inFile, onDevice, seed ->
            val random = Random(seed)
            fun rows(n: Int, title: String) = (0 until n).map { entry("h$it", random.nextLong(5), title) }.shuffled(random)
            val theirs = rows(inFile, "file")
            val ours = rows(onDevice, "device")
            val src = testGraph().also { it.db.history().insertAll(theirs) }
            val dst = testGraph().also { it.db.history().insertAll(ours) }
            dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
            val file = theirs.associateBy { it.itemId }
            val device = ours.associateBy { it.itemId }
            val expected = (file.keys + device.keys).associateWith { id ->
                val mine = device[id]
                val other = file[id]
                if (mine == null || (other != null && other.lastWatchedAtMillis > mine.lastWatchedAtMillis)) other else mine
            }
            assertEquals<Map<String, HistoryEntry?>>(expected, dst.watched())
        }
    }

    @Test fun inboxEventsMergeTheSameInAnyChunk() = runTest {
        checkAll(props(12), sizes, Arb.long()) { n, seed ->
            val random = Random(seed)
            fun event(i: Int, title: String): InboxEvent {
                val at = if (random.nextBoolean()) random.nextLong(1, 5) else null
                return inboxEvent("i$i", title = title).copy(ackAtMillis = at, ackOrigin = if (at != null) InboxAckOrigin.OPEN else InboxAckOrigin.UNDONE.takeIf { random.nextBoolean() })
            }
            val file = (0 until n).map { event(it, "file") }
            val device = (0 until n step 2).map { event(it, "device") }
            val src = testGraph().also { it.db.inbox().upsertAll(file) }
            val dst = testGraph().also { it.db.inbox().upsertAll(device) }
            dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
            val expected = file.associateBy { it.itemId } + device.associate { mine ->
                val other = file.single { it.itemId == mine.itemId }
                val theirAck = other.ackAtMillis
                val myAck = mine.ackAtMillis
                val fileWins = theirAck != null && (if (myAck == null) mine.ackOrigin != InboxAckOrigin.UNDONE else theirAck < myAck)
                mine.itemId to if (fileWins) other else mine
            }
            assertEquals(expected, dst.db.inbox().list().associateBy { it.itemId })
        }
    }

    @Test fun theOrderOfAFileDoesNotMatter() = runTest {
        val src = testGraph().also { it.seedEveryTable("a") }
        val file = releasedDecode(src.backup.export())
        val inOrder = testGraph().also { it.restoreTrustingRepos(file.encode(), RestoreMode.REPLACE) }.carried()
        checkAll(props(10), Arb.long()) { seed ->
            val shuffled = file.copy(tables = file.tables.entries.shuffled(Random(seed)).associate { it.key to it.value })
            assertEquals(inOrder, testGraph().also { it.restoreTrustingRepos(shuffled.encode(), RestoreMode.REPLACE) }.carried())
        }
        // why: the order a tool that sorts the names of an object leaves
        val sorted = """{"createdAtMillis":1,"extra":{"a":[1,"]"]},"sections":["HISTORY"],"tables":{"history":[]},"version":5}"""
        assertEquals(setOf(BackupSection.HISTORY), testGraph().backup.previewRestore(gzipOf(sorted)).sections)
    }

    /** A library that has rows of its own, and a check that nothing in it changed. */
    private suspend fun untouchedBy(attempt: suspend (TestGraph) -> Unit) {
        val lib = testGraph().also { it.seedEveryTable("mine") }
        val before = lib.carried()
        attempt(lib)
        assertEquals(before, lib.carried())
    }

    @Test fun aTruncatedFileChangesNothing() = runTest {
        val whole = testGraph().also { it.seedEveryTable("a") }.backup.export()
        untouchedBy { lib ->
            for (mode in RestoreMode.entries) {
                for (cut in listOf(0, 1, 9, 10, whole.size / 3, whole.size / 2, whole.size - 9, whole.size - 8, whole.size - 4, whole.size - 1)) {
                    assertFailsWith<BackupRejected>("cut at $cut of ${whole.size}") { lib.backup.restore(whole.copyOf(cut), mode) }
                }
            }
        }
    }

    @Test fun aDamagedFileChangesNothing() = runTest {
        val whole = testGraph().also { it.seedEveryTable("a") }.backup.export()
        untouchedBy { lib ->
            // why: from past the gzip header, whose time and system bytes mean nothing, to the last byte of its checksum and length
            checkAll(props(60), Arb.int(10 until whole.size), Arb.int(0..7)) { at, bit ->
                val bad = whole.copyOf().also { it[at] = (it[at].toInt() xor (1 shl bit)).toByte() }
                assertFailsWith<BackupRejected>("bit $bit of byte $at") { lib.backup.restore(bad, RestoreMode.REPLACE) }
            }
        }
    }

    @Test fun aWrongPasswordOrADamagedEncryptedFileChangesNothing() = runTest {
        val whole = (testGraph().also { it.seedEveryTable("a") }.backup as RoomBackupRepository).export(DEFAULT_BACKUP_SECTIONS, PASSWORD, fast)
        untouchedBy { lib ->
            assertFailsWith<WrongBackupPassword> { lib.backup.previewRestore(whole, "$PASSWORD!") }
            for (cut in listOf(8, 40, whole.size / 2, whole.size - 1)) assertFailsWith<BackupRejected> { lib.backup.previewRestore(whole.copyOf(cut), PASSWORD) }
            val bad = whole.copyOf().also { it[whole.size / 2] = (it[whole.size / 2] + 1).toByte() }
            assertFailsWith<WrongBackupPassword> { lib.backup.previewRestore(bad, PASSWORD) }
        }
    }

    private fun file(tables: String) = gzipOf("""{"version":5,"createdAtMillis":1,"sections":["TITLES","HISTORY","PLAYLISTS"],"tables":{$tables}}""")

    private fun historyRows(n: Int) = (0 until n).joinToString(",") { """{"source":"rss","itemId":"h$it","type":"VIDEO","title":"T","url":"u","lastWatchedAtMillis":1}""" }

    @Test fun aBadRowFarIntoATableRefusesTheFileBeforeAnyWrite() = runTest {
        val good = historyRows(3 * BACKUP_CHUNK_ROWS)
        untouchedBy { lib ->
            for (bad in listOf("""{"source":"rss"}""", "7", "null", "[]", """{"source":"rss",""")) {
                assertFailsWith<BackupRejected>(bad) { lib.backup.restore(file(""""history":[$good,$bad]"""), RestoreMode.REPLACE) }
            }
        }
    }

    @Test fun aFileWhoseShapeIsBrokenIsRefused() = runTest {
        val rows = """[{"source":"rss","itemId":"h","type":"VIDEO","title":"T","url":"u","lastWatchedAtMillis":1}]"""
        val envelope = """"version":5,"createdAtMillis":1,"sections":["HISTORY"]"""
        val broken = listOf(
            "", " ", "{", "[]", "null", "5", "\"a\"", "{]", "{,}", "{5:1}",
            """{$envelope""", """{$envelope,}""", """{$envelope,"tables"}""", """{$envelope,"tables":}""", """{$envelope,"tables":{}""", """{$envelope "tables":{}}""",
            """{$envelope,"tables":null}""", """{$envelope,"tables":[]}""", """{$envelope,"tables":{}} x""", """{$envelope,"tables":{}}{}""", """{$envelope,"tables":{}},""",
            """{$envelope,"tables":{"history":$rows,}}""", """{$envelope,"tables":{"history":$rows "queue":[]}}""", """{$envelope,"tables":{"history":$rows]}}""",
            """{$envelope,"tables":{"history":{}}}""", """{$envelope,"tables":{"history":null}}""", """{$envelope,"tables":{"history":}}""", """{$envelope,"tables":{"history":[1,]}}""",
            """{$envelope,"tables":{"history":[}}""", """{$envelope,"tables":{"other":}}""", """{$envelope,"tables":{"other":"a}}""", """{$envelope,"tables":{"subscriptions":[,]}}""",
            """{$envelope,"tables":{"history":$rows,"history":$rows}}""", """{$envelope,"tables":{},"tables":{}}""",
            """{"version":5,"sections":[],"tables":{}}""", """{"version":5,"createdAtMillis":1,"tables":{}}""", """{"version":5,"createdAtMillis":1,"sections":["NOPE"],"tables":{}}""",
            """{"version":5,"createdAtMillis":"x","sections":[],"tables":{}}""",
        )
        untouchedBy { lib ->
            for (text in broken) assertFailsWith<BackupRejected>(text) { lib.backup.restore(gzipOf(text), RestoreMode.REPLACE) }
        }
        for (text in listOf("""{"createdAtMillis":1,"sections":[],"tables":{}}""", """{"version":"new","sections":[]}""", """{"version":{"a":1},"sections":[]}""")) {
            assertEquals("Unsupported backup version null", assertFailsWith<BackupRejected> { openBackup(gzipOf(text)) }.message)
        }
    }

    @Test fun whiteSpaceEscapesAndWhatThisVersionDoesNotKnowArePassedOver() = runTest {
        val text = """
            { "version" : 5 , "note" : "a \" } ] , \\" , "createdAtMillis" : 1 , "sections" : [ "HISTORY" , "PLAYLISTS" ] , "empty" : { } ,
              "tables" : {
                "fromTheFuture" : [ { "a" : "\\\"]" , "b" : [ [ ] , { } ] } , -1.5e3 , true ] , "number" : 12 , "text" : "x" , "nothing" : null ,
                "histo\u0072y" : [ { "source" : "rss" , "itemId" : "h\"]}," , "type" : "VIDEO" , "title" : "é\\" , "url" : "u" , "lastWatchedAtMillis" : 1 , "later" : { "x" : [ 1 ] } } ] ,
                "queue" : [ ]
              }
            }
        """
        val lib = testGraph()
        lib.backup.restore(gzipOf(text))
        assertEquals(listOf("h\"]}," to "é\\"), lib.db.history().list().map { it.itemId to it.title })
    }

    @Test fun oneRowHeldInMemoryHasALimitAndAnyNumberOfRowsDoesNot() = runTest {
        val held = 16_384L
        val many = file(""""history":[${historyRows(2_000)}],"fromTheFuture":["${"x".repeat(100_000)}"]""")
        assertEquals(listOf("history"), openBackup(many, maxHeldBytes = held).tables.map { it.name })
        val long = """{"source":"rss","itemId":"long","type":"VIDEO","title":"${"x".repeat(5_000)}","url":"u","lastWatchedAtMillis":1}"""
        for (rows in listOf(long, "$long,${historyRows(3)}", "${historyRows(3)},$long")) {
            assertEquals("Backup is too large", assertFailsWith<BackupRejected> { openBackup(file(""""history":[$rows]"""), maxHeldBytes = held) }.message)
        }
        val extensions = (0 until 200).joinToString(",") { """{"id":"e$it","repoUrl":"https://r","name":"E","version":"1"}""" }
        assertFailsWith<BackupRejected>("a table that is read whole has the limit for all of it") { openBackup(file(""""extensions":[$extensions]"""), maxHeldBytes = held) }
        // why: an empty text is 3 bytes of JSON and some 30 of memory, so a limit on the JSON alone would let such a file fill the heap
        val empty = List(150) { "\"\"" }.joinToString(",")
        val dense = file(""""groups":[{"name":"g","position":0,"excludes":[$empty]}]""")
        assertEquals("Backup is too large", assertFailsWith<BackupRejected> { openBackup(dense, maxHeldBytes = held) }.message)
        assertEquals(listOf("groups"), openBackup(dense, maxHeldBytes = 2 * held).tables.map { it.name })
        assertFailsWith<BackupRejected>("a name too") { openBackup(file(""""${"x".repeat(100_000)}":[]""")) }
    }

    private fun usualFields(id: String) = """"source":"youtube","itemId":"$id","type":"VIDEO","title":"A title of a video of a usual length, number $id","url":"https://www.youtube.com/watch?v=$id","creatorId":"UCaaaaaaaaaaaaaaaaaaaaaa","creatorName":"Some channel","thumbnail":"https://i.ytimg.com/vi/$id/hqdefault.jpg","durationSeconds":600,"thumbnails":[{"url":"https://i.ytimg.com/vi/$id/hqdefault.jpg","width":336,"height":188}]"""

    // why: the released versions restored 40,000 of each of these on a heap of 192 MB
    @Test fun whatAReleasedVersionTookOnASmallHeapIsNotRefused() = runTest {
        val held = 192L * 1024 * 1024 / 2
        fun rows(row: (Int) -> String) = (0 until 40_000).joinToString(",", "[", "]") { "{${row(it)}}" }
        val items = rows { """${usualFields("v$it")},"position":$it,"addedAtMillis":1700000000000""" }
        assertEquals(listOf("playlists"), openBackup(file(""""playlists":[{"name":"Big","items":$items,"remoteSource":null}]"""), maxHeldBytes = held).tables.map { it.name })
        assertEquals(listOf("queue"), openBackup(file(""""queue":${rows { usualFields("v$it") }}"""), maxHeldBytes = held).tables.map { it.name })
        val subs = rows { """"source":"youtube","creatorId":"UCaaaaaaaaaaa$it","name":"Channel $it","url":"https://www.youtube.com/channel/UCaaaaaaaaaaa$it","avatar":"https://yt3.ggpht.com/${"a".repeat(60)}","addedAtMillis":1700000000000,"lastRefreshMillis":null,"category":"Music"""" }
        assertEquals(listOf("subscriptions"), openBackup(file(""""subscriptions":$subs"""), maxHeldBytes = held).tables.map { it.name })
        // why: an extension's store may hold 8 Mi characters, 1 Mi in one value
        val value = "x".repeat(1024 * 1024)
        val stores = (0 until 3 * 8).joinToString(",") { """{"extensionId":"e${it / 8}","key":"k$it","value":"$value"}""" }
        val secrets = encryptBackup(file(""""secrets":{"extensionStore":[$stores]}"""), PASSWORD, fast)
        assertEquals(listOf("secrets"), openBackup(secrets, PASSWORD, maxHeldBytes = held).tables.map { it.name })
    }

    // why: a table held whole has a limit of its own on a small heap, so only what a person types or picks may stay one
    @Test fun onlyTablesThatStaySmallAreHeldWhole() = assertEquals(
        listOf("films", "trust", "extensions", "settings", "personalization", "network"),
        BackupTables.all.filterIsInstance<WholeTable<*>>().map { it.name },
    )

    // why: a device that writes a file it cannot restore gives its user a backup in name only
    @Test fun whatAnExportWritesTheSameDeviceReads() = runTest {
        val held = 16_384L
        suspend fun outcomes(table: String, write: suspend TableWriter.(size: Int) -> Unit) = (3_000..4_100).map { size ->
            val written = runCatchingExceptions { writeBackup(1, all, BackupTables.all.filter { it.name == table }, maxHeldBytes = held) { _, out -> out.write(size) } }
            written.exceptionOrNull()?.let { assertIs<BackupRejected>(it) }
            written.onSuccess { assertEquals(listOf(table), openBackup(it, maxHeldBytes = held).tables.map { t -> t.name }) }.isSuccess
        }
        val byTable = listOf(
            outcomes("settings") { whole(MapSerializer(String.serializer(), String.serializer()), mapOf("k" to "x".repeat(it))) },
            outcomes("bookmarks") { size -> rows(BBookmark.serializer(), flowOf(List(3) { BBookmark("rss", "b$it", ContentType.VIDEO, "x".repeat(size), "u", positionMillis = 1, createdAtMillis = 1) })) },
            outcomes("playlists") { itemRows(ItemRows(BPlaylist.serializer(), "items", BPlaylistItem.serializer()), flowOf(BPlaylist("x".repeat(it)) to flowOf(emptyList()))) },
        )
        for (written in byTable) assertEquals(setOf(true, false), written.toSet(), "the sizes cross the limit")
    }

    @Test fun aPlaylistOfAnyLengthTravelsAndAMergeAddsWhatIsMissingAfterItsOwn() = runTest {
        fun item(playlist: Long, id: Int, at: Int) = PlaylistEntry(playlist, "rss", "i$id", ContentType.VIDEO, "T", "u", position = at, addedAtMillis = 1)
        val many = 2 * BACKUP_CHUNK_ROWS + 7
        val src = testGraph()
        val long = src.db.playlists().insert(Playlist(name = "Long", createdAtMillis = 1))
        src.db.playlists().insertEntries((0 until many).map { item(long, it, at = 3 * it) })
        src.db.playlists().insert(Playlist(name = "Empty", createdAtMillis = 2))
        (0 until many).forEach { src.db.queue().insert(QueueEntry(0, it, "rss", "q$it", ContentType.VIDEO, "T", "u", current = it == 1)) }
        val file = src.backup.export()
        for (mode in RestoreMode.entries) {
            val dst = testGraph()
            val mine = dst.db.playlists().insert(Playlist(name = "long", createdAtMillis = 1))
            dst.db.playlists().insertEntries(listOf(item(mine, many + 1, at = 4), item(mine, 300, at = 9)))
            dst.db.queue().insert(QueueEntry(0, 5, "rss", "q300", ContentType.VIDEO, "T", "u", current = true))
            dst.backup.restore(file, mode)
            val restored = dst.db.playlists().list().filter { it.name.lowercase() == "long" }.map { dst.db.playlists().entries(it.id) }.single()
            val queue = dst.db.queue().list()
            if (mode == RestoreMode.REPLACE) {
                assertEquals((0 until many).map { "i$it" to 3 * it }, restored.map { it.itemId to it.position })
                assertEquals((0 until many).map { "q$it" }, queue.map { it.itemId })
                assertEquals("q1", queue.single { it.current }.itemId)
            } else {
                assertEquals(listOf("i${many + 1}", "i300") + (0 until many).filter { it != 300 }.map { "i$it" }, restored.map { it.itemId })
                assertEquals(restored.size, restored.map { it.position }.toSet().size)
                assertEquals(listOf("q300") + (0 until many).filter { it != 300 }.map { "q$it" }, queue.map { it.itemId })
                assertEquals("q300", queue.single { it.current }.itemId)
            }
            assertEquals(1, dst.db.playlists().list().count { it.name == "Empty" })
        }
    }

    @Test fun theFieldsOfAPlaylistComeInAnyOrder() = runTest {
        val items = """"items":[{"source":"rss","itemId":"a","type":"VIDEO","title":"T","url":"u","position":0,"addedAtMillis":1}]"""
        val lib = testGraph()
        lib.backup.restore(file(""""playlists":[{$items,"fromTheFuture":{"items":[1]},"name":"First"},{"name":"None"},{"name":"Last",$items},{"items":[],"name":"No items"}]"""))
        val names = lib.db.playlists().list().filter { it.builtin == null }.associate { it.name to lib.db.playlists().entries(it.id).size }
        assertEquals(mapOf("First" to 1, "None" to 0, "Last" to 1, "No items" to 0), names)
        for (bad in listOf("""{"name":"Twice",$items,$items}""", """{$items}""", """{"name":"N","items":null}""", """{"name":"N","items":[{}]}""", """{"name":"N",}""", "7", """{"name":"N"""")) {
            assertFailsWith<BackupRejected>(bad) { openBackup(file(""""playlists":[$bad]""")) }
        }
    }

    private val long = listOf("subscriptions", "followStates", "mediaLinks", "groups", "folders", "history", "inboxEvents", "bookmarks", "playlists", "queue")

    private suspend fun TestGraph.seedLongTables(rows: Int) {
        val playlist = db.playlists().insert(Playlist(name = "Long", createdAtMillis = 1))
        db.playlists().insertEntries((0 until rows).map { PlaylistEntry(playlist, "rss", "i$it", ContentType.VIDEO, "T", "u", position = it, addedAtMillis = 1) })
        db.subscriptions().insertIgnore((0 until rows).map { Subscription("rss", "c$it", "C") })
        db.followStates().insertIgnore((0 until rows).map { FollowState("rss", "c$it") })
        for (i in 0 until rows) {
            db.groups().insert(Group(name = "g$i", position = i))
            db.playlists().insertFolder(PlaylistFolder(name = "f$i".padEnd(60), createdAtMillis = 1))
            val link = db.mediaLinks().insert(MediaLink(name = "l$i", createdAtMillis = 1))
            db.mediaLinks().addMembers(List(2) { MediaLinkMember(link, "rss", SubscriptionKind.CHANNEL, "c$i-$it", "C", position = it) })
            db.history().upsert(entry("h$i", 1))
            db.queue().insert(QueueEntry(0, i, "rss", "q$i", ContentType.VIDEO, "T", "u"))
        }
        db.bookmarks().insertAll((0 until rows).map { Bookmark(source = "rss", itemId = "b$it", type = ContentType.VIDEO, title = "T", url = "u", positionMillis = 1, createdAtMillis = 1) })
        db.inbox().insertAll((0 until rows).map { inboxEvent("e$it") })
    }

    private fun TestGraph.stores() = BackupStores(db, get(), get(), get())

    private suspend fun TestGraph.rowsOf(table: String) = when (table) {
        "subscriptions" -> db.subscriptions().list().size
        "followStates" -> db.followStates().list().size
        "mediaLinks" -> db.mediaLinks().list().size
        "groups" -> db.groups().list().size
        "folders" -> db.playlists().listFolders().size
        "history" -> db.history().list().size
        "inboxEvents" -> db.inbox().list().size
        "bookmarks" -> db.bookmarks().list().size
        "playlists" -> db.playlists().listEntries().size
        else -> db.queue().list().size
    }

    /** Does [then] at every byte after the first [bytes]. */
    private class After(private var bytes: Long, private val then: () -> Unit) {
        fun passed(n: Long) {
            bytes -= n
            if (bytes < 0) then()
        }
    }

    // why: a table that is gathered whole gives the same file and the same library, so only what happens half-way tells
    @Test fun aLongTableIsWrittenAChunkAtATime() = runTest {
        val lib = testGraph().also { it.seedLongTables(8 * BACKUP_CHUNK_ROWS) }
        for (table in BackupTables.all.filter { it.name in long }) {
            val whole = Buffer().also { table.export(lib.stores(), ExportRun(), TableWriter(it, NO_LIMIT, EmptyCoroutineContext)) }.size
            val caller = Job()
            val stop = After(whole / 8) { caller.cancel() }
            var written = 0L
            val out = object : ForwardingSink(blackholeSink()) {
                override fun write(source: Buffer, byteCount: Long) {
                    written += byteCount
                    super.write(source, byteCount)
                    stop.passed(byteCount)
                }
            }.buffer()
            assertFailsWith<CancellationException>(table.name) { table.export(lib.stores(), ExportRun(), TableWriter(out, NO_LIMIT, caller)) }
            assertTrue(written < whole / 2, "${table.name} wrote $written of $whole bytes after its caller was gone")
        }
    }

    @Test fun aLongTableIsRestoredAChunkAtATime() = runTest {
        val src = testGraph().also { it.seedLongTables(8 * BACKUP_CHUNK_ROWS) }
        for (table in BackupTables.all.filter { it.name in long }) {
            val text = Buffer().also { table.export(src.stores(), ExportRun(), TableWriter(it, NO_LIMIT, EmptyCoroutineContext)) }.readByteString()
            val lib = testGraph()
            val run = RestoreRun(1, emptySet())
            fun reader(source: Source) = TableReader(source.buffer(), NO_LIMIT, EmptyCoroutineContext)
            for (reading in table.readings.dropLast(1)) reading.restore(lib.stores(), reader(Buffer().write(text)), false, run)
            val stop = After(text.size / 2L) { throw IOException("the file ends here") }
            val half = object : ForwardingSource(Buffer().write(text)) {
                override fun read(sink: Buffer, byteCount: Long): Long = super.read(sink, byteCount).also { stop.passed(it) }
            }
            assertFailsWith<IOException>(table.name) { table.readings.last().restore(lib.stores(), reader(half), false, run) }
            assertTrue(lib.rowsOf(table.name) >= BACKUP_CHUNK_ROWS, "${table.name} had no row written when half of it was read")
        }
    }

    @Test fun ofTwoRowsOfAFileWithOneKeyTheNewerIsRestored() = runTest {
        fun row(title: String, at: Int) = """{"source":"rss","itemId":"twice","type":"VIDEO","title":"$title","url":"u","lastWatchedAtMillis":$at}"""
        for (between in listOf("", "${historyRows(BACKUP_CHUNK_ROWS)},")) {
            for (rows in listOf("${row("old", 1)},$between${row("new", 2)}", "${row("new", 2)},$between${row("old", 1)}")) {
                for (mode in RestoreMode.entries) {
                    val lib = testGraph()
                    lib.backup.restore(file(""""history":[$rows]"""), mode)
                    assertEquals("new", lib.watched().getValue("twice").title)
                }
            }
        }
    }

    @Test fun aRestoreThatFailsHalfWayLeavesEveryTableAsItWas() = runTest {
        val file = testGraph().also { it.seedEveryTable("a") }.backup.export()
        untouchedBy { lib ->
            // why: settings are among the last tables, so every section before them has been written by then
            lib.db.useWriterConnection { it.execSQL("CREATE TRIGGER refuse BEFORE INSERT ON settings WHEN NEW.`key` = 's.a' BEGIN SELECT RAISE(ABORT, 'refused'); END") }
            for (mode in RestoreMode.entries) assertFails { lib.backup.restore(file, mode) }
        }
    }

    @Test fun aRestoreOntoAFullDiskLeavesEveryTableAsItWas() = runTest {
        val src = testGraph()
        src.db.history().insertAll((0 until 5_000).map { entry("h$it", 1, "a title that takes some room on the disk of this device") })
        val file = src.backup.export()
        untouchedBy { lib ->
            // why: the most pages SQLite may use are what it already has and a few more, which fails as a full disk does (SQLITE_FULL)
            lib.db.useWriterConnection { c ->
                val pages = c.usePrepared("PRAGMA page_count") { st ->
                    st.step()
                    st.getLong(0)
                }
                c.usePrepared("PRAGMA max_page_count = ${pages + 20}") { it.step() }
            }
            for (mode in RestoreMode.entries) assertFails { lib.backup.restore(file, mode) }
        }
    }

    @Test fun aRestoreCancelledHalfWayLeavesEveryTableAsItWas() = runBlocking<Unit> {
        val sealing = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val vault = object : SecretVault {
            override val store = SecretBackend.SYSTEM_KEYRING

            override suspend fun seal(plain: ByteArray, aad: ByteArray): ByteArray {
                sealing.complete(Unit)
                cancelled.await()
                return plain
            }

            override suspend fun open(sealed: ByteArray, aad: ByteArray): ByteArray = sealed
        }
        val src = testGraph().also { it.seedEveryTable("a") }
        src.db.settings().put(Setting("device.net.proxy", "SOCKS:127.0.0.1:9050"))
        src.db.settings().put(Setting("device.net.proxy.password", "p"))
        val file = (src.backup as RoomBackupRepository).export(all, PASSWORD, fast)
        val lib = TestGraph(testDatabase(), secretVault = vault)
        lib.db.settings().put(Setting("device.net.proxy", "SOCKS:127.0.0.1:9050"))
        lib.db.history().upsert(entry("local", 1))
        val before = lib.db.settings().list()
        val preview = lib.backup.previewRestore(file, PASSWORD)
        // why: the secrets are the last table, so every other one has been written when the store is asked
        val restore = launch(start = CoroutineStart.UNDISPATCHED) { lib.backup.restore(preview, mode = RestoreMode.REPLACE) }
        withTimeout(10_000) { sealing.await() }
        restore.cancel()
        cancelled.complete(Unit)
        withTimeout(10_000) { restore.join() }
        assertEquals(setOf("local"), lib.watched().keys)
        assertEquals(before, lib.db.settings().list())
        assertEquals(emptyList(), lib.db.subscriptions().list())
        lib.stop()
    }

    // why: Room does not pass a cancellation on to the work of a transaction, so the rows themselves have to end with their caller
    @Test fun rowsStopAtTheNextChunkWhenTheCallerIsCancelled() = runTest {
        val caller = Job()
        var chunks = 0
        val numbers = Buffer().writeUtf8((0 until 5 * BACKUP_CHUNK_ROWS).joinToString(",", "[", "]"))
        assertFailsWith<CancellationException> {
            TableReader(numbers, NO_LIMIT, caller).rows(Int.serializer()).collect {
                chunks++
                caller.cancel()
            }
        }
        assertEquals(1, chunks)
        assertFailsWith<CancellationException> { TableWriter(Buffer(), NO_LIMIT, caller).rows(Int.serializer(), flowOf(listOf(1))) }
    }
}
