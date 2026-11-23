package io.gitlab.marcosfariasdev.tyba.desktop.tray

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrayPixmapsTest {
    private val svg = checkNotNull(javaClass.getResourceAsStream("/tyba.svg")).readBytes()

    @Test fun reordersRgbaToArgbMostSignificantFirst() {
        val rgba = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte())
        assertContentEquals(byteArrayOf(0x44, 0x11, 0x22, 0x33, 0x88.toByte(), 0x55, 0x66, 0x77), argbNetworkOrder(rgba))
    }

    @Test fun offersEverySizeAsWholeSquares() {
        val pixmaps = trayPixmaps(svg)
        assertEquals(listOf(16, 22, 24, 32, 48, 64), pixmaps.map { it.width })
        pixmaps.forEach {
            assertEquals(it.width, it.height)
            assertEquals(it.width * it.height * 4, it.data.size)
        }
    }

    @Test fun roundedCornersAreClearAndTheMiddleOpaque() {
        val p = trayPixmaps(svg, listOf(32)).single()
        assertEquals(0, alpha(p, 0, 0))
        assertEquals(255, alpha(p, 16, 4))
    }

    @Test fun edgePixelsKeepTheIconColourNotWhiteOrDarkened() {
        // why: the fringe was edge pixels gone white (lost alpha) or dark (premultiplied); straight alpha keeps the violet at any opacity
        for (size in TRAY_ICON_SIZES) {
            val p = trayPixmaps(svg, listOf(size)).single()
            var edges = 0
            for (i in 0 until size * size) {
                val a = p.data[i * 4].toInt() and 0xff
                // why: below 16 of 255 the colour is too quantised to judge, and that faint a pixel is invisible anyway
                if (a < 16 || a == 255) continue
                edges++
                val r = p.data[i * 4 + 1].toInt() and 0xff
                val b = p.data[i * 4 + 3].toInt() and 0xff
                assertTrue(b >= 0xC0, "size $size pixel $i: blue $b at alpha $a is darkened")
                assertTrue(r < 0xB0, "size $size pixel $i: red $r at alpha $a is whitish")
            }
            assertTrue(edges > 0, "size $size has no antialiased edge")
        }
    }

    private fun alpha(p: IconPixmap, x: Int, y: Int) = p.data[(y * p.width + x) * 4].toInt() and 0xff
}
