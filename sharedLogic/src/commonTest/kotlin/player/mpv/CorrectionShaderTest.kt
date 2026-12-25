package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CorrectionShaderTest {
    private val matrix = floatArrayOf(1f, 0f, 0f, 0.7f, 1.25f, -0.5f, 0.00001f, -0f, 1f)

    @Test fun `each colour of the picture is one row of the matrix over linear light`() {
        val rows = Regex("""dot\(vec3\(([^)]*)\), light\)""").findAll(correctionShader(matrix)).map { row -> row.groupValues[1].split(", ").map(String::toFloat) }.toList()

        assertEquals(matrix.toList().chunked(3), rows)
    }

    @Test fun `mpv runs it on the finished picture with the filter that images get`() {
        val shader = correctionShader(matrix)

        assertTrue(shader.startsWith("//!HOOK OUTPUT\n//!BIND HOOKED\n"))
        assertTrue(SRGB_CHAIN in shader)
        assertTrue("vec4 hook()" in shader)
    }

    // why: mpv reads a shader's file once and then goes by its name
    @Test fun `another matrix has another file name`() {
        assertEquals(correctionName(matrix), correctionName(matrix.copyOf()))
        assertNotEquals(correctionName(matrix), correctionName(matrix.copyOf().also { it[4] = 1.5f }))
    }

    @Test fun `mpv takes the file in place of the last one or none`() {
        assertEquals("""change-list glsl-shaders set "/a b/c.glsl"""", correctionCommand("/a b/c.glsl"))
        assertEquals("""change-list glsl-shaders clr """"", correctionCommand(null))
    }
}
