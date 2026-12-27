package io.gitlab.marcosfariasdev.tyba.ios.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.scan_open_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.scan_permission_denied
import io.gitlab.marcosfariasdev.tyba.uicore.resources.scan_preview_description
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** [camera]'s picture under a [hint], until a code that [accepts] takes is read; without the permission, the way to give it. */
@Composable
internal fun ScanScreen(camera: AVCaptureDevice, hint: StringResource, accepts: (String) -> Boolean, onText: (String) -> Unit, onClose: () -> Unit) = TybaTheme {
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(Unit) {
        AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted -> dispatch_async(dispatch_get_main_queue()) { allowed = granted } }
        onDispose {}
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim)) {
        when (allowed) {
            true -> {
                Preview(camera, accepts, onText)
                Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = MaterialTheme.colorScheme.scrim.copy(alpha = HINT_ALPHA), contentColor = MaterialTheme.colorScheme.onSurface) {
                    Text(stringResource(hint), Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(Spacing.lg), textAlign = TextAlign.Center)
                }
            }

            false -> Column(
                Modifier.align(Alignment.Center).safeDrawingPadding().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(CoreRes.string.scan_permission_denied), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                Button(::openAppSettings) { Text(stringResource(CoreRes.string.scan_open_settings)) }
            }

            null -> {}
        }
        FilledTonalIconButton(onClose, Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(Spacing.sm)) {
            Icon(Icons.Default.Close, stringResource(CoreRes.string.common_cancel))
        }
    }
}

// why: the hint stays readable over a white picture
private const val HINT_ALPHA = 0.7f

@Composable
private fun Preview(camera: AVCaptureDevice, accepts: (String) -> Boolean, onText: (String) -> Unit) {
    val reader = remember { CodeReader(camera, accepts, onText) }
    DisposableEffect(reader) {
        reader.start()
        onDispose(reader::stop)
    }
    val description = stringResource(CoreRes.string.scan_preview_description)
    UIKitView(
        factory = reader::view,
        modifier = Modifier.fillMaxSize().semantics { contentDescription = description },
        // why: the close button lies over it and takes the touches
        properties = UIKitInteropProperties(isInteractive = false, isNativeAccessibilityEnabled = false),
    )
}

private fun openAppSettings() {
    NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
}
