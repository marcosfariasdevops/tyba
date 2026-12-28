package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.CategoryTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonMapping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourceHosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourceMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SourcePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.defaultCategoryTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import org.jetbrains.compose.resources.StringResource

/** What the Mihon mapping screen edits (docs/backup.md), before anything is written. [extensions]: what a source can go to; [tags]: the names of the user's lists. */
internal class MihonImportDraft(val preview: MihonPreview, val extensions: List<ImportExtension>, val tags: List<String>) {
    /** The fetched source lists, null until the user agreed to fetch them. */
    var hosts: SourceHosts? by mutableStateOf(null)
        private set

    /** Mihon source id to its pick; null: skipped or not matched. */
    val picks = mutableStateMapOf<Long, SourcePick?>()

    /** Mihon category order to what it becomes. */
    val categories = mutableStateMapOf<Long, CategoryTarget>().apply { putAll(preview.defaultCategoryTargets()) }

    /** Whether the imported works are followed. */
    var follow: Boolean by mutableStateOf(true)

    /** Repo url to its check; absent: unticked. */
    val repos = mutableStateMapOf<String, RepoCheck>()

    // why: a source the user skipped has a null pick like an unmatched one; matched() must still leave it alone
    private val skipped = mutableSetOf<Long>()

    /** Takes the automatic [matches] and the fetched [hosts]; a source the user chose stays as chosen. */
    fun matched(matches: Map<Long, SourcePick?>, hosts: SourceHosts?) {
        this.hosts = hosts
        for ((id, pick) in matches) if (picks[id]?.match != SourceMatch.PICKED && id !in skipped) picks[id] = pick
    }

    /** The user's choice for a source: [extensionId], or null to skip it. */
    fun pick(sourceId: Long, extensionId: String?) {
        if (extensionId == null) {
            skipped += sourceId
            picks[sourceId] = null
        } else {
            skipped -= sourceId
            picks[sourceId] = SourcePick(extensionId, SourceMatch.PICKED)
        }
    }

    /** The works of sources with no pick, as (source, title). */
    val notImported: List<Pair<MihonSource, String>>
        get() = preview.sources.filter { picks[it.id] == null }.flatMap { s -> s.titles.map { s to it } }

    /** How many works have a source with a pick. */
    val importable: Int get() = preview.sources.filter { picks[it.id] != null }.sumOf { it.titles.size }

    /** The mapping [io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository.importMihon] takes. */
    fun mapping(): MihonMapping = MihonMapping(
        categories.toMap(),
        preview.sources.associate { it.id to picks[it.id]?.extensionId },
        hosts?.baseUrls.orEmpty(),
        follow,
    )
}

/** An extension repo of the backup, ticked. */
internal sealed interface RepoCheck {
    /** Its index is being read. */
    data object Checking : RepoCheck

    /** A Tyba repository that can be added. */
    data class Ready(val preview: RepoPreview) : RepoCheck

    /** Not added: [reason] is the resource the screen shows. */
    data class Refused(val reason: StringResource) : RepoCheck
}
