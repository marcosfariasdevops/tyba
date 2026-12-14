package io.gitlab.marcosfariasdev.tyba.sharedui

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.decodeQr
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.decodeQrImage
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QrImageTest {
    private val text = "[Interface]\nPrivateKey = abc\nAddress = 10.0.0.2/32\n\n[Peer]\nEndpoint = one.example:51820\n"
    private val scale = 4
    private val quiet = 4

    private fun matrix(): BitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))

    private fun side(m: BitMatrix) = (m.width + 2 * quiet) * scale

    private fun pixels(m: BitMatrix): IntArray {
        val side = side(m)
        return IntArray(side * side) { i ->
            val x = i % side / scale - quiet
            val y = i / side / scale - quiet
            if (x in 0 until m.width && y in 0 until m.height && m[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
    }

    @Test
    fun theTextComesBackFromThePixels() {
        val m = matrix()
        assertEquals(text, decodeQr(side(m), side(m), pixels(m)))
    }

    @Test
    fun aBlankImageHasNoCode() {
        assertNull(decodeQr(50, 50, IntArray(2500) { 0xFFFFFFFF.toInt() }))
    }

    @Test
    fun aPngFileIsDecoded() {
        val m = matrix()
        val side = side(m)
        val image = BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, side, side, pixels(m), 0, side) }
        val png = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
        assertEquals(text, decodeQrImage(png))
    }

    @Test
    fun bytesThatAreNoImageHaveNoCode() {
        assertNull(decodeQrImage(byteArrayOf(1, 2, 3)))
    }
}
