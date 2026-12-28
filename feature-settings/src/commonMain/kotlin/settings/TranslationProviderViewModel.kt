package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DraftProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderSave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.providerHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.sameServer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val translationProviderModule: Module = module { viewModel { TranslationProviderViewModel(get()) } }

/**
 * The form of one provider. [saved] is the provider it changes, as it was when the form opened or last changed it; null for a new one. The permission is for [allowedHost]
 * alone, so another address asks for it again. [models] is what the last test listed.
 */
data class ProviderForm(val draft: ProviderDraft, val saved: SavedProvider? = null, val allowedHost: String? = null, val models: List<ProviderModel> = emptyList()) {
    val host: String? get() = providerHost(draft.baseUrl.trim())
    val allowed: Boolean get() = host != null && host == allowedHost

    /** Whether the address is still of the host the provider was saved with, to which alone its permission goes. */
    val sameHost: Boolean get() = saved != null && host == providerHost(saved.baseUrl)

    /** Whether the address is still of the server the provider was saved with, its port included, to which alone its key goes. */
    val keyServer: Boolean get() = saved != null && sameServer(saved.baseUrl, draft.baseUrl.trim())

    /** Whether the form keeps the saved key, which shows masked. */
    val keepsKey: Boolean get() = keyServer && saved?.key?.saved == true && draft.key != null && draft.key?.secret == null

    /** Whether each field has something, so the form can be saved; whether it is right is for the save to say. */
    val filled: Boolean get() {
        val key = sent().key
        return draft.name.isNotBlank() && draft.baseUrl.isNotBlank() && draft.model.isNotBlank() && (key == null || (key.alias.isNotBlank() && (keepsKey || !key.secret.isNullOrBlank())))
    }

    /** This form after the permission of its provider changed on another page, as [all] has it now. */
    fun following(all: List<SavedProvider>): ProviderForm {
        val before = saved ?: return this
        val now = all.firstOrNull { it.id == before.id } ?: return this
        if (now.allowedAtMillis == before.allowedAtMillis) return this
        val old = providerHost(before.baseUrl)
        // why: what the person answered for another host they typed stays
        val permitted = if (allowedHost == null || allowedHost == old) old.takeIf { now.allowedAtMillis != null } else allowedHost
        return copy(saved = before.copy(allowedAtMillis = now.allowedAtMillis), allowedHost = permitted)
    }

    /** The draft without the spaces around what was typed, and with no key when none was given. */
    fun sent(): ProviderDraft {
        val key = draft.key?.let { KeyDraft(it.alias.trim(), it.secret?.trim()) }
        // why: a removed key still names itself, so only a person who clears its name too says the provider asks for none
        val none = key != null && !keepsKey && key.alias.isEmpty() && key.secret.isNullOrEmpty()
        val model = draft.model.trim()
        return draft.copy(name = draft.name.trim(), baseUrl = draft.baseUrl.trim(), model = model, modelName = draft.modelName.trim().ifEmpty { model }, key = key.takeIf { !none })
    }
}

/**
 * The saved providers and the [form] open over them; null shows the list. [test] is how far the test of the form is, [refused] why its last save was not taken,
 * [store] why the device can keep no key now, and [retrying] whether the provider in use is being asked again. [replacing] is whether the dialog for a new key is open.
 */
data class TranslationProviderState(
    val saved: List<SavedProvider> = emptyList(),
    val loaded: Boolean = false,
    val form: ProviderForm? = null,
    val test: ProviderTest? = null,
    val refused: DraftProblem? = null,
    val store: SecretFailure? = null,
    val saving: Boolean = false,
    val retrying: Boolean = false,
    val replacing: Boolean = false,
) {
    val inUse: SavedProvider? get() = saved.firstOrNull { it.inUse }
    val testing: Boolean get() = test is ProviderTest.AskingModels || test is ProviderTest.AskingModel

    /** What is wrong with the form, from its save or its test. */
    val problem: DraftProblem? get() = refused ?: (test as? ProviderTest.Invalid)?.problem
    val canTest: Boolean get() = form != null && form.draft.baseUrl.isNotBlank() && !testing && !saving
    val canSave: Boolean get() = form != null && form.filled && !testing && !saving && (test as? ProviderTest.Failed)?.problem != ProviderProblem.KEY_REJECTED
}

/** What the list of providers can ask for. */
interface ProviderListActions {
    /** Opens the form of a new provider: an outside service when [external], else a server of the person's own. */
    fun add(external: Boolean)

    /** Opens the form of the saved provider [id]. */
    fun edit(id: String)

    fun use(id: String)

    /** Puts the outside service [id] in use with the permission it did not have. */
    fun allowAndUse(id: String)

    /** Asks the provider in use again. */
    fun retry()
}

/** What the fields of the form change. */
interface ProviderFieldActions {
    fun changeName(name: String)

    fun changeAddress(address: String)

    fun changeAlias(alias: String)

    /** Takes a typed key; an empty one goes back to the saved key. */
    fun changeKey(secret: String)

    fun changeModel(model: ProviderModel)

    fun openReplace()
}

/** What the saved key of the form's provider can go through, each at once. */
interface ProviderKeyActions {
    fun closeReplace()

    /** Gives the provider the key [secret]; a refused one leaves the dialog open with the reason. */
    fun replaceKey(secret: String)

    /** Deletes the key; its name stays for the next one. */
    fun removeKey()

    /** Asks the device's secret store whether it can keep a key now. */
    fun checkStore()
}

/** What the form can ask for. */
interface ProviderFormActions :
    ProviderFieldActions,
    ProviderKeyActions {
    /** Leaves the form for the list, and forgets what was typed in it. */
    fun close()

    /** Allows text to go to the host of the form, or takes that back: at once where the provider is saved with that host, else when it is saved. */
    fun allow(allowed: Boolean)

    /** Saves the form and goes back to the list; a refused one stays open and says why. */
    fun save()

    fun delete(id: String)

    /** Tests the form as it is, saved or not. */
    fun test()

    /** Stops the test that runs, and forgets what the last one said. */
    fun stopTest()
}

/** The pages of the AI providers: the list, and the form of one with its test. */
class TranslationProviderViewModel(private val providers: TranslationProviders) :
    ViewModel(),
    ProviderListActions,
    ProviderFormActions {
    private val mutableState = MutableStateFlow(TranslationProviderState())
    val state: StateFlow<TranslationProviderState> = mutableState.asStateFlow()
    private var testing: Job? = null

    init {
        viewModelScope.launch { providers.saved.collect { saved -> mutableState.update { it.copy(saved = saved, loaded = true, form = it.form?.following(saved)) } } }
    }

    override fun add(external: Boolean) = open(ProviderForm(ProviderDraft(external = external)))

    override fun edit(id: String) {
        val saved = state.value.saved.firstOrNull { it.id == id } ?: return
        open(ProviderForm(saved.draft(), saved, saved.allowedAtMillis?.let { providerHost(saved.baseUrl) }))
    }

    private fun open(form: ProviderForm) {
        testing?.cancel()
        mutableState.update { it.copy(form = form, test = null, refused = null, replacing = false) }
        checkStore()
    }

    override fun close() {
        testing?.cancel()
        mutableState.update { it.copy(form = null, test = null, refused = null, replacing = false) }
    }

    override fun changeName(name: String) = change { it.copy(name = name) }

    override fun changeAddress(address: String) = change { it.copy(baseUrl = address) }

    override fun changeAlias(alias: String) = change { it.copy(key = (it.key ?: KeyDraft("", "")).copy(alias = alias)) }

    override fun changeKey(secret: String) {
        val had = state.value.form?.saved?.key != null
        change { it.copy(key = (it.key ?: KeyDraft("", "")).copy(secret = secret.ifEmpty { if (had) null else "" })) }
    }

    override fun changeModel(model: ProviderModel) = change { it.copy(model = model.id, modelName = model.name) }

    /** What a test or a refused save said is about the draft before, so it goes with the change. */
    private fun change(to: (ProviderDraft) -> ProviderDraft) {
        testing?.cancel()
        mutableState.update { now ->
            val form = now.form ?: return@update now
            val next = form.copy(draft = to(form.draft))
            // why: another host has other models
            now.copy(form = if (next.host == form.host) next else next.copy(models = emptyList()), test = null, refused = null)
        }
    }

    override fun allow(allowed: Boolean) {
        val form = state.value.form ?: return
        mutableState.update { it.copy(form = it.form?.copy(allowedHost = if (allowed) form.host else null)) }
        val saved = form.saved
        if (saved != null && saved.external && form.sameHost) viewModelScope.launch { providers.allow(saved.id, allowed) }
    }

    override fun save() {
        val form = state.value.form ?: return
        if (state.value.saving) return
        testing?.cancel()
        mutableState.update { it.copy(saving = true, test = null, refused = null) }
        viewModelScope.launch {
            when (val result = providers.save(form.sent())) {
                is ProviderSave.Refused -> mutableState.update { it.copy(saving = false, refused = result.problem) }

                is ProviderSave.Saved -> {
                    val had = providers.saved.first().firstOrNull { it.id == result.id }?.allowedAtMillis != null
                    // why: allowing again would move the day the person did it
                    if (form.draft.external && had != form.allowed) providers.allow(result.id, form.allowed)
                    mutableState.update { it.copy(saving = false) }
                    close()
                }
            }
        }
    }

    override fun use(id: String) {
        viewModelScope.launch { providers.use(id) }
    }

    override fun allowAndUse(id: String) {
        viewModelScope.launch {
            providers.allow(id, true)
            providers.use(id)
        }
    }

    override fun delete(id: String) {
        close()
        viewModelScope.launch { providers.delete(id) }
    }

    override fun test() {
        val draft = state.value.form?.sent() ?: return
        testing?.cancel()
        mutableState.update { it.copy(refused = null) }
        testing = viewModelScope.launch {
            providers.test(draft).collect { step ->
                val listed = (step as? ProviderTest.Connected)?.models ?: (step as? ProviderTest.Failed)?.models.orEmpty()
                // why: a provider can list a model twice, and the picker keys its rows by id
                val models = listed.distinctBy { it.id }
                mutableState.update { it.copy(test = step, form = if (models.isEmpty()) it.form else it.form?.copy(models = models)) }
            }
        }
    }

    override fun stopTest() {
        testing?.cancel()
        mutableState.update { it.copy(test = null) }
    }

    override fun retry() {
        val id = state.value.inUse?.id ?: return
        if (state.value.retrying) return
        mutableState.update { it.copy(retrying = true) }
        viewModelScope.launch {
            providers.retry(id)
            mutableState.update { it.copy(retrying = false) }
        }
    }

    override fun checkStore() {
        viewModelScope.launch {
            val store = providers.keyStoreProblem()
            mutableState.update { it.copy(store = store) }
        }
    }

    override fun openReplace() = mutableState.update { it.copy(replacing = true, refused = null) }

    override fun closeReplace() = mutableState.update { it.copy(replacing = false, refused = null) }

    override fun replaceKey(secret: String) {
        val id = state.value.form?.saved?.id ?: return
        if (state.value.saving) return
        stopTest()
        mutableState.update { it.copy(saving = true, refused = null) }
        viewModelScope.launch {
            when (val result = providers.replaceKey(id, secret.trim())) {
                is ProviderSave.Refused -> mutableState.update { it.copy(saving = false, refused = result.problem) }
                is ProviderSave.Saved -> follow(id) { it.copy(saving = false, replacing = false) }
            }
        }
    }

    override fun removeKey() {
        val saved = state.value.form?.saved ?: return
        stopTest()
        closeReplace()
        viewModelScope.launch {
            providers.removeKey(saved.id)
            follow(saved.id) { now -> now.copy(form = now.form?.copy(draft = now.form.draft.copy(key = KeyDraft(saved.key?.alias.orEmpty())))) }
        }
    }

    /** Takes the provider [id] as it is saved now into its form, which keeps what was typed. */
    private suspend fun follow(id: String, also: (TranslationProviderState) -> TranslationProviderState) {
        val saved = providers.saved.first().firstOrNull { it.id == id }
        mutableState.update { now -> also(if (now.form?.saved?.id == id) now.copy(form = now.form.copy(saved = saved)) else now) }
    }
}
