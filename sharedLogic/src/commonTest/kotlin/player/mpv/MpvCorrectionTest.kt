package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MpvCorrectionTest {
    private val matrix = floatArrayOf(1f, 0f, 0f, 0.7f, 1.25f, -0.5f, 0f, 0f, 1f)
    private val folder = tempDirectory("mpv correction")
    private val mpv = FakeMpv()

    private fun TestScope.correction(folder: Path = this@MpvCorrectionTest.folder) = MpvCorrection(mpv, folder, StandardTestDispatcher(testScheduler))

    @Test fun `mpv gets the shader of the matrix from a file in place of the last one`() = runTest {
        correction().use(matrix)

        val shader = systemFileSystem().list(folder).single()
        assertEquals(correctionShader(matrix), systemFileSystem().read(shader) { readUtf8() })
        assertEquals(listOf("""change-list glsl-shaders set "$shader""""), mpv.commands)
    }

    // why: mpv reads a shader's file once and then goes by its name
    @Test fun `another matrix has another file and the same one the same`() = runTest {
        val correction = correction()
        correction.use(matrix)
        correction.use(matrix.copyOf().also { it[4] = 1.5f })
        correction.use(matrix.copyOf())

        assertNotEquals(mpv.commands[0], mpv.commands[1])
        assertEquals(mpv.commands[0], mpv.commands[2])
    }

    @Test fun `no matrix takes the shader away`() = runTest {
        correction().use(null)

        assertEquals(listOf("""change-list glsl-shaders clr """""), mpv.commands)
    }

    @Test fun `without room for the file the video plays uncorrected`() = runTest {
        val file = folder / "file"
        systemFileSystem().write(file) {}

        correction(file).use(matrix)

        assertEquals(listOf("""change-list glsl-shaders clr """""), mpv.commands)
    }
}
