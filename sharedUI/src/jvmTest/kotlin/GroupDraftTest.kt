package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.saveable.SaverScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The group editor's draft: dirty rule, membership rules, save and saver, with no compose rule. */
class GroupDraftTest {
    private val lofi = Subscription("rss", "https://h/lofi", "Lofi beats")
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val name = setOf(RuleField.NAME)
    private val db = testDatabase()
    private val library: Library = testLibrary(db)

    private fun model(): GroupedSubscriptions = runBlocking { library.groups.grouped().first() }
    private fun draft(id: Long?) = GroupDraft(id).also { it.load(model()) }
    private fun subs(vararg s: Subscription) = runBlocking { db.subscriptions().insertIgnore(s.toList()) }

    @Test
    fun aNewDraftIsCleanUntilEdited() {
        val d = draft(null)
        assertFalse(d.isDirty)
        assertEquals(setOf(RuleField.NAME), d.fields)
        assertEquals(setOf(ChannelFilter.MATCHED, ChannelFilter.ADDED), d.filters)
        d.name = "x"
        assertTrue(d.isDirty)
        d.name = ""
        assertFalse(d.isDirty)
    }

    @Test
    fun anOpenedGroupStartsFromItsRow() {
        val other = Subscription("a.ext", "o", "Other")
        subs(lofi, alpha, other)
        val b = runBlocking { library.groups.create("B") }
        val id = runBlocking {
            library.groups.create(
                "A",
                setOf(ContentType.VIDEO),
                setOf("rss"),
                false,
                listOf(alpha.key),
                GroupRule(name, "lofi"),
                listOf(lofi.key),
                listOf(b),
            )
        }
        val d = draft(id)
        assertEquals("A", d.name)
        assertEquals(setOf(ContentType.VIDEO), d.types)
        assertEquals(setOf("rss"), d.sources)
        assertFalse(d.allChannels)
        assertEquals(GroupRule(name, "lofi"), d.rule)
        assertEquals(setOf(alpha.key), d.added)
        assertEquals(setOf(lofi.key), d.banned)
        assertEquals(setOf(b), d.excluded)
        assertFalse(d.isDirty)
        fun dirtyAfter(edit: GroupDraft.() -> Unit): Boolean = draft(id).apply(edit).isDirty
        assertTrue(dirtyAfter { name = "A2" })
        assertTrue(dirtyAfter { types = emptySet() })
        assertTrue(dirtyAfter { sources = emptySet() })
        assertTrue(dirtyAfter { allChannels = true })
        assertTrue(dirtyAfter { ruleText = "other" })
        assertTrue(dirtyAfter { toggle(alpha.key) })
        assertTrue(dirtyAfter { unban(lofi.key) })
        assertTrue(dirtyAfter { excluded = emptySet() })
    }

    @Test
    fun toggleBansAMatchAndAddsAPick() {
        subs(lofi, alpha)
        val id = runBlocking { library.groups.create("L", rule = GroupRule(name, "lofi")) }
        val d = draft(id)
        assertTrue(d.isMember(lofi.key))
        d.toggle(lofi.key)
        assertFalse(d.isMember(lofi.key))
        assertTrue(lofi.key in d.banned)
        d.toggle(lofi.key)
        assertTrue(d.isMember(lofi.key))
        assertFalse(lofi.key in d.banned)
        d.toggle(alpha.key)
        assertTrue(d.isMember(alpha.key))
        assertTrue(alpha.key in d.added)
    }

    @Test
    fun linkedSubscriptionsAreTickedOneByOne() {
        val pt = Subscription("peertube", "alice@pt", "alice")
        subs(lofi, pt)
        runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val id = runBlocking { library.groups.create("Empty") }
        val d = draft(id)
        d.toggle(lofi.key)
        assertTrue(d.isMember(lofi.key))
        assertFalse(d.isMember(pt.key))
        assertEquals(setOf(lofi.key), d.added)
        d.toggle(pt.key)
        d.toggle(lofi.key)
        assertTrue(d.isMember(pt.key))
        assertFalse(d.isMember(lofi.key))
    }

    @Test
    fun banningOneSubscriptionDoesNotBanItsLinkedOnes() {
        val pt = Subscription("peertube", "lofi@pt", "Lofi on PT")
        subs(lofi, pt)
        runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val id = runBlocking { library.groups.create("L", rule = GroupRule(name, "lofi")) }
        val d = draft(id)
        d.toggle(lofi.key)
        assertEquals(setOf(lofi.key), d.banned)
        assertFalse(d.isMember(lofi.key))
        assertTrue(d.isMember(pt.key))
    }

    @Test
    fun aTickedMediaLinkMakesItsFollowedMembersMembers() {
        val pt = Subscription("peertube", "alice@pt", "alice")
        subs(lofi, pt, alpha)
        val link = runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val id = runBlocking { library.groups.create("Empty") }
        val d = draft(id)
        assertEquals(emptySet(), d.mediaLinks)
        d.toggleMediaLink(link)
        assertEquals(setOf(link), d.mediaLinks)
        assertTrue(d.isMember(lofi.key) && d.isMember(pt.key))
        assertFalse(d.isMember(alpha.key))
        assertEquals(setOf(lofi, pt), d.members.toSet())
        d.toggleMediaLink(link)
        assertEquals(emptySet(), d.mediaLinks)
        assertFalse(d.isMember(lofi.key) || d.isMember(pt.key))
    }

    @Test
    fun aBanStillWinsOverATickedMediaLinkInTheDraft() {
        val pt = Subscription("peertube", "alice@pt", "alice")
        subs(lofi, pt)
        val link = runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val id = runBlocking { library.groups.create("Empty", banned = listOf(pt.key)) }
        val d = draft(id)
        d.toggleMediaLink(link)
        assertTrue(d.isMember(lofi.key))
        assertFalse(d.isMember(pt.key))
    }

    @Test
    fun mediaLinksTickedAndSavedComeBackWhenTheGroupIsOpenedAgain() {
        val pt = Subscription("peertube", "alice@pt", "alice")
        subs(lofi, pt)
        val link = runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val id = runBlocking { library.groups.create("G") }
        val d = draft(id)
        assertFalse(d.isDirty)
        d.toggleMediaLink(link)
        assertTrue(d.isDirty)
        assertTrue(runBlocking { d.save(library.groups) })
        assertEquals(setOf(lofi.key, pt.key), model().membersOf(id).map { it.key }.toSet())
        val again = draft(id)
        assertEquals(setOf(link), again.mediaLinks)
        assertFalse(again.isDirty)
        again.toggleMediaLink(link)
        assertTrue(runBlocking { again.save(library.groups) })
        assertEquals(emptyList(), model().membersOf(id))
    }

    @Test
    fun aNewGroupSavesItsTickedMediaLinks() {
        val pt = Subscription("peertube", "alice@pt", "alice")
        subs(lofi, pt)
        val link = runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val d = draft(null)
        d.name = "Fresh"
        d.toggleMediaLink(link)
        assertTrue(runBlocking { d.save(library.groups) })
        val g = model().groups.single()
        assertEquals(setOf(lofi.key, pt.key), model().membersOf(g.id).map { it.key }.toSet())
    }

    @Test
    fun theSaverKeepsTheTickedMediaLinks() {
        val pt = Subscription("peertube", "alice@pt", "alice")
        subs(lofi, pt)
        val link = runBlocking { library.mediaLinkRepository.newMediaLink(lofi.asMember(), pt.asMember()) }
        val id = runBlocking { library.groups.create("G") }
        val d = draft(id)
        d.toggleMediaLink(link)
        val saved = with(GroupDraft.Saver) { SaverScope { true }.save(d) }!!
        val r = GroupDraft.Saver.restore(saved)!!
        assertEquals(setOf(link), r.mediaLinks)
        assertTrue(r.isDirty)
        r.load(model())
        assertEquals(d.members, r.members)
    }

    @Test
    fun sourcesNarrowMembership() {
        val ext = Subscription("a.ext", "lofi2", "Lofi two")
        subs(lofi, ext)
        val id = runBlocking { library.groups.create("L", rule = GroupRule(name, "lofi")) }
        val d = draft(id)
        assertEquals(2, d.members.size)
        d.sources = setOf("a.ext")
        assertFalse(d.isMember(lofi.key))
        assertEquals(listOf(ext), d.members)
    }

    @Test
    fun groupsLeftOutHideTheirChannels() {
        subs(lofi, alpha)
        val b = runBlocking { library.groups.create("B", members = listOf(lofi.key)) }
        val a = runBlocking { library.groups.create("A", rule = GroupRule(name, "lofi")) }
        val d = draft(a)
        d.excluded = setOf(b)
        assertTrue(d.leftOut(lofi.key))
        assertFalse(d.isMember(lofi.key))
        assertEquals(listOf("B"), d.leftOutIn[lofi.key])
        assertTrue(lofi in d.listed)
        d.filters = setOf(ChannelFilter.ADDED)
        assertFalse(lofi in d.listed)
        assertTrue(alpha in d.listed)
    }

    @Test
    fun listedFollowsTheFilters() {
        val cafe = Subscription("rss", "https://h/cafe", "Cafe")
        subs(lofi, alpha, cafe)
        val id = runBlocking { library.groups.create("L", members = listOf(alpha.key), rule = GroupRule(name, "lofi"), banned = listOf(cafe.key)) }
        val d = draft(id)
        assertEquals(setOf(lofi, alpha), d.listed.toSet())
        assertTrue(d.bannedListed.isEmpty())
        d.filters = setOf(ChannelFilter.BANNED)
        assertFalse(cafe in d.listed)
        assertEquals(listOf(cafe), d.bannedListed)
        assertTrue(lofi !in d.listed && alpha !in d.listed)
        val plain = Subscription("rss", "https://h/plain", "Plain")
        subs(plain)
        val e = draft(id)
        e.filters = emptySet()
        assertEquals(listOf(plain), e.listed)
    }

    @Test
    fun saveCreatesOrUpdates() {
        subs(lofi, alpha)
        val d = draft(null)
        d.name = "Mine"
        d.types = setOf(ContentType.MUSIC)
        d.ruleText = "lofi"
        assertTrue(runBlocking { d.save(library.groups) })
        assertNull(d.error)
        val row = model().groups.single()
        assertEquals("Mine", row.name)
        assertEquals(setOf(ContentType.MUSIC), row.types)
        assertEquals("lofi", row.ruleText)

        val e = draft(row.id)
        e.name = "Renamed"
        e.toggle(lofi.key)
        e.toggle(alpha.key)
        assertTrue(runBlocking { e.save(library.groups) })
        assertNull(e.error)
        val m = model()
        assertEquals("Renamed", m.groups.single().name)
        assertEquals(setOf(alpha.key), m.addedOf(row.id))
        assertEquals(setOf(lofi.key), m.bannedOf(row.id))
    }

    @Test
    fun aRefusedSaveKeepsTheErrorUntilTheNameChanges() {
        val d = draft(null)
        assertFalse(runBlocking { d.save(library.groups) })
        assertNotNull(d.error)
        d.name = "other"
        assertNull(d.error)
    }

    @Test
    fun saverRoundTrip() {
        subs(lofi, alpha)
        val id = runBlocking { library.groups.create("L", rule = GroupRule(name, "lofi")) }
        val d = draft(id)
        d.name = "Edited"
        d.ruleText = "alpha"
        d.toggle(alpha.key)
        d.filters = setOf(ChannelFilter.BANNED)
        val saved = with(GroupDraft.Saver) { SaverScope { true }.save(d) }!!
        val r = GroupDraft.Saver.restore(saved)!!
        assertTrue(r.loaded)
        assertEquals(id, r.groupId)
        assertEquals(d.name, r.name)
        assertEquals(d.rule, r.rule)
        assertEquals(d.added, r.added)
        assertEquals(d.filters, r.filters)
        assertTrue(r.isDirty)
        assertEquals(d.isDirty, r.isDirty)
        r.load(model())
        assertEquals(d.members, r.members)
    }
}
