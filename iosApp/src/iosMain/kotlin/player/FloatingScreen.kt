@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import cnames.structs.mpv_handle
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_API_TYPE_SW
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_SW_FORMAT
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_SW_POINTER
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_SW_SIZE
import com.guyuuan.kmp.mpv.mpv.MPV_RENDER_PARAM_SW_STRIDE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.ObjCClass
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readValue
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.value
import platform.AVFoundation.AVQueuedSampleBufferRenderingStatusFailed
import platform.AVFoundation.AVSampleBufferDisplayLayer
import platform.AVFoundation.sampleBufferRenderer
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreGraphics.CGRectZero
import platform.CoreMedia.CMClockGetHostTimeClock
import platform.CoreMedia.CMSampleBufferCreateReadyWithImageBuffer
import platform.CoreMedia.CMSampleBufferGetSampleAttachmentsArray
import platform.CoreMedia.CMSampleBufferRef
import platform.CoreMedia.CMSampleBufferRefVar
import platform.CoreMedia.CMSampleTimingInfo
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimebaseCreateWithSourceClock
import platform.CoreMedia.CMTimebaseGetTime
import platform.CoreMedia.CMTimebaseRef
import platform.CoreMedia.CMTimebaseRefVar
import platform.CoreMedia.CMTimebaseSetRate
import platform.CoreMedia.CMTimebaseSetTime
import platform.CoreMedia.CMVideoFormatDescriptionCreateForImageBuffer
import platform.CoreMedia.CMVideoFormatDescriptionRefVar
import platform.CoreMedia.kCMSampleAttachmentKey_DisplayImmediately
import platform.CoreMedia.kCMTimeInvalid
import platform.CoreVideo.CVBufferSetAttachment
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferPoolCreate
import platform.CoreVideo.CVPixelBufferPoolCreatePixelBuffer
import platform.CoreVideo.CVPixelBufferPoolRef
import platform.CoreVideo.CVPixelBufferPoolRefVar
import platform.CoreVideo.CVPixelBufferPoolRelease
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVAttachmentMode_ShouldPropagate
import platform.CoreVideo.kCVImageBufferAlphaChannelIsOpaque
import platform.CoreVideo.kCVPixelBufferHeightKey
import platform.CoreVideo.kCVPixelBufferIOSurfacePropertiesKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelBufferWidthKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.UIKit.UIView
import platform.UIKit.UIViewMeta
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_sync
import platform.posix.memset
import platform.posix.size_tVar
import kotlin.concurrent.Volatile

/** The view whose layer iOS shows in the picture-in-picture window. */
internal class FloatingView : UIView(CGRectZero.readValue()) {
    val display: AVSampleBufferDisplayLayer get() = layer as AVSampleBufferDisplayLayer

    companion object : UIViewMeta() {
        override fun layerClass(): ObjCClass = AVSampleBufferDisplayLayer
    }
}

/**
 * Draws mpv's picture for the picture-in-picture window: the processor draws each frame into memory, since iOS lets no app use the GPU off
 * the screen, and iOS shows it. Only the queue touches mpv's renderer.
 */
internal class FloatingScreen(private val handle: CPointer<mpv_handle>) {
    private val queue = dispatch_queue_create("tyba.floating", null)
    private var render: MpvRender? = null
    private var size = 0 to 0
    private var pixels: PixelPool? = null

    /** How many frames went to the window, without those that iOS could not show. */
    @Volatile var drawn = 0
        private set

    /** Lies under the app's own picture until iOS lifts it into the window. The main thread makes it. */
    val view: FloatingView by lazy { FloatingView().also { it.display.controlTimebase = clock } }
    private val output by lazy { view.display.sampleBufferRenderer }

    /** Where the video is, for the window's progress; the frames themselves are shown as they come. */
    private val clock: CMTimebaseRef? = memScoped {
        val made = alloc<CMTimebaseRefVar>()
        CMTimebaseCreateWithSourceClock(null, CMClockGetHostTimeClock(), made.ptr)
        made.value
    }

    /** Tells the window the video's place and speed, 0 while it is paused. */
    fun follow(positionMillis: Long, speed: Double) {
        CMTimebaseSetTime(clock, CMTimeMake(positionMillis, MILLIS))
        CMTimebaseSetRate(clock, speed)
    }

    /** Makes the picture [size] pixels; called on the main thread. Until the window opens it is a black one, from which iOS takes its shape. */
    fun fit(size: Pair<Int, Int>) {
        // why: the queue uses it too, and only the main thread may make the view it belongs to
        val output = output
        dispatch_async(queue) {
            if (size == this.size) return@dispatch_async
            this.size = size
            pixels?.close()
            pixels = PixelPool(size.first, size.second)
            if (render == null) blacken() else draw(always = true)
        }
    }

    /** Draws from now on, with no other renderer. */
    fun show() = dispatch_sync(queue) {
        if (render == null) {
            runCatchingExceptions { render = MpvRender(handle, MPV_RENDER_API_TYPE_SW) { dispatch_async(queue) { draw(always = false) } } }
                .onFailure { println("floating video: ${it.message}") }
        }
    }

    /** Ends all drawing before it returns, and leaves no picture for the next video to open with. */
    fun hide() = dispatch_sync(queue) {
        val open = render ?: return@dispatch_sync
        open.close()
        render = null
        blacken()
    }

    private fun blacken() {
        show { base, bytes -> memset(base, 0, bytes * size.second.toULong()) != null }
    }

    /** Draws the frame mpv has ready, or with [always] the last one again. Runs on [queue]. */
    private fun draw(always: Boolean) {
        val render = render ?: return
        if (!render.ready() && !always) return
        val shown = show { base, bytes ->
            memScoped {
                val stride = alloc<size_tVar>()
                stride.value = bytes
                val sides = allocArray<IntVar>(2)
                sides[0] = size.first
                sides[1] = size.second
                val drew = with(render) {
                    draw(
                        MPV_RENDER_PARAM_SW_SIZE to sides,
                        MPV_RENDER_PARAM_SW_FORMAT to "bgr0".cstr.ptr,
                        MPV_RENDER_PARAM_SW_STRIDE to stride.ptr,
                        MPV_RENDER_PARAM_SW_POINTER to base,
                    )
                }
                if (drawn % 48 == 0) {
                    val at = base.reinterpret<UByteVar>()
                    val end = bytes.toInt() * size.second
                    val seen = (0 until end step 4099).map { at[it].toInt() }
                    println("frame: $size mean=${seen.average()} most=${seen.max()} status=${output.status} error=${output.error} flush=${output.requiresFlushToResumeDecoding} ready=${output.readyForMoreMediaData}")
                }
                drew
            }
        }
        if (!shown) return render.skip()
        render.shown()
        drawn++
    }

    /**
     * Hands iOS a picture that [paint] draws from its address and the bytes of a line; false when there is none, or when iOS failed to show
     * the one before it.
     */
    private fun show(paint: (COpaquePointer, ULong) -> Boolean): Boolean {
        val picture = pixels?.painted(paint) ?: return false
        val sample = sample(picture)
        CFRelease(picture)
        if (sample == null) return false
        // why: a layer that failed, or that lost what it held while the app was away, takes nothing more until it is flushed
        val failed = output.status == AVQueuedSampleBufferRenderingStatusFailed
        if (failed || output.requiresFlushToResumeDecoding) output.flush()
        output.enqueueSampleBuffer(sample)
        CFRelease(sample)
        return !failed
    }

    /** [picture] to be shown at once. */
    private fun sample(picture: CVPixelBufferRef): CMSampleBufferRef? = memScoped {
        val format = alloc<CMVideoFormatDescriptionRefVar>()
        if (CMVideoFormatDescriptionCreateForImageBuffer(null, picture, format.ptr) != 0) return null
        val timing = alloc<CMSampleTimingInfo>()
        CMTimebaseGetTime(clock).place(timing.presentationTimeStamp.ptr)
        kCMTimeInvalid.readValue().place(timing.duration.ptr)
        kCMTimeInvalid.readValue().place(timing.decodeTimeStamp.ptr)
        val made = alloc<CMSampleBufferRefVar>()
        CMSampleBufferCreateReadyWithImageBuffer(null, picture, format.value, timing.ptr, made.ptr)
        CFRelease(format.value)
        val sample = made.value ?: return null
        val attachments: CFMutableDictionaryRef? = CFArrayGetValueAtIndex(CMSampleBufferGetSampleAttachmentsArray(sample, true), 0)?.reinterpret()
        CFDictionarySetValue(attachments, kCMSampleAttachmentKey_DisplayImmediately, kCFBooleanTrue)
        sample
    }
}

private const val MILLIS = 1000

/** Pictures of [width] by [height] pixels that iOS can show without copying them; it takes each back when it was shown. */
private class PixelPool(width: Int, height: Int) {
    private val pool: CVPixelBufferPoolRef? = memScoped {
        val shape = mapOf<Any?, Any?>(
            kCVPixelBufferPixelFormatTypeKey.text() to kCVPixelFormatType_32BGRA,
            kCVPixelBufferWidthKey.text() to width,
            kCVPixelBufferHeightKey.text() to height,
            // why: iOS shows only memory that its own processes can read too
            kCVPixelBufferIOSurfacePropertiesKey.text() to emptyMap<Any?, Any?>(),
        )
        val attributes = CFBridgingRetain(shape)
        val made = alloc<CVPixelBufferPoolRefVar>()
        CVPixelBufferPoolCreate(null, null, attributes?.reinterpret(), made.ptr)
        CFRelease(attributes)
        made.value
    }

    /** A new picture with what [paint] put into it; the caller releases it. */
    fun painted(paint: (COpaquePointer, ULong) -> Boolean): CVPixelBufferRef? = memScoped {
        val made = alloc<CVPixelBufferRefVar>()
        CVPixelBufferPoolCreatePixelBuffer(null, pool, made.ptr)
        val picture = made.value ?: return null
        CVPixelBufferLockBaseAddress(picture, 0u)
        val base = CVPixelBufferGetBaseAddress(picture)
        val painted = base != null && paint(base, CVPixelBufferGetBytesPerRow(picture))
        CVPixelBufferUnlockBaseAddress(picture, 0u)
        // why: mpv leaves the fourth byte of a pixel undefined, which iOS would read as how transparent it is
        CVBufferSetAttachment(picture, kCVImageBufferAlphaChannelIsOpaque, kCFBooleanTrue, kCVAttachmentMode_ShouldPropagate)
        if (painted) return picture
        CFRelease(picture)
        null
    }

    fun close() = CVPixelBufferPoolRelease(pool)
}

private fun CFStringRef?.text(): Any? = CFBridgingRelease(CFRetain(this))
