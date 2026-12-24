package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.resolveLiteral
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnnouncedTest {
    private val lan = LocalNet(resolveLiteral("192.168.1.2"), 24, vpn = false)

    private fun announced(id: String?, vararg hosts: String, name: String? = "Desk", port: Int = 47110) =
        Announced(listOfNotNull(id?.let { "id" to it }, name?.let { "name" to it }).toMap(), "tyba-$id", port, hosts.map(::resolveLiteral))

    @Test fun aRecordReadsBackAsItWasWritten() {
        val entries = mapOf("id" to "ab12", "name" to "Área de trabalho = 1", "empty" to "")
        assertEquals(entries, readTxtRecord(txtRecord(entries)))
        assertContentEquals(byteArrayOf(4) + "id=a".encodeToByteArray(), txtRecord(mapOf("id" to "a")))
    }

    @Test fun aNameTooLongForARecordLosesItsEnd() {
        val name = "é".repeat(200)
        val read = readTxtRecord(txtRecord(mapOf("id" to "a", "name" to name)))
        assertEquals("a", read["id"])
        assertTrue(name.startsWith(read.getValue("name")) && read.getValue("name").length == 125, read["name"])
    }

    @Test fun aBrokenRecordGivesWhatCameBeforeTheBreak() {
        assertEquals(mapOf("id" to "a"), readTxtRecord(txtRecord(mapOf("id" to "a")) + byteArrayOf(90, 1)))
        assertEquals(emptyMap(), readTxtRecord(ByteArray(1)))
        assertEquals(mapOf("id" to "a"), readTxtRecord(byteArrayOf(4) + "flag".encodeToByteArray() + txtRecord(mapOf("id" to "a")) + txtRecord(mapOf("id" to "b"))))
    }

    @Test fun aDeviceOnTwoInterfacesIsOneWithAllItsAddresses() {
        val found = foundOf(listOf(announced("a", "10.8.0.4"), announced("a", "192.168.1.7", "10.8.0.4")), "me", listOf(lan))
        assertEquals(listOf(Found("a", "Desk", listOf("192.168.1.7", "10.8.0.4"), 47110)), found)
    }

    @Test fun thisDeviceAndWhatHasNoIdOrNoAddressToDialAreLeftOut() {
        val all = listOf(announced("me", "192.168.1.9"), announced(null, "192.168.1.9"), announced("a"), announced("b", "fe80::1"), announced("c", "192.168.1.2"))
        assertEquals(emptyList(), foundOf(all, "me", listOf(lan)))
    }

    @Test fun aDeviceWithNoNameTakesItsServices() {
        assertEquals("tyba-a", foundOf(listOf(announced("a", "192.168.1.7", name = null)), "me", listOf(lan)).single().name)
    }
}
