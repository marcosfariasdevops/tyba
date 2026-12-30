package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.titlesLanguagePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceHoldings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import kotlin.uuid.Uuid

/**
 * A kind of text that may be translated, in the order the screens list them; [id] is what history stores. For each the person chooses who translates it
 * ([TranslationProviders.choose]) and when: [mode] is [AI_MODE_AUTO], [AI_MODE_MANUAL] or, where nobody does, [AI_MODE_OFF]. A new kind is one more entry here, with its words in
 * the screens; its [mode] starts as [AI_MODE_OFF], so nobody translates it before the person says so.
 */
public enum class TranslatedField(public val id: String, public val mode: Pref<String>) {
    TITLE("title", AiTitlesPref),
    DESCRIPTION("description", AiDescriptionsPref),
    ;

    /** The id of the provider chosen for it; empty for none. It stays while [mode] is [AI_MODE_OFF]. */
    internal val provider: Pref<String> = stringPref("${mode.key}.provider", PrefScope.DEVICE)

    /** Whether it is translated as it shows where the person said who translates it and not when. */
    public val startsAutomatic: Boolean get() = mode.default == AI_MODE_AUTO
}

/** One [field] of one work; items and series with the same id stay apart by [kind]. */
public data class FieldKey(val source: String, val workId: String, val kind: TextVariantKind, val field: TranslatedField)

/** What the kind says in history. */
internal val TextVariantKind.stored: String get() = name.lowercase()

/**
 * What history keeps of a work, so its row shows a cover, opens the work and follows the content gate. An episode or a chapter names its [entry], which tells it apart from a
 * video of its own. A field left null is not known where the text was asked for.
 */
public data class WorkInfo(
    val type: ContentType?,
    val cover: String? = null,
    val url: String? = null,
    val rating: ContentRating? = null,
    val entry: EntryRef? = null,
    val creatorId: String? = null,
    val creatorName: String? = null,
)

/** What the source gave for a field, and the [title] its work goes by in history, with the [work] itself. */
public data class FieldText(
    val text: String,
    val language: String?,
    val original: String? = null,
    val originalLanguage: String? = null,
    val availableLanguages: List<String> = emptyList(),
    val title: String = text,
    val work: WorkInfo? = null,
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

/** What this device lacks to translate a field it is chosen for. */
public enum class DeviceNeed {
    /** The language of the text, which its source does not say: the person has to. */
    LANGUAGE,

    /** The files of the language, which are not on this device. */
    FILES,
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
    /** What to ask the person for before it can be translated, which goes to [MetadataTranslator.translate]; null when nothing lacks. */
    val need: DeviceNeed? = null,
) {
    /** The translation to show, or null while the source's own text shows. */
    val shown: String? get() = entry?.result?.takeIf { (status == FieldStatus.DONE || status == FieldStatus.RUNNING) && !original }
}

/**
 * Translates the titles on screen and the descriptions a person asks for (docs/library.md). Screens [watch] a field while they show it and draw
 * [state]; what is missing in the person's language is read from the saved translations, or else asked in batches from the provider chosen for the kind of text. Nothing is
 * asked while AI is off, without a provider that is [ready][SavedProvider.ready], or for Telegram's content. Each provider has a queue of its own, so a slow one holds up no other. A text over the length limit, and any on a
 * metered connection unless [AiMeteredPref] says otherwise, waits for the person to ask. With [this device][onDevice] as the provider nothing is
 * sent, so the connection does not matter; a text it has no files for, or whose language nobody says, waits for them instead ([DeviceNeed]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class MetadataTranslator internal constructor(
    private val prefs: PrefStore,
    private val sender: TranslationSender,
    private val history: TranslationHistoryDao,
    private val calls: SourceCalls,
    private val device: DeviceState,
    private val onDevice: DeviceTranslation,
    /** The languages of this device, to fetch one that a text [needs][DeviceNeed]. */
    public val languages: DeviceLanguages,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    private val fields = MutableStateFlow<Map<FieldKey, FieldTranslation>>(emptyMap())

    /** The person had this device translate a field [from] a language, in the place of the translation [replaces] where there was one. */
    private data class Wish(val from: String, val replaces: String? = null)

    // it holds for the session, so the text is translated once its files arrive
    private val wishes = MutableStateFlow<Map<FieldKey, Wish>>(emptyMap())

    /** What this device has, while it translates any kind of text. */
    private val holdings: Flow<DeviceHoldings?> = prefs.prefRows.filterNotNull().map(::usesDevice).distinctUntilChanged().flatMapLatest { if (it) onDevice.holdings else flowOf(null) }

    // guards everything below
    private val lock = Mutex()
    private val waiting = LinkedHashMap<Ask, Wanted>()

    // when entries past their days were last deleted
    private var prunedAtMillis: Long? = null

    // what is sent and has no answer yet; a text leaves it once it is settled, also while the rest of its batch goes on
    private val running = HashMap<Ask, Wanted>()
    private val declined = HashSet<FieldKey>()

    // by the id of the provider, null for none
    private val queues = HashMap<String?, Queue>()

    // the last failure of each kind of text, until its provider answers
    private val pauses = HashMap<TranslatedField, Pause>()
    private val watchers = HashMap<FieldKey, Int>()

    // the fields no screen shows, the one that left first at the start
    private val unwatched = LinkedHashSet<FieldKey>()

    private data class Ask(val field: TranslatedField, val input: TranslationInput)

    /** A text to ask for. Every field with the same text and target shares one, so a text is asked for once. */
    private class Wanted(val ask: Ask, val owner: FieldKey, val title: String, val work: WorkInfo?) {
        val input: TranslationInput get() = ask.input
        val fields = ArrayList<FieldKey>()

        /** Asked for by a press, so it stays wanted when the screen that shows it goes. */
        var pressed = false

        /** The queue that sent it. */
        var queue: Queue? = null
        val done = CompletableDeferred<Unit>()
    }

    /** What works through the texts of one provider, one [request] after the other. */
    private class Queue(val worker: Job) {
        var request: Job? = null
    }

    /** Automatic requests wait after the provider failed with [reason], unless the person changed it, chose another one, or tried it with success ([restart]), or this device [holds][here] other files. */
    private class Pause(val untilMillis: Long, val reason: TranslationFailure, val provider: StoredProvider?, val restart: Int, val here: DeviceHoldings?)

    /** [SAVED] shows what is saved, and neither asks nor offers to. */
    private enum class Mode { OFF, SAVED, MANUAL, AUTO }

    /** The rules for one kind of text. [longest] is the most characters of a text that is translated on its own; [restart] is here so that what waited is looked at anew, and [here] what this device has while it is the [provider]. */
    private data class Rules(val policy: TranslationPolicy, val mode: Mode, val sourceOff: Boolean, val longest: Int, val provider: StoredProvider?, val restart: Int, val here: DeviceHoldings?)

    /** Whether any field can be translated: AI is on and one of them has a provider that may be asked. */
    public val available: Flow<Boolean> = combine(prefs.prefRows.filterNotNull(), holdings) { rows, here -> rows.read(AiEnabledPref) && TranslatedField.entries.any { rows.translatorOf(it) { here != null }?.ready == true } }.distinctUntilChanged()

    public fun state(key: FieldKey): Flow<FieldTranslation?> = fields.map { it[key] }.distinctUntilChanged()

    /** What [state] holds now, for a first frame. */
    public fun stateNow(key: FieldKey): FieldTranslation? = fields.value[key]

    /** [title] of a card, whose language is known only from what the source sent for it, with the [work] it stands for. */
    public suspend fun cardText(key: FieldKey, title: String, work: WorkInfo? = null): FieldText {
        val others = TextVariantKind.entries.filter { it != key.kind }
        // why: a list gives a series as an item, whose text is stored as one
        val found = (listOf(key.kind) + others).firstNotNullOfOrNull { kind -> calls.cachedVariants(key.source, key.workId, kind).takeIf { v -> v.any { it.title == title } } }.orEmpty()
        return FieldText(title, found.firstOrNull { it.title == title }?.language, availableLanguages = found.map(TextVariant::language), work = work)
    }

    /**
     * Keeps [state] of [key] current while a screen shows the text [read] gives, and suspends until it is cancelled. An automatic field is translated,
     * and so is one of a page the person [asked] to translate, on this device [from] the language they named where the source names none; what has not
     * been sent when the screen goes is not sent.
     */
    public suspend fun watch(key: FieldKey, asked: Boolean = false, from: String? = null, read: suspend () -> FieldText?) {
        if (!translatable(key.source)) return
        val extension = parseSourceKey(key.source).first
        lock.withLock { hold(key) }
        try {
            val rules = combine(prefs.prefRows.filterNotNull(), device.metered, sender.restarts, holdings) { rows, metered, restart, here -> rows.rules(extension, key.field, metered, restart, here) }.distinctUntilChanged()
            combine(rules, wishes.map { it[key] ?: from.takeIf { asked }?.let(::Wish) }.distinctUntilChanged(), ::Pair).collectLatest { (rules, wish) ->
                val text = if (rules.policy.enabled && rules.mode != Mode.OFF) read() else null
                if (text == null) put(key, null) else resolve(key, text, rules, asked, wish)
            }
        } finally {
            withContext(NonCancellable) { lock.withLock { release(key) } }
        }
    }

    private fun hold(key: FieldKey) {
        watchers[key] = (watchers[key] ?: 0) + 1
        unwatched -= key
    }

    /** Remembers [key] for when it scrolls back, but only the last [REMEMBERED] fields, or each title ever seen would stay. */
    private fun release(key: FieldKey) {
        val left = (watchers[key] ?: 1) - 1
        if (left > 0) {
            watchers[key] = left
            return
        }
        watchers -= key
        // why: a person's pick of the original holds for the session
        if (fields.value[key]?.original != true) unwatched += key
        if (unwatched.size > REMEMBERED) {
            unwatched.first().let {
                unwatched -= it
                put(it, null)
            }
        }
    }

    private suspend fun resolve(key: FieldKey, text: FieldText, rules: Rules, asked: Boolean, wish: Wish?) {
        val sent = rules.policy.input(TranslationField(text.text, text.language, text.original, text.originalLanguage, text.availableLanguages))
        if (sent == null) {
            // why: the store of what sources sent is pruned, and a saved translation still knows the language of its text
            val saved = if (text.language == null) saved(key.field, text.text, rules.policy.target)?.takeUnless { rules.sourceOff || isRead(it.sourceLanguage, rules.policy.kept) } else null
            if (saved == null) put(key, null) else resolveSaved(key, saved, text, rules, wish)
            return
        }
        // why: a server finds the language of a text by itself, and this device has to be told it
        val input = if (rules.here != null && sent.source == UNKNOWN_LANGUAGE && wish != null) sent.copy(source = wish.from) else sent
        val idle = FieldTranslation(FieldStatus.OFFERED, input.text, input.source, input.target)
        if (rules.sourceOff) {
            put(key, idle.copy(status = FieldStatus.OFF))
            return
        }
        val saved = saved(key.field, sent)?.takeUnless { sent.source == UNKNOWN_LANGUAGE && isRead(it.sourceLanguage, rules.policy.kept) }
        if (saved != null) {
            resolveSaved(key, saved, text, rules, wish)
            return
        }
        if (rules.mode == Mode.SAVED && !asked) {
            put(key, null)
            return
        }
        if (rules.here != null) {
            val here = lacking(idle, rules.here, wish != null && lock.withLock { key !in declined })
            if (here == null || here.need != null) {
                put(key, here)
                return
            }
        }
        // why: text whose language nobody says may be one the person reads, so it is sent only when they ask
        val auto = asked || (rules.here != null && wish != null) || (rules.mode == Mode.AUTO && input.source != UNKNOWN_LANGUAGE && input.text.length <= rules.longest)
        val before = fields.value[key]?.takeIf { it.text == input.text && it.language == input.source && it.target == input.target }
        val joined = lock.withLock { pending(Ask(key.field, input)) != null }
        when {
            !joined && (!auto || lock.withLock { key in declined }) -> put(key, if (before?.status == FieldStatus.FAILED && !lock.withLock { leftBehind(key.field, before, rules.provider) }) before else idle)

            !joined && lock.withLock { paused(key.field, rules.provider, rules.here) } != null -> put(key, idle.copy(status = FieldStatus.FAILED, failure = lock.withLock { pauses[key.field]?.reason } ?: TranslationFailure.NO_ANSWER))

            else -> {
                put(key, if (joined) idle.copy(status = FieldStatus.RUNNING) else idle)
                // why: a list that flies past sends nothing; what stays on screen is asked for
                if (!joined) delay(SETTLE_MILLIS)
                // why: a press may have had it translated during that wait, and what is saved is not asked for again
                val since = if (joined) null else saved(key.field, sent)
                if (since != null) put(key, done(since)) else await(key, want(key, input, text.title, text.work, pressed = false))
            }
        }
    }

    /** Shows [saved], with what this device lacks to make it again; one the person [wished][wish] for is made once nothing does. */
    private suspend fun resolveSaved(key: FieldKey, saved: TranslationHistory, text: FieldText, rules: Rules, wish: Wish?) {
        val shown = done(saved)
        val again = wish?.takeIf { it.replaces == saved.id && lock.withLock { key !in declined } }
        // why: the person names one language for all a page asks about, and a text whose source stated its own keeps that
        val sent = if (again == null || shown.language != UNKNOWN_LANGUAGE) shown else shown.copy(language = again.from)
        val now = rules.here?.let { lacking(sent, it, again != null) }
        put(key, now ?: shown)
        if (now != null && now.need == null && again != null) want(key, now.input, text.title, text.work, pressed = true)
    }

    /**
     * [idle] with what this device lacks to translate it, if anything, or null for a language it can never translate. One the person [wished] for goes
     * on by itself once its files are here.
     */
    private fun lacking(idle: FieldTranslation, here: DeviceHoldings, wished: Boolean): FieldTranslation? {
        if (!onDevice.writes(idle.target)) return null
        if (idle.language == UNKNOWN_LANGUAGE) return idle.copy(need = DeviceNeed.LANGUAGE)
        val pair = onDevice.pair(idle.language, idle.target) ?: return null
        return when {
            onDevice.has(pair, here) -> idle
            wished && pair in here.coming -> idle.copy(status = FieldStatus.RUNNING, need = DeviceNeed.FILES)
            wished && pair in here.failed -> idle.failed(TranslationFailure.NOT_DOWNLOADED).copy(need = DeviceNeed.FILES)
            else -> idle.copy(need = DeviceNeed.FILES)
        }
    }

    /** The saved translation of [input], if it was made from its language; a text of no stated language takes the one there is. */
    private suspend fun saved(field: TranslatedField, input: TranslationInput): TranslationHistory? = saved(field, input.text, input.target)?.takeIf { input.source == UNKNOWN_LANGUAGE || it.sourceLanguage == input.source }

    /** Waits for [wanted] while the field shows; one that nobody shows any more and that is not sent yet is dropped. */
    private suspend fun await(key: FieldKey, wanted: Wanted) {
        try {
            wanted.done.await()
        } finally {
            if (!wanted.done.isCompleted) withContext(NonCancellable) { leave(key, wanted) }
        }
    }

    private suspend fun leave(key: FieldKey, wanted: Wanted) = lock.withLock {
        if (wanted.pressed || waiting[wanted.ask] !== wanted) return@withLock
        wanted.fields.remove(key)
        if (key !in wanted.fields) settle(key, wanted) { it.idle() }
        if (wanted.fields.isEmpty()) waiting.remove(wanted.ask)
    }

    private fun pending(ask: Ask): Wanted? = waiting[ask] ?: running[ask]

    private suspend fun want(key: FieldKey, input: TranslationInput, title: String, work: WorkInfo?, pressed: Boolean): Wanted = lock.withLock {
        val ask = Ask(key.field, input)
        val wanted = pending(ask) ?: Wanted(ask, key, title, work).also { waiting[ask] = it }
        wanted.fields += key
        if (pressed) {
            wanted.pressed = true
            declined -= key
        }
        change(key) { FieldTranslation(FieldStatus.RUNNING, input.text, input.source, input.target, it.entry) }
        serve()
        wanted
    }

    /** Has a worker for each provider that a text waits for. Runs under [lock]. */
    private fun serve() = waiting.values.map { it.ask.field }.distinct().map { chosenFor(it)?.id }.distinct().forEach { id ->
        if (queues[id]?.worker?.isActive != true) queues[id] = Queue(scope.launch { work(id) })
    }

    /** Who translates [field] now. */
    private fun chosenFor(field: TranslatedField): StoredProvider? = prefs.prefRows.value?.translatorOf(field) { onDevice.holdingsNow() != null }

    /**
     * Translates the field [key] now, also when it has a translation already; [title] names its [work] in history. What this device [needs][DeviceNeed]
     * for it comes first: [from] is the language the person named, and a download that runs is waited for.
     */
    public fun translate(key: FieldKey, title: String, work: WorkInfo? = null, from: String? = null) {
        val now = fields.value[key] ?: return
        if (now.status == FieldStatus.RUNNING || now.status == FieldStatus.OFF || !translatable(key.source)) return
        if (now.need != null) {
            val language = from ?: now.language.takeIf { it != UNKNOWN_LANGUAGE } ?: return
            scope.launch {
                lock.withLock { declined -= key }
                wishes.update { it + (key to Wish(language, now.entry?.id)) }
            }
            return
        }
        scope.launch { want(key, now.input, title, work, pressed = true) }
    }

    /** Stops the translation of [key] and leaves the original. */
    public fun cancel(key: FieldKey) {
        scope.launch {
            wishes.update { it - key }
            lock.withLock {
                val now = fields.value[key]?.takeIf { it.status == FieldStatus.RUNNING } ?: return@withLock
                declined += key
                // why: what waits for its files was not asked for yet
                val wanted = pending(Ask(key.field, now.input)) ?: return@withLock change(key) { it.idle() }
                wanted.fields.removeAll { it == key }
                settle(key, wanted) { it.idle() }
                if (wanted.fields.isNotEmpty()) return@withLock
                if (waiting.remove(wanted.ask) == null) {
                    running.remove(wanted.ask)
                    if (running.values.none { it.queue === wanted.queue }) wanted.queue?.request?.cancel()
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

    /** The name of who translates [field], or nothing while nobody does. */
    public suspend fun providerName(field: TranslatedField): String = sender.translator(field)?.name.orEmpty()

    /** The id of who translates [field], or null while nobody does. */
    public suspend fun providerId(field: TranslatedField): String? = sender.translator(field)?.id

    /** Sends what waits for the provider [id] until nothing does. */
    private suspend fun work(id: String?) {
        while (true) {
            // why: the cards of one screen arrive one by one, and one request can hold them all
            delay(GATHER_MILLIS)
            val batch = lock.withLock {
                next(id).also { taken ->
                    taken.forEach {
                        waiting.remove(it.ask)
                        running[it.ask] = it
                        it.queue = queues[id]
                    }
                    // why: under the lock, so a text wanted from now on finds that it has to start the work again; one whose provider changed meanwhile has another queue
                    if (taken.isEmpty()) {
                        queues -= id
                        serve()
                    }
                }
            }
            if (batch.isEmpty()) return
            // why: what breaks here (a closed database) ends this batch, whose fields go back to idle below, and not the scope
            val job = scope.launch { runCatchingExceptions { ask(batch) } }
            lock.withLock { queues[id]?.request = job }
            job.join()
            lock.withLock {
                queues[id]?.request = null
                // why: a request that was cancelled or broke leaves nobody waiting, but for what waits for another provider
                batch.filter { !it.done.isCompleted && running[it.ask] === it }.forEach { finish(it) { now -> now.idle() } }
            }
        }
    }

    /** What goes in one request to the provider [id]: titles of one language pair up to the longest request, or any other text alone. */
    private fun next(id: String?): List<Wanted> {
        // why: the person may have turned AI off, for a field or for a source, since they pressed Translate
        waiting.values.filter { w -> w.fields.none(::allowed) }.forEach { w ->
            waiting.remove(w.ask)
            finish(w) { it.idle() }
        }
        val own = waiting.values.filter { chosenFor(it.ask.field)?.id == id }
        // why: automatic texts that waited while a request failed wait out the pause too, instead of each batch failing on its own
        val left = own.filter { w ->
            val held = if (w.pressed) null else paused(w.ask.field, chosenFor(w.ask.field), hereNow(id))
            if (held != null) {
                waiting.remove(w.ask)
                finish(w) { it.failed(held.reason) }
            }
            held == null
        }
        val first = left.firstOrNull() ?: return emptyList()
        if (first.owner.field != TranslatedField.TITLE) return listOf(first)
        val longest = prefs.prefRows.value?.longest() ?: 0
        val batch = ArrayList<Wanted>()
        for (w in left) {
            if (batch.size == BATCH) break
            if (w.owner.field != TranslatedField.TITLE || w.input.source != first.input.source || w.input.target != first.input.target) continue
            if (batch.isEmpty() || Json.encodeToString((batch + w).map { it.input.text }).length <= longest) batch += w
        }
        return batch
    }

    private fun allowed(key: FieldKey): Boolean = prefs.prefRows.value?.rules(parseSourceKey(key.source).first, key.field, device.metered.value, sender.restarts.value, onDevice.holdingsNow())?.let { it.policy.enabled && !it.sourceOff && it.mode != Mode.OFF } == true

    /** What this device has at this moment, when it is the provider [id]. */
    private fun hereNow(id: String?): DeviceHoldings? = if (id == DEVICE_PROVIDER) onDevice.holdingsNow() else null

    private suspend fun ask(batch: List<Wanted>) {
        // why: a list is one request instead of many, and this device makes none; its models would translate the brackets too
        if (batch.size > 1 && chosenFor(batch.first().ask.field)?.onDevice != true) {
            when (val answer = attempt(batch)) {
                is TranslationAnswer.Failed -> return fail(batch, answer)

                is TranslationAnswer.Translated -> {
                    val texts = textsOf(answer.result.text, batch.size)
                    if (texts != null) return batch.forEachIndexed { i, w -> store(w, texts[i], answer.result) }
                }
            }
        }
        // why: a small model may not keep to a list, and still translates one text
        batch.forEachIndexed { i, w ->
            // why: the person may have turned AI or the source off since the batch went out, and what is not asked goes back to idle with the end of the batch
            if (lock.withLock { w.fields.none(::allowed) }) return@forEachIndexed
            when (val answer = attempt(listOf(w))) {
                is TranslationAnswer.Translated -> store(w, answer.result.text, answer.result)
                is TranslationAnswer.Failed -> if (answer.lasts) return fail(batch.drop(i), answer) else fail(listOf(w), answer)
            }
        }
    }

    private suspend fun attempt(batch: List<Wanted>): TranslationAnswer {
        val input = batch.first().input
        val text = if (batch.size == 1) input.text else Json.encodeToString(batch.map { it.input.text })
        return sender.attempt(TranslationRequest(text, input.source, input.target, list = batch.size > 1), batch.first().ask.field)
    }

    private suspend fun store(wanted: Wanted, text: String, result: TranslationResult) {
        val owner = wanted.owner
        val entry = result.sign(
            TranslationHistory(
                id = Uuid.random().toString(),
                source = owner.source,
                workId = owner.workId,
                workKind = owner.kind.stored,
                field = owner.field.id,
                titleReference = wanted.title,
                sourceText = wanted.input.text,
                sourceLanguage = wanted.input.source,
                targetLanguage = wanted.input.target,
                createdAtMillis = clock(),
                provider = "",
                model = "",
                credentialAlias = null,
                credentialVersion = null,
                result = clean(owner.field, text),
                providerId = "",
                workType = wanted.work?.type,
                workCover = wanted.work?.cover,
                workUrl = wanted.work?.url,
                contentRating = wanted.work?.rating,
                entry = wanted.work?.entry,
                creatorId = wanted.work?.creatorId,
                creatorName = wanted.work?.creatorName,
            ),
        )
        // why: what the person stopped waiting for is neither shown nor kept
        if (lock.withLock { wanted.fields.isEmpty() }) return
        if (!keep(owner.field, entry)) return fail(listOf(wanted), TranslationAnswer.Failed(TranslationFailure.NO_ANSWER, result.provider))
        lock.withLock {
            goOn(wanted.ask.field, result.provider)
            finish(wanted) { done(entry) }
        }
    }

    private suspend fun keep(field: TranslatedField, entry: TranslationHistory): Boolean = (entry.result.isNotEmpty() && runCatchingExceptions { history.record(entry, cacheKey(field, entry.sourceText, entry.targetLanguage)) }.isSuccess).also { if (it) prune() }

    /** Deletes what the history has held for more than [KEPT_DAYS] days. */
    private suspend fun prune() {
        val now = clock()
        // why: it reads the whole table, which has no index on the time, so once a day is enough
        val due = lock.withLock { (prunedAtMillis?.let { now - it !in 0 until DAY_MILLIS } ?: true).also { if (it) prunedAtMillis = now } }
        if (due) runCatchingExceptions { history.deleteBefore(now - KEPT_DAYS * DAY_MILLIS) }
    }

    /** [TranslationHistories.translateAgain] for [entry]. */
    internal suspend fun translateAgain(entry: TranslationHistory): Retranslation {
        val field = TranslatedField.entries.firstOrNull { it.id == entry.field }
        val refused = !prefs.prefValue(AiEnabledPref) || !translatable(entry.source) || prefs.prefValue(sourceAiPref(parseSourceKey(entry.source).first)) == AI_FOR_SOURCE_NEVER
        if (field == null || refused || prefs.prefValue(field.mode) == AI_MODE_OFF) return Retranslation.Failed(TranslationFailure.NO_ANSWER)
        return when (val answer = sender.attempt(TranslationRequest(entry.sourceText, entry.sourceLanguage, entry.targetLanguage), field)) {
            is TranslationAnswer.Failed -> Retranslation.Failed(answer.reason)

            is TranslationAnswer.Translated -> {
                val again = answer.result.sign(entry.copy(id = Uuid.random().toString(), createdAtMillis = clock(), result = clean(field, answer.result.text)))
                if (!keep(field, again)) return Retranslation.Failed(TranslationFailure.NO_ANSWER)
                lock.withLock { goOn(field, answer.result.provider) }
                show(field, again)
                Retranslation.Done(again.id)
            }
        }
    }

    /** Puts [entry] wherever its text is on screen. */
    private fun show(field: TranslatedField, entry: TranslationHistory) = fields.update { all ->
        all.mapValues { (key, now) ->
            when {
                key.field != field || now.input != TranslationInput(entry.sourceText, entry.sourceLanguage, entry.targetLanguage) || now.status == FieldStatus.OFF -> now
                now.status == FieldStatus.RUNNING -> now.copy(entry = entry)
                else -> done(entry).copy(original = now.original)
            }
        }
    }

    /** Goes back to the original where the deleted entry [id] shows, or any entry for null. */
    internal fun forget(id: String? = null) {
        val gone = fields.value.filterValues { now -> now.entry != null && (id == null || now.entry.id == id) }.keys
        wishes.update { it - gone }
        fields.update { all ->
            all.mapValues { (_, now) ->
                if (now.entry == null || (id != null && now.entry.id != id)) now else now.copy(entry = null, original = false).let { if (it.status == FieldStatus.DONE) it.copy(status = FieldStatus.OFFERED, failure = null) else it }
            }
        }
    }

    private suspend fun fail(batch: List<Wanted>, answer: TranslationAnswer.Failed) {
        if (batch.isEmpty()) return
        val provider = sender.translator(batch.first().ask.field)
        lock.withLock {
            if (answer.reason != TranslationFailure.LIMIT && answer.lasts) {
                val pause = Pause(clock() + PAUSE_MILLIS, answer.reason, answer.provider, sender.restarts.value, hereNow(answer.provider?.id))
                // why: a server that is away is not asked anew for each kind of text it translates
                (TranslatedField.entries.filter { chosenFor(it) == answer.provider } + batch.first().ask.field).forEach { pauses[it] = pause }
            }
            val switched = answer.reason != TranslationFailure.LIMIT && provider != answer.provider
            batch.forEach { w -> if (switched) askAnew(w) else finish(w) { it.failed(answer.reason) } }
        }
    }

    /** Puts [wanted] back in the queue, for the provider that is chosen now; a text that nobody shows or pressed for any more is let go. Runs under [lock]. */
    private fun askAnew(wanted: Wanted) {
        if (running[wanted.ask] !== wanted) return
        if (!wanted.pressed) {
            val (shown, gone) = wanted.fields.partition { it in watchers }
            gone.forEach { key -> settle(key, wanted) { it.idle() } }
            wanted.fields.clear()
            wanted.fields += shown
        }
        if (wanted.fields.isEmpty()) return finish(wanted) { it.idle() }
        running.remove(wanted.ask)
        waiting[wanted.ask] = wanted
    }

    /** Whether [failed], of a text of [field], is a failure of another provider than [provider]. Read under [lock]. */
    private fun leftBehind(field: TranslatedField, failed: FieldTranslation, provider: StoredProvider?): Boolean = when (failed.failure) {
        TranslationFailure.NO_ANSWER -> pauses[field]?.provider != provider
        TranslationFailure.DEVICE, TranslationFailure.NOT_DOWNLOADED -> provider?.onDevice != true
        TranslationFailure.LIMIT, null -> false
    }

    private fun finish(wanted: Wanted, state: (FieldTranslation) -> FieldTranslation) {
        wanted.fields.toSet().forEach { key -> settle(key, wanted, state) }
        if (running[wanted.ask] === wanted) running.remove(wanted.ask)
        wanted.done.complete(Unit)
    }

    /** Changes [key] only while it waits for [wanted]: its source may be off by now, or its text or target another one, which has a request of its own. */
    private fun settle(key: FieldKey, wanted: Wanted, state: (FieldTranslation) -> FieldTranslation) = change(key) { if (it.status == FieldStatus.RUNNING && it.input == wanted.input) state(it) else it }

    /** The pause that holds back [field] with its [provider]. Read under [lock]. */
    private fun paused(field: TranslatedField, provider: StoredProvider?, here: DeviceHoldings?): Pause? = pauses[field]?.takeIf { clock() < it.untilMillis && it.provider == provider && it.restart == sender.restarts.value && it.here?.installed == here?.installed }

    /** Ends the pause of [field] and of whatever else waits for [provider], which answered. Runs under [lock]. */
    private fun goOn(field: TranslatedField, provider: StoredProvider) {
        pauses -= field
        pauses.entries.removeAll { it.value.provider?.id == provider.id }
    }

    private suspend fun saved(field: TranslatedField, text: String, target: String): TranslationHistory? = runCatchingExceptions { history.cached(cacheKey(field, text, target)) }.getOrNull()

    /** [state], keeping the original the person went back to. */
    private fun put(key: FieldKey, state: FieldTranslation?) = fields.update { all ->
        if (state == null) all - key else all + (key to state.copy(original = all[key]?.original == true && state.status == FieldStatus.DONE))
    }

    private fun change(key: FieldKey, to: (FieldTranslation) -> FieldTranslation) = fields.update { all -> all[key]?.let { all + (key to to(it)) } ?: all }

    private fun Map<String, String>.rules(extension: String, field: TranslatedField, metered: Boolean, restart: Int, here: DeviceHoldings?): Rules {
        val tag = deviceLanguageTag()
        val source = read(sourceAiPref(extension))
        val target = contentLanguageFor(titlesLanguagePick(read(sourceTitlesLanguagePref(extension)), otherLanguagesRule(read(OtherLanguagesPref), read(TitlesLanguagePref))), tag)
        val provider = translatorOf(field) { here != null }
        // why: this device sends nothing, whatever the connection
        val onMetered = when (if (metered && provider?.onDevice != true) read(AiMeteredPref) else "auto") {
            "auto" -> Mode.AUTO
            "off" -> Mode.SAVED
            else -> Mode.MANUAL
        }
        val mode = when (read(field.mode)) {
            AI_MODE_AUTO -> if (source == AI_FOR_SOURCE_MANUAL) Mode.MANUAL else onMetered
            AI_MODE_MANUAL -> Mode.MANUAL
            else -> Mode.OFF
        }
        // why: a romanized pick (ja-ro) asks a source for another script of its own title, not for a translation
        val policy = TranslationPolicy(read(AiEnabledPref) && provider?.ready == true && !target.endsWith("-ro"), target, keptLanguagesFor(read(KeptLanguagesPref), tag))
        return Rules(policy, mode, source == AI_FOR_SOURCE_NEVER, longest(), provider, restart, here.takeIf { provider?.onDevice == true })
    }
}

/** Whether this device is chosen for any kind of text. */
private fun usesDevice(rows: Map<String, String>): Boolean = TranslatedField.entries.any { rows.translatorId(it) == DEVICE_PROVIDER }

/** Whether text of [source] may go to a model: never Telegram's, whose terms rule it out (docs/telegram.md). */
private fun translatable(source: String): Boolean = parseSourceKey(source).first != TELEGRAM_SOURCE

private fun FieldTranslation.idle(): FieldTranslation = copy(status = if (entry == null) FieldStatus.OFFERED else FieldStatus.DONE)

private fun FieldTranslation.failed(reason: TranslationFailure): FieldTranslation = copy(status = if (entry == null) FieldStatus.FAILED else FieldStatus.DONE, failure = reason)

private val FieldTranslation.input: TranslationInput get() = TranslationInput(text, language, target)

private fun done(entry: TranslationHistory) = FieldTranslation(FieldStatus.DONE, entry.sourceText, entry.sourceLanguage, entry.targetLanguage, entry)

private fun Map<String, String>.longest(): Int = read(AiLengthPref).toIntOrNull() ?: 0

private fun clean(field: TranslatedField, text: String): String = if (field == TranslatedField.TITLE) text.trim().replace(whitespace, " ") else text.trim()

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
private const val REMEMBERED = 200
private const val PAUSE_MILLIS = 5 * 60_000L
