package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SRGB_CHAIN
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
