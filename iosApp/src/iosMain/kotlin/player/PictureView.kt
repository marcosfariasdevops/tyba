@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCClass
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectZero
import platform.EAGL.kEAGLColorFormatRGBA8
import platform.EAGL.kEAGLDrawablePropertyColorFormat
import platform.EAGL.kEAGLDrawablePropertyRetainedBacking
import platform.QuartzCore.CAEAGLLayer
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.UIKit.UIViewMeta

/** A view whose layer OpenGL ES draws into; [onSize] gets the layer after every layout, or null when the view left its window. */
internal class PictureView(private val onSize: (CAEAGLLayer?) -> Unit) : UIView(CGRectZero.readValue()) {
    init {
        val drawable = layer as CAEAGLLayer
        drawable.opaque = true
        drawable.drawableProperties = mapOf(kEAGLDrawablePropertyRetainedBacking to false, kEAGLDrawablePropertyColorFormat to kEAGLColorFormatRGBA8)
        backgroundColor = UIColor.blackColor
        userInteractionEnabled = false
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        fit()
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        fit()
    }

    fun fit() {
        val window = window
        val empty = bounds.useContents { size.width < 1.0 || size.height < 1.0 }
        if (window == null || empty) return onSize(null)
        val scale = window.screen.nativeScale
        // why: setting it can ask for another layout, which would come back here
        if (contentScaleFactor != scale) contentScaleFactor = scale
        onSize(layer as CAEAGLLayer)
    }

    companion object : UIViewMeta() {
        override fun layerClass(): ObjCClass = CAEAGLLayer
    }
}

/** One place in the UI that shows the picture. */
internal class PictureFrame : UIView(CGRectZero.readValue()) {
    init {
        backgroundColor = UIColor.blackColor
        userInteractionEnabled = false
        clipsToBounds = true
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        subviews.forEach { (it as UIView).setFrame(bounds) }
    }
}

/** The places that show the player: the picture is on the newest one, since the full player and the mini player overlap while one opens. */
internal class PictureFrames(private val picture: () -> UIView?) {
    private val frames = mutableListOf<PictureFrame>()

    fun open(): PictureFrame = PictureFrame().also {
        frames += it
        place()
    }

    fun leave(frame: PictureFrame) {
        frames -= frame
        place()
    }

    /** Puts the picture on the newest frame. */
    fun place() {
        val picture = picture() ?: return
        val frame = frames.lastOrNull()
        if (frame == null) {
            picture.removeFromSuperview()
        } else if (picture.superview != frame) {
            frame.addSubview(picture)
            frame.setNeedsLayout()
        }
    }
}
