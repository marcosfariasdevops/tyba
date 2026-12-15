package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.pickerRows
import kotlin.test.Test
import kotlin.test.assertEquals

class ChannelPickerTest {
    private fun sub(name: String, source: String = "rss") = Subscription(source, "https://h/$name", name)

    private val cafe = sub("Café Music")
    private val alpha = sub("alpha")
    private val zed = sub("Zed")
    private val beta = sub("Beta", "yt")

    @Test
    fun emptyQueryKeepsEveryChannelSortedByName() {
        assertEquals(listOf(alpha, beta, cafe, zed), pickerRows(listOf(zed, cafe, beta, alpha), { false }, ""))
    }

    @Test
    fun selectedChannelsComeFirstThenByName() {
        val picked = setOf(zed.key, beta.key)
        assertEquals(listOf(beta, zed, alpha, cafe), pickerRows(listOf(zed, cafe, beta, alpha), { it in picked }, ""))
    }

    @Test
    fun queryIgnoresCaseAndAccents() {
        assertEquals(listOf(cafe), pickerRows(listOf(alpha, cafe), { false }, "CAFE"))
        assertEquals(listOf(cafe), pickerRows(listOf(alpha, cafe), { false }, "  café mu "))
        assertEquals(listOf(sub("Crème")), pickerRows(listOf(sub("Crème")), { false }, "creme"))
    }

    @Test
    fun noMatchGivesNothing() {
        assertEquals(emptyList(), pickerRows(listOf(alpha, cafe), { false }, "zzz"))
    }
}
