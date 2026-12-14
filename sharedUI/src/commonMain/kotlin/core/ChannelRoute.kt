package io.gitlab.marcosfariasdev.tyba.sharedui.core

import kotlinx.serialization.Serializable

// why: a sealed [PushedRoute] takes its subclasses from its own package only, so the channel page's route stays here while its screen lives in the subscriptions package
@Serializable
internal data class ChannelRoute(val source: String, val creatorId: String, val name: String? = null, val avatar: String? = null) : PushedRoute
