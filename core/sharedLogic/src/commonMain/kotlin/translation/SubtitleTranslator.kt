package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceHoldings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslation
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The [cues] of a subtitle track of a work, in [language] ([UNKNOWN_LANGUAGE] where nobody says it), and the [title] the work goes by in history, with what is known of the [work] itself by then. */
internal data class SubtitleText(val source: String, val workId: String, val title: String, val work: () -> WorkInfo?, val language: String, val cues: List<TranscriptCue>)

/** Who translates the subtitles of a source to [target], nobody for a null [provider], and whether by themselves. [here] is what this device has while it is the one. */
internal data class SubtitleRules(val target: String, val kept: List<String>, val provider: StoredProvider?, val automatic: Boolean, val here: DeviceHoldings?, val longest: Int, private val restart: Int)

/** What a language of subtitles needs before they are translated. */
internal sealed interface SubtitleStanding {
    data object Ready : SubtitleStanding

    /** This device has no models that translate it. */
    data object Never : SubtitleStanding

    /** This device lacks [need], which is on its way while [coming]. */
    data class Lacks(val need: DeviceNeed, val coming: Boolean = false) : SubtitleStanding
}

/**
 * Translates the subtitles of what plays (docs/library.md), as long as somebody waits for them: what is said from the position on first. A server gets lists of lines, no
 * further ahead than [AHEAD]; this device makes one line after the other until all of them are done. What was made is kept as one entry of the history, which goes on where it stopped.
 */
public class SubtitleTranslator internal constructor(
    private val prefs: PrefStore,
    private val sender: TranslationSender,
    private val saves: SavedTranslations,
    private val device: DeviceState,
    private val onDevice: DeviceTranslation,
    private val clock: () -> Long,
) {
    /** The rules for subtitles of [source] now and after each change of them; null while none of it is translated: AI is off, for this source too, or its terms rule it out. */
    internal fun rules(source: String): Flow<SubtitleRules?> {
        if (!translatable(source)) return flowOf(null)
        val extension = parseSourceKey(source).first
        return combine(prefs.prefRows.filterNotNull(), device.metered, prefs.holdingsInUse(onDevice), sender.restarts) { rows, metered, here, restart -> rows.subtitleRules(extension, metered, here, restart) }.distinctUntilChanged()
    }

    private fun Map<String, String>.subtitleRules(extension: String, metered: Boolean, here: DeviceHoldings?, restart: Int): SubtitleRules? {
        val rules = translationRules(extension, TranslatedField.SUBTITLE, metered, here)
        if (!read(AiEnabledPref) || rules.sourceOff || rules.timing == TranslationTiming.SAVED) return null
        val provider = rules.provider?.takeIf { rules.policy.enabled && rules.timing != TranslationTiming.OFF }
        return SubtitleRules(rules.policy.target, rules.policy.kept, provider, rules.timing == TranslationTiming.AUTO, rules.here.takeIf { provider != null }, rules.longest, restart)
    }

    /** Whether subtitles in [language] can be translated by [rules], and what they wait for. */
    internal fun standing(language: String, rules: SubtitleRules): SubtitleStanding {
        val here = rules.here ?: return SubtitleStanding.Ready
        if (!onDevice.writes(rules.target)) return SubtitleStanding.Never
        if (language == UNKNOWN_LANGUAGE) return SubtitleStanding.Lacks(DeviceNeed.LANGUAGE)
        val pair = onDevice.pair(language, rules.target) ?: return SubtitleStanding.Never
        return if (onDevice.has(pair, here)) SubtitleStanding.Ready else SubtitleStanding.Lacks(DeviceNeed.FILES, coming = pair in here.coming)
    }

    /**
     * Translates [text] by [rules] and gives [onLines] each state of its lines, null for one that has no translation yet; it returns once all have one, or with why the rest has
     * none. [position] is where the item plays, in milliseconds. Cancelled, it keeps what it made.
     */
    internal suspend fun translate(text: SubtitleText, rules: SubtitleRules, position: Flow<Long>, onLines: (List<String?>) -> Unit): TranslationFailure? {
        val run = Run(text, rules.target)
        run.resume()
        onLines(run.lines)
        val here = rules.provider?.onDevice == true
        try {
            while (!run.done) {
                val at = position.first()
                val next = run.nextAfter(at) ?: if (here) run.nextAfter(Long.MIN_VALUE) else null
                // why: what a server is asked counts toward the limit of the day, and the person may not watch the rest
                if (next == null || (!here && text.cues[next].startMillis - at > AHEAD)) {
                    position.first { run.wantsAt(it) }
                    continue
                }
                // why: this device is slow enough for each line to count, and for a jump not to wait for the ones before it
                val failure = run.translate(if (here) listOf(next) else run.chunk(next, rules.longest))
                onLines(run.lines)
                if (failure != null) return failure
                if (!here) run.keep()
            }
        } finally {
            withContext(NonCancellable) { run.keep() }
        }
        return null
    }

    /** [TranslationHistories.translateAgain] for [entry], the lines of a whole track. */
    internal suspend fun translateAgain(entry: TranslationHistory, longest: Int): Retranslation {
        val lines = entry.sourceText.split('\n')
        val run = Run(SubtitleText(entry.source, entry.workId, entry.titleReference, { null }, entry.sourceLanguage, lines.map { TranscriptCue(0, 0, it) }), entry.targetLanguage, entry)
        while (!run.done) run.translate(run.chunk(checkNotNull(run.nextAfter(Long.MIN_VALUE)) { "lines are left" }, longest))?.let { return Retranslation.Failed(it) }
        return run.keep()?.let { Retranslation.Done(it) } ?: Retranslation.Failed(TranslationFailure.NO_ANSWER)
    }

    /** One track on its way to [target], [again] where the person wants the whole of an entry anew. */
    private inner class Run(private val text: SubtitleText, private val target: String, private val again: TranslationHistory? = null) {
        // why: the history holds a track as its lines, one under the other
        private val sources = text.cues.map { it.text.oneLine() }
        private val made = Array(sources.size) { i -> sources[i].takeIf { line -> line.none(Char::isLetter) } }
        private var entry: TranslationHistory? = null
        private var last: TranslationResult? = null

        // how many lists came back with another number of lines since one of full length kept it, and how many lines one may have
        private var slips = 0
        private var listSize = CHUNK

        val lines: List<String?> get() = made.toList()
        val done: Boolean get() = made.none { it == null }

        /** Takes up what was made of the same lines before, at any time. */
        suspend fun resume() {
            val saved = saves.of(TranslatedField.SUBTITLE, sources.joinToString("\n"), target)?.takeIf { text.language == UNKNOWN_LANGUAGE || it.sourceLanguage == text.language } ?: return
            val kept = saved.result.split('\n').takeIf { it.size == made.size } ?: return
            entry = saved
            kept.forEachIndexed { i, line -> if (line.isNotBlank()) made[i] = line }
        }

        /** The first line without a translation that is still said after [millis]. */
        fun nextAfter(millis: Long): Int? = made.indices.firstOrNull { made[it] == null && (millis == Long.MIN_VALUE || text.cues[it].endMillis > millis) }

        /** Whether a server is to be asked for more with the item at [millis]. */
        fun wantsAt(millis: Long): Boolean = nextAfter(millis)?.let { text.cues[it].startMillis - millis <= AHEAD } == true

        /** The lines from [first] on that go together, in one request of at most [longest] characters. */
        fun chunk(first: Int, longest: Int): List<Int> {
            val chunk = arrayListOf(first)
            var length = sources[first].length
            for (i in first + 1..made.lastIndex) {
                length += sources[i].length + QUOTES
                if (made[i] != null || chunk.size == listSize || length > longest) break
                chunk += i
            }
            return chunk
        }

        /** Translates the lines at [chunk], or says why it did not. */
        suspend fun translate(chunk: List<Int>): TranslationFailure? {
            if (chunk.size > listSize) return chunk.chunked(listSize).firstNotNullOfOrNull { translate(it) }
            // why: this device makes no requests, and its models would translate the brackets of a list too
            if (chunk.size > 1 && sender.translator(TranslatedField.SUBTITLE)?.onDevice != true) {
                when (val answer = ask(Json.encodeToString(chunk.map { sources[it] }), list = true)) {
                    is TranslationAnswer.Failed -> return answer.reason

                    is TranslationAnswer.Translated -> {
                        val texts = textsOf(answer.result.text, chunk.size)
                        if (texts == null) return inHalves(chunk)
                        // why: a model that loses count now and then would end up with one request for each line of a long film
                        if (chunk.size == listSize) slips = 0
                        last = answer.result
                        chunk.forEachIndexed { i, line -> made[line] = texts[i].oneLine() }
                        return null
                    }
                }
            }
            for (line in chunk) {
                when (val answer = ask(sources[line], list = false)) {
                    is TranslationAnswer.Translated -> {
                        last = answer.result
                        made[line] = answer.result.text.oneLine().ifEmpty { sources[line] }
                    }

                    // why: one line that this device cannot make stays as it is said, and the others go on
                    is TranslationAnswer.Failed -> if (answer.reason == TranslationFailure.DEVICE && !answer.lasts) made[line] = sources[line] else return answer.reason
                }
            }
            return null
        }

        // why: a small model may lose count in a long list, and keep it in a shorter one; each list costs a request, so one that keeps losing count gets no more of that length
        private suspend fun inHalves(chunk: List<Int>): TranslationFailure? {
            val half = chunk.size / 2
            slips++
            if (slips >= SLIPS) listSize = half
            return translate(chunk.take(half)) ?: translate(chunk.drop(half))
        }

        /** Asks for [text], again after a while where no answer came. */
        private suspend fun ask(text: String, list: Boolean): TranslationAnswer {
            val request = TranslationRequest(text, this.text.language, target, list)
            for (wait in WAITS) {
                if (turnedOff()) return TranslationAnswer.Failed(TranslationFailure.NO_ANSWER, null)
                val answer = sender.attempt(request, TranslatedField.SUBTITLE)
                if ((answer as? TranslationAnswer.Failed)?.reason != TranslationFailure.NO_ANSWER) return answer
                delay(wait)
            }
            return if (turnedOff()) TranslationAnswer.Failed(TranslationFailure.NO_ANSWER, null) else sender.attempt(request, TranslatedField.SUBTITLE)
        }

        // why: a track anew takes many requests and nothing cancels it, while what plays stops with its rules
        private suspend fun turnedOff(): Boolean = again != null && !prefs.translates(text.source, TranslatedField.SUBTITLE)

        /** Keeps what was made since the last time, and gives the id it is kept under; null where nothing was, or could be, or the person deleted what was kept before. */
        suspend fun keep(): String? {
            val before = entry ?: again
            val work = text.work()
            // why: SFW mode goes by it, and the page that gives the stricter one may come after the last line, or not yet be there this time
            val rating = listOfNotNull(work?.rating, before?.contentRating).maxOrNull()
            val result = last ?: return rate(rating)
            last = null
            entry?.let { if (!saves.has(it.id)) return null }
            val now = result.sign(
                TranslationHistory(
                    id = entry?.id ?: newTranslationId(),
                    source = text.source,
                    workId = text.workId,
                    workKind = before?.workKind ?: TextVariantKind.ITEM.stored,
                    field = TranslatedField.SUBTITLE.id,
                    titleReference = text.title,
                    sourceText = sources.joinToString("\n"),
                    sourceLanguage = text.language,
                    targetLanguage = target,
                    createdAtMillis = clock(),
                    provider = "",
                    model = "",
                    credentialAlias = null,
                    credentialVersion = null,
                    result = made.joinToString("\n") { it.orEmpty() },
                    providerId = "",
                    workType = work?.type ?: before?.workType,
                    workCover = work?.cover ?: before?.workCover,
                    workUrl = work?.url ?: before?.workUrl,
                    contentRating = rating,
                    entry = work?.entry ?: before?.entry,
                    creatorId = work?.creatorId ?: before?.creatorId,
                    creatorName = work?.creatorName ?: before?.creatorName,
                ),
            )
            entry = now
            return now.id.takeIf { saves.keep(TranslatedField.SUBTITLE, now) }
        }

        /** Gives the entry kept before the [rating] its work has by now. */
        private suspend fun rate(rating: ContentRating?): String? {
            val rated = entry?.takeIf { it.contentRating != rating && saves.has(it.id) }?.copy(contentRating = rating) ?: return null
            entry = rated
            return rated.id.takeIf { saves.keep(TranslatedField.SUBTITLE, rated) }
        }
    }

    private companion object {
        /** How far ahead of what plays a server is asked. */
        val AHEAD = 5.minutes.inWholeMilliseconds
        const val CHUNK = 25

        /** After this many lists that came back with another number of lines they get shorter. */
        const val SLIPS = 3

        /** What a line of a list has around it. */
        const val QUOTES = 3
        val WAITS = listOf(2.seconds, 5.seconds)
    }
}

private fun String.oneLine(): String = trim().replace(whitespace, " ")

private val whitespace = Regex("\\s+")

/** The [count] texts of a list's answer, or null when it is anything else; a model may put the array in a code fence. */
internal fun textsOf(answer: String, count: Int): List<String>? {
    val start = answer.indexOf('[')
    val end = answer.lastIndexOf(']')
    if (start < 0 || end < start) return null
    return runCatchingExceptions { Json.decodeFromString<List<String>>(answer.substring(start, end + 1)) }.getOrNull()?.takeIf { it.size == count && it.none(String::isBlank) }
}
