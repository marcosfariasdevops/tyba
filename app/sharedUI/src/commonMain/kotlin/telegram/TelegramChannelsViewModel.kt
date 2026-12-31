package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramChannelDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.IOException

/** One channel of the picker, with its [pick] while it is chosen. */
@Immutable
internal data class ChannelRowUi(val id: Long, val title: String, val pick: TelegramPick?) {
    // why: which channels a person follows must not reach a log line
    override fun toString(): String = "ChannelRowUi"
}

/** The picker's state: null [rows] while the account's channels load, or [refusal] when they did not. */
@Immutable
internal data class TelegramChannelsUiState(val rows: List<ChannelRowUi>? = null, val refusal: TelegramRefusal? = null) {
    val chosen: Int get() = rows.orEmpty().count { it.pick != null }
}

/** The account's channels over [telegram], to pick from (docs/telegram.md). */
internal class TelegramChannelsViewModel(private val telegram: Telegram) : ViewModel() {
    private sealed interface Loaded {
        data object No : Loaded

        class Channels(val all: List<TelegramChannel>) : Loaded

        class Refused(val refusal: TelegramRefusal) : Loaded
    }

    private val loaded = MutableStateFlow<Loaded>(Loaded.No)
    private var loading: Job? = null
    private val details = mutableMapOf<Long, TelegramChannelDetails>()

    // why: each row on screen asks for its own, and a fast scroll must not send Telegram a burst it answers with a wait
    private val atOnce = Semaphore(DETAILS_AT_ONCE)

    val uiState: StateFlow<TelegramChannelsUiState> = combine(loaded, telegram.picks) { now, picks ->
        when (now) {
            Loaded.No -> TelegramChannelsUiState()
            is Loaded.Refused -> TelegramChannelsUiState(refusal = now.refusal)
            is Loaded.Channels -> TelegramChannelsUiState(now.all.map { c -> ChannelRowUi(c.id, c.title, picks.firstOrNull { it.id == c.id }) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), TelegramChannelsUiState())

    init {
        load()
    }

    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            loaded.value = Loaded.No
            loaded.value = try {
                val picks = telegram.picks.first()
                val all = telegram.channels()
                val chosen = picks.map { p -> all.firstOrNull { it.id == p.id } ?: TelegramChannel(p.id, p.title) }
                // why: the chosen ones first, those the account left included, so each can be turned off; the order then holds while the switches change
                Loaded.Channels((chosen + all).distinctBy { it.id })
            } catch (e: TelegramException) {
                Loaded.Refused(e.refusal)
            } catch (_: IOException) {
                Loaded.Refused(TelegramRefusal.Other)
            }
        }
    }

    fun choose(row: ChannelRowUi, chosen: Boolean) = change { if (chosen) telegram.pick(TelegramPick(row.id, row.title)) else telegram.unpick(row.id) }

    fun show(pick: TelegramPick) = change { telegram.pick(pick) }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (_: IOException) {
                // why: the account was signed out meanwhile, and its channels with it
                loaded.value = Loaded.Refused(TelegramRefusal.Other)
            }
        }
    }

    /** The picture and the subscribers of one row, or null when Telegram does not say. */
    suspend fun detailsOf(id: Long): TelegramChannelDetails? = details[id] ?: try {
        atOnce.withPermit { telegram.channelDetails(id) }.also { details[id] = it }
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val DETAILS_AT_ONCE = 4
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
