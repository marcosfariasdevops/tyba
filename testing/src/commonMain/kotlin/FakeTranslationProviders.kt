package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/**
 * [TranslationProviders] over a list in memory, for the pages that show and change them. It follows the rules of the interface for the choices, the key versions, the consent and
 * a key that must not go to another host; [refuse] makes the next saves fail and [testing] is what a test of a draft does.
 */
public class FakeTranslationProviders(saved: List<SavedProvider> = emptyList(), private val clock: () -> Long = { 0L }) : TranslationProviders {
    override val saved: MutableStateFlow<List<SavedProvider>> = MutableStateFlow(saved)

    public var refuse: DraftProblem? = null

    /** What the device's secret store says; while it says something no key is saved. */
    public var storeProblem: SecretFailure? = null

    /** The steps of a test; one that suspends here stays at the step before. */
    public var testing: suspend (ProviderDraft, emit: suspend (ProviderTest) -> Unit) -> Unit = { draft, emit ->
        emit(ProviderTest.AskingModels)
        emit(ProviderTest.Connected(listOf(ProviderModel("m1", "Model 1")), draft.model.ifBlank { null }, 800))
    }

    /** What [retry] finds. */
    public var health: ProviderHealth? = ProviderHealth(problem = null, sinceMillis = 0)

    /** The drafts tested, in order. */
    public val tested: MutableList<ProviderDraft> = mutableListOf()

    /** The ids of [retry], in order. */
    public val retried: MutableList<String> = mutableListOf()

    /** When each kind of text is translated, as [choose] said it: as it shows, or on demand. */
    public val automatics: MutableMap<TranslatedField, Boolean> = mutableMapOf()

    private var added = 0

    // how many keys each provider had, which one that asks for none now does not say
    private val versions = HashMap<String, Int>()

    override suspend fun save(draft: ProviderDraft): ProviderSave {
        val before = draft.id?.let { id -> saved.value.firstOrNull { it.id == id } ?: return ProviderSave.Refused(DraftProblem.GONE) }
        problem(draft, before)?.let { return ProviderSave.Refused(it) }
        val sameHost = before != null && providerHost(before.baseUrl) == providerHost(draft.baseUrl)
        val version = (before?.let { it.key?.version ?: versions[it.id] } ?: 0) + if (draft.key?.secret != null) 1 else 0
        val next = SavedProvider(
            id = before?.id ?: "p${++added}",
            name = draft.name,
            baseUrl = draft.baseUrl,
            model = draft.model,
            modelName = draft.modelName,
            external = draft.external,
            key = draft.key?.let { ProviderKey(it.alias, version) },
            allowedAtMillis = before?.allowedAtMillis.takeIf { sameHost && draft.external },
            translates = before?.translates ?: if (saved.value.isEmpty()) setOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION) else emptySet(),
            health = before?.health,
        )
        versions[next.id] = version
        saved.update { all -> if (before == null) all + next else all.map { if (it.id == next.id) next else it } }
        return ProviderSave.Saved(next.id)
    }

    private fun problem(draft: ProviderDraft, before: SavedProvider?): DraftProblem? {
        val key = draft.key
        return refuse ?: when {
            draft.name.isBlank() -> DraftProblem.NAME_MISSING
            providerHost(draft.baseUrl) == null -> DraftProblem.ADDRESS_INVALID
            (draft.external || key != null) && !draft.baseUrl.startsWith("https://") -> DraftProblem.ADDRESS_NOT_SECURE
            draft.model.isBlank() -> DraftProblem.MODEL_MISSING
            key == null -> null
            key.alias.isBlank() -> DraftProblem.KEY_NAME_MISSING
            key.secret == null && (before?.key?.saved != true || providerHost(before.baseUrl) != providerHost(draft.baseUrl)) -> DraftProblem.KEY_NEEDED
            key.secret?.isBlank() == true -> DraftProblem.KEY_INVALID
            key.secret != null && storeProblem != null -> DraftProblem.KEY_NOT_STORED
            else -> null
        }
    }

    override suspend fun choose(id: String?, fields: Collection<TranslatedField>, automatic: Boolean?): Unit = saved.update { all ->
        if (id != null && all.none { it.id == id }) return@update all
        if (id != null && automatic != null) fields.forEach { automatics[it] = automatic }
        all.map { it.copy(translates = if (it.id == id) it.translates + fields else it.translates - fields.toSet()) }
    }

    override suspend fun delete(id: String): Unit = saved.update { all -> all.filterNot { it.id == id } }

    override suspend fun replaceKey(id: String, secret: String): ProviderSave {
        val now = saved.value.firstOrNull { it.id == id } ?: return ProviderSave.Refused(DraftProblem.GONE)
        return save(now.draft().copy(key = KeyDraft(now.key?.alias.orEmpty(), secret)))
    }

    override suspend fun removeKey(id: String): Unit = change(id) { it.copy(key = it.key?.copy(saved = false)) }

    override suspend fun allow(id: String, allowed: Boolean): Unit = change(id) { it.copy(allowedAtMillis = if (allowed && it.external) clock() else null) }

    override suspend fun keyStoreProblem(): SecretFailure? = storeProblem

    override fun test(draft: ProviderDraft): Flow<ProviderTest> = flow {
        tested += draft
        testing(draft) { emit(it) }
    }

    override suspend fun retry(id: String): ProviderHealth? {
        retried += id
        change(id) { it.copy(health = health) }
        return health
    }

    private fun change(id: String, to: (SavedProvider) -> SavedProvider) = saved.update { all -> all.map { if (it.id == id) to(it) else it } }
}
