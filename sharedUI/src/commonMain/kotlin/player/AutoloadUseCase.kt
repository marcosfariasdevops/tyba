package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import kotlinx.coroutines.flow.Flow

/** Autoload and up next (docs/ui.md): whether a list pulls its next page by itself, and the related items the player lists next, less the hidden ones. */
internal class AutoloadUseCase(private val channels: ChannelRepository) {
    /** Whether [list] loads its next page as its end comes into view (true) or waits for Load more (false). */
    fun autoload(list: AutoloadList): Flow<Boolean> = channels.autoload(list)

    /** What plays after an item with [detail] on [source]: its related items without the hidden channels and words, or none when up next is hidden. */
    fun upNext(detail: Detail?, source: String): Flow<UpNext> = channels.upNext(detail, source)
}
