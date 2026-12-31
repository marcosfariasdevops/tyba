package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Appearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.appearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.thumbnailQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.thumbnailQualityNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Handoff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrandingContext
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.autoBackupFolder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the app shell draws from the settings and the repositories (docs/ui.md): the look, the shortcuts, the DeArrow setup the cards read,
 * the Inbox's count on the Feed icon and where the floating mini-player sits.
 */
@Immutable
internal data class AppUiState(
    val look: Appearance = Appearance(),
    val keymap: Keymap = Keymap.Default,
    val deArrow: DeArrowConfig? = null,
    /** The pending Inbox groups, whatever the Feed's own filters show of them. */
    val inboxPending: Int = 0,
    val miniPlayerAnchor: MiniPlayerAnchor = MiniPlayerAnchorPref.default,
)

/** The pieces of sync and playback that handoff (ADR 0007) runs over, built into a new [Handoff] for each run. */
internal class HandoffParts(val sync: SyncService, val watchTogether: WatchTogether, val controller: PlayerController, val clock: () -> Long)

/** The parts the shell's images go through: DeArrow's [branding] lookups and the [device]'s network, which picks the thumbnail quality. */
internal class ShellImages(val branding: BrandingCache, val device: DeviceState)

/**
 * The app shell's state (docs/ui.md), over [prefs], [streams], [inbox], the installed [extensions], the content [gates] and the [images]' parts;
 * App's own, not a back stack entry's, as it lives as long as the window. Taking the toggles and moves as events keeps the shell's composables off
 * the settings store.
 */
internal class AppViewModel(
    private val prefs: PrefStore,
    streams: StreamRepository,
    inbox: InboxRepository,
    private val handoff: HandoffParts,
    extensions: ExtensionRepository,
    gates: ContentGateUseCase,
    private val images: ShellImages,
) : ViewModel() {
    // why: the stored keymap and anchor are there on the first frame (prefState), so a shortcut works and the card does not jump from the default corner
    private val keymap = prefs.prefState(ShortcutsPref)
    private val anchor = prefs.prefState(MiniPlayerAnchorPref)

    // why: each flow starts from the value the shell drew before its first answer, so one slow query does not hold back the others
    val uiState: StateFlow<AppUiState> = combine(
        prefs.appearance().onStart { emit(Appearance()) },
        keymap,
        streams.deArrowConfig().onStart { emit(null) },
        inbox.pendingGroupCount().onStart { emit(0) },
        anchor,
    ) { look, keys, deArrow, pending, at -> AppUiState(look, keys, deArrow, pending, at) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), AppUiState(keymap = keymap.value, miniPlayerAnchor = anchor.value))

    /** The app's language tag, null to follow the system; stored on the first frame, as the whole tree is drawn in it. */
    val language: StateFlow<String?> = prefs.prefState(LanguagePref)

    /** Each installed extension's manifest by id, which its texts are translated through. */
    val manifests: StateFlow<Map<String, Manifest>> = extensions.installed()
        .map { list -> list.mapNotNull { e -> runCatching { e.id to e.parsedManifest() }.getOrNull() }.toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), emptyMap())

    /**
     * The content gate every drawn item goes through (docs/library.md), kept current.
     * why: it starts from the stored limit, SFW mode and style, so the first frame already hides and blurs; the installed sources follow
     */
    val gate: StateFlow<ContentGate> = gates.followGate()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), contentGateOf(prefs.prefState(MaxContentRatingPref).value, prefs.prefState(SfwModePref).value, prefs.prefState(SfwStylePref).value, emptyList()).copy(followRatings = null))

    /** The folder automatic backups go to, the one the settings chose. */
    fun backupFolder(): AutoBackupFolder = autoBackupFolder(prefs)

    /** What the cards' DeArrow titles and thumbnails go through, with DeArrow set up as [config] (null while it is off). */
    fun branding(config: DeArrowConfig?): BrandingContext = BrandingContext(
        config,
        images.branding::get,
        { source -> prefs.thumbnailQuality(source, images.device.metered) },
        { source -> prefs.thumbnailQualityNow(source, images.device.metered.value) },
    )

    /** Turns safe-for-work mode on or off (the shortcut and the filters' switch and chip). */
    fun setSfwMode(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    /** Over a reader, tucks the player toolbar away or brings it back (docs/player.md). */
    fun toggleReaderTuck() {
        viewModelScope.launch {
            val now = prefs.prefValue(ReaderPlayerTuckPref)
            prefs.set(ReaderPlayerTuckPref, if (now == ReaderPlayerTuck.SHOWN) ReaderPlayerTuck.END else ReaderPlayerTuck.SHOWN)
        }
    }

    /** Snaps the floating mini-player to [to] and keeps it there. */
    fun moveMiniPlayer(to: MiniPlayerAnchor) {
        viewModelScope.launch { prefs.set(MiniPlayerAnchorPref, to) }
    }

    /** Runs handoff (ADR 0007) until cancelled, telling [onEvent] what it did. */
    // why: a fresh Handoff per run, as before: App runs it only while unlocked, and what it took up before a lock is not taken up again after
    suspend fun runHandoff(onEvent: suspend (HandoffEvent) -> Unit) = Handoff(handoff.sync, handoff.watchTogether, prefs, handoff.clock, handoff.controller).run(onEvent)

    private companion object {
        // why: the shell keeps collecting through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
