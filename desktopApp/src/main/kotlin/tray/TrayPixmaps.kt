package io.gitlab.marcosfariasdev.tyba.desktop.tray

import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.annotations.Position
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength

/** The sizes the tray item offers; the panel picks the closest one, so it never scales a bitmap up. */
internal val TRAY_ICON_SIZES = listOf(16, 22, 24, 32, 48, 64)

/** One StatusNotifierItem icon (D-Bus `(iiay)`): [data] is ARGB32 in network byte order with straight alpha. */
class IconPixmap(@field:Position(0) @JvmField val width: Int, @field:Position(1) @JvmField val height: Int, @field:Position(2) @JvmField val data: ByteArray) : Struct()

/** [svg] rendered at each of [sizes], ready for the item's IconPixmap. */
internal fun trayPixmaps(svg: ByteArray, sizes: List<Int> = TRAY_ICON_SIZES): List<IconPixmap> = sizes.map { IconPixmap(it, it, argbNetworkOrder(renderStraightRgba(svg, it))) }

/** [svg] drawn into a [size] square, as RGBA bytes with straight (not premultiplied) alpha. */
internal fun renderStraightRgba(svg: ByteArray, size: Int): ByteArray {
    val dom = SVGDOM(Data.makeFromBytes(svg))
    dom.root?.apply {
        width = SVGLength(size.toFloat())
        height = SVGLength(size.toFloat())
    }
    dom.setContainerSize(size.toFloat(), size.toFloat())
    val surface = Surface.makeRasterN32Premul(size, size)
    dom.render(surface.canvas)
    // why: Skia draws premultiplied; reading into an UNPREMUL bitmap divides the alpha back out, which is what the SNI spec expects
    val bitmap = Bitmap().apply { allocPixels(ImageInfo(size, size, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)) }
    check(surface.makeImageSnapshot().readPixels(bitmap, 0, 0)) { "could not read the tray icon pixels" }
    return checkNotNull(bitmap.readPixels()) { "tray icon bitmap is empty" }
}

/** RGBA bytes reordered to ARGB, most significant byte first (D-Bus network order), alpha untouched. */
internal fun argbNetworkOrder(rgba: ByteArray): ByteArray {
    require(rgba.size % 4 == 0) { "not whole pixels: ${rgba.size} bytes" }
    val out = ByteArray(rgba.size)
    for (i in rgba.indices step 4) {
        out[i] = rgba[i + 3]
        out[i + 1] = rgba[i]
        out[i + 2] = rgba[i + 1]
        out[i + 3] = rgba[i + 2]
    }
    return out
}
