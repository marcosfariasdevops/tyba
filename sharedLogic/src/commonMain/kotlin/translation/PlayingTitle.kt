package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PART_SEPARATOR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** The title of what plays: as its item has it ([sent]), and as the system's own controls write it ([shown]). */
public data class PlayingTitle(public val sent: String, public val shown: String) {
    /** What to write in place of [loaded], the title the engine got for what it plays, which names the part too when the item has several; null when it is of another item. */
    public fun over(loaded: String): String? = when {
        loaded == sent -> shown
        loaded.startsWith(sent + PART_SEPARATOR) -> shown + loaded.removePrefix(sent)
        else -> null
    }
}

/** What plays, reduced to what decides its title. */
private data class PlayingText(val item: PlayItem, val title: String, val language: String?, val shows: Boolean)

/**
 * The [PlayingTitle] of [playing] for the system's own controls (docs/player.md): AI translates it there too, also while no screen of the app shows it. What [gates]
 * cover is not sent anywhere. Null while nothing plays.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun MetadataTranslator.playingTitle(playing: Flow<NowPlaying?>, gates: Flow<ContentGate>): Flow<PlayingTitle?> = combine(playing, gates) { now, gate ->
    now?.let {
        val detail = it.detail?.item
        val item = it.rated().copy(entry = it.entryRef ?: it.item.entry)
        PlayingText(item, detail?.title ?: item.title, detail?.textLanguage, gate.mayName(item))
    }
}.distinctUntilChanged().flatMapLatest { text -> if (text == null) flowOf(null) else titleOf(text) }.distinctUntilChanged()

private fun MetadataTranslator.titleOf(text: PlayingText): Flow<PlayingTitle> {
    val item = text.item
    if (!text.shows) return flowOf(PlayingTitle(item.title, item.title))
    val key = FieldKey(item.source, item.itemId, if (item.kind == ItemKind.SERIES) TextVariantKind.SERIES else TextVariantKind.ITEM, TranslatedField.TITLE)
    return channelFlow {
        launch {
            watch(key) {
                val read = cardText(key, text.title, item.workInfo())
                if (read.language == null) read.copy(language = text.language) else read
            }
        }
        state(key).collect { send(PlayingTitle(item.title, it?.shown ?: item.title)) }
    }
}
