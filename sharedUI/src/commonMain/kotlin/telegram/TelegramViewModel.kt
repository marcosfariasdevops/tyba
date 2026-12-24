package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramStep
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How the person signs in. */
internal enum class SignInWay { QR_CODE, PHONE }

/** What the Telegram page shows (docs/telegram.md). */
@Immutable
internal sealed interface TelegramPage {
    data object Loading : TelegramPage

    /** This platform has no Telegram client. */
    data object Unavailable : TelegramPage

    /** The form of the person's API key; [stored] once there is one to change or remove, [signedIn] when changing it signs out. */
    data class Key(val stored: Boolean, val signedIn: Boolean) : TelegramPage

    /** The statement and the first step of the sign-in; [link] is the QR code's. */
    data class Connect(val link: String?, val endedElsewhere: Boolean) : TelegramPage {
        // why: whoever opens the link is signed in
        override fun toString(): String = "Connect"
    }

    data class Code(val step: TelegramStep.Code) : TelegramPage

    data class Password(val hint: String) : TelegramPage {
        override fun toString(): String = "Password"
    }

    /** Telegram asks for something only its own app does. */
    data object Unsupported : TelegramPage

    data class Account(val name: String, val picked: Int, val keyId: Int?) : TelegramPage {
        override fun toString(): String = "Account"
    }
}

/** The Telegram page's state: the [page], and what the last request to Telegram came to. */
@Immutable
internal data class TelegramUiState(
    val page: TelegramPage = TelegramPage.Loading,
    /** Null until the page chose how to begin. */
    val way: SignInWay? = null,
    val busy: Boolean = false,
    val refusal: TelegramRefusal? = null,
    /** Telegram takes no other try for this many seconds. */
    val waitSeconds: Long? = null,
    /** The sign-out did not reach Telegram, which still lists the session. */
    val untold: Boolean = false,
    /** This device has no store for secrets, so the key and the sign-in are plain text. */
    val plainText: Boolean = false,
) {
    /** Whether a request may go now. */
    val ready: Boolean get() = !busy && waitSeconds == null
}

/** What the person types. It lives as long as the page and never in a saved state, which the system writes to disk. */
@Stable
internal class TelegramForm {
    var keyId by mutableStateOf("")
    var keyHash by mutableStateOf("")

    /** The two values were sent once and cannot be a key, so their fields say what is wrong. */
    var keyChecked by mutableStateOf(false)

    /** The country of [phone] (ISO 3166), or null before one is known. */
    var region by mutableStateOf<String?>(null)
    var phone by mutableStateOf("")
    var code by mutableStateOf("")
    var password by mutableStateOf("")

    /** The number as Telegram takes it, or null while it cannot be one. */
    val number: String? get() = internationalNumber(region, phone)

    fun forget() {
        keyHash = ""
        keyChecked = false
        code = ""
        password = ""
    }
}

/** What the Telegram page does, as plain functions (docs/ui.md). */
internal class TelegramEvents(
    val onSaveKey: () -> Unit,
    val onRemoveKey: () -> Unit,
    val onEditKey: () -> Unit,
    /** A field changed, so what was refused about it no longer holds. */
    val onEdit: () -> Unit,
    /** Picks how to begin; a QR code is asked for at once. */
    val onWay: (SignInWay) -> Unit,
    val onSendNumber: () -> Unit,
    val onSendCodeAgain: () -> Unit,
    val onCheckCode: () -> Unit,
    val onCheckPassword: () -> Unit,
    /** Gives the sign-in up, or closes the key's form. */
    val onStepBack: () -> Unit,
    val onSignOut: () -> Unit,
)

/** The account's page over [telegram]: the key, the sign-in and the connected account. The sign-in runs in here, so leaving the page gives it up. */
internal class TelegramViewModel(private val telegram: Telegram, private val prefs: PrefStore, private val clock: () -> Long) : ViewModel() {
    private data class Asking(
        val way: SignInWay? = null,
        val busy: Boolean = false,
        val refusal: TelegramRefusal? = null,
        val waitSeconds: Long? = null,
        val untold: Boolean = false,
        val editingKey: Boolean = false,
    )

    private val asking = MutableStateFlow(Asking())
    private val signInRefusal = MutableStateFlow<TelegramRefusal?>(null)
    private var signIn: Job? = null
    private var request: Job? = null
    private var waiting: Job? = null

    val form: TelegramForm = TelegramForm()

    val uiState: StateFlow<TelegramUiState> = combine(telegram.state, telegram.picks, prefs.pref(TelegramKeyPref), asking, prefs.secretState) { state, picks, key, now, secrets ->
        TelegramUiState(pageOf(state, picks.size, key, now.editingKey), now.way, now.busy, now.refusal, now.waitSeconds, now.untold, secrets.store == SecretStore.PLAIN)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), TelegramUiState())

    val events: TelegramEvents = TelegramEvents(::saveKey, ::removeKey, ::editKey, ::edited, ::begin, ::sendNumber, ::sendCodeAgain, ::checkCode, ::checkPassword, ::stepBack, ::signOut)

    private fun pageOf(state: TelegramState, picked: Int, key: TelegramKey?, editingKey: Boolean): TelegramPage = when {
        state == TelegramState.Unavailable -> TelegramPage.Unavailable
        editingKey || state == TelegramState.NeedsKey -> TelegramPage.Key(stored = key != null, signedIn = state is TelegramState.SignedIn)
        state is TelegramState.SignedIn -> TelegramPage.Account(state.account.name, picked, key?.id)
        state is TelegramState.SignedOut -> TelegramPage.Connect(null, state.endedElsewhere)
        state is TelegramState.SigningIn -> pageOf(state.step)
        else -> TelegramPage.Loading
    }

    private fun pageOf(step: TelegramStep): TelegramPage = when (step) {
        is TelegramStep.QrCode -> TelegramPage.Connect(step.link, endedElsewhere = false)
        is TelegramStep.Code -> TelegramPage.Code(step)
        is TelegramStep.Password -> TelegramPage.Password(step.hint)
        TelegramStep.Unsupported -> TelegramPage.Unsupported
        TelegramStep.Starting, TelegramStep.PhoneOrQrCode, TelegramStep.SignedIn, TelegramStep.Over, TelegramStep.Stopped -> TelegramPage.Connect(null, endedElsewhere = false)
    }

    private fun saveKey() {
        val key = TelegramKey.of(form.keyId, form.keyHash)
        if (key == null) {
            form.keyChecked = true
            return
        }
        ask {
            giveUp()
            val told = telegram.setKey(key)
            asking.update { it.copy(editingKey = false, way = null, untold = !told) }
        }
    }

    private fun removeKey() = ask {
        giveUp()
        val told = telegram.setKey(null)
        form.forget()
        form.keyId = ""
        asking.update { it.copy(editingKey = false, way = null, untold = !told) }
    }

    private fun editKey() {
        viewModelScope.launch {
            form.forget()
            form.keyId = prefs.pref(TelegramKeyPref).first()?.id?.toString().orEmpty()
            asking.update { it.copy(editingKey = true, refusal = null) }
        }
    }

    private fun edited() = asking.update { if (it.waitSeconds == null) it.copy(refusal = null) else it }

    private fun begin(way: SignInWay) {
        asking.update { it.copy(way = way, refusal = null) }
        if (way != SignInWay.QR_CODE) return
        ask(signingIn = true) {
            // why: the code Telegram gave stays good while the person looks at the phone number's fields
            if (telegram.state.first().step() !is TelegramStep.QrCode) telegram.askQrCode()
            // why: the code comes a moment after the answer, and the page would offer to ask again meanwhile
            withTimeoutOrNull(QR_CODE_WAIT) { telegram.state.first { it.step() != TelegramStep.PhoneOrQrCode } }
        }
    }

    private fun TelegramState.step(): TelegramStep? = (this as? TelegramState.SigningIn)?.step

    private fun sendNumber() {
        val number = form.number ?: return
        form.code = ""
        ask(signingIn = true) { telegram.sendPhoneNumber(number) }
    }

    private fun sendCodeAgain() = ask { telegram.sendCodeAgain() }

    private fun checkCode() = ask { telegram.checkCode(form.code.filter { it.isDigit() }) }

    private fun checkPassword() = ask { telegram.checkPassword(form.password) }

    private fun stepBack() {
        request?.cancel()
        val editing = asking.value.editingKey
        asking.update { it.copy(editingKey = false, refusal = null, busy = false, way = if (editing) it.way else SignInWay.PHONE) }
        form.forget()
        if (!editing) signIn?.cancel()
    }

    private fun signOut() = ask {
        val told = telegram.signOut()
        // why: a new QR code would ask Telegram for a sign-in right after the person ended one
        asking.update { it.copy(untold = !told, way = SignInWay.PHONE) }
    }

    /** Runs one request after the one before it, and keeps what Telegram refused. With [signingIn] a sign-in starts first unless one runs. */
    private fun ask(signingIn: Boolean = false, block: suspend () -> Unit) {
        if (asking.value.waitSeconds != null) return
        val before = request
        request = viewModelScope.launch {
            before?.cancelAndJoin()
            asking.update { it.copy(busy = true, refusal = null, untold = false) }
            try {
                if (signingIn) awaitSignIn()
                block()
            } catch (e: TelegramException) {
                refused(e.refusal)
            } catch (_: IOException) {
                refused(TelegramRefusal.Other)
            } finally {
                asking.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun awaitSignIn() {
        if (signIn?.isActive != true) {
            // why: a sign-in given up still deletes its files, and the next one starts from none
            signIn?.join()
            signInRefusal.value = null
            signIn = viewModelScope.launch { runSignIn() }
        }
        combine(telegram.state, signInRefusal) { state, refusal -> state to refusal }.first { (state, refusal) ->
            refusal != null || state is TelegramState.SignedIn || (state is TelegramState.SigningIn && state.step != TelegramStep.Starting)
        }
        signInRefusal.value?.let { throw TelegramException(it) }
    }

    private suspend fun runSignIn() {
        try {
            telegram.signIn()
            form.forget()
        } catch (e: TelegramException) {
            signInEnded(e.refusal)
        } catch (_: IOException) {
            signInEnded(TelegramRefusal.Other)
        }
    }

    private fun signInEnded(refusal: TelegramRefusal) {
        signInRefusal.value = refusal
        refused(refusal)
    }

    private suspend fun giveUp() {
        signIn?.cancelAndJoin()
    }

    private fun refused(refusal: TelegramRefusal) {
        asking.update { it.copy(refusal = refusal, editingKey = it.editingKey || refusal == TelegramRefusal.Key) }
        // why: the library keeps the key it started with, so another one needs a new sign-in
        if (refusal == TelegramRefusal.Key) signIn?.cancel()
        if (refusal is TelegramRefusal.TooMany) refusal.wait?.let(::holdFor)
    }

    private fun holdFor(wait: Duration) {
        waiting?.cancel()
        val until = clock() + wait.inWholeMilliseconds
        asking.update { it.copy(waitSeconds = wait.inWholeSeconds) }
        waiting = viewModelScope.launch {
            while (true) {
                // why: rounded up, so the last second still shows as one
                val left = (until - clock() + 999) / 1000
                asking.update { it.copy(waitSeconds = left.takeIf { s -> s > 0 }, refusal = if (left > 0) it.refusal else null) }
                if (left <= 0) break
                delay(1.seconds)
            }
        }
    }

    private companion object {
        // why: a rotation keeps the page's state, and nothing else reads it once the page is gone
        const val STOP_AFTER_MILLIS = 5_000L
        val QR_CODE_WAIT = 5.seconds
    }
}
