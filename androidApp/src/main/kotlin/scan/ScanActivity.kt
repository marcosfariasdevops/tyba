package io.gitlab.marcosfariasdev.tyba.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.looksLikeWireGuardConfig
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val PAIR_LINK_PREFIX = "tyba://pair?"
private const val WATCH_LINK_PREFIX = "tyba://watch?"

/**
 * Reads a pairing, watch invitation or WireGuard config QR code with the camera and returns its text in [EXTRA_TEXT].
 * The camera permission is asked here, so only a user who taps Scan QR is ever asked.
 */
class ScanActivity : ComponentActivity() {
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startCamera()
        } else {
            Toast.makeText(this, R.string.scan_permission_denied, Toast.LENGTH_LONG).show()
            finish()
        }
    }
    private lateinit var preview: PreviewView
    private lateinit var analysis: ExecutorService
    private val done = AtomicBoolean(false)
    private val mode get() = intent.getStringExtra(EXTRA_MODE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        analysis = Executors.newSingleThreadExecutor()
        preview = PreviewView(this).apply { contentDescription = getString(R.string.scan_preview_description) }
        val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16f, resources.displayMetrics).toInt()
        val hint = TextView(this).apply {
            setText(
                when (mode) {
                    MODE_WIREGUARD -> R.string.scan_hint_wireguard
                    MODE_WATCH -> R.string.scan_hint_watch
                    else -> R.string.scan_hint
                },
            )
            setTextColor(Color.WHITE)
            setBackgroundColor(0x99000000.toInt())
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER
        }
        ViewCompat.setOnApplyWindowInsetsListener(hint) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(pad + bars.left, pad, pad + bars.right, pad + bars.bottom)
            insets
        }
        setContentView(
            FrameLayout(this).apply {
                addView(preview, FrameLayout.LayoutParams(-1, -1))
                addView(hint, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            },
        )
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera() else permission.launch(Manifest.permission.CAMERA)
    }

    override fun onDestroy() {
        super.onDestroy()
        analysis.shutdown()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val view = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val frames = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            frames.setAnalyzer(analysis, ::read)
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, view, frames)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun read(image: ImageProxy) {
        image.use {
            if (done.get()) return
            val plane = it.planes[0]
            val data = ByteArray(plane.buffer.remaining()).also { b -> plane.buffer.get(b) }
            // why: the Y plane's rows can be padded, so the row stride is the data width and the image width is the crop
            val rows = data.size / plane.rowStride
            val bitmap = BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(data, plane.rowStride, rows, 0, 0, minOf(it.width, plane.rowStride), rows, false)))
            val text = runCatching { reader.decodeWithState(bitmap).text }.getOrNull()
            reader.reset()
            if (text != null && accepts(text) && done.compareAndSet(false, true)) {
                runOnUiThread {
                    setResult(RESULT_OK, Intent().putExtra(EXTRA_TEXT, text))
                    finish()
                }
            }
        }
    }

    private fun accepts(text: String): Boolean = when (mode) {
        MODE_WIREGUARD -> looksLikeWireGuardConfig(text)
        MODE_WATCH -> text.startsWith(WATCH_LINK_PREFIX)
        else -> text.startsWith(PAIR_LINK_PREFIX)
    }

    private val reader = MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
    }

    companion object {
        const val EXTRA_TEXT = "text"

        /** The kind of code to accept: [MODE_PAIR] (default), [MODE_WATCH] or [MODE_WIREGUARD]. */
        const val EXTRA_MODE = "mode"
        const val MODE_PAIR = "pair"
        const val MODE_WATCH = "watch"
        const val MODE_WIREGUARD = "wireguard"
    }
}
