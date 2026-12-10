package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV37Test {
    @Test fun minApi() {
        assertEquals("1.37.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.37.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.38.0")) }
    }

    @Test fun creatorsDeserializeOnItemAndPost() {
        val item = lenientJson.decodeFromString<Item>(
            """{"id":"v","type":"video","title":"T","url":"https://example.org/v","creator":{"id":"a","name":"A"},"creators":[{"id":"a","name":"A"},{"id":"b","name":"B"}]}""",
        )
        assertEquals(listOf("a", "b"), item.creators.map { it.id })
        val post = lenientJson.decodeFromString<Post>("""{"id":"p","url":"https://example.org/p","creators":[{"id":"c","name":"C"}]}""")
        assertEquals(listOf("c"), post.creators.map { it.id })
    }

    @Test fun creatorsRoundTripOnItemAndPost() {
        val item = Item("v", ContentType.VIDEO, "T", "https://e/v", creators = listOf(CreatorRef("a", "A")))
        val itemText = lenientJson.encodeToString(Item.serializer(), item)
        assertEquals(listOf("a"), lenientJson.decodeFromString(Item.serializer(), itemText).creators.map { it.id })
        val post = Post("p", "https://e/p", creators = listOf(CreatorRef("b", "B")))
        val postText = lenientJson.encodeToString(Post.serializer(), post)
        assertEquals(listOf("b"), lenientJson.decodeFromString(Post.serializer(), postText).creators.map { it.id })
    }

    @Test fun missingCreatorsIsEmpty() {
        val item = lenientJson.decodeFromString<Item>("""{"id":"v","type":"video","title":"T","url":"https://example.org/v"}""")
        assertEquals(emptyList(), item.creators)
    }
}
