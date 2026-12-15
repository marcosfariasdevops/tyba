package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nameTermsOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.rule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toEntity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withRule
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupsTest {
    private val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
    private val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")

    private suspend fun TestGraph.seed() = db.subscriptions().insertIgnore(listOf(a, b))

    @Test fun createAndRenameRejectDuplicates() = runTest {
        val lib = testGraph()
        val id = lib.groups.create("  Music ")
        assertEquals("Music", lib.db.groups().get(id)!!.name)
        assertFailsWith<IllegalArgumentException> { lib.groups.create("music") }
        assertFailsWith<IllegalArgumentException> { lib.groups.create("  ") }
        val other = lib.groups.create("News")
        assertFailsWith<IllegalArgumentException> { lib.groups.rename(other, "MUSIC") }
        lib.groups.rename(id, "MUSIC")
        assertEquals("MUSIC", lib.db.groups().get(id)!!.name)
    }

    @Test fun moveRenumbers() = runTest {
        val lib = testGraph()
        val x = lib.groups.create("X")
        val y = lib.groups.create("Y")
        val z = lib.groups.create("Z")
        lib.groups.move(z, 0)
        assertEquals(listOf(z, x, y), lib.db.groups().list().map { it.id })
        lib.groups.move(z, 99)
        assertEquals(listOf(x, y, z), lib.db.groups().list().map { it.id })
        assertEquals(listOf(0, 1, 2), lib.db.groups().list().map { it.position })
    }

    @Test fun deleteCascadesMembers() = runTest {
        val lib = testGraph()
        lib.seed()
        val id = lib.groups.create("X", members = listOf(a.key))
        assertEquals(1, lib.db.groups().membersOf(id).size)
        lib.groups.delete(id)
        assertTrue(lib.db.groups().listMembers().isEmpty())
    }

    @Test fun channelInTwoGroupsAndAlsoIn() = runTest {
        val lib = testGraph()
        lib.seed()
        val x = lib.groups.create("X")
        val y = lib.groups.create("Y")
        lib.groups.setGroupsOf(a.key, setOf(x, y))
        assertEquals(2, lib.db.groups().listMembers().size)
        val grouped = lib.groups.grouped().first()
        assertEquals(listOf("Y"), grouped.alsoIn(a.key, x))
        assertEquals(listOf("X", "Y"), grouped.alsoIn(a.key, null))
        lib.groups.setGroupsOf(a.key, setOf(y))
        assertEquals(1, lib.db.groups().listMembers().size)
    }

    private val name = setOf(RuleField.NAME)

    @Test fun ruleIsStoredTidyAndAllChannelsTakesNone() = runTest {
        val lib = testGraph()
        lib.seed()
        val id = lib.groups.create("Lo-fi", members = listOf(b.key), rule = GroupRule(name, " lofi , LOFI,, chill"))
        val g = lib.db.groups().get(id)!!
        assertEquals("lofi, chill", g.ruleText)
        assertEquals(GroupRule(name, "lofi, chill"), g.rule)
        assertEquals(listOf(b.key), lib.db.groups().membersOf(id).map { SubKey(it.source, it.creatorId) })
        assertFailsWith<IllegalArgumentException> { lib.groups.create("Both", allChannels = true, rule = GroupRule(name, "x")) }
        val regex = lib.groups.create("Re", rule = GroupRule(name, " ^a ", regex = true))
        assertEquals(" ^a ", lib.db.groups().get(regex)!!.ruleText)
        lib.groups.update(g.withRule(null), listOf(a.key))
        assertNull(lib.db.groups().get(id)!!.rule)
        assertEquals(emptySet(), lib.db.groups().get(id)!!.ruleFields)
        assertNull(lib.db.groups().get(lib.groups.create("Nothing checked", rule = GroupRule(emptySet(), "a")))!!.rule)
    }

    @Test fun nameTermsSplitOnCommas() {
        assertEquals(setOf("a b", "Café"), nameTermsOf(" a b , Café,, café ,"))
        assertTrue(nameTermsOf(" , ").isEmpty())
    }

    @Test fun eachFieldMatchesOnlyWhenChecked() {
        val facts = ChannelFacts(listOf("Daily Show", "MÚSICA Creator"), "All about synthwave", listOf("retro", "eighties"), setOf("Gaming"))
        assertTrue(GroupRule(name, "música").matches(facts))
        assertFalse(GroupRule(name, "synthwave").matches(facts))
        assertTrue(GroupRule(setOf(RuleField.DESCRIPTION), "SYNTHWAVE").matches(facts))
        assertFalse(GroupRule(setOf(RuleField.DESCRIPTION), "retro").matches(facts))
        assertTrue(GroupRule(setOf(RuleField.TAGS), "nope, Eight").matches(facts))
        assertFalse(GroupRule(setOf(RuleField.TAGS), "gaming").matches(facts))
        assertTrue(GroupRule(setOf(RuleField.CATEGORIES), "gam").matches(facts))
        assertFalse(GroupRule(setOf(RuleField.CATEGORIES), "retro").matches(facts))
        assertTrue(GroupRule(setOf(RuleField.NAME, RuleField.TAGS), "retro").matches(facts))
        assertFalse(GroupRule(RuleField.entries.toSet(), " , ").matches(facts))
        assertFalse(GroupRule(setOf(RuleField.DESCRIPTION), "x").matches(ChannelFacts(listOf("x"))))
    }

    @Test fun regexRunsOverEachCheckedFieldAndAnInvalidOneMatchesNothing() {
        val facts = ChannelFacts(listOf("Lofi Girl"), "beats to relax", listOf("study", "chill hop"), setOf("Music"))
        assertTrue(GroupRule(name, "^lo-?fi", regex = true).matches(facts))
        assertTrue(GroupRule(setOf(RuleField.TAGS), "^chill\\s", regex = true).matches(facts))
        assertFalse(GroupRule(setOf(RuleField.TAGS), "study chill", regex = true).matches(facts))
        assertTrue(GroupRule(setOf(RuleField.DESCRIPTION, RuleField.CATEGORIES), "^music$", regex = true).matches(facts))
        assertTrue(GroupRule(name, "a, b", regex = false).isActive)
        val broken = GroupRule(name, "(lofi", regex = true)
        assertTrue(broken.isActive)
        assertFalse(broken.matches(facts))
        assertNotNull(broken.error)
        assertNull(GroupRule(name, "(lofi", regex = false).error)
        assertNull(GroupRule(name, "lofi", regex = true).error)
    }

    @Test fun membersAreMatchedPlusAddedMinusBanned() = runTest {
        val lib = testGraph()
        val synth = Subscription(YOUTUBE_SOURCE, "s", "Night Drive", description = "Synthwave every week", tags = "retro\nmusic")
        val game = Subscription(YOUTUBE_SOURCE, "g", "Pixels")
        val other = Subscription(YOUTUBE_SOURCE, "o", "Other")
        lib.db.subscriptions().insertIgnore(listOf(synth, game, other))
        lib.db.feed().upsertAll(listOf(FeedItem(game.source, "i1", game.creatorId, game.name, ContentType.VIDEO, "t", "u")))
        lib.db.itemCategories().putAll(listOf(ItemCategory(game.source, "i1", "Retro Gaming")))
        val id = lib.groups.create("Retro", members = listOf(other.key), rule = GroupRule(setOf(RuleField.DESCRIPTION, RuleField.CATEGORIES), "synthwave, retro"))
        suspend fun members() = lib.groups.grouped().first().membersOf(id).map { it.key }.toSet()
        assertEquals(setOf(synth.key, game.key, other.key), members())
        val m = lib.groups.grouped().first()
        assertEquals(GroupReason.MATCHED, m.reasonOf(id, synth.key))
        assertEquals(GroupReason.ADDED, m.reasonOf(id, other.key))
        lib.groups.update(lib.db.groups().get(id)!!, listOf(other.key, game.key), banned = listOf(game.key, other.key))
        assertEquals(setOf(synth.key), members())
        assertNull(lib.groups.grouped().first().reasonOf(id, game.key))
        lib.groups.update(lib.db.groups().get(id)!!.withRule(GroupRule(setOf(RuleField.TAGS), "music")), emptyList())
        assertEquals(setOf(synth.key), members())
    }

    @Test fun banAddAndRulePrecedenceHoldsForTheFeedAndTheSubscriptionsList() = runTest {
        val lib = testGraph()
        val matched = Subscription(YOUTUBE_SOURCE, "m", "Lofi one")
        val matchedBanned = Subscription(YOUTUBE_SOURCE, "mb", "Lofi two")
        val addedBanned = Subscription(YOUTUBE_SOURCE, "ab", "Plain")
        val added = Subscription(YOUTUBE_SOURCE, "ad", "Added")
        val outside = Subscription(YOUTUBE_SOURCE, "o", "Outside")
        val all = listOf(matched, matchedBanned, addedBanned, added, outside)
        lib.db.subscriptions().insertIgnore(all)
        lib.db.feed().upsertAll(all.map { FeedItem(it.source, "i-" + it.creatorId, it.creatorId, it.name, ContentType.VIDEO, "t", "u", publishedAtMillis = 1) })
        val id = lib.groups.create("G", members = listOf(added.key, addedBanned.key), rule = GroupRule(name, "lofi"), banned = listOf(matchedBanned.key, addedBanned.key))
        val expected = setOf(matched.key, added.key)
        assertEquals(expected, lib.groups.grouped().first().membersOf(id).map { it.key }.toSet())
        assertEquals(expected.map { "i-" + it.creatorId }.toSet(), lib.feed.items(FeedFilter(groupId = id)).first().map { it.itemId }.toSet())
    }

    @Test fun tickingAddsOrLiftsABanAndUntickingBansOrDropsTheAdd() = runTest {
        val lib = testGraph()
        val lofi = Subscription(YOUTUBE_SOURCE, "l", "Lofi beats")
        lib.db.subscriptions().insertIgnore(listOf(lofi, a))
        val rule = lib.groups.create("Lofi", rule = GroupRule(name, "lofi"))
        val plain = lib.groups.create("Plain")
        val all = lib.groups.create("All", allChannels = true)
        lib.groups.setGroupsOf(lofi.key, setOf(plain))
        assertEquals(listOf(GroupBan(rule, lofi.source, lofi.creatorId)), lib.db.groups().bansOf(rule))
        assertEquals(listOf(GroupMember(plain, lofi.source, lofi.creatorId)), lib.db.groups().membersOf(plain))
        assertTrue(lib.db.groups().membersOf(all).isEmpty())
        lib.groups.setGroupsOf(lofi.key, setOf(rule))
        assertTrue(lib.db.groups().bansOf(rule).isEmpty())
        assertTrue(lib.db.groups().membersOf(rule).isEmpty())
        assertTrue(lib.db.groups().membersOf(plain).isEmpty())
        lib.groups.setGroupsOf(a.key, setOf(rule))
        assertEquals(listOf(GroupMember(rule, a.source, a.creatorId)), lib.db.groups().membersOf(rule))
        assertEquals(setOf(lofi.key, a.key), lib.groups.grouped().first().membersOf(rule).map { it.key }.toSet())
        lib.groups.setGroupsOf(a.key, emptySet())
        assertTrue(lib.db.groups().membersOf(rule).isEmpty())
        assertTrue(lib.db.groups().bansOf(rule).none { it.creatorId == a.creatorId })
    }

    @Test fun tickingOrBanningOneSubscriptionLeavesTheOthersOfItsMediaLinkAlone() = runTest {
        val lib = testGraph()
        val yt = Subscription(YOUTUBE_SOURCE, "y", "Lofi on YT")
        val pod = Subscription(RSS_SOURCE, "https://p/feed", "The podcast")
        lib.db.subscriptions().insertIgnore(listOf(yt, pod, a))
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pod.asMember())
        lib.mediaLinkRepository.renameMediaLink(link, "Lofi Person")
        val byRule = lib.groups.create("Lofi", rule = GroupRule(name, "lofi"))
        val plain = lib.groups.create("Plain")
        suspend fun members(id: Long) = lib.groups.grouped().first().membersOf(id).map { it.key }.toSet()
        assertEquals(setOf(yt.key), members(byRule))
        lib.groups.setGroupsOf(pod.key, setOf(plain))
        assertEquals(setOf(yt.key), members(byRule))
        assertEquals(setOf(pod.key), members(plain))
        lib.groups.setGroupsOf(yt.key, emptySet())
        assertEquals(emptySet(), members(byRule))
        assertEquals(setOf(pod.key), members(plain))
        assertEquals(listOf(GroupBan(byRule, yt.source, yt.creatorId)), lib.db.groups().bansOf(byRule))
    }

    @Test fun subscribingTicksLikeTheGroupsDialog() = runTest {
        val lib = testGraph()
        val rule = lib.groups.create("Beats", rule = GroupRule(name, "beats"))
        val other = lib.groups.create("Other", rule = GroupRule(name, "beats"))
        val plain = lib.groups.create("Plain")
        val created = lib.subscriptions.subscribe("none.ext", CreatorRef("c", "Lofi Beats"), setOf(rule, plain), listOf("New"))
        val m = lib.groups.grouped().first()
        val key = SubKey("none.ext", "c")
        assertEquals(GroupReason.MATCHED, m.reasonOf(rule, key))
        assertEquals(GroupReason.ADDED, m.reasonOf(plain, key))
        assertEquals(GroupReason.ADDED, m.reasonOf(created.single(), key))
        assertNull(m.reasonOf(other, key))
        assertEquals(listOf(GroupBan(other, key.source, key.creatorId)), lib.db.groups().bansOf(other))
    }

    @Test fun opmlWritesARuleGroupsCurrentChannels() = runTest {
        val lib = testGraph()
        val y1 = Subscription(YOUTUBE_SOURCE, "UC1", "Lofi one")
        val y2 = Subscription(YOUTUBE_SOURCE, "UC2", "Lofi two")
        lib.db.subscriptions().insertIgnore(listOf(y1, y2, a))
        lib.groups.create("Lofi", members = listOf(a.key), rule = GroupRule(name, "lofi"), banned = listOf(y2.key))
        val folders = parseOpml(lib.backup.exportOpml()).folders
        assertEquals(listOf("Lofi" to listOf("UCa", "UC1")), folders.map { (n, urls) -> n to urls.map { it.substringAfter("channel_id=") } })
    }

    @Test fun aBackupFromBeforeRulesRestoresNameTermsAsANameRule() {
        val g = BGroup(name = "Old", position = 0, nameTerms = setOf("lofi", "chill")).toEntity()
        assertEquals(GroupRule(name, "lofi, chill"), g.rule)
        val now = BGroup(name = "New", position = 0, ruleFields = setOf("TAGS", "FUTURE"), ruleText = "x|y", ruleRegex = true, nameTerms = setOf("ignored")).toEntity()
        assertEquals(GroupRule(setOf(RuleField.TAGS), "x|y", regex = true), now.rule)
    }

    @Test fun allChannelsStoresNoMembers() = runTest {
        val lib = testGraph()
        lib.seed()
        val id = lib.groups.create("Pods", types = setOf(ContentType.PODCAST), allChannels = true, members = listOf(a.key))
        assertTrue(lib.db.groups().membersOf(id).isEmpty())
        val g = lib.db.groups().get(id)!!
        lib.groups.update(g.copy(allChannels = false), listOf(b.key))
        assertEquals(listOf(b.key), lib.db.groups().membersOf(id).map { SubKey(it.source, it.creatorId) })
    }

    @Test fun aCatastrophicRegexIsRefusedAndMatchesQuickly() {
        val rule = GroupRule(setOf(RuleField.NAME), "(a+)+$", regex = true)
        assertNotNull(rule.error)
        val took = kotlin.time.measureTime { assertFalse(rule.matches(ChannelFacts(listOf("a".repeat(40) + "!")))) }
        assertTrue(took.inWholeSeconds < 2)
    }
}
