package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagViewModel

/** A [TagViewModel] over [library], with the route's fields in its SavedStateHandle as the navigation graph puts them, so toRoute reads them back. */
internal fun testTagViewModel(library: Library, route: TagRoute): TagViewModel = TagViewModel(library.seriesRepository, SavedStateHandle(mapOf("source" to route.source, "tagId" to route.tagId, "name" to route.name)))
