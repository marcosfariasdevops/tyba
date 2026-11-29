package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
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

    private suspend fun Library.seed() = db.subscriptions().insertIgnore(listOf(a, b))

    @Test fun createAndRenameRejectDuplicates() = runTest {
        val lib = testLibrary()
        val id = lib.createGroup("  Music ")
        assertEquals("Music", lib.db.groups().get(id)!!.name)
        assertFailsWith<IllegalArgumentException> { lib.createGroup("music") }
        assertFailsWith<IllegalArgumentException> { lib.createGroup("  ") }
        val other = lib.createGroup("News")
        assertFailsWith<IllegalArgumentException> { lib.renameGroup(other, "MUSIC") }
        lib.renameGroup(id, "MUSIC")
        assertEquals("MUSIC", lib.db.groups().get(id)!!.name)
    }

    @Test fun moveRenumbers() = runTest {
        val lib = testLibrary()
        val x = lib.createGroup("X")
        val y = lib.createGroup("Y")
        val z = lib.createGroup("Z")
        lib.moveGroup(z, 0)
        assertEquals(listOf(z, x, y), lib.db.groups().list().map { it.id })
        lib.moveGroup(z, 99)
        assertEquals(listOf(x, y, z), lib.db.groups().list().map { it.id })
        assertEquals(listOf(0, 1, 2), lib.db.groups().list().map { it.position })
    }

    @Test fun deleteCascadesMembers() = runTest {
        val lib = testLibrary()
        lib.seed()
        val id = lib.createGroup("X", members = listOf(a.key))
        assertEquals(1, lib.db.groups().membersOf(id).size)
        lib.deleteGroup(id)
        assertTrue(lib.db.groups().listMembers().isEmpty())
    }

    @Test fun channelInTwoGroupsAndAlsoIn() = runTest {
        val lib = testLibrary()
        lib.seed()
        val x = lib.createGroup("X")
        val y = lib.createGroup("Y")
        lib.setGroupsOf(a.key, setOf(x, y))
        assertEquals(2, lib.db.groups().listMembers().size)
        val grouped = lib.groupedSubscriptions().first()
        assertEquals(listOf("Y"), grouped.alsoIn(a.key, x))
        assertEquals(listOf("X", "Y"), grouped.alsoIn(a.key, null))
        lib.setGroupsOf(a.key, setOf(y))
        assertEquals(1, lib.db.groups().listMembers().size)
    }

    private val name = setOf(RuleField.NAME)

    @Test fun ruleIsStoredTidyAndAllChannelsTakesNone() = runTest {
        val lib = testLibrary()
        lib.seed()
        val id = lib.createGroup("Lo-fi", members = listOf(b.key), rule = GroupRule(name, " lofi , LOFI,, chill"))
        val g = lib.db.groups().get(id)!!
        assertEquals("lofi, chill", g.ruleText)
        assertEquals(GroupRule(name, "lofi, chill"), g.rule)
        assertEquals(listOf(b.key), lib.db.groups().membersOf(id).map { SubKey(it.source, it.creatorId) })
        assertFailsWith<IllegalArgumentException> { lib.createGroup("Both", allChannels = true, rule = GroupRule(name, "x")) }
        val regex = lib.createGroup("Re", rule = GroupRule(name, " ^a ", regex = true))
        assertEquals(" ^a ", lib.db.groups().get(regex)!!.ruleText)
        lib.updateGroup(g.withRule(null), listOf(a.key))
        assertNull(lib.db.groups().get(id)!!.rule)
        assertEquals(emptySet(), lib.db.groups().get(id)!!.ruleFields)
        assertNull(lib.db.groups().get(lib.createGroup("Nothing checked", rule = GroupRule(emptySet(), "a")))!!.rule)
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
        val lib = testLibrary()
        val synth = Subscription(YOUTUBE_SOURCE, "s", "Night Drive", description = "Synthwave every week", tags = "retro\nmusic")
        val game = Subscription(YOUTUBE_SOURCE, "g", "Pixels")
        val other = Subscription(YOUTUBE_SOURCE, "o", "Other")
        lib.db.subscriptions().insertIgnore(listOf(synth, game, other))
        lib.db.feed().upsertAll(listOf(FeedItem(game.source, "i1", game.creatorId, game.name, ContentType.VIDEO, "t", "u")))
        lib.db.itemCategories().putAll(listOf(ItemCategory(game.source, "i1", "Retro Gaming")))
        val id = lib.createGroup("Retro", members = listOf(other.key), rule = GroupRule(setOf(RuleField.DESCRIPTION, RuleField.CATEGORIES), "synthwave, retro"))
        suspend fun members() = lib.groupedSubscriptions().first().membersOf(id).map { it.key }.toSet()
        assertEquals(setOf(synth.key, game.key, other.key), members())
        val m = lib.groupedSubscriptions().first()
        assertEquals(GroupReason.MATCHED, m.reasonOf(id, synth.key))
        assertEquals(GroupReason.ADDED, m.reasonOf(id, other.key))
        lib.updateGroup(lib.db.groups().get(id)!!, listOf(other.key, game.key), banned = listOf(game.key, other.key))
        assertEquals(setOf(synth.key), members())
        assertNull(lib.groupedSubscriptions().first().reasonOf(id, game.key))
        lib.updateGroup(lib.db.groups().get(id)!!.withRule(GroupRule(setOf(RuleField.TAGS), "music")), emptyList())
        assertEquals(setOf(synth.key), members())
    }

    @Test fun banAddAndRulePrecedenceHoldsForTheFeedAndTheSubscriptionsList() = runTest {
        val lib = testLibrary()
        val matched = Subscription(YOUTUBE_SOURCE, "m", "Lofi one")
        val matchedBanned = Subscription(YOUTUBE_SOURCE, "mb", "Lofi two")
        val addedBanned = Subscription(YOUTUBE_SOURCE, "ab", "Plain")
        val added = Subscription(YOUTUBE_SOURCE, "ad", "Added")
        val outside = Subscription(YOUTUBE_SOURCE, "o", "Outside")
        val all = listOf(matched, matchedBanned, addedBanned, added, outside)
        lib.db.subscriptions().insertIgnore(all)
        lib.db.feed().upsertAll(all.map { FeedItem(it.source, "i-" + it.creatorId, it.creatorId, it.name, ContentType.VIDEO, "t", "u", publishedAtMillis = 1) })
        val id = lib.createGroup("G", members = listOf(added.key, addedBanned.key), rule = GroupRule(name, "lofi"), banned = listOf(matchedBanned.key, addedBanned.key))
        val expected = setOf(matched.key, added.key)
        assertEquals(expected, lib.groupedSubscriptions().first().membersOf(id).map { it.key }.toSet())
        assertEquals(expected.map { "i-" + it.creatorId }.toSet(), lib.feed(FeedFilter(groupId = id)).first().map { it.itemId }.toSet())
    }

    @Test fun tickingAddsOrLiftsABanAndUntickingBansOrDropsTheAdd() = runTest {
        val lib = testLibrary()
        val lofi = Subscription(YOUTUBE_SOURCE, "l", "Lofi beats")
        lib.db.subscriptions().insertIgnore(listOf(lofi, a))
        val rule = lib.createGroup("Lofi", rule = GroupRule(name, "lofi"))
        val plain = lib.createGroup("Plain")
        val all = lib.createGroup("All", allChannels = true)
        lib.setGroupsOf(lofi.key, setOf(plain))
        assertEquals(listOf(GroupBan(rule, lofi.source, lofi.creatorId)), lib.db.groups().bansOf(rule))
        assertEquals(listOf(GroupMember(plain, lofi.source, lofi.creatorId)), lib.db.groups().membersOf(plain))
        assertTrue(lib.db.groups().membersOf(all).isEmpty())
        lib.setGroupsOf(lofi.key, setOf(rule))
        assertTrue(lib.db.groups().bansOf(rule).isEmpty())
        assertTrue(lib.db.groups().membersOf(rule).isEmpty())
        assertTrue(lib.db.groups().membersOf(plain).isEmpty())
        lib.setGroupsOf(a.key, setOf(rule))
        assertEquals(listOf(GroupMember(rule, a.source, a.creatorId)), lib.db.groups().membersOf(rule))
        assertEquals(setOf(lofi.key, a.key), lib.groupedSubscriptions().first().membersOf(rule).map { it.key }.toSet())
        lib.setGroupsOf(a.key, emptySet())
        assertTrue(lib.db.groups().membersOf(rule).isEmpty())
        assertTrue(lib.db.groups().bansOf(rule).none { it.creatorId == a.creatorId })
    }

    @Test fun tickingOrBanningOneSubscriptionLeavesTheOthersOfItsMediaLinkAlone() = runTest {
        val lib = testLibrary()
        val yt = Subscription(YOUTUBE_SOURCE, "y", "Lofi on YT")
        val pod = Subscription(RSS_SOURCE, "https://p/feed", "The podcast")
        lib.db.subscriptions().insertIgnore(listOf(yt, pod, a))
        val link = lib.newMediaLink(yt.asMember(), pod.asMember())
        lib.renameMediaLink(link, "Lofi Person")
        val byRule = lib.createGroup("Lofi", rule = GroupRule(name, "lofi"))
        val plain = lib.createGroup("Plain")
        suspend fun members(id: Long) = lib.groupedSubscriptions().first().membersOf(id).map { it.key }.toSet()
        assertEquals(setOf(yt.key), members(byRule))
        lib.setGroupsOf(pod.key, setOf(plain))
        assertEquals(setOf(yt.key), members(byRule))
        assertEquals(setOf(pod.key), members(plain))
        lib.setGroupsOf(yt.key, emptySet())
        assertEquals(emptySet(), members(byRule))
        assertEquals(setOf(pod.key), members(plain))
        assertEquals(listOf(GroupBan(byRule, yt.source, yt.creatorId)), lib.db.groups().bansOf(byRule))
    }

    @Test fun subscribingTicksLikeTheGroupsDialog() = runTest {
        val lib = testLibrary()
        val rule = lib.createGroup("Beats", rule = GroupRule(name, "beats"))
        val other = lib.createGroup("Other", rule = GroupRule(name, "beats"))
        val plain = lib.createGroup("Plain")
        val created = lib.subscriptions.subscribe("none.ext", CreatorRef("c", "Lofi Beats"), setOf(rule, plain), listOf("New"))
        val m = lib.groupedSubscriptions().first()
        val key = SubKey("none.ext", "c")
        assertEquals(GroupReason.MATCHED, m.reasonOf(rule, key))
        assertEquals(GroupReason.ADDED, m.reasonOf(plain, key))
        assertEquals(GroupReason.ADDED, m.reasonOf(created.single(), key))
        assertNull(m.reasonOf(other, key))
        assertEquals(listOf(GroupBan(other, key.source, key.creatorId)), lib.db.groups().bansOf(other))
    }

    @Test fun opmlWritesARuleGroupsCurrentChannels() = runTest {
        val lib = testLibrary()
        val y1 = Subscription(YOUTUBE_SOURCE, "UC1", "Lofi one")
        val y2 = Subscription(YOUTUBE_SOURCE, "UC2", "Lofi two")
        lib.db.subscriptions().insertIgnore(listOf(y1, y2, a))
        lib.createGroup("Lofi", members = listOf(a.key), rule = GroupRule(name, "lofi"), banned = listOf(y2.key))
        val folders = parseOpml(lib.exportOpml()).folders
        assertEquals(listOf("Lofi" to listOf("UCa", "UC1")), folders.map { (n, urls) -> n to urls.map { it.substringAfter("channel_id=") } })
    }

    @Test fun aBackupFromBeforeRulesRestoresNameTermsAsANameRule() {
        val g = BGroup(name = "Old", position = 0, nameTerms = setOf("lofi", "chill")).toEntity()
        assertEquals(GroupRule(name, "lofi, chill"), g.rule)
        val now = BGroup(name = "New", position = 0, ruleFields = setOf("TAGS", "FUTURE"), ruleText = "x|y", ruleRegex = true, nameTerms = setOf("ignored")).toEntity()
        assertEquals(GroupRule(setOf(RuleField.TAGS), "x|y", regex = true), now.rule)
    }

    @Test fun allChannelsStoresNoMembers() = runTest {
        val lib = testLibrary()
        lib.seed()
        val id = lib.createGroup("Pods", types = setOf(ContentType.PODCAST), allChannels = true, members = listOf(a.key))
        assertTrue(lib.db.groups().membersOf(id).isEmpty())
        val g = lib.db.groups().get(id)!!
        lib.updateGroup(g.copy(allChannels = false), listOf(b.key))
        assertEquals(listOf(b.key), lib.db.groups().membersOf(id).map { SubKey(it.source, it.creatorId) })
    }

    @Test fun aCatastrophicRegexIsRefusedAndMatchesQuickly() {
        val rule = GroupRule(setOf(RuleField.NAME), "(a+)+$", regex = true)
        assertNotNull(rule.error)
        val took = kotlin.time.measureTime { assertFalse(rule.matches(ChannelFacts(listOf("a".repeat(40) + "!")))) }
        assertTrue(took.inWholeSeconds < 2)
    }
}
