@file:OptIn(ExperimentalNativeApi::class, ExperimentalAtomicApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.AllowlistedHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TrafficWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import kotlinx.coroutines.flow.first
import org.koin.core.Koin
import platform.UIKit.UIViewController
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.experimental.ExperimentalNativeApi
import kotlin.experimental.xor
import kotlin.io.encoding.Base64

private const val QUERY = "alice"

/** What the manifest of an extension names that has nothing to do with the refused addresses. */
private const val OTHER_DOMAIN = "example.org"

/** What the clients of the network did since the last [reset]. */
internal class ProofTraffic : TrafficWatch {
    private val proxied = AtomicInt(0)
    private val direct = AtomicInt(0)
    private val connections = AtomicInt(0)
    private val asked = concurrentSet<String>()
    private val connected = concurrentSet<String>()

    override fun request(host: String, proxied: Boolean) {
        val _ = (if (proxied) this.proxied else direct).incrementAndFetch()
        asked += host
    }

    override fun connection(host: String) {
        val _ = connections.incrementAndFetch()
        connected += host
    }

    fun reset() {
        for (count in listOf(proxied, direct, connections)) count.store(0)
        asked.clear()
        connected.clear()
    }

    /** Whether every request was given the proxy, and the proxy was asked for every host: a session that went around it would leave its host out. */
    fun allThroughTheProxy(): Boolean = proxied.load() > 0 && direct.load() == 0 && connected.containsAll(asked.toSet())

    override fun toString(): String = "proxied=${proxied.load()} direct=${direct.load()} connections=${connections.load()} asked=${asked.sorted()} connected=${connected.sorted()}"
}

/**
 * Proves with the app's own graph that the Keychain seals its secrets, that a signed extension installs and searches, that a name leading to a
 * local address is refused, and that a web view keeps to its extension's sites, for the simulator job of `ios.yml`, which reads the lines it prints. Only a debug build has a way here
 * (`TybaApp.swift`), and another one refuses it.
 */
internal fun extensionProofScreen(koin: Koin, traffic: ProofTraffic, ids: List<String>, refused: List<String>): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves an extension" }
    return ComposeUIViewController {
        LaunchedEffect(Unit) {
            val sync = koin.get<SyncService>()
            val extensions = koin.get<ExtensionRepository>()
            // why: a run on macOS is long, so each part runs whatever became of the one before
            prove("identity") { proveIdentity(sync) }
            prove("secrets") { proveSecrets(sync, koin.get()) }
            prove("signature") { proveSignature(extensions, extensions.entry(ids.first())) }
            prove("search") { proveSearch(extensions, koin.get(), traffic, ids) }
            prove("refusals") { proveRefusals(koin.get(), refused) }
            prove("web-view") { proveWebView(koin.get(), koin.get(), refused) }
            println("proof: done")
        }
    }
}

/** Runs [proof] and prints how it went, for the script that reads the lines. */
internal suspend fun prove(part: String, proof: suspend () -> Unit) {
    val failure = refusalOf(proof)
    println(if (failure == null) "proof: passed=$part" else "proof: failed=$part ${failure.stackTraceToString()}")
}

/** The certificate is public, and the script has OpenSSL read it and check its signature. */
private suspend fun proveIdentity(sync: SyncService) {
    val identity = sync.identity()
    check(DeviceIdentity.decode(identity.encode())?.id == identity.id) { "the identity does not read back" }
    println("proof: identity=${identity.id} certificate=${identity.certificateText}")
}

/** The app started before this run and sealed its identity then, so a row that opens now opened under the key the Keychain kept. */
private suspend fun proveSecrets(sync: SyncService, prefs: PrefStore) {
    sync.identity()
    val state = prefs.secretState.first()
    println("proof: store=${prefs.secretStore} $state")
    check(state == SecretState(SecretStore.SEALED) && !sync.temporaryIdentity.value) { "the secrets are not sealed under a key of the Keychain" }
}

/** What the official repo offers as [id], once its index is signed with the key in the app. */
private suspend fun ExtensionRepository.entry(id: String): IndexEntry {
    seedOfficialRepo()
    val repo = previewRepo(OFFICIAL_REPO_URL)
    check(repo.key == KeyCheck.Trusted) { "the repo's key is not the one in the app" }
    return repo.index.extensions.firstOrNull { it.id == id } ?: error("no $id in ${repo.index.extensions.map { it.id }}")
}

private suspend fun proveSignature(extensions: ExtensionRepository, entry: IndexEntry) {
    val signature = Base64.decode(entry.signature).also { it[0] = it[0] xor 1 }
    val refusal = refusalOf { extensions.install(OFFICIAL_REPO_URL, entry.copy(signature = Base64.encode(signature))) }
    check(refusal is ExtensionRejected && extensions.installed().first().none { it.id == entry.id }) { "a changed signature was not refused: $refusal" }
    println("proof: signature refused=${refusal.message}")
}

/** Passes with the first of [ids] that installs and answers. */
private suspend fun proveSearch(extensions: ExtensionRepository, browse: BrowseRepository, traffic: ProofTraffic, ids: List<String>) {
    for (id in ids) {
        val entry = extensions.entry(id)
        val asked = extensions.install(OFFICIAL_REPO_URL, entry) as? InstallResult.NeedsApproval ?: error("$id asked for no domain")
        check(extensions.install(OFFICIAL_REPO_URL, entry, asked.domains, asked.hiddenBrowser) == InstallResult.Installed) { "$id did not install" }
        println("proof: installed=$id version=${entry.version} domains=${asked.domains}")
        traffic.reset()
        val found = runCatchingExceptions { browse.search(id, QUERY).items }.getOrElse {
            // why: the source's own server may refuse a runner's address, which says nothing about the app; the next one is asked
            println("proof: unanswered=$id $it")
            continue
        }
        println("proof: traffic $traffic")
        check(traffic.allThroughTheProxy()) { "a request did not go through the proxy" }
        if (found.isEmpty()) continue
        println("proof: search=$id items=${found.size} first=${found.first().title}")
        return
    }
    error("no extension answered")
}

/** [refused] are addresses of names that lead to a local address; each is asked for as an extension whose manifest names it would, and as one whose manifest does not. */
private suspend fun proveRefusals(http: HttpFetcher, refused: List<String>) {
    for (url in refused) {
        val name = url.substringAfter("://").substringBefore('/').substringBefore(':')
        val unnamed = refusalOf { AllowlistedHttp(listOf(OTHER_DOMAIN), inner = http).fetch(HttpRequest(url)) }
        check(unnamed is ExtensionRejected) { "$name is not in the manifest and was asked for: $unnamed" }
        val local = refusalOf { AllowlistedHttp(listOf(name), inner = http).fetch(HttpRequest(url)) }
        // why: any other failure (no such name, a certificate) would come from past the address filter
        check(local?.message?.contains("resolves only to local addresses") == true) { "$name was not refused for its address: $local" }
        println("proof: address refused=$name because=${local.message}")
    }
}

internal suspend fun refusalOf(attempt: suspend () -> Unit): Throwable? = runCatchingExceptions { attempt() }.exceptionOrNull()
