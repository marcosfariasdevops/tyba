package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

/** One answer to a search in a channel: the messages in it that carry media, and where the next one starts; [next] is 0 at the end of the channel. */
internal class TelegramSearchPage(val media: List<TelegramMedia>, val next: Long)

/**
 * The newest [limit] messages with media older than [before], from as many pages as it takes: one may hold less than was asked for, or no
 * media at all, with more behind it. Fewer than [limit] means that there are no more. [page] answers from where the last one says, first from [start].
 */
internal suspend fun newestMedia(start: Long, before: Long?, limit: Int, page: suspend (from: Long) -> TelegramSearchPage): List<TelegramMedia> {
    // why: a page may start with the message it was asked from, and one counted twice would end the list early
    val found = LinkedHashMap<Long, TelegramMedia>()
    var from = start
    do {
        val answer = page(from)
        answer.media.filter { before == null || it.message < before }.forEach { val _ = found.getOrPut(it.message) { it } }
        val next = answer.next.takeIf { it != from } ?: 0
        from = next
    } while (next != 0L && found.size < limit)
    return found.values.take(limit)
}

/**
 * The oldest [limit] messages with media newer than [after], oldest first, from as many pages as it takes. [page] answers with the messages
 * that follow the one it is asked from, which may be among them, in any order; one that holds nothing newer ends the list.
 */
internal suspend fun oldestMedia(after: Long, limit: Int, page: suspend (from: Long) -> List<TelegramMedia>): List<TelegramMedia> {
    val found = ArrayList<TelegramMedia>()
    do {
        val from = found.lastOrNull()?.message ?: after
        val next = page(from).filter { it.message > from }.sortedBy { it.message }
        found += next
    } while (next.isNotEmpty() && found.size < limit)
    return found.take(limit)
}

/** What [known] finds after as few loads as it takes: each of [more] loads one part of a list and says whether there is another part. Null when all are loaded without it. */
internal suspend fun <T : Any> findWhileLoading(more: List<suspend () -> Boolean>, known: suspend () -> T?): T? {
    known()?.let { return it }
    for (load in more) {
        do {
            val again = load()
            known()?.let { return it }
        } while (again)
    }
    return null
}
