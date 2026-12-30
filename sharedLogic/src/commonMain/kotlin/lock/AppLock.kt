package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.keptUp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

// why: ADR 0012, the lock belongs to this device, so it never syncs and only the Secrets section of an encrypted backup carries it
public val AppLockPref: Pref<Boolean> = boolPref("device.lock.enabled", PrefScope.DEVICE, false)
public val LockTimeoutPref: Pref<LockTimeout> = enumPref("device.lock.timeout", PrefScope.DEVICE, LockTimeout.ONE_MINUTE)

/** How long the app may be away before it locks. */
public enum class LockTimeout(public val millis: Long) {
    IMMEDIATELY(0),
    ONE_MINUTE(60_000),
    FIVE_MINUTES(300_000),
    FIFTEEN_MINUTES(900_000),
}

/** Who checks that the person at this device may open the lock (ADR 0012); each app's platform module binds its own. */
public enum class LockCheck {
    /** The system asks for the device credential, and the app keeps no PIN (Android, iOS). */
    SYSTEM,

    /** The app asks for its own PIN or password (the desktop). */
    SECRET,
}

/** CHECKING: the settings are not read yet, so nothing may show. */
public enum class LockState { CHECKING, LOCKED, OPEN }

/**
 * The app lock: LOCKED at a cold start when enabled, and again when the app has been [away] for the timeout.
 * It only says whether the UI may show; it never touches playback or downloads (ADR 0012).
 */
public class AppLock(private val scope: CoroutineScope, private val now: () -> Long) {
    private val _state = MutableStateFlow(LockState.CHECKING)
    public val state: StateFlow<LockState> = _state.asStateFlow()
    private val _enabled = MutableStateFlow(false)
    public val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private var timeout = LockTimeout.ONE_MINUTE
    private var awaySince: Long? = null
    private var timer: Job? = null
    private var held: (() -> Unit)? = null

    /** The first call settles CHECKING; turning the lock on later leaves the app open, since the user is here. */
    public fun configure(enabled: Boolean, timeout: LockTimeout) {
        this.timeout = timeout
        _enabled.value = enabled
        when {
            !enabled -> {
                timer?.cancel()
                _state.value = LockState.OPEN
                release()
            }

            _state.value == LockState.CHECKING -> _state.value = LockState.LOCKED
        }
    }

    /**
     * Runs [action] now when open, else holds it until the unlock (latest wins; leaving the app again drops it).
     * Why: ADR 0012, nothing new starts from outside while locked, and what already plays keeps playing.
     */
    public fun whenOpen(action: () -> Unit) {
        if (_state.value == LockState.OPEN) {
            action()
        } else {
            held = action
        }
    }

    private fun release() {
        val action = held ?: return
        held = null
        action()
    }

    /** The app left the screen: Activity stopped, window minimised or unfocused. Repeated calls keep the first time. */
    public fun away() {
        if (awaySince != null) return
        awaySince = now()
        held = null
        if (!_enabled.value) return
        if (timeout.millis == 0L) {
            lockNow()
        } else {
            timer = scope.launch {
                delay(timeout.millis)
                lockNow()
            }
        }
    }

    // why: a frozen process may fire the timer late, so coming back checks the elapsed time too; Immediately already locked
    // on leaving, and checking again could relock after an unlock that the OS prompt delivered before onStart
    public fun back() {
        val since = awaySince ?: return
        awaySince = null
        timer?.cancel()
        if (_enabled.value && timeout.millis > 0 && now() - since >= timeout.millis) lockNow()
    }

    public fun lockNow() {
        if (_enabled.value) _state.value = LockState.LOCKED
    }

    public fun unlock() {
        if (_state.value != LockState.LOCKED) return
        _state.value = LockState.OPEN
        release()
    }

    public companion object {
        /**
         * An [AppLock] that follows the lock settings in [prefs]. Where the app asks for a PIN or password ([check]) it stays off until one is
         * stored, so a lock with no way to open it never shows.
         */
        public fun following(prefs: PrefStore, clock: () -> Long, scope: CoroutineScope, check: LockCheck): AppLock {
            val lock = AppLock(scope, clock)
            scope.launch {
                combine(prefs.pref(AppLockPref), prefs.pref(LockTimeoutPref), prefs.pref(LockSecretPref)) { on, timeout, secret ->
                    (on && (check == LockCheck.SYSTEM || secret != null)) to timeout
                }.onEach { (on, timeout) -> lock.configure(on, timeout) }.keptUp().collect()
            }
            return lock
        }
    }
}
