package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/**
 * The ads over a video in fullscreen, at the bottom left and clear of the control bar, [above] which they sit while it is up. With the controls on a phone
 * [onSide] they go under the title, beside the transport. Their times count only while the video [plays] and nothing covers them, as a phone's [panelOpen] does.
 */
@Composable
internal fun VideoAdOverlay(ads: VideoAds, links: LinkEvents, plays: Boolean, above: Dp?, onSide: Boolean, panelOpen: Boolean) {
    val shown by ads.shown.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = !paneSizeClass(maxWidth).atLeastMedium
        val covered = narrow && panelOpen
        val watched = plays && !covered
        LifecycleStartEffect(ads, watched) {
            ads.watched(watched)
            onStopOrDispose { ads.watched(false) }
        }
        val now = shown?.takeUnless { covered } ?: return@BoxWithConstraints
        val sideways = onSide && !narrow
        val place = when {
            sideways && above != null -> Modifier.align(Alignment.TopStart).padding(start = SIDE_START, top = SIDE_TOP, bottom = SIDE_BOTTOM)
            sideways -> Modifier.align(Alignment.BottomStart).padding(start = SIDE_START, top = HUD_INSET, bottom = SIDE_BOTTOM)
            else -> Modifier.align(Alignment.BottomStart).padding(HUD_INSET_FULLSCREEN).padding(bottom = above?.let { it + if (narrow) Spacing.sm else HUD_INSET_FULLSCREEN } ?: 0.dp)
        }
        VideoAdBox(AdShown(now.ad, ads, links), now.closesIn, ads::close, small = sideways, place.widthIn(max = if (sideways) SIDE_WIDTH else WIDTH))
    }
}

@Composable
private fun VideoAdBox(shown: AdShown, closesIn: Int, onClose: () -> Unit, small: Boolean, modifier: Modifier) = Column(modifier.floats(MaterialTheme.shapes.large).testTag("video-ad")) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        AdBadge(shown.ad)
        if (small) Spacer(Modifier.weight(1f)) else AdShownBy(shown.ad, Modifier.padding(horizontal = Spacing.sm).weight(1f))
        AdMenu(shown)
        if (closesIn > 0) CloseCountdown(closesIn) else IconAction(Icons.Default.Close, stringResource(PlayerRes.string.player_ad_close), onClose)
    }
    // why: large text on a low screen has no room for all of a long ad, whose button and menu stay in reach
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        AdWords(shown, onScreen = true, Modifier.padding(horizontal = Spacing.lg))
    }
    AdButton(shown, Modifier.padding(horizontal = Spacing.lg, vertical = if (small) Spacing.xs else Spacing.sm), icon = false)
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
private val SIDE_WIDTH = 226.dp

/** On a phone on its side: clear of the camera, of the title over it and of the subtitles under it. */
private val SIDE_START = 32.dp
private val SIDE_TOP = 73.dp
private val SIDE_BOTTOM = 50.dp
private const val COUNTDOWN_GROUND = 0.14f
