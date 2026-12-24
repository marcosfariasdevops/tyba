@file:OptIn(ExperimentalNativeApi::class, ExperimentalAtomicApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import kotlinx.coroutines.CancellationException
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

/** What the clients of the network did since the last [reset]. */
internal class ProofTraffic : TrafficWatch {
    private val proxied = AtomicInt(0)
    private val direct = AtomicInt(0)
    private val connections = AtomicInt(0)
    private val asked = concurrentSet<String>()
    private val connected = concurrentSet<String>()

    override fun request(host: String, proxied: Boolean) {
        (if (proxied) this.proxied else direct).incrementAndFetch()
        asked += host
    }

    override fun connection(host: String) {
        connections.incrementAndFetch()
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
 * Proves with the app's own graph that a signed extension installs and searches, and that a name leading to a local address is refused, for the
 * simulator job of `ios.yml`, which reads the lines it prints. Only a debug build has a way here (`TybaApp.swift`), and another one refuses it.
 */
internal fun extensionProofScreen(koin: Koin, traffic: ProofTraffic, ids: List<String>, refused: List<String>): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves an extension" }
    return ComposeUIViewController {
        LaunchedEffect(Unit) {
            try {
                proveIdentity(koin.get())
                val domains = proveSearch(koin.get(), koin.get(), traffic, ids)
                proveRefusals(koin.get(), domains, refused)
                println("proof: done")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("proof: failed ${e.stackTraceToString()}")
            }
        }
    }
}

/** The certificate is public, and the script has OpenSSL read it and check its signature. */
private suspend fun proveIdentity(sync: SyncService) {
    val identity = sync.identity()
    check(DeviceIdentity.decode(identity.encode())?.id == identity.id) { "the stored identity does not read back" }
    println("proof: identity=${identity.id} certificate=${identity.certificateText}")
}

/** Returns the domains of the first of [ids] that installed and answered. */
private suspend fun proveSearch(extensions: ExtensionRepository, browse: BrowseRepository, traffic: ProofTraffic, ids: List<String>): List<String> {
    extensions.seedOfficialRepo()
    val repo = extensions.previewRepo(OFFICIAL_REPO_URL)
    check(repo.key == KeyCheck.Trusted) { "the repo's key is not the one in the app" }
    for (id in ids) {
        val entry = repo.index.extensions.firstOrNull { it.id == id } ?: error("no $id in ${repo.index.extensions.map { it.id }}")
        proveSignature(extensions, entry)
        val asked = extensions.install(OFFICIAL_REPO_URL, entry) as? InstallResult.NeedsApproval ?: error("$id asked for no domain")
        check(extensions.install(OFFICIAL_REPO_URL, entry, asked.domains) == InstallResult.Installed) { "$id did not install" }
        println("proof: installed=$id version=${entry.version} domains=${asked.domains}")
        traffic.reset()
        val found = try {
            browse.search(id, QUERY).items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // why: the source's own server may refuse a runner's address, which says nothing about the app; the next one is asked
            println("proof: unanswered=$id $e")
            continue
        }
        println("proof: traffic $traffic")
        check(traffic.allThroughTheProxy()) { "a request did not go through the proxy" }
        if (found.isEmpty()) continue
        println("proof: search=$id items=${found.size} first=${found.first().title}")
        return asked.domains.toList()
    }
    error("no extension answered")
}

private suspend fun proveSignature(extensions: ExtensionRepository, entry: IndexEntry) {
    val signature = Base64.decode(entry.signature).also { it[0] = it[0] xor 1 }
    val refusal = refusalOf { extensions.install(OFFICIAL_REPO_URL, entry.copy(signature = Base64.encode(signature))) }
    check(refusal is ExtensionRejected && extensions.installed().first().none { it.id == entry.id }) { "a changed signature was not refused: $refusal" }
    println("proof: signature refused=${refusal.message}")
}

/** [refused] are addresses of names that lead to a local address; each is asked for as an extension whose manifest names it would, and as one whose manifest does not. */
private suspend fun proveRefusals(http: HttpFetcher, domains: List<String>, refused: List<String>) {
    for (url in refused) {
        val name = url.substringAfter("://").substringBefore('/').substringBefore(':')
        val unnamed = refusalOf { AllowlistedHttp(domains, inner = http).fetch(HttpRequest(url)) }
        check(unnamed is ExtensionRejected) { "$name is not in the manifest and was asked for: $unnamed" }
        val local = refusalOf { AllowlistedHttp(listOf(name), inner = http).fetch(HttpRequest(url)) }
        // why: any other failure (no such name, a certificate) would come from past the address filter
        check(local?.message?.contains("resolves only to local addresses") == true) { "$name was not refused for its address: $local" }
        println("proof: address refused=$name because=${local.message}")
    }
}

private suspend fun refusalOf(attempt: suspend () -> Unit): Exception? = try {
    attempt()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    e
}
