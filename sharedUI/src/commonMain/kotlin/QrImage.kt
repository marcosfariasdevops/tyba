package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.graphics.ImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.ChecksumException
import com.google.zxing.DecodeHintType
import com.google.zxing.FormatException
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The text of the QR code in an image of [width] by [height] ARGB [argb] pixels, or null when there is none to read (#224). */
internal fun decodeQr(width: Int, height: Int, argb: IntArray): String? {
    val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, argb)))
    val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
    return try {
        QRCodeReader().decode(bitmap, hints).text
    } catch (_: NotFoundException) {
        null
    } catch (_: ChecksumException) {
        null
    } catch (_: FormatException) {
        null
    }
}

/** The text of the QR code in an image file's [bytes] (PNG, JPEG or WebP), or null when the bytes are no image or hold no code. */
internal fun decodeQrImage(bytes: ByteArray): String? {
    val image: ImageBitmap = try {
        bytes.decodeToImageBitmap()
    } catch (_: Exception) {
        return null
    }
    val pixels = IntArray(image.width * image.height)
    image.readPixels(pixels)
    return decodeQr(image.width, image.height, pixels)
}
