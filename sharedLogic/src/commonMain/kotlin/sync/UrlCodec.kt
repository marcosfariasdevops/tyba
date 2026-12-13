package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter

// why: Ktor's multiplatform codec replaces java.net.URLEncoder/URLDecoder; a space becomes "+" as before and the decoder reads "+" and "%20" alike
internal fun urlEncode(s: String): String = s.encodeURLParameter(spaceToPlus = true)

/** Throws on a malformed escape, as URLDecoder did. */
internal fun urlDecode(s: String): String = s.decodeURLQueryComponent(plusIsSpace = true)
