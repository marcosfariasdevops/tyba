package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import okio.Path

/**
 * What a [PlayerController] works with besides its engine: the playback settings, the resume points, what an item plays, the queue and
 * the series it moves through, the relay and tunnel an item loads through, and the watch together session it follows. Koin builds one.
 */
public class PlayerParts(
    internal val prefs: PrefStore,
    internal val device: DeviceState,
    internal val history: HistoryRepository,
    internal val streams: StreamRepository,
    internal val queue: QueueRepository,
    internal val series: SeriesRepository,
    internal val sourceRelay: SourceRelay,
    internal val tunnelControl: TunnelControl,
    internal val watchTogether: WatchTogether,
    /** What the content gate covers is not sent to be translated. */
    internal val contentGate: Flow<ContentGate>,
    /** Translates the subtitles of what plays. */
    internal val subtitles: SubtitleTranslator,
    internal val http: HttpClient,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    internal val ioDispatcher: CoroutineDispatcher,
    /** [CacheDir][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir], where the subtitles go. */
    internal val cacheDir: Path,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    internal val clock: () -> Long,
)
