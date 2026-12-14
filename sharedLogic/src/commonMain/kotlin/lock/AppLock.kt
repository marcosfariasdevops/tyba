package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// why: ADR 0012, the lock belongs to this device, and backups skip device.* keys
public val AppLockPref: Pref<Boolean> = boolPref("device.lock.enabled", PrefScope.DEVICE, false)
public val LockTimeoutPref: Pref<LockTimeout> = enumPref("device.lock.timeout", PrefScope.DEVICE, LockTimeout.ONE_MINUTE)

/** How long the app may be away before it locks. */
public enum class LockTimeout(public val millis: Long) {
    IMMEDIATELY(0),
    ONE_MINUTE(60_000),
    FIVE_MINUTES(300_000),
    FIFTEEN_MINUTES(900_000),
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
         * An [AppLock] that follows [library]'s settings. With [needsSecret] (the desktop) it stays off until a PIN or password is
         * stored, so a lock with no way to open it never shows.
         */
        public fun following(library: Library, scope: CoroutineScope, needsSecret: Boolean): AppLock {
            val lock = AppLock(scope, library.clock)
            scope.launch {
                combine(library.prefs.pref(AppLockPref), library.prefs.pref(LockTimeoutPref), library.prefs.pref(LockSecretPref)) { on, timeout, secret ->
                    (on && (!needsSecret || secret != null)) to timeout
                }.collect { (on, timeout) -> lock.configure(on, timeout) }
            }
            return lock
        }
    }
}
