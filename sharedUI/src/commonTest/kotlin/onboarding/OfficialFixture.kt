package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_KEY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialOffers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoIndex
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

internal const val OTHER_REPO = "https://other.test/index.json"

private fun manifest(id: String, name: String, domains: List<String>, types: List<ContentType>, settings: List<SettingSpec> = emptyList(), capabilities: Set<Capability> = setOf(Capability.FEED)) = Manifest(id, name, "1.0.0", "2.0.0", domains, capabilities, userDomains = settings.isNotEmpty(), settings = settings, types = types, audience = Audience.GENERAL)

private val address = SettingSpec("server", "server", "Server address")
private val signIn = listOf(address, SettingSpec("username", "text", "User name"), SettingSpec("password", "secret", "Password"))

internal val openBooks = manifest("open-books", "Open Books", listOf("books.example.org", "files.example.net"), listOf(ContentType.BOOK))
internal val openFilms = manifest("open-films", "Open Films", listOf("films.example.org"), listOf(ContentType.VIDEO, ContentType.MUSIC))
internal val homeServer = manifest("home-server", "Home Server", emptyList(), listOf(ContentType.VIDEO, ContentType.MUSIC), signIn)
internal val halfServer = manifest("half-server", "Half Server", listOf("sign-in.example.com"), emptyList(), signIn)
internal val liveChannel = manifest("live-channel", "Live Channel", emptyList(), listOf(ContentType.VIDEO), listOf(address), setOf(Capability.FEED, Capability.LIVE))

private val official = listOf(liveChannel, openBooks, homeServer, openFilms, halfServer)

private fun entry(m: Manifest) = IndexEntry(m.id, m.name, m.version, "${m.id}/manifest.json", "${m.id}/index.js", "sig")

/** The official repo, offering an extension of each kind, and [OTHER_REPO] with one of its own under another key; [up] says whether they answer. */
internal fun reposClient(up: () -> Boolean = { true }) = HttpClient(
    MockEngine { req ->
        val path = req.url.encodedPath
        val other = req.url.host == "other.test"
        when {
            !up() -> respondError(HttpStatusCode.ServiceUnavailable)
            other && path == "/index.json" -> respond(Json.encodeToString(RepoIndex(Base64.encode(ByteArray(32) { 7 }), listOf(IndexEntry("elsewhere", "Elsewhere", "2.0.0", "m.json", "b.js", "sig")))))
            path.endsWith("/index.json") -> respond(Json.encodeToString(RepoIndex(OFFICIAL_REPO_KEY, official.map(::entry))))
            else -> official.firstOrNull { path.endsWith("/${it.id}/manifest.json") }?.let { respond(Json.encodeToString(it)) } ?: respondError(HttpStatusCode.NotFound)
        }
    },
) { expectSuccess = true }

/** What the official repo offers here, for a graph with no [reposClient]. */
internal val officialFixture: OfficialOffers = OfficialOffers(official.map { ExtensionOffer(entry(it), it) }, unread = 0)

/** The graph's repository with [offers] of its own when given, and installs that need no signature, as only the official key makes one; [shown] keeps the domains each press approved, [hold] an install that waits, and [result] what each answers. */
internal class PressedInstalls(private val graph: TestGraph, private val offers: OfficialOffers? = null) : ExtensionRepository by graph.extensions {
    val shown = mutableMapOf<String, Set<String>>()
    val approved = mutableMapOf<String, Set<String>>()
    val hold = mutableMapOf<String, CompletableDeferred<Unit>>()
    var result: (IndexEntry, Set<String>) -> InstallResult = { _, _ -> InstallResult.Installed }

    override suspend fun officialOffers(): OfficialOffers = offers ?: graph.extensions.officialOffers()

    override suspend fun installOfficial(entry: IndexEntry, shown: Set<String>): InstallResult {
        this.shown[entry.id] = shown
        return end(OFFICIAL_REPO_URL, entry, shown)
    }

    override suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String>): InstallResult {
        this.approved[entry.id] = approved
        return end(repoUrl, entry, approved)
    }

    private suspend fun end(repoUrl: String, entry: IndexEntry, approved: Set<String>): InstallResult {
        hold[entry.id]?.await()
        return result(entry, approved).also { if (it == InstallResult.Installed) put(entry, repoUrl) }
    }

    suspend fun put(entry: IndexEntry, repoUrl: String = OFFICIAL_REPO_URL) {
        val m = official.firstOrNull { it.id == entry.id } ?: manifest(entry.id, entry.name, listOf("elsewhere.example.org"), emptyList())
        graph.db.extensions().upsertInstalled(InstalledExtension(entry.id, repoUrl, entry.name, entry.version, Json.encodeToString(m), "", "sig"))
    }

    suspend fun put(m: Manifest) = put(entry(m))
}
