package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ad_close
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ad_closes_in
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAds
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdAsked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdShown
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdShownBy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import org.jetbrains.compose.resources.stringResource

/** How the video stands that an ad goes over: whether it may have one, how much its [controls] take of it, and whether a panel is open. */
@Immutable
internal class VideoAdStage(
    val allowed: Boolean,
    val plays: Boolean,
    val controls: Boolean,
    val locked: Boolean,
    /** How far over the video's edge the control bar reaches while it is up. */
    val barTop: Dp,
    /** On a phone on its side. */
    val onSide: Boolean,
    val panelOpen: Boolean,
)

/** The room that an ad has over the video, from each edge. */
private class Room(val top: Dp, val bottom: Dp, val start: Dp, val width: Dp, val under: Boolean)

/**
 * The ads over a video in fullscreen, at the bottom left and above the control bar while that is up. With the controls on a phone on its side they go under the
 * title, beside the transport. Their times count only while the video plays, the person asks nothing of the ad, and it can be seen: what leaves it no room,
 * as a phone's panel does, makes it wait. [onFocusGone] is called when it goes with the keyboard's focus.
 */
@Composable
internal fun VideoAdOverlay(ads: VideoAds, links: LinkEvents, stage: VideoAdStage, onFocusGone: () -> Unit) {
    val shown by ads.shown.collectAsStateWithLifecycle()
    val asked = remember(ads) { AdAsked() }
    var focused by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val free = roomFor(stage, maxWidth, maxHeight)
        // why: a dialog of the ad is not to go from under the person because the controls came up and left the ad too little room
        var last by remember { mutableStateOf(free) }
        val room = free ?: last.takeIf { asked.now }
        SideEffect(room) { last = room }
        val watched = stage.plays && room != null && !asked.now
        LifecycleStartEffect(ads, watched) {
            ads.watched(watched)
            onStopOrDispose { ads.watched(false) }
        }
        val now = shown?.takeIf { room != null }
        // why: once the box is gone it has lost the focus already, so this is read while it goes
        val focusGoes = now == null && focused
        SideEffect(focusGoes) {
            if (focusGoes) {
                focused = false
                onFocusGone()
            }
        }
        if (now != null && room != null) {
            val place = Modifier.align(if (room.under) Alignment.TopStart else Alignment.BottomStart)
                .padding(start = room.start, top = room.top, end = HUD_INSET, bottom = room.bottom)
                .widthIn(max = room.width)
                .onFocusChanged { focused = it.hasFocus }
            VideoAdBox(AdShown(now.ad, ads, links, asked), now.closesIn, ads::close, small = room.width < NAMES_SOURCE, locked = stage.locked, place)
        }
    }
}

/** The room for an ad on a video of [width] by [height], or null while there is too little. */
private fun roomFor(stage: VideoAdStage, width: Dp, height: Dp): Room? {
    val narrow = !paneSizeClass(width).atLeastMedium
    if (!stage.allowed || (narrow && stage.panelOpen)) return null
    val sideways = stage.onSide && !narrow
    val bar = stage.barTop.takeIf { stage.controls && !stage.locked }
    // why: on a phone the transport stands over the middle of the picture
    val beside = if (sideways && bar != null) (width - TRANSPORT_WIDTH) / 2 - Spacing.sm else width - HUD_INSET
    val most = if (sideways) SIDE_WIDTH else WIDTH
    val start = if (sideways) (beside - most).coerceIn(HUD_INSET, SIDE_START) else HUD_INSET_FULLSCREEN
    val top = when {
        bar == null -> HUD_INSET
        sideways -> SIDE_TOP
        narrow -> height / 2 + TRANSPORT_HALF
        else -> UNDER_TITLE
    }
    val bottom = when {
        bar != null -> bar + if (sideways || narrow) Spacing.sm else HUD_INSET_FULLSCREEN
        stage.controls && !sideways && width / 2 - UNLOCK_HALF < start + WIDTH -> OVER_UNLOCK
        sideways -> SIDE_BOTTOM
        else -> HUD_INSET_FULLSCREEN
    }
    return Room(top, bottom, start, minOf(most, beside - start), under = sideways && bar != null).takeIf { it.width >= LEAST_WIDTH && height - top - bottom >= LEAST_HEIGHT }
}

/** The ad; [locked] controls leave only what there is to read, as nothing on the video answers a tap then. */
@Composable
private fun VideoAdBox(shown: AdShown, closesIn: Int, onClose: () -> Unit, small: Boolean, locked: Boolean, modifier: Modifier) = Column(modifier.then(if (locked) Modifier.background(hudGround(), MaterialTheme.shapes.large) else Modifier.floats(MaterialTheme.shapes.large)).testTag("video-ad")) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = Spacing.lg, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        AdBadge(shown.ad)
        if (small) Spacer(Modifier.weight(1f)) else AdShownBy(shown.ad, Modifier.padding(horizontal = Spacing.sm).weight(1f))
        if (!locked) {
            AdMenu(shown)
            if (closesIn > 0) CloseCountdown(closesIn) else IconAction(Icons.Default.Close, stringResource(PlayerRes.string.player_ad_close), onClose)
        }
    }
    // why: large text on a low screen has no room for all of a long ad, whose button and menu stay in reach
    Column(Modifier.weight(1f, fill = false).then(if (locked) Modifier else Modifier.verticalScroll(rememberScrollState()))) {
        AdWords(shown, onScreen = true, Modifier.padding(horizontal = Spacing.lg))
    }
    if (locked) Spacer(Modifier.height(Spacing.lg)) else AdButton(shown, Modifier.padding(horizontal = Spacing.lg, vertical = if (small) Spacing.xs else Spacing.sm), icon = false)
}

/** The seconds until the ad can be closed, where its close button comes. */
@Composable
private fun CloseCountdown(seconds: Int) {
    val label = stringResource(PlayerRes.string.player_ad_closes_in, seconds)
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = COUNTDOWN_GROUND), CircleShape), contentAlignment = Alignment.Center) {
            Text(seconds.toString(), Modifier.clearAndSetSemantics { contentDescription = label }.testTag("video-ad-seconds"), style = MaterialTheme.typography.labelMedium)
        }
    }
}

private val WIDTH = 344.dp

/** From here on the header has room for who shows the ad. */
private val NAMES_SOURCE = 300.dp
private val SIDE_WIDTH = 226.dp

/** What a box needs for its header, a line of each text and its button. */
private val LEAST_WIDTH = 180.dp
private val LEAST_HEIGHT = 144.dp

/** The transport over the picture on a phone: its width on its side, and half its height with some space upright. */
private val TRANSPORT_WIDTH = 304.dp
private val TRANSPORT_HALF = 44.dp

/** Clear of the title over it, and of the Unlock button under it. */
private val UNDER_TITLE = 88.dp
private val OVER_UNLOCK = 72.dp

/** Half the width of the Unlock button, which stands in the middle under the picture. */
private val UNLOCK_HALF = 88.dp

/** On a phone on its side: clear of the camera, of the title over it and of the subtitles under it. */
private val SIDE_START = 32.dp
private val SIDE_TOP = 73.dp
private val SIDE_BOTTOM = 50.dp
private const val COUNTDOWN_GROUND = 0.14f
