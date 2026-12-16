package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedui.core.PushedRoute
import kotlinx.serialization.Serializable

/** A channel's page, pushed over a top-level destination: [source] and [creatorId] name it, [name] and [avatar] show while it loads. */
@Serializable
internal data class ChannelRoute(val source: String, val creatorId: String, val name: String? = null, val avatar: String? = null) : PushedRoute
