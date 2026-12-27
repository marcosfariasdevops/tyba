package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.DurationUnit

private val PLACEHOLDER = Regex("""\$(RepresentationID|Bandwidth|Number|Time|)(?:%0\d+d)?\$""")
private val OPEN_REPEAT = Regex("""(<S\s(?:[^>]*\s)?r\s*=\s*["'])-\d+(["'])""")
private val SITE = Regex("""^(?:[A-Za-z][A-Za-z0-9+.-]*:)?//[^/]*""")

/** The addresses the segments of one DASH representation have: [size] of them, null when the manifest does not tell. [counted]: from a length, not from a list. */
internal class DashSegments(media: String, id: String, bandwidth: String, val size: Int?, val counted: Boolean) {
    private val address = Regex(pattern(media, id, bandwidth))

    /** What tells the same representation from another: its [media] template with everything but the number filled in. */
    val template: String get() = address.pattern

    /** [url] without what changes from one segment to the next; null when it is no segment of this representation. */
    fun track(url: String): String? = address.find(url)?.let { found -> url.removeSuffix(found.value) + found.groupValues.drop(1).joinToString("#") }
}

/** The end of an address made from [media], with a group for each piece that stays the same from segment to segment. */
private fun pattern(media: String, id: String, bandwidth: String): String {
    val path = media.replace(SITE, "").trimStart('.', '/')
    var end = 0
    val pieces = PLACEHOLDER.findAll(path).joinToString("") { found ->
        val before = Regex.escape(path.substring(end, found.range.first))
        end = found.range.last + 1
        before + when (found.groupValues[1]) {
            "RepresentationID" -> Regex.escape(id)
            "Bandwidth" -> "0*" + Regex.escape(bandwidth)
            "" -> Regex.escape("$")
            else -> """)\d+("""
        }
    }
    return "((?:^|/)" + pieces + Regex.escape(path.substring(end)) + ")$"
}

/** A `SegmentTemplate` level by level, the nearest first, each adding what the ones before leave out, in a period of [seconds]. */
private class Template(private val levels: List<Element>, private val seconds: Double?) {
    /** The entries of the timeline; null when there is none. */
    val entries: List<Element>? = levels.firstNotNullOfOrNull { it.named("SegmentTimeline").firstOrNull() }?.named("S")

    fun value(name: String): String? = levels.firstNotNullOfOrNull { it.attr(name).ifEmpty { null } }

    fun number(name: String): Long? = value(name)?.toLongOrNull()

    /** The length of the period in the unit the template counts in. */
    private val length get() = seconds?.let { it * (number("timescale") ?: 1) }

    /** How often each of the [entries] comes, the last perhaps until the period ends; null when that cannot be told. */
    fun times(): List<Long>? {
        val end = length?.let { it + (number("presentationTimeOffset") ?: 0) }
        var time = 0L
        return entries?.mapIndexed { index, entry ->
            time = entry.attr("t").toLongOrNull() ?: time
            val length = entry.attr("d").toLongOrNull()?.takeIf { it > 0 } ?: return null
            val times = if (entry.repeats() >= 0) {
                entry.repeats() + 1
            } else if (end != null && index == entries.lastIndex) {
                ceil((end - time) / length).toLong()
            } else {
                return null
            }
            time += times * length
            times
        }
    }

    /** How many segments there are; null when that cannot be told. */
    fun size(): Int? {
        val duration = number("duration")?.takeIf { it > 0 }
        val size = if (entries != null) times()?.sum() else length?.let { length -> duration?.let { ceil(length / it).toLong() } }
        return size?.takeIf { it in 1..Int.MAX_VALUE }?.toInt()
    }
}

/** What [then] makes of each period of [manifest] and its length in seconds, which is null when the manifest does not tell or goes on. */
private fun <T> inPeriods(manifest: String, then: (period: Element, seconds: Double?) -> List<T>): List<T> {
    val root = Ksoup.parse(manifest, parser = Parser.xmlParser()).children().firstOrNull { it.tagName() == "MPD" } ?: return emptyList()
    val periods = root.named("Period")
    return periods.flatMap { period ->
        val whole = root.seconds("mediaPresentationDuration")?.takeIf { periods.size == 1 }?.minus(period.seconds("start") ?: 0.0)
        then(period, if (root.attr("type") == "dynamic") null else period.seconds("duration") ?: whole)
    }
}

private fun Element.seconds(name: String): Double? = Duration.parseIsoStringOrNull(attr(name))?.toDouble(DurationUnit.SECONDS)

private fun Element.named(name: String): List<Element> = children().filter { it.tagName() == name }

private fun Element.repeats(): Long = attr("r").toLongOrNull() ?: 0

/** The segments of every representation in [manifest] that has a template for them. */
internal fun dashSegments(manifest: String): List<DashSegments> = inPeriods(manifest) { period, seconds ->
    period.named("AdaptationSet").flatMap { set ->
        set.named("Representation").mapNotNull { representation ->
            val template = Template(listOf(representation, set, period).flatMap { it.named("SegmentTemplate") }, seconds)
            val counted = template.entries?.any { it.repeats() < 0 } ?: (template.value("duration") != null)
            template.value("media")?.let { DashSegments(it, representation.attr("id"), representation.attr("bandwidth"), template.size(), counted) }
        }
    }
}

/**
 * [manifest] with the number of segments wherever a DASH timeline repeats one until the period ends (`r="-1"`).
 *
 * why: FFmpeg counts those from the duration of the period alone, in whole seconds, and as if the segments were numbered from 1, so it leaves
 * out the last ones, or all but the first, or asks for more than there are.
 */
public fun withCountedRepeats(manifest: String): String {
    val open = OPEN_REPEAT.findAll(manifest).toList()
    if (open.isEmpty()) return manifest
    val counts = inPeriods(manifest) { period, seconds ->
        period.getAllElements().filter { it.tagName() == "SegmentTemplate" }.flatMap { own ->
            val levels = generateSequence(own.parent()) { it.parent() }.takeWhile { it != period.parent() }.flatMap { it.named("SegmentTemplate") }.filter { it !== own }.toList()
            val template = Template(listOf(own) + levels, seconds)
            val times = template.times()
            template.entries.orEmpty().takeIf { own.named("SegmentTimeline").isNotEmpty() }.orEmpty().withIndex().filter { (_, entry) -> entry.repeats() < 0 }.map { (index, _) -> times?.get(index) }
        }
    }
    // why: a comment may hold an entry too, and then it is not known which is which
    if (counts.size != open.size) return manifest
    val next = counts.iterator()
    return OPEN_REPEAT.replace(manifest) { found -> next.next()?.takeIf { it > 0 }?.let { "${found.groupValues[1]}${it - 1}${found.groupValues[2]}" } ?: found.value }
}
