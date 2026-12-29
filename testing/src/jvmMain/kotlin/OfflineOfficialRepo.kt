package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialOffers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.signedMessage
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.io.File
import java.security.SecureRandom
import kotlin.io.encoding.Base64

private const val ID = "fake-channel"

/**
 * The official repo with no network: it offers the fake-channel extension of [fixtures], and installing it writes the rows a real
 * install leaves. The official key signs nothing here, so [add] stores the repo under a throwaway one, which the runtime then checks.
 */
public class OfflineOfficialRepo(private val graph: TestGraph, fixtures: File) : ExtensionRepository by graph.extensions {
    private val secret = ByteArray(Ed25519.SECRET_KEY_SIZE).also { Ed25519.generatePrivateKey(SecureRandom(), it) }
    private val public = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }
    private val extension: InstalledExtension = run {
        val manifest = File(fixtures, "$ID/manifest.json").readBytes()
        val bundle = File(fixtures, "$ID/dist/index.js").readBytes()
        val message = signedMessage(manifest, bundle)
        val signature = ByteArray(Ed25519.SIGNATURE_SIZE).also { Ed25519.sign(secret, 0, message, 0, message.size, it, 0) }
        InstalledExtension(ID, OFFICIAL_REPO_URL, "Fake Channel", "1.0.0", manifest.decodeToString(), bundle.decodeToString(), Base64.encode(signature))
    }

    /** Stores the repo, as a first start-up does. */
    public suspend fun add() {
        graph.db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, Base64.encode(public), System.currentTimeMillis())))
    }

    override suspend fun officialOffers(): OfficialOffers {
        val entry = IndexEntry(ID, extension.name, extension.version, "$ID/manifest.json", "$ID/index.js", extension.signature)
        return OfficialOffers(listOf(ExtensionOffer(entry, checkNotNull(extension.manifestOrNull()))), unread = 0)
    }

    override suspend fun installOfficial(entry: IndexEntry, shown: Set<String>): InstallResult {
        graph.db.extensions().upsertInstalled(extension)
        graph.db.extensions().addGrants(shown.map { Grant(entry.id, it) })
        return InstallResult.Installed
    }
}
