package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hasChat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Why a comment surface is not shown. The first that applies wins, in this order. */
public enum class SurfaceOff {
    /** The source (or the source id) does not implement it. */
    UNSUPPORTED,

    /** Live items have chat only; on-demand items have the others. */
    LIVE,

    /** Settings -> Distractions turned comments below the video off for every source (docs/library.md). */
    GLOBAL_SWITCH,

    /** The source's own comments switch is off. */
    SOURCE_SWITCH,
}

/** One surface: shown when [off] is null. */
public data class Surface(val off: SurfaceOff? = null) {
    val on: Boolean get() = off == null
}

/**
 * Which comment surfaces an item gets. [belowSwitch] and [sourceSwitch] are the two stored choices behind [below]:
 * the global switch overrides the source's without changing it, so the settings row shows [sourceSwitch] and [belowSwitch].
 * Chat and timed comments are not governed by either switch.
 */
public data class CommentSurfaces(
    val below: Surface = Surface(SurfaceOff.UNSUPPORTED),
    val chat: Surface = Surface(SurfaceOff.UNSUPPORTED),
    val timed: Surface = Surface(SurfaceOff.UNSUPPORTED),
    val belowSwitch: Boolean = true,
    val sourceSwitch: Boolean = true,
)

/** Whether [n] is live: the engine said so, or the source typed the item LIVE. Live items get chat; on-demand ones get comments. */
public fun isLive(n: NowPlaying): Boolean = n.live || n.item.type == ContentType.LIVE

/** The surfaces of an item of [source] (under [sourceId]); [live] items get chat, on-demand ones the rest. Re-emits when a switch flips. */
public fun Library.commentSurfaces(source: String, sourceId: String?, live: Boolean): Flow<CommentSurfaces> = flow {
    val comments = hasComments(source, sourceId)
    val chat = hasChat(source, sourceId)
    val timed = hasTimedComments(source, sourceId)
    emitAll(
        combine(pref(CommentsBelowPref), pref(commentsPref(source))) { all, one ->
            CommentSurfaces(
                below = Surface(
                    when {
                        !comments -> SurfaceOff.UNSUPPORTED
                        live -> SurfaceOff.LIVE
                        !all -> SurfaceOff.GLOBAL_SWITCH
                        !one -> SurfaceOff.SOURCE_SWITCH
                        else -> null
                    },
                ),
                chat = Surface(
                    when {
                        !chat -> SurfaceOff.UNSUPPORTED
                        !live -> SurfaceOff.LIVE
                        else -> null
                    },
                ),
                timed = Surface(
                    when {
                        !timed -> SurfaceOff.UNSUPPORTED
                        live -> SurfaceOff.LIVE
                        else -> null
                    },
                ),
                belowSwitch = all,
                sourceSwitch = one,
            )
        },
    )
}
