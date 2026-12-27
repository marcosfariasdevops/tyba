package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlin.concurrent.Volatile

/**
 * A source server that keeps one audiobook's place (API 1.35.0, docs/library.md), stamped with its own [clock], which need not agree with the device's.
 * Its [http] answers `https://example.org/progress/<id>` with the place and `https://example.org/set/<id>/<partId>/<seconds>/<finished>` by
 * storing one; [calls] lists every path asked, in order.
 */
public class FakeProgressServer {
    @Volatile public var clock: Long = 0L

    @Volatile public var place: String = ""
    public val calls: MutableList<String> = copyOnWriteList()

    /** Stores a place as written at [clock]. */
    public fun write(partId: String, seconds: Double, finished: List<String> = emptyList()) {
        val ids = finished.joinToString(",") { "\"$it\"" }
        place = "{\"partId\":\"$partId\",\"positionSeconds\":$seconds,\"updatedAtMillis\":$clock,\"finishedPartIds\":[$ids]}"
    }

    public val http: HttpFetcher = HttpFetcher { req ->
        val path = req.url.removePrefix("https://example.org/")
        calls += path
        if (path.startsWith("set/")) {
            val (_, _, part, seconds, finished) = path.split("/")
            write(part, seconds.toDouble(), if (finished == "true") listOf(part) else emptyList())
            HttpResponse(req.url, 200, emptyMap(), "")
        } else {
            HttpResponse(req.url, 200, emptyMap(), place)
        }
    }
}
