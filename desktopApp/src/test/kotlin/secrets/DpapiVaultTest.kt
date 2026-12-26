package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import com.sun.jna.Memory
import com.sun.jna.Pointer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Stands for one Windows user: a blob opens only under the same user and the same entropy, as DPAPI does. */
private class InMemoryDpapi(private val user: String = "alice") : Dpapi {
    val entropies = mutableListOf<List<Byte>>()
    var failProtect = false
    var failUnprotect = false
    var protectCalls = 0
    var unprotectCalls = 0

    override fun protect(plain: ByteArray, entropy: ByteArray): ByteArray {
        protectCalls++
        if (failProtect) throw SecretVaultException("CryptProtectData failed")
        entropies += entropy.toList()
        return user.encodeToByteArray() + 0 + entropy + 0 + plain.map { (it.toInt() xor 0x5a).toByte() }
    }

    override fun unprotect(blob: ByteArray, entropy: ByteArray): ByteArray? {
        unprotectCalls++
        entropies += entropy.toList()
        if (failUnprotect) throw SecretVaultException("CryptUnprotectData failed")
        val head = user.encodeToByteArray() + 0 + entropy + 0
        if (blob.size < head.size || !blob.copyOf(head.size).contentEquals(head)) return null
        return blob.copyOfRange(head.size, blob.size).map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }
}

private class RefusingCrypt32(private val output: ByteArray = ByteArray(0)) : Crypt32 {
    override fun CryptProtectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean {
        if (output.isNotEmpty()) {
            dataOut.cbData = output.size
            dataOut.pbData = Memory(output.size.toLong()).also { it.write(0, output, 0, output.size) }
        }
        return false
    }

    override fun CryptUnprotectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean = false
}

private class UnsealingCrypt32(private val plaintext: ByteArray) : Crypt32 {
    override fun CryptProtectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean = false

    override fun CryptUnprotectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean {
        dataOut.cbData = plaintext.size
        dataOut.pbData = Memory(plaintext.size.toLong()).also { it.write(0, plaintext, 0, plaintext.size) }
        return true
    }
}

private class ProtectingCrypt32(private val blob: ByteArray) : Crypt32 {
    var input: DataBlob? = null

    override fun CryptProtectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean {
        input = dataIn
        dataOut.cbData = blob.size
        dataOut.pbData = Memory(blob.size.toLong()).also { it.write(0, blob, 0, blob.size) }
        return true
    }

    override fun CryptUnprotectData(dataIn: DataBlob, description: Pointer?, entropy: DataBlob, reserved: Pointer?, prompt: Pointer?, flags: Int, dataOut: DataBlob): Boolean = false
}

private class RecordingKernel32 : Kernel32 {
    val freed = mutableListOf<Pointer?>()

    override fun LocalFree(memory: Pointer?): Pointer? {
        freed += memory
        return null
    }
}

private fun counting(): (Int) -> ByteArray {
    var n = 0
    return { size -> ByteArray(size) { (++n).toByte() } }
}

class DpapiVaultTest {
    private val aad = "device.sync.identity".encodeToByteArray()
    private val plain = "secret".encodeToByteArray()
    private fun dir(): File = Files.createTempDirectory("tyba-dpapi").toFile().also { it.deleteOnExit() }

    @Test fun reportsWindowsDataProtection() {
        assertEquals(SecretBackend.WINDOWS_DATA_PROTECTION, dpapiVault(dir(), InMemoryDpapi()).store)
    }

    @Test fun firstUseWritesAProtectedBlobNextToTheDatabaseAndNeverTheKey() = runTest {
        val dir = dir()
        val dpapi = InMemoryDpapi()
        val random = counting()
        val vault = dpapiVault(dir, dpapi, random, io = UnconfinedTestDispatcher(testScheduler))
        val sealed = vault.seal(plain, aad)
        val blob = File(dir, DPAPI_KEY_FILE).readBytes()
        val key = ByteArray(32) { (it + 1).toByte() }
        assertFalse(String(blob, Charsets.ISO_8859_1).contains(String(key, Charsets.ISO_8859_1)))
        assertContentEquals(plain, vault.open(sealed, aad))
        assertEquals(listOf(DPAPI_ENTROPY.toList()), dpapi.entropies.distinct())
        assertTrue(DPAPI_ENTROPY.isNotEmpty())
        assertEquals(listOf(DPAPI_KEY_FILE), dir.list().orEmpty().toList())
    }

    @Test fun aNewVaultOnTheSameBlobOpensWhatTheOldSealed() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).open(sealed, aad))
    }

    @Test fun aBlobCopiedToAnotherUserIsKeyLostAndTheNextSealMakesANewKey() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, InMemoryDpapi("alice"), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        val bob = dpapiVault(dir, InMemoryDpapi("bob"), random = { size -> ByteArray(size) { 7 } }, io = UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { bob.open(sealed, aad) }
        val fresh = bob.seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, InMemoryDpapi("bob"), random = { size -> ByteArray(size) { 8 } }, io = UnconfinedTestDispatcher(testScheduler)).open(fresh, aad))
        // why: the old blob is set aside, not deleted, so its user opens what it sealed again (ADR 0023)
        assertContentEquals(plain, dpapiVault(dir, InMemoryDpapi("alice"), random = { size -> ByteArray(size) { 9 } }, io = UnconfinedTestDispatcher(testScheduler)).open(sealed, aad))
    }

    @Test fun aBlobThatDoesNotOpenIsMovedAsideNotDeleted() = runTest {
        val dir = dir()
        val old = dpapiVault(dir, InMemoryDpapi("alice"), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad).let { File(dir, DPAPI_KEY_FILE).readBytes() }
        dpapiVault(dir, InMemoryDpapi("bob"), { size -> ByteArray(size) { 7 } }, { 1234L }, io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        assertContentEquals(old, File(dir, "$DPAPI_KEY_FILE.lost-1234").readBytes())
    }

    @Test fun onlyTheLastThreeSetAsideBlobsAreKept() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(0))
        for (n in 1..5) {
            File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(n.toByte()))
            dpapiVault(dir, InMemoryDpapi(), counting(), { n * 10L }, io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        }
        assertEquals(listOf("$DPAPI_KEY_FILE.lost-30", "$DPAPI_KEY_FILE.lost-40", "$DPAPI_KEY_FILE.lost-50"), dir.list().orEmpty().filter { it.contains(".lost-") }.sorted())
    }

    @Test fun aSetAsideBlobOpensAgainWhenItsStoreComesBackAfterAKeyLost() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, InMemoryDpapi("alice"), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        // another DPAPI identity (the data copied to another user): alice's blob does not open and a new key is made
        val transient = InMemoryDpapi("alice-unloaded")
        dpapiVault(dir, transient, random = { size -> ByteArray(size) { 7 } }, io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        assertContentEquals(plain, dpapiVault(dir, InMemoryDpapi("alice"), random = { size -> ByteArray(size) { 9 } }, io = UnconfinedTestDispatcher(testScheduler)).open(sealed, aad))
    }

    @Test fun aFailedStoreStaysFailedForTheRun() = runTest {
        val dir = dir()
        val dpapi = InMemoryDpapi().apply { failProtect = true }
        val vault = dpapiVault(dir, dpapi, counting(), io = UnconfinedTestDispatcher(testScheduler))
        repeat(3) { assertFailsWith<SecretVaultException> { vault.seal(plain, aad) } }
        assertEquals(1, dpapi.protectCalls)
    }

    @Test fun aCorruptBlobIsKeyLost() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(1, 2, 3))
        val vault = dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler))
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun aKeyOfTheWrongSizeIsKeyLost() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(InMemoryDpapi().protect(ByteArray(5), DPAPI_ENTROPY))
        val vault = dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler))
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun aFailedProtectIsNoStoreAndWritesNothing() = runTest {
        val dir = dir()
        val dpapi = InMemoryDpapi().apply { failProtect = true }
        assertFailsWith<SecretVaultException> { dpapiVault(dir, dpapi, counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad) }
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    @Test fun aBlobThatCannotBeReadIsNoStoreAndIsNotOverwritten() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).mkdir()
        assertFailsWith<SecretVaultException> { dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad) }
        assertTrue(File(dir, DPAPI_KEY_FILE).isDirectory)
    }

    @Test fun theKeyIsUnprotectedOncePerVault() = runTest {
        val dir = dir()
        dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        val dpapi = InMemoryDpapi()
        val vault = dpapiVault(dir, dpapi, counting(), io = UnconfinedTestDispatcher(testScheduler))
        repeat(3) { vault.seal(plain, aad) }
        assertEquals(1, dpapi.entropies.size)
    }

    @Test fun theDefaultDpapiCannotRunHereSoItIsNoStore() = runTest {
        val dir = dir()
        val e = assertFailsWith<SecretVaultException> { dpapiVault(dir, io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("DPAPI is not available"))
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    @Test fun theDefaultDpapiCannotOpenAnExistingBlobSoItIsNoStore() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(1, 2, 3))
        val e = assertFailsWith<SecretVaultException> { dpapiVault(dir, io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("DPAPI is not available"))
    }

    private fun unprotectFailingWith(error: Int): Dpapi = WindowsDpapi(loadCrypt32 = { RefusingCrypt32() }, loadKernel32 = { RecordingKernel32() }, lastError = { error })

    @Test fun aRefusalThatMeansTheBlobNeverOpensIsKeyLost() {
        // ERROR_INVALID_DATA, ERROR_INVALID_PARAMETER and NTE_BAD_KEY_STATE
        for (error in listOf(13, 87, 0x8009000B.toInt())) assertNull(unprotectFailingWith(error).unprotect(byteArrayOf(1), DPAPI_ENTROPY), "error $error")
    }

    @Test fun anyOtherUnprotectFailureIsNoStoreAndLeavesTheKeyInPlace() = runTest {
        val dir = dir()
        val sealed = dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        val blob = File(dir, DPAPI_KEY_FILE).readBytes()
        // ERROR_FILE_NOT_FOUND (the user's profile is not loaded), ERROR_NOT_ENOUGH_MEMORY, RPC_S_SERVER_UNAVAILABLE and no code at all
        for (error in listOf(2, 8, 1722, 0)) {
            val e = assertFailsWith<SecretVaultException> { dpapiVault(dir, unprotectFailingWith(error), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad) }
            assertEquals(SecretFailure.STORE_FAILED, e.reason)
            assertTrue(e.message.orEmpty().contains("error $error"))
        }
        assertEquals(listOf(DPAPI_KEY_FILE), dir.list().orEmpty().toList())
        assertContentEquals(blob, File(dir, DPAPI_KEY_FILE).readBytes())
        assertContentEquals(plain, dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).open(sealed, aad))
    }

    @Test fun aDataBlobCarriesItsBytesAndSize() {
        val empty = DataBlob()
        assertEquals(0, empty.cbData)
        assertNull(empty.pbData)
        assertContentEquals(ByteArray(0), empty.bytes())

        val bytes = byteArrayOf(1, 2, 3, 4)
        val blob = DataBlob(bytes)
        assertEquals(4, blob.cbData)
        assertContentEquals(bytes, blob.bytes())
        assertContentEquals(ByteArray(0), DataBlob(ByteArray(0)).bytes())
    }

    @Test fun aDataDirThatCannotBeCreatedIsNoStore() = runTest {
        val dataDir = File(dir(), "not-a-directory").apply { writeBytes(ByteArray(0)) }
        val e = assertFailsWith<SecretVaultException> { dpapiVault(dataDir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad) }
        assertTrue(e.message.orEmpty().contains("cannot write the vault key"))
    }

    @Test fun aKeyThatCannotBeMovedAsideIsNoStore() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(1, 2, 3))
        val random: (Int) -> ByteArray = { size ->
            File(dir, "$DPAPI_KEY_FILE.lost-1234").mkdirs()
            ByteArray(size) { 7 }
        }
        val e = assertFailsWith<SecretVaultException> {
            dpapiVault(dir, InMemoryDpapi(), random, { 1234L }, io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        }
        assertTrue(e.message.orEmpty().contains("set the old vault key aside"))
    }

    @Test fun aStoreThatThrowsWhileUnprotectingStaysFailedForTheRun() = runTest {
        val dir = dir()
        File(dir, DPAPI_KEY_FILE).writeBytes(byteArrayOf(1, 2, 3))
        val dpapi = InMemoryDpapi().apply { failUnprotect = true }
        val vault = dpapiVault(dir, dpapi, counting(), io = UnconfinedTestDispatcher(testScheduler))
        repeat(3) { assertFailsWith<SecretVaultException> { vault.seal(plain, aad) } }
        assertEquals(1, dpapi.unprotectCalls)
    }

    @Test fun aMissingDataDirIsCreated() = runTest {
        val dir = File(dir(), "nested")
        val vault = dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler))
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
        assertTrue(File(dir, DPAPI_KEY_FILE).isFile)
    }

    @Test fun aSetAsideFileWithoutANumericTimestampDoesNotBreakTheKey() = runTest {
        val dir = dir()
        File(dir, "$DPAPI_KEY_FILE.lost-old").writeBytes(byteArrayOf(1))
        val vault = dpapiVault(dir, InMemoryDpapi(), counting(), io = UnconfinedTestDispatcher(testScheduler))
        assertContentEquals(plain, vault.open(vault.seal(plain, aad), aad))
    }

    @Test fun aProtectThatReturnsFalseIsNoStoreAndNamesTheErrorCode() = runTest {
        val dir = dir()
        val kernel32 = RecordingKernel32()
        val port: Dpapi = WindowsDpapi(
            loadCrypt32 = { RefusingCrypt32(byteArrayOf(1, 2, 3)) },
            loadKernel32 = { kernel32 },
            lastError = { 42 },
        )
        val e = assertFailsWith<SecretVaultException> {
            dpapiVault(dir, port, counting(), io = UnconfinedTestDispatcher(testScheduler)).seal(plain, aad)
        }
        assertTrue(e.message.orEmpty().contains("error 42"))
        assertEquals(emptyList(), dir.list().orEmpty().toList())
        assertEquals(1, kernel32.freed.size)
    }

    @Test fun aProtectThatSucceedsIgnoresAStaleLastErrorFreesOnceAndWipesItsInput() {
        val kernel32 = RecordingKernel32()
        val crypt32 = ProtectingCrypt32(byteArrayOf(4, 5, 6))
        // why: Win32 leaves GetLastError undefined on success, so a non-zero value must not turn a success into a failure
        val port: Dpapi = WindowsDpapi(loadCrypt32 = { crypt32 }, loadKernel32 = { kernel32 }, lastError = { 87 })
        assertContentEquals(byteArrayOf(4, 5, 6), port.protect(byteArrayOf(1, 2, 3), DPAPI_ENTROPY))
        assertEquals(1, kernel32.freed.size)
        val input = assertNotNull(assertNotNull(crypt32.input).pbData)
        assertContentEquals(byteArrayOf(0, 0, 0), input.getByteArray(0, 3))
    }

    @Test fun unprotectZeroesThePlaintextBeforeFreeingTheOutput() {
        val kernel32 = RecordingKernel32()
        val port: Dpapi = WindowsDpapi(
            loadCrypt32 = { UnsealingCrypt32(byteArrayOf(7, 8, 9)) },
            loadKernel32 = { kernel32 },
            lastError = { 0 },
        )
        assertContentEquals(byteArrayOf(7, 8, 9), port.unprotect(byteArrayOf(1), DPAPI_ENTROPY))
        assertContentEquals(byteArrayOf(0, 0, 0), assertNotNull(kernel32.freed.single()).getByteArray(0, 3))
    }

    @Test fun keyWorkRunsOnTheInjectedDispatcher() = runTest {
        val io = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val vault = dpapiVault(dir(), InMemoryDpapi(), counting(), io = io)
        vault.seal(plain, aad)
        assertTrue(io.dispatches > 0)
    }

    @Test fun twoConcurrentFirstCallsMakeOneKey() = runTest {
        val io = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val dir = dir()
        val dpapi = InMemoryDpapi()
        val vault = dpapiVault(dir, dpapi, counting(), io = io)
        val sealed = listOf(
            async { vault.seal(plain, aad) },
            async { vault.seal("other".encodeToByteArray(), aad) },
        ).awaitAll()
        assertEquals(1, dpapi.protectCalls)
        assertContentEquals(plain, vault.open(sealed.first(), aad))
        assertTrue(File(dir, DPAPI_KEY_FILE).isFile)
    }
}
