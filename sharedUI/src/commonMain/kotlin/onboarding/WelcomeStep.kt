package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Scrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_no_account
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_no_account_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_no_algorithm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_no_algorithm_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_own_data
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_own_data_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_welcome_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_live
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_book
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_podcast
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_video
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One of the three things the welcome says about the app. */
private enum class Point(val icon: ImageVector, val title: StringResource, val hint: StringResource) {
    NO_ACCOUNT(Icons.Outlined.PersonOff, Res.string.onboarding_no_account, Res.string.onboarding_no_account_hint),
    NO_ALGORITHM(Icons.Outlined.VisibilityOff, Res.string.onboarding_no_algorithm, Res.string.onboarding_no_algorithm_hint),
    OWN_DATA(Icons.Outlined.Lock, Res.string.onboarding_own_data, Res.string.onboarding_own_data_hint),
}

/** The first step: what the app is for, in a mosaic of the kinds of media, and what it does without. */
@Composable
internal fun WelcomeStep(page: FirstRunPage, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize()) {
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = if (page.wide) Spacing.xxl else Spacing.lg).padding(top = Spacing.sm, bottom = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        MediaMosaic(Modifier.widthIn(max = MosaicWidth))
        Text(stringResource(Res.string.onboarding_welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        // why: three columns are too narrow for a word such as "recommendation" once the font grows
        if (page.wide && LocalDensity.current.fontScale < COLUMNS_FONT) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) { Point.entries.forEach { PointColumn(it, Modifier.weight(1f)) } }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) { Point.entries.forEach { PointRow(it) } }
        }
    }
    ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
}

private val MosaicWidth = 440.dp

/** The font scale from which the welcome's points go under each other. */
private const val COLUMNS_FONT = 1.3f

// why: every tile keeps the shape its media has on a card, and a row's widths share it in the ratio of those shapes, so its tiles are as tall as each other
private const val WIDE_ART = 16f / 9
private const val TALL_ART = 2f / 3
private const val SQUARE_ART = 1f

@Composable
private fun MediaMosaic(modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Tile(Icons.Outlined.PlayArrow, CoreRes.string.type_video, VideoArt, WIDE_ART)
        Tile(Icons.Outlined.Dashboard, CoreRes.string.feed_kind_comics, ComicArt, TALL_ART)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Tile(Icons.Outlined.Mic, CoreRes.string.type_podcast, PodcastArt, SQUARE_ART)
        Tile(Icons.Outlined.Videocam, CoreRes.string.media_live, LiveArt, WIDE_ART, live = true)
        Tile(Icons.AutoMirrored.Outlined.MenuBook, CoreRes.string.type_book, BookArt, TALL_ART)
    }
}

// why: these stand for artwork, which has its own colours in every theme; what is written on them has the scrim of a card's badge
private val VideoArt = listOf(Color(0xFF5A62CF), Color(0xFF8A5CB8))
private val ComicArt = listOf(Color(0xFFE2463F), Color(0xFFC42760))
private val PodcastArt = listOf(Color(0xFFD98D3C), Color(0xFFE6B84C))
private val LiveArt = listOf(Color(0xFF3E63D6), Color(0xFFA763B0))
private val BookArt = listOf(Color(0xFF199A78), Color(0xFF2ECB84))

@Composable
private fun RowScope.Tile(icon: ImageVector, label: StringResource, art: List<Color>, ratio: Float, live: Boolean = false) = Box(
    Modifier.weight(ratio).aspectRatio(ratio).clip(MaterialTheme.shapes.large).background(Brush.linearGradient(art)),
) {
    // why: above the middle, clear of the badge
    Icon(icon, null, Modifier.align(Alignment.Center).padding(bottom = Spacing.lg).size(40.dp), tint = OnScrim)
    Badge(Alignment.BottomStart, if (live) MaterialTheme.colorScheme.errorContainer else Scrim) {
        BadgeText(stringResource(label), if (live) MaterialTheme.colorScheme.onErrorContainer else OnScrim)
    }
}

@Composable
private fun PointRow(point: Point) = Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
    PointIcon(point.icon)
    PointWords(point, TextAlign.Start)
}

@Composable
private fun PointColumn(point: Point, modifier: Modifier = Modifier) = Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
    PointIcon(point.icon, Modifier.padding(bottom = Spacing.sm))
    PointWords(point, TextAlign.Center)
}

@Composable
private fun PointIcon(icon: ImageVector, modifier: Modifier = Modifier) = Box(modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), Alignment.Center) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
}

/** The title over the hint. */
@Composable
private fun PointWords(point: Point, align: TextAlign) = Column(horizontalAlignment = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start) {
    Text(stringResource(point.title), style = MaterialTheme.typography.titleMedium, textAlign = align)
    Text(stringResource(point.hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align)
}
