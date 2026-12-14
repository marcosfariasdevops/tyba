package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The age limit, SFW mode and its style now, with the keys of installed adult and mixed sources (docs/library.md). */
public fun Library.contentGate(): Flow<ContentGate> = combine(
    prefs.pref(MaxContentRatingPref),
    prefs.pref(SfwModePref),
    prefs.pref(SfwStylePref),
    db.extensions().observeInstalled().map { exts -> exts.flatMap { it.browseSources() } }.distinctUntilChanged(),
) { max, sfw, style, sources -> contentGateOf(max, sfw, style, sources) }.distinctUntilChanged()

/** [this] without the rows the gate hides; blurred rows stay for the UI to blur. */
internal fun <T : ItemRow> Library.gated(rows: Flow<List<T>>): Flow<List<T>> = combine(rows, contentGate()) { list, gate -> gate.visible(list) }

/** The gate as it is now, for work that cannot observe (a notification about to be posted). */
internal suspend fun Library.contentGateNow(): ContentGate = contentGate().first()
