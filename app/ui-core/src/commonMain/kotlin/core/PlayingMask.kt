package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mayName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.stringResource

/**
 * Whether a player that stands over the app's tabs or over a page (the mini players, the reader's player bar) masks [n] (docs/ui.md, "SFW toggle").
 * One the gate hides is masked and not left out, since what sounds must stay in reach of pause and close. The open player shows [n] all the same, but its item menu and its row of the episodes go by this, and so does what it lets AI translate.
 */
@Composable
@ReadOnlyComposable
fun playingMasked(n: NowPlaying): Boolean = !LocalContentGate.current.mayName(n)

/** The picture of what plays in a mini player: the video itself, or the cover of a sound; under [PlayingCovered] while the content gate masks it. */
@Composable
fun PlayingPicture(player: PlayerUi, n: NowPlaying, modifier: Modifier = Modifier) {
    val masked = playingMasked(n)
    Box(modifier) {
        if (!n.audioOnly) {
            // why: the desktop renderer needs a composed surface to keep drawing video, so a masked one is covered and not left out
            player.platform.VideoSurface(Modifier.matchParentSize())
        } else if (!masked) {
            AsyncImage(rememberBranded(n.item).thumbnail?.let { sourceImageModel(LocalPlatformContext.current, it, n.item.source) }, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Crop)
        }
        if (masked) PlayingCovered(Modifier.matchParentSize())
    }
}

/** What stands where a masked player's picture would be. It is opaque: a video under a blur still tells what it shows, and not every device draws the blur. */
@Composable
fun PlayingCovered(modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest).testTag("playing-covered"), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.VisibilityOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The title and creator line of what plays in a mini player, in dots and blurred while the content gate masks it, as on a card. */
@Composable
fun PlayingLines(n: NowPlaying, titleStyle: TextStyle, modifier: Modifier = Modifier, creatorColor: Color = Color.Unspecified) {
    val masked = playingMasked(n)
    val named = rememberPlayingNames(n)
    val title = named.title
    val hidden = stringResource(CoreRes.string.sfw_blurred)
    Column(modifier) {
        Text(
            if (masked) title.masked() else title,
            if (masked) Modifier.clearAndSetSemantics { contentDescription = hidden }.sfwBlur(true) else Modifier,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = titleStyle,
        )
        creatorLine(named)?.let {
            Text(
                if (masked) it.masked() else it,
                if (masked) Modifier.clearAndSetSemantics {}.sfwBlur(true) else Modifier,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = creatorColor,
            )
        }
    }
}
