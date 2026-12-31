package io.gitlab.marcosfariasdev.tyba.sharedlogic.startup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshResult
import kotlinx.coroutines.flow.first

/** Something start-up wants the user told. */
public sealed interface StartupNotice {
    /** The one-time category split kept some edited groups as the user's. */
    public data object CategoriesSplit : StartupNotice

    /** The first refresh could not update [count] subscriptions. */
    public data class RefreshFailed(val count: Int) : StartupNotice

    /** [count] subscriptions have no installed extension. */
    public data class NoExtension(val count: Int) : StartupNotice
}

/** What a refresh round wants the user told, in the order to tell it. */
public fun RefreshResult.notices(): List<StartupNotice> = listOfNotNull(
    StartupNotice.RefreshFailed(failed.size).takeIf { failed.isNotEmpty() },
    StartupNotice.NoExtension(noExtension).takeIf { noExtension > 0 },
)
