package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistoryDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TranslationField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TranslationInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TranslationPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.titlesLanguagePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import kotlin.uuid.Uuid

/** The text of a work that a model may translate; [id] is what history stores. */
public enum class TranslatedField(internal val id: String) { TITLE("title"), DESCRIPTION("description") }

/** One [field] of one work; items and series with the same id stay apart by [kind]. */
public data class FieldKey(val source: String, val workId: String, val kind: TextVariantKind, val field: TranslatedField)

/** What the source gave for a field, and the [title] its work goes by in history. */
public data class FieldText(
    val text: String,
    val language: String?,
    val original: String? = null,
    val originalLanguage: String? = null,
    val availableLanguages: List<String> = emptyList(),
    val title: String = text,
)

public enum class FieldStatus {
    /** The person can ask for it. */
    OFFERED,
    RUNNING,
    DONE,
    FAILED,

    /** The person turned AI off for its source. */
    OFF,
}

/** How the translation of one field stands. Without one there is nothing to translate, and the screen offers nothing. */
public data class FieldTranslation(
    val status: FieldStatus,
    /** The text given to the model, as its creator wrote it where the source knows that. */
    val text: String,
    val language: String,
    val target: String,
    /** The saved translation; it stays while the text is translated again. */
    val entry: TranslationHistory? = null,
    /** Why the last try gave nothing. */
    val failure: TranslationFailure? = null,
    /** The person went back to the original; the translation stays saved. */
    val original: Boolean = false,
) {
    /** The translation to show, or null while the source's own text shows. */
    val shown: String? get() = entry?.result?.takeIf { (status == FieldStatus.DONE || status == FieldStatus.RUNNING) && !original }
}

/**
 * Translates the titles on screen and the descriptions a person asks for (docs/library.md). Screens [watch] a field while they show it and draw
 * [state]; what is missing in the person's language is read from the saved translations, or else asked from the provider in batches. Nothing is
 * asked while AI is off, without a provider, or for Telegram's content.
 */
public class MetadataTranslator internal constructor(
    private val prefs: PrefStore,
    private val provider: TranslationProvider,
    private val history: TranslationHistoryDao,
    private val calls: SourceCalls,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private val fields = MutableStateFlow<Map<FieldKey, FieldTranslation>>(emptyMap())

    // guards everything below
    private val lock = Mutex()
    private val waiting = LinkedHashMap<String, Wanted>()
    private val running = HashMap<String, Wanted>()
    private val declined = HashSet<FieldKey>()
    private var worker: Job? = null
    private var request: Job? = null
    private var pause: Pause? = null

    /** A text to ask for. Every field with the same text and target shares one, so a text is asked for once. */
    private class Wanted(val cacheKey: String, val input: TranslationInput, val owner: FieldKey, val title: String) {
        val fields = ArrayList<FieldKey>()

        /** Asked for by a press, so it stays wanted when the screen that shows it goes. */
        var pressed = false
        val done = CompletableDeferred<Unit>()
    }

    /** Automatic requests wait after the provider failed, unless the person set another [account]. */
    private class Pause(val untilMillis: Long, val account: String)

    private enum class Mode { OFF, MANUAL, AUTO }

    private data class Rules(val policy: TranslationPolicy, val titles: Mode, val descriptions: Mode, val sourceOff: Boolean, val account: String) {
        fun of(field: TranslatedField): Mode = if (field == TranslatedField.TITLE) titles else descriptions
    }

    /** Whether any field can be translated: AI is on and has a provider. */
    public val available: Flow<Boolean> = prefs.prefRows.filterNotNull().map { it.read(AiEnabledPref) && it.read(TranslationAccountPref).isNotEmpty() }.distinctUntilChanged()

    public fun state(key: FieldKey): Flow<FieldTranslation?> = fields.map { it[key] }.distinctUntilChanged()

    /** What [state] holds now, for a first frame. */
    public fun stateNow(key: FieldKey): FieldTranslation? = fields.value[key]

    /** [title] of a card, whose language is known only from what the source sent for it. */
    public suspend fun cardText(key: FieldKey, title: String): FieldText {
        val others = TextVariantKind.entries.filter { it != key.kind }
        // why: a list gives a series as an item, whose text is stored as one
        val found = (listOf(key.kind) + others).firstNotNullOfOrNull { kind -> calls.cachedVariants(key.source, key.workId, kind).takeIf { v -> v.any { it.title == title } } }.orEmpty()
        return FieldText(title, found.firstOrNull { it.title == title }?.language, availableLanguages = found.map(TextVariant::language))
    }

    /**
     * Keeps [state] of [key] current while a screen shows the text [read] gives, and suspends until it is cancelled. An automatic field is translated,
     * and so is one of a page the person [asked] to translate; what has not been sent when the screen goes is not sent.
     */
    public suspend fun watch(key: FieldKey, asked: Boolean = false, read: suspend () -> FieldText?) {
        if (!translatable(key.source)) return
        val extension = parseSourceKey(key.source).first
        prefs.prefRows.filterNotNull().map { it.rules(extension) }.distinctUntilChanged().collectLatest { rules ->
            val mode = rules.of(key.field)
            val text = if (rules.policy.enabled && mode != Mode.OFF) read() else null
            if (text == null) put(key, null) else resolve(key, text, rules, auto = mode == Mode.AUTO || asked)
        }
    }

    private suspend fun resolve(key: FieldKey, text: FieldText, rules: Rules, auto: Boolean) {
        val input = rules.policy.input(TranslationField(text.text, text.language, text.original, text.originalLanguage, text.availableLanguages))
        if (input == null) {
            // why: the store of what sources sent is pruned, and a saved translation still knows the language of its text
            val saved = if (text.language == null) saved(key.field, text.text, rules.policy.target)?.takeUnless { rules.sourceOff || isRead(it.sourceLanguage, rules.policy.kept) } else null
            put(key, saved?.let { done(it) })
            return
        }
        val idle = FieldTranslation(FieldStatus.OFFERED, input.text, input.source, input.target)
        if (rules.sourceOff) {
            put(key, idle.copy(status = FieldStatus.OFF))
            return
        }
        val saved = saved(key.field, input.text, input.target)?.takeIf { it.sourceLanguage == input.source }
        if (saved != null) {
            put(key, done(saved))
            return
        }
        val before = fields.value[key]?.takeIf { it.text == input.text && it.language == input.source && it.target == input.target }
        val joined = lock.withLock { cacheKey(key.field, input.text, input.target).let { waiting[it] ?: running[it] } != null }
        when {
            !joined && (!auto || lock.withLock { key in declined }) -> put(key, if (before?.status == FieldStatus.FAILED) before else idle)

            !joined && paused(rules.account) -> put(key, idle.copy(status = FieldStatus.FAILED, failure = TranslationFailure.NO_ANSWER))

            else -> {
                put(key, if (joined) idle.copy(status = FieldStatus.RUNNING) else idle)
                // why: a list that flies past sends nothing; what stays on screen is asked for
                if (!joined) delay(SETTLE_MILLIS)
                await(key, want(key, input, text.title, pressed = false))
            }
        }
    }

    /** Waits for [wanted] while the field shows; one that nobody shows any more and that is not sent yet is dropped. */
    private suspend fun await(key: FieldKey, wanted: Wanted) {
        try {
            wanted.done.await()
        } finally {
            if (!wanted.done.isCompleted) withContext(NonCancellable) { leave(key, wanted) }
        }
    }

    private suspend fun leave(key: FieldKey, wanted: Wanted) = lock.withLock {
        if (wanted.pressed || waiting[wanted.cacheKey] !== wanted) return@withLock
        wanted.fields.remove(key)
        if (key !in wanted.fields) change(key) { it.idle() }
        if (wanted.fields.isEmpty()) waiting.remove(wanted.cacheKey)
    }

    private suspend fun want(key: FieldKey, input: TranslationInput, title: String, pressed: Boolean): Wanted = lock.withLock {
        val id = cacheKey(key.field, input.text, input.target)
        val wanted = waiting[id] ?: running[id] ?: Wanted(id, input, key, title).also { waiting[id] = it }
        wanted.fields += key
        if (pressed) {
            wanted.pressed = true
            declined -= key
        }
        change(key) { FieldTranslation(FieldStatus.RUNNING, input.text, input.source, input.target, it.entry) }
        if (worker?.isActive != true) worker = scope.launch { work() }
        wanted
    }

    /** Translates the field [key] now, also when it has a translation already; [title] names its work in history. */
    public fun translate(key: FieldKey, title: String) {
        val now = fields.value[key] ?: return
        if (now.status == FieldStatus.RUNNING || now.status == FieldStatus.OFF || !translatable(key.source)) return
        scope.launch { want(key, TranslationInput(now.text, now.language, now.target), title, pressed = true) }
    }

    /** Stops the translation of [key] and leaves the original. */
    public fun cancel(key: FieldKey) {
        scope.launch {
            lock.withLock {
                val wanted = (waiting.values + running.values).firstOrNull { key in it.fields } ?: return@withLock
                declined += key
                wanted.fields.removeAll { it == key }
                change(key) { it.idle() }
                if (wanted.fields.isNotEmpty()) return@withLock
                if (waiting[wanted.cacheKey] === wanted) {
                    waiting.remove(wanted.cacheKey)
                } else if (running.values.all { it.fields.isEmpty() }) {
                    request?.cancel()
                }
                wanted.done.complete(Unit)
            }
        }
    }

    /** Shows the original of [key] for this session, or its translation again. */
    public fun showOriginal(key: FieldKey, original: Boolean): Unit = change(key) { it.copy(original = original) }

    /** Sets what AI does with the text of [source] ([sourceAiPref]) and returns what it was. */
    public suspend fun setSource(source: String, value: String): String {
        val pref = sourceAiPref(parseSourceKey(source).first)
        return prefs.prefValue(pref).also { prefs.set(pref, value) }
    }

    /** The provider's name for people, or its address while it has none. */
    public suspend fun providerName(): String = provider.configuration()?.endpoint?.label.orEmpty()

    private suspend fun work() {
        while (true) {
            // why: the cards of one screen arrive one by one, and one request can hold them all
            delay(GATHER_MILLIS)
            val batch = lock.withLock {
                next().also { taken ->
                    taken.forEach {
                        waiting.remove(it.cacheKey)
                        running[it.cacheKey] = it
                    }
                    // why: under the lock, so a text wanted from now on finds that it has to start the work again
                    if (taken.isEmpty()) worker = null
                }
            }
            if (batch.isEmpty()) return
            // why: what breaks here (a closed database) ends this batch, whose fields go back to idle below, and not the scope
            val job = scope.launch { runCatchingExceptions { ask(batch) } }
            lock.withLock { request = job }
            job.join()
            lock.withLock {
                request = null
                batch.forEach {
                    running.remove(it.cacheKey)
                    // why: a request that was cancelled or broke leaves nobody waiting
                    if (!it.done.isCompleted) finish(it) { now -> now.idle() }
                }
            }
        }
    }

    /** What goes in one request: a description alone, or titles of one language pair up to the longest request. */
    private suspend fun next(): List<Wanted> {
        // why: the person may have turned AI off, for a field or for a source, since they pressed Translate
        waiting.values.filter { w -> w.fields.none(::allowed) }.forEach { w ->
            waiting.remove(w.cacheKey)
            finish(w) { it.idle() }
        }
        val first = waiting.values.firstOrNull() ?: return emptyList()
        if (first.owner.field != TranslatedField.TITLE) return listOf(first)
        val longest = runCatchingExceptions { provider.longestRequest() }.getOrDefault(0)
        val batch = ArrayList<Wanted>()
        for (w in waiting.values) {
            if (batch.size == BATCH) break
            if (w.owner.field != TranslatedField.TITLE || w.input.source != first.input.source || w.input.target != first.input.target) continue
            if (batch.isEmpty() || Json.encodeToString((batch + w).map { it.input.text }).length <= longest) batch += w
        }
        return batch
    }

    private fun allowed(key: FieldKey): Boolean = prefs.prefRows.value?.rules(parseSourceKey(key.source).first)?.let { it.policy.enabled && !it.sourceOff && it.of(key.field) != Mode.OFF } == true

    private suspend fun ask(batch: List<Wanted>) {
        if (batch.size > 1) {
            when (val answer = attempt(batch)) {
                is TranslationAnswer.Failed -> return fail(batch, answer.reason)

                is TranslationAnswer.Translated -> {
                    val texts = textsOf(answer.result.text, batch.size)
                    if (texts != null) return batch.forEachIndexed { i, w -> store(w, texts[i], answer.result) }
                }
            }
        }
        // why: a small model may not keep to a list, and still translates one text
        batch.forEachIndexed { i, w ->
            if (lock.withLock { w.fields.isEmpty() }) return@forEachIndexed
            when (val answer = attempt(listOf(w))) {
                is TranslationAnswer.Translated -> store(w, answer.result.text, answer.result)

                is TranslationAnswer.Failed -> {
                    fail(listOf(w), answer.reason)
                    if (answer.reason != TranslationFailure.TOO_LONG) return fail(batch.drop(i + 1), answer.reason)
                }
            }
        }
    }

    private suspend fun attempt(batch: List<Wanted>): TranslationAnswer {
        val input = batch.first().input
        val text = if (batch.size == 1) input.text else Json.encodeToString(batch.map { it.input.text })
        return provider.attempt(TranslationRequest(text, input.source, input.target, list = batch.size > 1))
    }

    private suspend fun store(wanted: Wanted, text: String, result: TranslationResult) {
        val owner = wanted.owner
        val clean = if (owner.field == TranslatedField.TITLE) text.trim().replace(whitespace, " ") else text.trim()
        val entry = TranslationHistory(
            id = Uuid.random().toString(),
            source = owner.source,
            workId = owner.workId,
            workKind = owner.kind.name.lowercase(),
            field = owner.field.id,
            titleReference = wanted.title,
            sourceText = wanted.input.text,
            sourceLanguage = wanted.input.source,
            targetLanguage = wanted.input.target,
            createdAtMillis = clock(),
            provider = result.provider.endpoint.label,
            model = result.model,
            credentialAlias = result.provider.alias,
            credentialVersion = result.provider.credentialVersion,
            result = clean,
        )
        // why: what the person stopped waiting for is neither shown nor kept
        if (lock.withLock { wanted.fields.isEmpty() }) return
        val kept = clean.isNotEmpty() && runCatchingExceptions { history.record(entry, wanted.cacheKey) }.isSuccess
        if (!kept) return fail(listOf(wanted), TranslationFailure.NO_ANSWER)
        lock.withLock {
            pause = null
            finish(wanted) { done(entry) }
        }
    }

    private suspend fun fail(batch: List<Wanted>, reason: TranslationFailure) {
        if (batch.isEmpty()) return
        val account = prefs.prefValue(TranslationAccountPref)
        lock.withLock {
            if (reason == TranslationFailure.NO_ANSWER) pause = Pause(clock() + PAUSE_MILLIS, account)
            batch.forEach { w -> finish(w) { it.copy(status = if (it.entry == null) FieldStatus.FAILED else FieldStatus.DONE, failure = reason) } }
        }
    }

    private fun finish(wanted: Wanted, state: (FieldTranslation) -> FieldTranslation) {
        // why: a field whose source was turned off meanwhile stays off
        wanted.fields.toSet().forEach { key -> change(key) { if (it.status == FieldStatus.RUNNING) state(it) else it } }
        wanted.done.complete(Unit)
    }

    private suspend fun paused(account: String): Boolean = lock.withLock { pause?.let { clock() < it.untilMillis && it.account == account } == true }

    private suspend fun saved(field: TranslatedField, text: String, target: String): TranslationHistory? = runCatchingExceptions { history.cached(cacheKey(field, text, target)) }.getOrNull()

    /** [state], keeping the original the person went back to. */
    private fun put(key: FieldKey, state: FieldTranslation?) = fields.update { all ->
        if (state == null) all - key else all + (key to state.copy(original = all[key]?.original == true && state.status == FieldStatus.DONE))
    }

    private fun change(key: FieldKey, to: (FieldTranslation) -> FieldTranslation) = fields.update { all -> all[key]?.let { all + (key to to(it)) } ?: all }

    private fun Map<String, String>.rules(extension: String): Rules {
        val tag = deviceLanguageTag()
        val source = read(sourceAiPref(extension))
        val target = contentLanguageFor(titlesLanguagePick(read(sourceTitlesLanguagePref(extension)), otherLanguagesRule(read(OtherLanguagesPref), read(TitlesLanguagePref))), tag)
        val account = read(TranslationAccountPref)

        fun mode(value: String) = when (value) {
            "auto" -> if (source == AI_FOR_SOURCE_MANUAL) Mode.MANUAL else Mode.AUTO
            "manual" -> Mode.MANUAL
            else -> Mode.OFF
        }
        // why: a romanized pick (ja-ro) asks a source for another script of its own title, not for a translation
        val policy = TranslationPolicy(read(AiEnabledPref) && account.isNotEmpty() && !target.endsWith("-ro"), target, keptLanguagesFor(read(KeptLanguagesPref), tag))
        return Rules(policy, mode(read(AiTitlesPref)), mode(read(AiDescriptionsPref)), source == AI_FOR_SOURCE_NEVER, account)
    }
}

/** Whether text of [source] may go to a model: never Telegram's, whose terms rule it out (docs/telegram.md). */
private fun translatable(source: String): Boolean = parseSourceKey(source).first != TELEGRAM_SOURCE

private fun FieldTranslation.idle(): FieldTranslation = copy(status = if (entry == null) FieldStatus.OFFERED else FieldStatus.DONE)

private fun done(entry: TranslationHistory) = FieldTranslation(FieldStatus.DONE, entry.sourceText, entry.sourceLanguage, entry.targetLanguage, entry)

private val TranslationEndpoint.label: String get() = name.ifBlank { baseUrl }

/** A changed text or target language has another key, so an old result is never shown for a new text. */
private fun cacheKey(field: TranslatedField, text: String, target: String): String = "${field.id}\n$target\n$text".encodeUtf8().sha256().hex()

/** The [count] texts of a list's answer, or null when it is anything else; a model may put the array in a code fence. */
private fun textsOf(answer: String, count: Int): List<String>? {
    val start = answer.indexOf('[')
    val end = answer.lastIndexOf(']')
    if (start < 0 || end < start) return null
    return runCatchingExceptions { Json.decodeFromString<List<String>>(answer.substring(start, end + 1)) }.getOrNull()?.takeIf { it.size == count && it.none(String::isBlank) }
}

private val whitespace = Regex("\\s+")
private const val BATCH = 20
private const val SETTLE_MILLIS = 300L
private const val GATHER_MILLIS = 100L
private const val PAUSE_MILLIS = 5 * 60_000L
