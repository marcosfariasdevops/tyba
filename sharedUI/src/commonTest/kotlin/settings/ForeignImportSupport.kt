package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.KindCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.OpenedImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SkipReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SkippedImport
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlin.test.assertIs

/** A NewPipe export with one channel, which the app places without an extension. */
internal const val NEWPIPE_FILE = """{"app_version":"0.27","subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UC1","name":"One"}]}"""

/** [NEWPIPE_FILE] as the pipeline opens it over this graph. */
internal suspend fun TestGraph.newPipePreview(): ForeignPreview = assertIs<OpenedImport.Ready>(get<ForeignImports>().open("newpipe.json", NEWPIPE_FILE.encodeToByteArray())).preview

/** The report of an import with a channel of a site that nothing installed serves. */
internal val WaitingReport = ForeignReport(
    counts = mapOf(ForeignKind.SUBSCRIPTIONS to KindCount(imported = 1, skipped = 1)),
    playlists = 0,
    groups = 0,
    skipped = listOf(SkippedImport(ForeignKind.SUBSCRIPTIONS, "Waiting channel", "https://media.test/c/x", SkipReason.NO_SOURCE)),
    unreadable = 0,
)

/** The same import once that channel found its place. */
internal val WholeReport = ForeignReport(mapOf(ForeignKind.SUBSCRIPTIONS to KindCount(imported = 1, merged = 1)), playlists = 0, groups = 0, skipped = emptyList(), unreadable = 0)

/** [ForeignImports] that opens files as [real] does and answers each import with [answer], which gets the number of the import, from 1. */
internal class ScriptedImports(private val real: ForeignImports, private val answer: suspend (Int) -> ForeignReport) : ForeignImports by real {
    /** The kinds each import was asked for. */
    val asked = mutableListOf<Set<ForeignKind>>()

    override suspend fun apply(preview: ForeignPreview, kinds: Set<ForeignKind>): ForeignReport {
        asked += kinds
        return answer(asked.size)
    }
}
