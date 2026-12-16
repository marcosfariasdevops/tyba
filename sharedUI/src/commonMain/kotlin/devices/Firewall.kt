package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SYNC_PORT
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_after_android
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_after_firewalld
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_after_macos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_after_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_after_ufw
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_after_windows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_copy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_detected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_every
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_intro
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_os_android
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_os_firewalld
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_os_macos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_os_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_os_ufw
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_os_windows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_port_moved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_port_tcp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_port_udp
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The UDP port mDNS discovery uses; fixed by the protocol. */
internal const val MDNS_PORT = 5353

/** The firewall a host most likely runs, which picks the commands the guide offers. */
internal enum class HostFirewall(val label: StringResource) {
    FIREWALLD(Res.string.firewall_os_firewalld),
    UFW(Res.string.firewall_os_ufw),
    WINDOWS(Res.string.firewall_os_windows),
    MACOS(Res.string.firewall_os_macos),
    ANDROID(Res.string.firewall_os_android),
    OTHER(Res.string.firewall_os_other),
}

private val firewalldFamily = setOf("fedora", "rhel", "centos", "rocky", "almalinux", "opensuse", "suse", "opensuse-tumbleweed", "opensuse-leap")
private val ufwFamily = setOf("ubuntu", "debian", "linuxmint", "pop", "elementary", "zorin")

/** Picks the firewall from the JVM's os.name and vm name and the host's os-release text (ID and ID_LIKE). */
internal fun hostFirewall(osName: String, vmName: String, osRelease: String?): HostFirewall {
    if (vmName.contains("Dalvik", ignoreCase = true)) return HostFirewall.ANDROID
    if (osName.startsWith("Windows", ignoreCase = true)) return HostFirewall.WINDOWS
    if (osName.startsWith("Mac", ignoreCase = true)) return HostFirewall.MACOS
    val ids = Regex("""^(?:ID|ID_LIKE)="?([^"\n]*)"?""", RegexOption.MULTILINE).findAll(osRelease.orEmpty())
        .flatMap { it.groupValues[1].lowercase().split(' ') }.toSet()
    return when {
        ids.any { it in firewalldFamily } -> HostFirewall.FIREWALLD
        ids.any { it in ufwFamily } -> HostFirewall.UFW
        else -> HostFirewall.OTHER
    }
}

// why: inside the Flatpak /etc is the runtime's, and the host's os-release is mounted at /run/host
private fun readOsRelease(): String? {
    val fs = systemFileSystem()
    return listOf("/run/host/os-release", "/etc/os-release").map { it.toPath() }
        .firstOrNull { fs.metadataOrNull(it)?.isRegularFile == true }
        ?.let { runCatching { fs.read(it) { readUtf8() } }.getOrNull() }
}

private fun thisHostFirewall(): HostFirewall = hostFirewall(System.getProperty("os.name").orEmpty(), System.getProperty("java.vm.name").orEmpty(), readOsRelease())

/**
 * The commands that let other devices in on [port] and mDNS. firewalld and ufw get a named "tyba" service or app profile,
 * so a firewall's own settings list it by name; empty where there is nothing to run.
 */
internal fun firewallCommands(fw: HostFirewall, port: Int): String = when (fw) {
    HostFirewall.FIREWALLD -> listOf(
        "sudo firewall-cmd --permanent --new-service=tyba",
        "sudo firewall-cmd --permanent --service=tyba --set-short=tyba",
        "sudo firewall-cmd --permanent --service=tyba --set-description='tyba device sync'",
        "sudo firewall-cmd --permanent --service=tyba --add-port=$port/tcp",
        "sudo firewall-cmd --permanent --service=tyba --add-port=$MDNS_PORT/udp",
        "sudo firewall-cmd --permanent --add-service=tyba",
        "sudo firewall-cmd --reload",
    )

    HostFirewall.UFW -> listOf(
        "printf '[tyba]\\ntitle=tyba\\ndescription=tyba device sync\\nports=$port/tcp|$MDNS_PORT/udp\\n' | sudo tee /etc/ufw/applications.d/tyba",
        "sudo ufw allow tyba",
    )

    HostFirewall.WINDOWS -> listOf(
        "New-NetFirewallRule -DisplayName 'tyba' -Direction Inbound -Protocol TCP -LocalPort $port -Action Allow -Profile Private",
        "New-NetFirewallRule -DisplayName 'tyba (discovery)' -Direction Inbound -Protocol UDP -LocalPort $MDNS_PORT -Action Allow -Profile Private",
    )

    HostFirewall.MACOS, HostFirewall.ANDROID, HostFirewall.OTHER -> emptyList()
}.joinToString("\n")

private val HostFirewall.after
    get() = when (this) {
        HostFirewall.FIREWALLD -> Res.string.firewall_after_firewalld
        HostFirewall.UFW -> Res.string.firewall_after_ufw
        HostFirewall.WINDOWS -> Res.string.firewall_after_windows
        HostFirewall.MACOS -> Res.string.firewall_after_macos
        HostFirewall.ANDROID -> Res.string.firewall_after_android
        HostFirewall.OTHER -> Res.string.firewall_after_other
    }

/** Settings › Devices › Connection: the ports other devices need and how to open them on each kind of host, this one picked first. */
@Composable
internal fun FirewallGuide(boundPort: Int?, modifier: Modifier = Modifier) {
    val detected = remember { thisHostFirewall() }
    var fw by remember { mutableStateOf(detected) }
    val port = boundPort ?: SYNC_PORT
    val copyText = rememberTextCopier()
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.testTag("firewall-guide"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(Res.string.firewall_intro), style = MaterialTheme.typography.bodyMedium)
        PortLine("TCP $port", stringResource(Res.string.firewall_port_tcp))
        PortLine("UDP $MDNS_PORT", stringResource(Res.string.firewall_port_udp))
        if (boundPort != null && boundPort != SYNC_PORT) {
            Text(
                stringResource(Res.string.firewall_port_moved, SYNC_PORT.toString(), boundPort.toString()),
                style = small,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            HostFirewall.entries.forEach { f ->
                val label = stringResource(f.label)
                FilterChip(fw == f, { fw = f }, { Text(if (f == detected) stringResource(Res.string.firewall_detected, label) else label) }, Modifier.testTag("firewall-${f.name.lowercase()}"))
            }
        }
        val commands = firewallCommands(fw, port)
        if (commands.isNotEmpty()) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(Modifier.padding(start = Spacing.md, top = Spacing.xs, bottom = Spacing.xs), verticalAlignment = Alignment.Top) {
                    SelectionContainer(Modifier.weight(1f).padding(vertical = Spacing.sm).horizontalScroll(rememberScrollState())) {
                        Text(commands, Modifier.testTag("firewall-commands"), fontFamily = FontFamily.Monospace, style = small)
                    }
                    IconAction(Icons.Default.ContentCopy, stringResource(Res.string.firewall_copy), { copyText(commands) })
                }
            }
        }
        Text(stringResource(fw.after, port.toString()), style = small, color = muted)
        Text(stringResource(Res.string.firewall_every), style = small, color = muted)
    }
}

@Composable
private fun PortLine(port: String, what: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(port, Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge)
    }
    Text(what, style = MaterialTheme.typography.bodyMedium)
}
