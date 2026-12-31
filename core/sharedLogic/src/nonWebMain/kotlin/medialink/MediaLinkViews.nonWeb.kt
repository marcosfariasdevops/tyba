package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

internal fun TybaDatabase.linkRows(): Flow<Pair<List<MediaLink>, List<MediaLinkMember>>> = combine(mediaLinks().observe(), mediaLinks().observeMembers()) { l, m -> l to m }
