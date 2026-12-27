package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_blocked_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_blocked_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_diagram_description
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_down_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_down_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_node_app
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_node_client
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_node_lan
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_node_server
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_node_server_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_node_sites
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_outside_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_outside_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_privacy_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_privacy_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_providers_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_providers_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_rotation_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_rotation_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_through_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_through_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.tunnel_info_title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun TunnelInfoScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(SettingsRes.string.tunnel_info_title), onBack)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            SidePane(
                maxWidth,
                "tunnel-info",
                "tunnel-info-diagram-pane",
                fallback = {
                    TextColumn {
                        TunnelDiagram()
                        TunnelSections()
                    }
                },
                main = { TextColumn { TunnelSections() } },
                side = { w -> SideDiagram(w) },
            )
        }
    }
}

@Composable
private fun TextColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        val margin = LocalShell.current.window.windowMargin
        Column(
            Modifier.widthIn(max = Sizes.formMax).fillMaxWidth().padding(start = margin, end = margin, top = Spacing.sm, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) { content() }
    }
}

@Composable
private fun SideDiagram(width: Dp = Sizes.formMax) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = width)) { TunnelDiagram() }
    }
}

@Composable
private fun TunnelSections() {
    Section(SettingsRes.string.tunnel_info_through_title, SettingsRes.string.tunnel_info_through_body)
    Section(SettingsRes.string.tunnel_info_outside_title, SettingsRes.string.tunnel_info_outside_body)
    Section(SettingsRes.string.tunnel_info_down_title, SettingsRes.string.tunnel_info_down_body)
    Section(SettingsRes.string.tunnel_info_blocked_title, SettingsRes.string.tunnel_info_blocked_body)
    Section(SettingsRes.string.tunnel_info_providers_title, SettingsRes.string.tunnel_info_providers_body)
    Section(SettingsRes.string.tunnel_info_rotation_title, SettingsRes.string.tunnel_info_rotation_body)
    Section(SettingsRes.string.tunnel_info_privacy_title, SettingsRes.string.tunnel_info_privacy_body)
}

@Composable
private fun Section(title: StringResource, body: StringResource) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun TunnelDiagram() {
    val description = stringResource(SettingsRes.string.tunnel_info_diagram_description)
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().testTag("tunnel-diagram").semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Node(stringResource(SettingsRes.string.tunnel_info_node_app), null, colors.surfaceContainerHigh)
        Arrow()
        Node(stringResource(SettingsRes.string.tunnel_info_node_client), null, colors.primaryContainer)
        Arrow()
        Node(stringResource(SettingsRes.string.tunnel_info_node_server), stringResource(SettingsRes.string.tunnel_info_node_server_hint), colors.surfaceContainerHigh)
        Arrow()
        Node(stringResource(SettingsRes.string.tunnel_info_node_sites), null, colors.surfaceContainerHigh)
        Surface(
            Modifier.fillMaxWidth().padding(top = Spacing.md),
            shape = MaterialTheme.shapes.large,
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.outline),
        ) {
            Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Icon(Icons.Default.Devices, null)
                Text(stringResource(SettingsRes.string.tunnel_info_node_lan), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Node(title: String, hint: String?, color: Color) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = color) {
        Column(Modifier.padding(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Arrow() = Icon(Icons.Default.ArrowDownward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
