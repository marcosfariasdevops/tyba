package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourceHosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.imagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import kotlinx.coroutines.flow.Flow
import okio.Path

/**
 * Extensions, their repos and trust (docs/extensions.md): the repos and what they install, the grants, opening an extension's runtime with its
 * settings, chat, image quality and WebView session, and the extension side of a Mihon import. The extension side of a backup restore
 * ([reinstallExtensions], [restoreStore]) sits below it, on the database, since the backup tables call it with the backup's own rows.
 * Every write to repos, extensions and grants goes through here and `extension/Trust.kt` (ADRs 0004, 0005, 0009).
 */
public interface ExtensionRepository {
    /** The installed extensions, local ones too. */
    public fun installed(): Flow<List<InstalledExtension>>

    /** The trusted repos. */
    public fun repos(): Flow<List<Repo>>

    /** The user-granted domains of every extension. */
    public fun grants(): Flow<List<Grant>>

    /**
     * Adds the official repo unless the user removed it; an existing row is kept.
     * A row stored under the old GitLab Pages URL moves to [OFFICIAL_REPO_URL] first, with its installed extensions (same key).
     */
    public suspend fun seedOfficialRepo()

    /** Re-adds the official repo after the user removed it. */
    public suspend fun addOfficialRepo()

    /** Fetches the repo at [input] (normalised with [normalizeRepoUrl]) and checks its key against the one pinned here. */
    public suspend fun previewRepo(input: String): RepoPreview

    /** Pins [preview]'s key; throws [ExtensionRejected] when the key changed. */
    public suspend fun trustRepo(preview: RepoPreview)

    /** Removes the repo at [url] with its extensions, their grants and their WebView sessions. */
    public suspend fun removeRepo(url: String)

    /** Installs an extension from a hand-picked file, which no repo vouches for (ADR 0009), with the approvals of [install]. */
    public suspend fun installUnsigned(ext: UnsignedExtension, approved: Set<String> = emptySet(), approvedHiddenBrowser: Boolean = false): InstallResult

    /**
     * [approved] is the set of new domains the user agreed to, [approvedHiddenBrowser] whether they agreed to a hidden browser it did not have;
     * a manifest that needs anything else asks again.
     */
    public suspend fun install(repoUrl: String, entry: IndexEntry, approved: Set<String> = emptySet(), approvedHiddenBrowser: Boolean = false): InstallResult

    /** What the official repo offers, each with its manifest; throws [ExtensionRejected] when the repo is not here or has another key ([isOfficial]). */
    public suspend fun officialOffers(): OfficialOffers

    /**
     * Installs [entry] from the official repo for a person who saw the domains it reaches, [shown], beside the button: a first install
     * asks again only for a domain that was not among them ([approvedByTap]), and for the hidden browser, which the row does not name.
     */
    public suspend fun installOfficial(entry: IndexEntry, shown: Set<String>): InstallResult

    /** Removes [id] with its grants and its WebView session. */
    public suspend fun uninstall(id: String)

    /** Grants [extensionId] the domain in [input]; throws [ExtensionRejected] when it does not take user-added domains or the domain is bad. */
    public suspend fun addGrant(extensionId: String, input: String)

    public suspend fun removeGrant(extensionId: String, domain: String)

    /** The runtime of [extensionId] (one of its sources, [sourceId]); null when it is not installed. Throws [ExtensionUnloadable] when this app no longer loads it. */
    public suspend fun openRuntime(extensionId: String, sourceId: String? = null): ExtensionRuntime?

    /** The values set for [m]'s settings, secrets included, by setting key. */
    public suspend fun settings(m: Manifest): Map<String, String>

    /** True when [source] (under [sourceId], API 1.14.0) is installed and declares [Capability.CHAT]. */
    public suspend fun hasChat(source: String, sourceId: String? = null): Boolean

    /** Chat for one item: opens the source's runtime, runs [chatSession] with the app's chat connector, closes the runtime when the flow ends. Emits [ChatEvent.Failed] when the source is not installed or no longer loads. */
    public fun chat(source: String, itemId: String, sourceId: String? = null): Flow<ChatEvent>

    /** The image quality picked for each [ImageKind]. */
    public fun imagePrefs(): Flow<ImagePrefs>

    /** Per-extension isolated disk storage directory for native WebView engines. */
    public fun webViewStorageDir(extensionId: String): Path

    /** Observes how many cookies that have not expired and whether a `User-Agent` are stored for [extensionId]. */
    public fun observeWebViewSession(extensionId: String): Flow<WebViewSessionSummary>

    /**
     * Opens an interactive browser session for [extensionId] at [url] (or its manifest/domain default) and persists synced cookies and UA.
     * [challenge] is what the source asked for, null when the person opened it unasked; a finished check is counted ([ExtensionUse.BROWSER_CHECK]).
     */
    public suspend fun openInteractiveWebView(extensionId: String, url: String? = null, challenge: ChallengeKind? = null): WebViewSessionSnapshot

    /**
     * Clears the saved cookies and `User-Agent` of [extensionId] at once, and its native WebView storage after a page load or window of it that
     * is open now, even when the caller is cancelled. A call that is running saves no session any more. What the extension used
     * ([ExtensionUsageRepository]) stays.
     */
    public suspend fun clearWebViewSession(extensionId: String)

    /**
     * [extensionId]'s installed allowlisted WebView session context for resolving missing session headers per request URL, or null when the
     * extension is not installed, lacks [Capability.WEBVIEW], or its session cannot be read; never throws.
     */
    public suspend fun webViewSessionFor(extensionId: String): WebViewSessionRequest?

    /**
     * Allowlisted WebView session headers (`Cookie`, `User-Agent`) to add to requests for [extensionId] to every URL in [urls], skipping any
     * header named in [existingHeaders] (case-insensitively). Empty when [extensionId] is not installed, lacks [Capability.WEBVIEW], any URL is
     * outside its policy, or nothing applies; never fails image or media loading.
     */
    public suspend fun webViewSessionHeaders(
        extensionId: String,
        urls: Collection<String>,
        existingHeaders: Collection<String> = emptyList(),
    ): Map<String, String>

    /** The installed extensions a source can go to, by name; local ones too. */
    public suspend fun importExtensions(): List<ImportExtension>

    /** Fetches each repo's index.min.json (data only, docs/backup.md); asked for by the user each time. */
    public suspend fun fetchMihonSourceHosts(repos: List<MihonRepo>): SourceHosts
}
