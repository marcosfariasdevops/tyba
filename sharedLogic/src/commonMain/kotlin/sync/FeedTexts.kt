package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection
import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.composeNfc

internal const val FEED_ITEMS = "feed_items"

// why: the series title is read and written inside the entry's JSON, so its ids stay as the source wrote them
private const val SELECT_TEXTS = "SELECT rowid, title, creatorName, CASE WHEN json_valid(episode) THEN json_extract(episode, '$.seriesTitle') END FROM $FEED_ITEMS"
private const val UPDATE_TEXTS = "UPDATE $FEED_ITEMS SET title = ?2, creatorName = ?3, " +
    "episode = CASE WHEN ?4 IS NULL THEN episode ELSE json_set(episode, '$.seriesTitle', ?4) END WHERE rowid = ?1"

private data class FeedTexts(val rowId: Long, val title: String, val creatorName: String, val seriesTitle: String?) {
    fun composed() = copy(title = composeNfc(title), creatorName = composeNfc(creatorName), seriesTitle = seriesTitle?.let(::composeNfc))
}

/**
 * Puts the texts that the Feed's search reads in normal form C (docs/library.md), in every stored row. Sync does not send the rows again
 * for it: their log entries take the new text and keep their timestamps, so an old row here never replaces a newer one of a peer.
 */
internal suspend fun composeStoredFeedTexts(db: TybaDatabase) = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val cols = syncSql().columns(FEED_ITEMS)
        execSQL("UPDATE sync_state SET applying = 1 WHERE id = 0")
        for (rowId in composeFeedTexts()) {
            usePrepared(
                "UPDATE sync_log SET row = (SELECT ${rowJson("R", cols)} FROM $FEED_ITEMS R WHERE R.rowid = ?1) " +
                    "WHERE tbl = '$FEED_ITEMS' AND deleted = 0 AND pk = (SELECT ${pkJson("R", cols)} FROM $FEED_ITEMS R WHERE R.rowid = ?1)",
            ) { st ->
                st.bindLong(1, rowId)
                st.step()
            }
        }
        execSQL("UPDATE sync_state SET applying = 0 WHERE id = 0")
    }
}

/** Like [composeStoredFeedTexts], for the one row keyed [pk] that a peer sent; the caller logs it. */
internal suspend fun PooledConnection.composeFeedTexts(cols: Columns, pk: String) {
    composeFeedTexts(" WHERE ${pkMatch(cols, prefix = "")}", pk)
}

/** Composes the texts of the rows that [where] keeps, with [pk] bound to its ?1, and returns the ids of the rows that changed. */
private suspend fun PooledConnection.composeFeedTexts(where: String = "", pk: String? = null): List<Long> {
    val changed = usePrepared(SELECT_TEXTS + where) { st ->
        if (pk != null) st.bindText(1, pk)
        buildList {
            while (st.step()) {
                val stored = FeedTexts(st.getLong(0), st.getText(1), st.getText(2), if (st.isNull(3)) null else st.getText(3))
                val composed = stored.composed()
                if (composed != stored) add(composed)
            }
        }
    }
    for (texts in changed) {
        usePrepared(UPDATE_TEXTS) { st ->
            st.bindLong(1, texts.rowId)
            st.bindText(2, texts.title)
            st.bindText(3, texts.creatorName)
            if (texts.seriesTitle == null) st.bindNull(4) else st.bindText(4, texts.seriesTitle)
            st.step()
        }
    }
    return changed.map { it.rowId }
}
