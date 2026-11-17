// why: PROTOTYPE, throwaway; lives only on proto/desktop-shell and never merges. TYBA_SHELL=A|B|C turns it on.
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.SeekBar
import kotlinx.coroutines.launch

enum class ShellVariant(val title: String) {
    A("Sidebar + player bar"),
    B("Top navigation + floating player"),
    C("Compact rail + search + player pill"),
}

internal object ProtoShell {
    var variant by mutableStateOf<ShellVariant?>(null)
    fun cycle(by: Int) {
        val v = variant ?: return
        variant = ShellVariant.entries[(v.ordinal + by).mod(ShellVariant.entries.size)]
    }
}

internal class NavEntry(val label: String, val icon: @Composable () -> Unit, val selected: Boolean, val onClick: () -> Unit)

@Composable
internal fun DesktopShell(
    variant: ShellVariant,
    entries: List<NavEntry>,
    settings: NavEntry,
    onSearch: () -> Unit,
    player: PlayerUi,
    content: @Composable (Modifier) -> Unit,
) {
    val arrowKeysCycle = Modifier.onPreviewKeyEvent {
        if (it.type != KeyEventType.KeyDown) false
        else when (it.key) { Key.DirectionLeft -> { ProtoShell.cycle(-1); true }; Key.DirectionRight -> { ProtoShell.cycle(1); true }; else -> false }
    }
    Box(Modifier.fillMaxSize().then(arrowKeysCycle)) {
        when (variant) {
            ShellVariant.A -> SidebarShell(entries, settings, player, content)
            ShellVariant.B -> TopNavShell(entries, settings, onSearch, player, content)
            ShellVariant.C -> CompactRailShell(entries, settings, onSearch, player, content)
        }
        PrototypeSwitcher(Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp))
    }
}

@Composable
private fun SidebarShell(entries: List<NavEntry>, settings: NavEntry, player: PlayerUi, content: @Composable (Modifier) -> Unit) {
    val chrome = MaterialTheme.colorScheme.surfaceContainer
    Column(Modifier.fillMaxSize().background(chrome)) {
        Row(Modifier.weight(1f)) {
            WideNavigationRail(
                Modifier.width(232.dp).fillMaxHeight(),
                state = rememberWideNavigationRailState(WideNavigationRailValue.Expanded),
                colors = WideNavigationRailDefaults.colors(containerColor = chrome),
                header = { Wordmark(Modifier.padding(start = Spacing.xl, top = Spacing.lg, bottom = Spacing.lg)) },
            ) {
                Column(Modifier.fillMaxHeight()) {
                    for (e in entries) WideNavigationRailItem(e.selected, e.onClick, e.icon, { Text(e.label) }, railExpanded = true)
                    Spacer(Modifier.weight(1f))
                    WideNavigationRailItem(settings.selected, settings.onClick, settings.icon, { Text(settings.label) }, railExpanded = true)
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
            content(Modifier.weight(1f).padding(end = Spacing.sm, bottom = Spacing.sm).clip(MaterialTheme.shapes.largeIncreased))
        }
        PlayerBar(player)
    }
}

@Composable
private fun TopNavShell(entries: List<NavEntry>, settings: NavEntry, onSearch: () -> Unit, player: PlayerUi, content: @Composable (Modifier) -> Unit) {
    val chrome = MaterialTheme.colorScheme.surfaceContainer
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(chrome).height(64.dp).padding(horizontal = Spacing.xl), verticalAlignment = Alignment.CenterVertically) {
                Wordmark()
                Spacer(Modifier.width(Spacing.xxl))
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    entries.forEachIndexed { i, e ->
                        ToggleButton(
                            e.selected, { e.onClick() },
                            shapes = when (i) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                        ) { e.icon(); Spacer(Modifier.width(Spacing.sm)); Text(e.label, maxLines = 1) }
                    }
                }
                Spacer(Modifier.weight(1f))
                SearchField(onSearch, Modifier.width(320.dp))
                Spacer(Modifier.width(Spacing.sm))
                IconAction(Icons.Default.Settings, settings.label, settings.onClick, tint = if (settings.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content(Modifier.weight(1f))
        }
        FloatingPlayerCard(player, Modifier.align(Alignment.BottomEnd).padding(Spacing.xl))
    }
}

@Composable
private fun CompactRailShell(entries: List<NavEntry>, settings: NavEntry, onSearch: () -> Unit, player: PlayerUi, content: @Composable (Modifier) -> Unit) {
    val chrome = MaterialTheme.colorScheme.surfaceContainer
    Row(Modifier.fillMaxSize().background(chrome)) {
        Column(Modifier.width(80.dp).fillMaxHeight().padding(vertical = Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                Text("t", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(Spacing.xl))
            for (e in entries) RailIcon(e)
            Spacer(Modifier.weight(1f))
            RailIcon(settings)
        }
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth().height(64.dp), Alignment.Center) { SearchField(onSearch, Modifier.widthIn(max = 640.dp).fillMaxWidth(0.6f)) }
            Box(Modifier.weight(1f).padding(end = Spacing.sm, bottom = Spacing.sm).clip(MaterialTheme.shapes.largeIncreased)) {
                content(Modifier.fillMaxSize())
                PlayerPill(player, Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.lg))
            }
        }
    }
}

@Composable
private fun RailIcon(e: NavEntry) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.padding(vertical = Spacing.xs).size(56.dp, 40.dp).clip(CircleShape)
            .background(if (e.selected) c.secondaryContainer else Color.Transparent).clickable(onClick = e.onClick)
            .semantics(mergeDescendants = true) { text = AnnotatedString(e.label); role = Role.Tab; selected = e.selected },
        Alignment.Center,
    ) { e.icon() }
}

@Composable
private fun Wordmark(modifier: Modifier = Modifier) =
    Text("tyba", modifier, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)

@Composable
private fun SearchField(onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.height(48.dp).clip(CircleShape).background(c.surfaceContainerHigh).clickable(onClick = onSearch).padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, null, tint = c.onSurfaceVariant)
        Spacer(Modifier.width(Spacing.md))
        Text("Search your sources", Modifier.weight(1f), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        Text("Ctrl K", Modifier.border(1.dp, c.outlineVariant, MaterialTheme.shapes.small).padding(horizontal = 6.dp, vertical = 2.dp), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PlayerBar(player: PlayerUi) {
    val np = player.controller.nowPlaying.collectAsState().value ?: return
    val st by player.platform.engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Row(Modifier.fillMaxWidth().height(88.dp).padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable { player.expanded = true }, verticalAlignment = Alignment.CenterVertically) {
            Art(player, Modifier.width(112.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium))
            Column(Modifier.padding(horizontal = Spacing.md)) {
                Text(np.item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                np.item.creatorName?.let { Text(it, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Default.SkipPrevious, "Previous", { scope.launch { player.controller.previous() } })
                PlayButton(player, st.playing, st.buffering)
                IconAction(Icons.Default.SkipNext, "Next", { scope.launch { player.controller.next() } })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(duration(st.positionMillis / 1000), style = MaterialTheme.typography.labelSmall)
                SeekBar(st.positionMillis, st.durationMillis, st.bufferedMillis, emptyList(), emptyList(), player.controller::seekTo, Modifier.weight(1f).padding(horizontal = Spacing.sm), compact = true)
                Text(st.durationMillis?.let { duration(it / 1000) } ?: "", style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            IconAction(Icons.AutoMirrored.Filled.QueueMusic, "Queue", { player.expanded = true })
            IconAction(Icons.Default.OpenInFull, "Expand", { player.expanded = true })
            IconAction(Icons.Default.Close, "Close", { scope.launch { player.controller.close() } })
        }
    } }
}

@Composable
private fun FloatingPlayerCard(player: PlayerUi, modifier: Modifier) {
    val np = player.controller.nowPlaying.collectAsState().value ?: return
    val st by player.platform.engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    Surface(modifier.width(360.dp).shadow(12.dp, MaterialTheme.shapes.extraLarge), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clickable { player.expanded = true }) {
                Art(player, Modifier.matchParentSize())
                IconAction(Icons.Default.Close, "Close", { scope.launch { player.controller.close() } }, Modifier.align(Alignment.TopEnd), tint = OnScrim)
            }
            SeekBar(st.positionMillis, st.durationMillis, st.bufferedMillis, emptyList(), emptyList(), player.controller::seekTo, compact = true)
            Row(Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(np.item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    np.item.creatorName?.let { Text(it, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                PlayButton(player, st.playing, st.buffering)
                IconAction(Icons.Default.SkipNext, "Next", { scope.launch { player.controller.next() } })
            }
        }
    }
}

@Composable
private fun PlayerPill(player: PlayerUi, modifier: Modifier) {
    val np = player.controller.nowPlaying.collectAsState().value ?: return
    val st by player.platform.engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    Surface(modifier.widthIn(max = 720.dp).fillMaxWidth(0.7f).shadow(12.dp, CircleShape), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.height(72.dp).padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Art(player, Modifier.size(56.dp).clip(CircleShape).clickable { player.expanded = true })
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(np.item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                SeekBar(st.positionMillis, st.durationMillis, st.bufferedMillis, emptyList(), emptyList(), player.controller::seekTo, compact = true)
            }
            IconAction(Icons.Default.SkipPrevious, "Previous", { scope.launch { player.controller.previous() } })
            PlayButton(player, st.playing, st.buffering)
            IconAction(Icons.Default.SkipNext, "Next", { scope.launch { player.controller.next() } })
            IconAction(Icons.AutoMirrored.Filled.QueueMusic, "Queue", { player.expanded = true })
        }
    }
}

@Composable
private fun Art(player: PlayerUi, modifier: Modifier) {
    val np = player.controller.nowPlaying.collectAsState().value ?: return
    val st by player.platform.engine.state.collectAsState()
    Box(modifier.background(Color.Black)) {
        // why: the desktop renderer needs a composed surface to keep drawing video
        if (!np.audioOnly && st.stats.height != null) player.platform.VideoSurface(Modifier.matchParentSize())
        else AsyncImage(np.item.thumbnail, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun PlayButton(player: PlayerUi, playing: Boolean, buffering: Boolean) =
    FilledIconButton({ player.controller.togglePlay() }, Modifier.size(48.dp)) {
        if (buffering) LoadingIndicator(Modifier.size(24.dp))
        else Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play")
    }

private val SwitcherYellow = Color(0xFFFFE066)

@Composable
private fun PrototypeSwitcher(modifier: Modifier) {
    val v = ProtoShell.variant ?: return
    Row(
        modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(SwitcherYellow).padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SwitchArrow(Icons.Default.ChevronLeft) { ProtoShell.cycle(-1) }
        Text("${v.name} (${v.title})", color = Color.Black, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = Spacing.sm))
        SwitchArrow(Icons.Default.ChevronRight) { ProtoShell.cycle(1) }
    }
}

@Composable
private fun SwitchArrow(icon: ImageVector, onClick: () -> Unit) =
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) { Icon(icon, null, tint = Color.Black) }
