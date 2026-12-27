package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_share
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_chart
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_clear
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_clear_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_copied
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_copy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_environment
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_heap
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_legend_total
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_mark
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_markers
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_native_tracking
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_native_tracking_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_native_tracking_restart
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_now
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_now_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_peak
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_threads
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_title
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.THREADS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.currentSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.diagnostics
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private val markerTime = LocalDateTime.Format {
    hour()
    char(':')
    minute()
    char(':')
    second()
}

private fun markerText(time: Instant): String = time.toLocalDateTime(systemTimeZone()).format(markerTime)
private const val MARKERS_SHOWN = 40
private const val NATIVE_TRACKING = "native memory tracking"

private fun mb(kb: Long?) = kb?.let { ((it + 512) / 1024).toString() } ?: "-"

private enum class DiagnosticsPart { CRASHES, MEMORY }

/** Settings > About & diagnostics > Diagnostics: crash reports and the memory history, both kept on this device until the user shares them. */
@Composable
fun DiagnosticsPage(ioDispatcher: CoroutineDispatcher, onClose: () -> Unit) {
    var part by remember { mutableStateOf<DiagnosticsPart?>(null) }
    // why: keyed on [part], so the count is read again when a page closes; null until the first read
    val crashes by produceState<Int?>(null, part, ioDispatcher) { value = withContext(ioDispatcher) { CrashReports.store?.reports()?.size ?: 0 } }
    val changes = Diagnostics.memory?.changes?.collectAsStateWithLifecycle()?.value
    val now = remember(changes) { Diagnostics.memory?.entries()?.lastOrNull { it is HistoryEntry.Sample } as HistoryEntry.Sample? }
    FullWindowPage(stringResource(CoreRes.string.diagnostics), onClose) {
        ScrollingText {
            SettingRow(
                stringResource(SettingsRes.string.crash_reports),
                crashes?.let { if (it == 0) stringResource(SettingsRes.string.crash_reports_empty) else stringResource(SettingsRes.string.crash_reports_count, it) },
                onClick = { part = DiagnosticsPart.CRASHES },
            ) { OpensIcon() }
            SettingRow(
                stringResource(SettingsRes.string.memory_title),
                now?.let { stringResource(SettingsRes.string.memory_now_hint, mb(it.values["rss"] ?: it.values["pss"])) } ?: stringResource(SettingsRes.string.memory_empty),
                onClick = { part = DiagnosticsPart.MEMORY },
            ) { OpensIcon() }
            Text(stringResource(SettingsRes.string.crash_reports_hint), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.md), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    when (part) {
        DiagnosticsPart.CRASHES -> CrashReportsPage(ioDispatcher) { part = null }
        DiagnosticsPart.MEMORY -> MemoryPage(ioDispatcher) { part = null }
        null -> {}
    }
}

/** The memory history: what the app holds now, a chart of this run with its markers, the setup, and the report to copy or export. */
@Composable
fun MemoryPage(ioDispatcher: CoroutineDispatcher, onClose: () -> Unit) {
    val memory = Diagnostics.memory
    val changes = memory?.changes?.collectAsStateWithLifecycle()?.value
    val entries = remember(changes) { memory?.entries().orEmpty() }
    val session = remember(entries) { currentSession(entries) }
    val samples = remember(session) { session.filterIsInstance<HistoryEntry.Sample>() }
    val markers = remember(session) { session.filterIsInstance<HistoryEntry.Event>() }
    val environment = remember(changes) { Diagnostics.environment() }
    val copyText = rememberTextCopier()
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val export = rememberExporter(ioDispatcher)
    val sharing = rememberFileSharer(ioDispatcher) != null
    var confirmClear by remember { mutableStateOf(false) }
    var tracking by remember { mutableStateOf(Diagnostics.nativeTrackingRequested) }
    FullWindowPage(stringResource(SettingsRes.string.memory_title), onClose) {
        Row(Modifier.padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextButton({
                copyText(Diagnostics.report())
                scope.launch { notices.show(getString(SettingsRes.string.memory_copied)) }
            }) { Text(stringResource(SettingsRes.string.memory_copy)) }
            TextButton({ export(Export("tyba-memory", "txt", "text/plain", Diagnostics.export().encodeToByteArray())) }) {
                Text(stringResource(if (sharing) SettingsRes.string.crash_share else SettingsRes.string.crash_save))
            }
            TextButton({ Diagnostics.mark("user marker") }) { Text(stringResource(SettingsRes.string.memory_mark)) }
            TextButton({ confirmClear = true }) { Text(stringResource(SettingsRes.string.memory_clear)) }
        }
        ScrollingText {
            val last = samples.lastOrNull()
            if (last == null) {
                Text(stringResource(SettingsRes.string.memory_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val total = if ("rss" in last.values) "rss" else "pss"
                val peak = samples.maxBy { it.values[total] ?: 0 }
                Figure(stringResource(SettingsRes.string.memory_now), "${mb(last.values[total])} MB")
                Figure(stringResource(SettingsRes.string.memory_peak), "${mb(peak.values[total])} MB · ${markerText(peak.time)}")
                Figure(stringResource(SettingsRes.string.memory_heap), "${mb(last.values["heap"])} / ${mb(last.values["heap-max"])} MB")
                last.values[THREADS]?.let { Figure(stringResource(SettingsRes.string.memory_threads), it.toString()) }
                MemoryChart(samples, markers, total, Modifier.padding(top = Spacing.md))
            }
            if (NATIVE_TRACKING in environment) {
                val on = environment[NATIVE_TRACKING] == "on"
                SwitchRow(
                    stringResource(SettingsRes.string.memory_native_tracking),
                    stringResource(if (tracking != on) SettingsRes.string.memory_native_tracking_restart else SettingsRes.string.memory_native_tracking_hint),
                    tracking,
                ) {
                    tracking = it
                    Diagnostics.nativeTrackingRequested = it
                }
            }
            if (markers.isNotEmpty()) {
                SectionHeader(stringResource(SettingsRes.string.memory_markers))
                markers.takeLast(MARKERS_SHOWN).asReversed().forEach { e ->
                    Text("${markerText(e.time)}  ${e.text}", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            }
            SectionHeader(stringResource(SettingsRes.string.memory_environment))
            Text(environment.entries.joinToString("\n") { "${it.key}: ${it.value}" }, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.memory_clear),
            text = stringResource(SettingsRes.string.memory_clear_body),
            confirmLabel = stringResource(SettingsRes.string.memory_clear),
            destructive = true,
            onConfirm = {
                memory?.clear()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun Figure(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** This run's total size and Java heap over time, markers as thin vertical lines. */
@Composable
private fun MemoryChart(samples: List<HistoryEntry.Sample>, markers: List<HistoryEntry.Event>, total: String, modifier: Modifier) {
    val totalColor = MaterialTheme.colorScheme.primary
    val heapColor = MaterialTheme.colorScheme.tertiary
    val markerColor = MaterialTheme.colorScheme.outlineVariant
    val description = stringResource(SettingsRes.string.memory_chart, mb(samples.last().values[total]), mb(samples.maxOf { it.values[total] ?: 0 }))
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(160.dp).semantics { contentDescription = description }) {
            val start = samples.first().time.toEpochMilliseconds()
            val span = (samples.last().time.toEpochMilliseconds() - start).coerceAtLeast(1).toFloat()
            val top = (samples.maxOf { it.values[total] ?: 0 } * 1.1f).coerceAtLeast(1f)
            fun x(ms: Long) = (ms - start) / span * size.width
            fun y(kb: Long) = size.height - kb / top * size.height
            markers.forEach { m -> if (m.time.toEpochMilliseconds() >= start) x(m.time.toEpochMilliseconds()).let { drawLine(markerColor, Offset(it, 0f), Offset(it, size.height), 1.dp.toPx()) } }
            fun line(key: String, color: Color) {
                val path = Path()
                var started = false
                samples.forEach { s ->
                    val v = s.values[key] ?: return@forEach
                    val px = x(s.time.toEpochMilliseconds())
                    if (started) {
                        path.lineTo(px, y(v))
                    } else {
                        path.moveTo(px, y(v))
                        started = true
                    }
                }
                if (started) drawPath(path, color, style = Stroke(2.dp.toPx()))
            }
            line("heap", heapColor)
            line(total, totalColor)
        }
        Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Legend(totalColor, stringResource(SettingsRes.string.memory_legend_total))
            Legend(heapColor, stringResource(SettingsRes.string.memory_heap))
            Legend(markerColor, stringResource(SettingsRes.string.memory_markers))
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
    Text(label, Modifier.padding(start = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
