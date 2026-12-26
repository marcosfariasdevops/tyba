package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlsAutoHide
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerNotice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.shownVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dragLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/** What the one panel over the video shows. The chapters and the queue have the side panel instead outside fullscreen and theater. */
enum class PlayerDrawerTab { TRACKS, SPEED, OPTIONS, CHAPTERS, QUEUE }

const val SEEK_STEP_MS = 10_000L
private const val FLASH_MS = 500L
private const val SEEK_BADGE_MS = 800L
private const val FEEDBACK_MS = 1200L

/** What the expanded player's snackbar shows; the screen picks the words. */
sealed interface PlayerSnack {
    /** A segment was skipped; [undo] goes back to its start. */
    class Skipped(val segment: Segment, val undo: () -> Unit) : PlayerSnack

    /** The segment can be skipped on request; [accept] skips it. */
    class AskSkip(val segment: Segment, val accept: () -> Unit) : PlayerSnack

    /** Playback failed with [message] and the screen does not already show it. */
    class Failed(val message: String) : PlayerSnack

    /** The next entry ([forward]) or the previous one could not be looked up; [retry] goes there again. */
    class EntryFailed(val forward: Boolean, val retry: () -> Unit) : PlayerSnack

    /** A screenshot went to [where], or failed when null. */
    class Screenshot(val where: String?) : PlayerSnack
    class BookmarkSaved(val atMillis: Long) : PlayerSnack
}

/**
 * The expanded player's view state and its rules, apart from rendering. Key actions, pointer input and the window go in;
 * the view state and [snacks] come out. Playback itself stays with the [PlayerUi.controller]. [scope] runs the badge
 * timers, the auto-hide timer, screenshots and bookmark saves; [watchSession] is the watch-together session now, and
 * [storeBookmark] returns once a bookmark is saved.
 */
class PlayerScreenState(
    private val player: PlayerUi,
    private val scope: CoroutineScope,
    private val onCollapse: () -> Unit,
    private val watchSession: () -> SessionControl?,
    private val storeBookmark: suspend (PlayItem, Long, String) -> Unit,
    private val now: () -> Long = TimeSource.Monotonic.markNow().let { mark -> { mark.elapsedNow().inWholeMilliseconds } },
) {
    private val controller get() = player.controller
    private val engine get() = player.platform.engine
    private val windowMode get() = player.platform.windowMode

    /** Theater hides the side panel while on, and leaves the panel's own open state as it is. */
    var theater by mutableStateOf(false)
        private set
    var showStats by mutableStateOf(false)
        private set

    /** The dialog with the languages to translate the subtitles into is up. */
    var translating by mutableStateOf(false)

    /** A press on the bar's time swapped the time left with the length. */
    var timeSwapped by mutableStateOf(false)
        private set
    var drawerTab by mutableStateOf<PlayerDrawerTab?>(null)
        private set

    /** The list the panel button brings back. */
    var lastDrawerTab by mutableStateOf(PlayerDrawerTab.QUEUE)
        private set
    var controlsLocked by mutableStateOf(false)
        private set
    var holdSpeedActive by mutableStateOf(false)
        private set
    var holdSpeedTarget by mutableFloatStateOf(2f)
        private set
    var hudFeedback by mutableStateOf<String?>(null)
        private set

    private var speedBeforeHold: Float? = null
    private var holdSession: SessionControl? = null

    // why: a screen reader or keyboard focus in progress must not lose its control to the auto-hide
    var controlsFocused by mutableStateOf(false)

    /** How far over the video's edge the control bar reaches, once it is measured. */
    var barTop by mutableStateOf(HUD_BAR + HUD_INSET_FULLSCREEN)

    // why: the last pointer decides what a tap on the video means, so a touchscreen laptop or a phone with a mouse each get their own
    var touch by mutableStateOf(false)
        private set

    /** The volume a drag on the video is setting, while one is in progress. */
    var dragVolume by mutableStateOf<Float?>(null)
        private set

    /** The brightness a drag on the video is setting, while one is in progress. */
    var dragBrightness by mutableStateOf<Float?>(null)
        private set

    /** The play or pause badge after a click: true for play. */
    var flash by mutableStateOf<Boolean?>(null)
        private set

    /** The double-tap seek total in ms, shown on its side while taps keep coming. */
    var seekBadge by mutableStateOf<Long?>(null)
        private set

    /** Where the bookmark being noted sits; the note dialog is up while set. */
    var bookmarkAt by mutableStateOf<Long?>(null)
        private set

    private var autoHide by mutableStateOf(ControlsAutoHide())
    val controlsShown: Boolean get() = autoHide.shown

    private val own = MutableSharedFlow<PlayerSnack>(extraBufferCapacity = 16)

    /** Everything the snackbar shows: the controller's notices and this screen's own results. */
    val snacks: Flow<PlayerSnack> = merge(controller.notices.mapNotNull(::snackFor), own)

    private var flashJob: Job? = null
    private var seekJob: Job? = null
    private var hideJob: Job? = null
    private var feedbackJob: Job? = null

    /** A key action: the controller's first; what it leaves belongs to the window and this screen. */
    fun perform(a: PlayerAction) {
        if (!controller.perform(a)) {
            when (a) {
                PlayerAction.ToggleFullscreen -> toggleFullscreen()
                PlayerAction.ToggleTheater -> toggleTheater()
                PlayerAction.Screenshot -> shoot()
                PlayerAction.ToggleStats -> toggleStats()
                PlayerAction.AddBookmark -> addBookmark()
                else -> {}
            }
        }
    }

    /** Back or Escape: unlocks controls, else closes the overlay drawer, then leaves fullscreen, then collapses the player. */
    fun collapse() {
        if (controlsLocked) {
            unlockControls()
        } else if (drawerTab != null) {
            drawerTab = null
        } else if (windowMode.fullscreen.value) {
            windowMode.setFullscreen(false)
        } else {
            onCollapse()
        }
    }

    fun lockControls() {
        controlsLocked = true
        translating = false
        drawerTab = null
        endHoldSpeed()
        poke()
    }

    fun unlockControls() {
        controlsLocked = false
        poke()
    }

    /** The audio page took the video page's place: it has no lock and no drawer, so neither may take its first Collapse or Escape. */
    fun leaveVideo() {
        controlsLocked = false
        drawerTab = null
        translating = false
    }

    fun startHoldSpeed(enabled: Boolean) {
        if (!enabled || controlsLocked || holdSpeedActive || controller.nowPlaying.value?.live == true || !engine.state.value.playing) return
        val session = watchSession()
        val cur = session?.state?.value?.speed?.toFloat() ?: engine.state.value.speed
        val target = if (cur < 2f) 2f else 3f
        speedBeforeHold = cur
        holdSession = session
        holdSpeedTarget = target
        holdSpeedActive = true
        controller.setTemporarySpeed(target)
    }

    fun endHoldSpeed() {
        if (!holdSpeedActive) return
        val restore = speedBeforeHold ?: 1f
        if (holdSession === watchSession()) controller.setTemporarySpeed(restore)
        holdSession = null
        speedBeforeHold = null
        holdSpeedActive = false
    }

    fun showFeedback(message: String) {
        hudFeedback = message
        feedbackJob?.cancel()
        feedbackJob = scope.launch {
            delay(FEEDBACK_MS)
            hudFeedback = null
        }
    }

    fun toggleFullscreen() = windowMode.setFullscreen(!windowMode.fullscreen.value)
    fun toggleTheater() {
        theater = !theater
        translating = false
        if (!theater && !windowMode.fullscreen.value) closeList()
    }

    fun swapTime() {
        timeSwapped = !timeSwapped
    }

    fun openDrawer(tab: PlayerDrawerTab) {
        drawerTab = tab
        if (tab.isList) lastDrawerTab = tab
        translating = false
    }

    fun toggleDrawer(tab: PlayerDrawerTab) {
        if (drawerTab == tab) drawerTab = null else openDrawer(tab)
    }

    fun closeDrawer() {
        drawerTab = null
    }

    /** Closes the chapters or the queue, which the side panel shows from here on; the other panels stay. */
    fun closeList() {
        if (drawerTab?.isList == true) drawerTab = null
    }

    /** The tab the panel should switch to, set by [showTab] and cleared by the panel once it has switched. */
    var requestedTab by mutableStateOf<PanelTab?>(null)
        private set

    /** Switches the panel to [tab]; for a seek by chapter the screen asks only while the panel is open, so a closed panel stays closed. */
    fun showTab(tab: PanelTab) {
        requestedTab = tab
    }

    fun tabShown() {
        requestedTab = null
    }
    fun toggleStats() {
        showStats = !showStats
    }

    /** Opens the note dialog at the current position, unless the item is live, loading or failed. */
    fun addBookmark() {
        // why: the spot is the position when the button or key is pressed, not when the dialog is confirmed
        if (controller.nowPlaying.value?.let { !it.live && !it.loading && it.error == null } == true) bookmarkAt = engine.state.value.positionMillis
    }

    /** Saves a bookmark on [item] at [atMillis] with [note]; the dialog closes on its own. */
    fun saveBookmark(item: PlayItem, atMillis: Long, note: String) {
        scope.launch {
            storeBookmark(item, atMillis, note)
            own.emit(PlayerSnack.BookmarkSaved(atMillis))
        }
    }

    fun dismissBookmark() {
        bookmarkAt = null
    }

    fun shoot() {
        scope.launch { own.emit(PlayerSnack.Screenshot(player.platform.screenshots.save())) }
    }

    /** A key press or pointer event: keeps the controls up. */
    fun poke() = updateAutoHide(autoHide.interact(now()))

    /** Call when playback, [translating], [drawerTab] or [controlsFocused] changes. */
    fun syncAutoHide(playing: Boolean) = updateAutoHide(autoHide.inputs(playing, translating || drawerTab != null, controlsFocused, now()))

    /** A pointer event on the video; [touch] says whether it came from a touchscreen, null when it carries no pointer. */
    fun pointer(touch: Boolean?) {
        touch?.let { this.touch = it }
        // why: a touch-down that showed the controls made the tap right after it hide them again (#96)
        if (touch == true) updateAutoHide(autoHide.press(now())) else poke()
    }

    // why: the convention of YouTube and most web players: a click plays or pauses and a double-click toggles fullscreen; a tap on touch shows or hides the controls
    fun tap() {
        if (controlsLocked) {
            updateAutoHide(autoHide.tap(engine.state.value.playing, now()))
            return
        }
        val playing = engine.state.value.playing
        if (touch) {
            updateAutoHide(autoHide.tap(playing, now()))
        } else {
            flash = !playing
            flashJob?.cancel()
            flashJob = scope.launch {
                delay(FLASH_MS)
                flash = null
            }
            controller.togglePlay()
        }
    }

    /** A double tap on the [forward] or back half; seeks on touch when [seekGesture] is on. */
    fun doubleTap(forward: Boolean, seekGesture: Boolean) {
        if (controlsLocked) return
        if (!touch) {
            toggleFullscreen()
        } else if (seekGesture) {
            val step = if (forward) SEEK_STEP_MS else -SEEK_STEP_MS
            controller.seekBy(step)
            // why: repeated double-taps on one side add up in the badge, as on YouTube
            seekBadge = seekBadge.let { if (it != null && (it > 0) == forward) it + step else step }
            seekJob?.cancel()
            seekJob = scope.launch {
                delay(SEEK_BADGE_MS)
                seekBadge = null
            }
        }
    }

    /** A volume drag by [fraction] of the video's height; [system] moves the system's volume, where there is one, with the player at 100%. */
    fun dragVolume(fraction: Float, system: Boolean = false) {
        val levels = player.platform.levels
        val systemLevel = if (system) levels.systemVolume() else null
        val v = dragLevel(dragVolume ?: systemLevel ?: shownVolume(engine.state.value), fraction)
        dragVolume = v
        if (systemLevel == null) {
            controller.setVolume(v)
        } else {
            if (shownVolume(engine.state.value) != 1f) controller.setVolume(1f)
            levels.setSystemVolume(v)
        }
    }

    /** A brightness drag by [fraction] of the video's height; [system] writes the system's brightness where the app may. */
    fun dragBrightness(fraction: Float, system: Boolean = false) {
        val levels = player.platform.levels
        val v = dragLevel(dragBrightness ?: levels.brightness(system), fraction)
        dragBrightness = v
        levels.setBrightness(v, system)
    }

    fun endLevelDrag() {
        dragVolume = null
        dragBrightness = null
    }

    private fun updateAutoHide(next: ControlsAutoHide) {
        val before = autoHide.hideAt
        autoHide = next
        val at = next.hideAt
        if (at == before && hideJob?.isActive == true) return
        hideJob?.cancel()
        hideJob = at?.let {
            scope.launch {
                delay(it - now())
                autoHide = autoHide.tick(it)
            }
        }
    }

    /** What the snackbar shows for a controller notice: undo for a skip, accept for an offer, and a failure the screen does not already show. */
    fun snackFor(n: PlayerNotice): PlayerSnack? = when (n) {
        is PlayerNotice.Skipped -> PlayerSnack.Skipped(n.segment) { controller.undoSkip(n.segment) }

        is PlayerNotice.AskSkip -> PlayerSnack.AskSkip(n.segment) { controller.acceptSkip(n.segment) }

        is PlayerNotice.Failed -> if (controller.nowPlaying.value?.error != n.message) PlayerSnack.Failed(n.message) else null

        is PlayerNotice.EntryFailed -> {
            val item = controller.nowPlaying.value?.item
            PlayerSnack.EntryFailed(n.forward) {
                // why: another item may play by the time it is pressed, and going on from that one was not asked for
                if (controller.nowPlaying.value?.item == item) scope.launch { if (n.forward) controller.next() else controller.previous(restarts = false) }
            }
        }
    }
}
