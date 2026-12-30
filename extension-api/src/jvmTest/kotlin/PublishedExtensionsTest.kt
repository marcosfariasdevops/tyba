package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What published extensions send must keep being read in full, whatever the API becomes: `published/` holds the manifests and recorded
 * answers of the official extensions, every version of them that added a field or a value kind. Add to these files, never edit them.
 */
class PublishedExtensionsTest {
    // the host reads with unknown keys ignored, so a renamed or removed property loses data without failing: each value sent is looked for
    // in what the decoded type writes back
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun manifestsAreReadInFull() = assertEquals(
        emptyList(),
        published("manifests").flatMap { lost(Manifest.serializer(), it.getValue("manifest"), it.name("manifest")) },
    )

    @Test
    fun answersAreReadInFull() = assertEquals(
        emptyList(),
        published("answers").flatMap {
            val call = it.getValue("call").jsonPrimitive.content
            lost(answerOf(call), it.getValue("answer"), it.name(call))
        },
    )

    private fun answerOf(call: String): KSerializer<*> = when (call) {
        "search", "feed", "section" -> Page.serializer(Item.serializer())
        "feeds" -> ListSerializer(FeedSection.serializer())
        "detail" -> Detail.serializer()
        "streams" -> Streams.serializer()
        "series" -> Series.serializer()
        "pages" -> Pages.serializer()
        "book" -> BookContent.serializer()
        else -> error("no type for the answer of $call")
    }

    private fun published(file: String): List<JsonObject> = json.parseToJsonElement(checkNotNull(javaClass.getResource("/published/$file.json")).readText()).jsonArray.map { it.jsonObject }

    private fun JsonObject.name(what: String): String = "${getValue("extension").jsonPrimitive.content}@${getValue("commit").jsonPrimitive.content} $what"

    private fun <T> lost(serializer: KSerializer<T>, sent: JsonElement, name: String): List<String> = lost(sent, json.encodeToJsonElement(serializer, json.decodeFromJsonElement(serializer, sent)), name)

    private fun lost(sent: JsonElement, read: JsonElement?, path: String): List<String> = when (sent) {
        is JsonNull -> emptyList()

        is JsonObject -> sent.entries.flatMap { (key, value) ->
            val fields = read as? JsonObject
            lost(value, fields?.get(key) ?: fields?.get(RENAMED[key]), "$path.$key")
        }

        is JsonArray -> if (read is JsonArray && read.size == sent.size) sent.indices.flatMap { lost(sent[it], read[it], "$path[$it]") } else listOf(path)

        is JsonPrimitive -> if (read is JsonPrimitive && same(sent, read)) emptyList() else listOf("$path: $sent read as $read")
    }

    // a number may come back written another way (5 as 5.0)
    private fun same(sent: JsonPrimitive, read: JsonPrimitive): Boolean = sent == read || (!sent.isString && !read.isString && sent.doubleOrNull != null && sent.doubleOrNull == read.doubleOrNull)

    private companion object {
        // the old names the API still reads (@JsonNames)
        val RENAMED = mapOf("seasons" to "sections", "season" to "section", "seasonId" to "sectionId", "episodeCount" to "entryCount", "episode" to "entry")
    }
}
