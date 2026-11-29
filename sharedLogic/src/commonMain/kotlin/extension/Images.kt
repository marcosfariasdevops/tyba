package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

public enum class ImageQuality { LOW, MEDIUM, HIGH, ORIGINAL }

/** Target widths in px for LOW, MEDIUM, HIGH; ORIGINAL takes the widest. [listKey] holds the sizes, [urlKey] the single URL. */
public enum class ImageKind(public val listKey: String, public val urlKey: String, public val targets: List<Int>, public val default: ImageQuality) {
    THUMBNAIL("thumbnails", "thumbnail", listOf(320, 640, 1280), ImageQuality.MEDIUM),
    AVATAR("avatars", "avatar", listOf(88, 176, 512), ImageQuality.MEDIUM),
    BANNER("banners", "banner", listOf(1060, 1707, 2560), ImageQuality.HIGH),
}

public data class ImagePrefs(val quality: Map<ImageKind, ImageQuality> = emptyMap()) {
    public operator fun get(k: ImageKind): ImageQuality = quality[k] ?: k.default
}

public fun imageSettingKey(k: ImageKind): String = "images.${k.name.lowercase()}"

/** Unknown or unset = the kind's default. */
public fun imageQualityPref(k: ImageKind): Pref<ImageQuality> = enumPref(imageSettingKey(k), PrefScope.SYNCED, k.default)

public fun Library.imagePrefs(): Flow<ImagePrefs> = combine(ImageKind.entries.map { k -> pref(imageQualityPref(k)) }) { qs -> ImagePrefs(ImageKind.entries.zip(qs).toMap()) }

/** The URL to load: null when [sizes] is empty (caller keeps its single URL). */
public fun pickImage(sizes: List<SizedImage>, kind: ImageKind, q: ImageQuality): String? {
    if (sizes.isEmpty()) return null
    if (q == ImageQuality.ORIGINAL) return sizes.reduce { best, s -> if ((s.width ?: 0) > (best.width ?: 0)) s else best }.url
    val target = kind.targets[q.ordinal]
    val sized = sizes.mapNotNull { s -> s.width?.let { s to it } }
    if (sized.isEmpty()) return sizes.first().url
    return sized.minWith(compareBy<Pair<SizedImage, Int>> { kotlin.math.abs(it.second - target) }.thenByDescending { it.second }).first.url
}

/** The URLs of [sizes] to try in order: the pick for [q], then each narrower width, widest first, then sizes without a width; empty when [sizes] is. A permanent failure moves to the next. */
public fun imageLadder(sizes: List<SizedImage>, kind: ImageKind, q: ImageQuality): List<String> {
    val pick = pickImage(sizes, kind, q) ?: return emptyList()
    val pickWidth = sizes.first { it.url == pick }.width
    val narrower = if (pickWidth == null) {
        emptyList()
    } else {
        sizes.filter { it.url != pick && it.width?.let { w -> w < pickWidth } == true }.sortedByDescending { it.width }
    }
    val unsized = if (pickWidth == null) sizes.filter { it.url != pick } else sizes.filter { it.width == null }
    return (listOf(pick) + narrower.map { it.url } + unsized.map { it.url }).distinct()
}

internal fun JsonElement.withPickedImages(prefs: ImagePrefs): JsonElement = when (this) {
    is JsonArray -> JsonArray(map { it.withPickedImages(prefs) })

    is JsonObject -> {
        val out = LinkedHashMap<String, JsonElement>(mapValues { (_, v) -> v.withPickedImages(prefs) })
        for (kind in ImageKind.entries) {
            val list = this[kind.listKey] as? JsonArray ?: continue
            val sizes = list.mapNotNull { e -> runCatching { lenientJson.decodeFromJsonElement<SizedImage>(e) }.getOrNull() }
            pickImage(sizes, kind, prefs[kind])?.let { out[kind.urlKey] = JsonPrimitive(it) }
        }
        JsonObject(out)
    }

    else -> this
}
