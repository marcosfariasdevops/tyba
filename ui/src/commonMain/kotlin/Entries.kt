package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.EpisodeRef
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** An episode number as a source shows it: 3.0 is "3", 12.5 stays "12.5". */
internal fun episodeNumberText(n: Double): String = if (n % 1.0 == 0.0 && n >= Long.MIN_VALUE && n <= Long.MAX_VALUE) n.toLong().toString() else n.toString()

/** "S2 E5", "E5" or "S2" by what the source gave; null when it gave neither. */
@Composable
internal fun episodeLabel(season: Int?, number: Double?): String? = when {
    season != null && number != null -> stringResource(Res.string.episode_label_se, season, episodeNumberText(number))
    number != null -> stringResource(Res.string.episode_label_e, episodeNumberText(number))
    season != null -> stringResource(Res.string.episode_label_s, season)
    else -> null
}

/** "Series title · S2 E5" for an episode of [ref]. */
@Composable
internal fun episodeMeta(ref: EpisodeRef): String = listOfNotNull(ref.seriesTitle, episodeLabel(ref.season, ref.number)).joinToString(" · ")

/** The line under an item's title: an episode names its series and place, anything else its creator. */
@Composable
internal fun creatorLine(item: PlayItem): String? = item.episode?.let { episodeMeta(it) } ?: item.creatorName
