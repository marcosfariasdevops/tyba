@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.scan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIColor
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

/** The system's own QR reader on [camera]: [onText] gets the first text that [accepts] takes, once, on the main thread. */
internal class CodeReader(camera: AVCaptureDevice, private val accepts: (String) -> Boolean, private val onText: (String) -> Unit) {
    private val session = AVCaptureSession()

    // why: starting and stopping the camera block, and in one queue a stop never overtakes the start before it
    private val queue = dispatch_queue_create("io.gitlab.marcosfariasdev.tyba.camera", null)
    private var read = false

    // why: the output holds its delegate weakly
    private val delegate = object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
        override fun captureOutput(output: AVCaptureOutput, didOutputMetadataObjects: List<*>, fromConnection: AVCaptureConnection) {
            val text = didOutputMetadataObjects.firstNotNullOfOrNull { (it as? AVMetadataMachineReadableCodeObject)?.stringValue?.takeIf(accepts) }
            if (read || text == null) return
            read = true
            onText(text)
        }
    }

    init {
        val input = AVCaptureDeviceInput.deviceInputWithDevice(camera, null)
        if (input != null && session.canAddInput(input)) session.addInput(input)
        val output = AVCaptureMetadataOutput()
        if (session.canAddOutput(output)) {
            session.addOutput(output)
            output.setMetadataObjectsDelegate(delegate, dispatch_get_main_queue())
            // why: iPadOS otherwise takes the camera away from an app that shares the screen
            if (session.multitaskingCameraAccessSupported) session.multitaskingCameraAccessEnabled = true
            // why: a type the camera does not offer throws
            if (AVMetadataObjectTypeQRCode in output.availableMetadataObjectTypes) output.metadataObjectTypes = listOf(AVMetadataObjectTypeQRCode)
        }
    }

    fun start() = dispatch_async(queue) { session.startRunning() }

    fun stop() = dispatch_async(queue) { session.stopRunning() }

    fun view(): UIView = CameraView(session)
}

private const val PORTRAIT = 90.0
private const val HALF_TURN = 180.0

private class CameraView(session: AVCaptureSession) : UIView(CGRectZero.readValue()) {
    private val picture = AVCaptureVideoPreviewLayer(session = session).also {
        it.videoGravity = AVLayerVideoGravityResizeAspectFill
        layer.addSublayer(it)
    }

    init {
        backgroundColor = UIColor.blackColor
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        picture.frame = bounds
        // why: the sensor lies on its side, and iOS turns the screen but not the picture
        val angle = when (window?.windowScene?.interfaceOrientation) {
            UIInterfaceOrientationLandscapeRight -> 0.0
            UIInterfaceOrientationLandscapeLeft -> HALF_TURN
            UIInterfaceOrientationPortraitUpsideDown -> PORTRAIT + HALF_TURN
            else -> PORTRAIT
        }
        picture.connection?.let { if (it.isVideoRotationAngleSupported(angle)) it.videoRotationAngle = angle }
    }
}
