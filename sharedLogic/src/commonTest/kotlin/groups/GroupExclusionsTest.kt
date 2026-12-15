package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withRule
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupExclusionsTest {
    private val name = setOf(RuleField.NAME)
    private val lofi = Subscription(YOUTUBE_SOURCE, "l", "Lofi")
    private val beats = Subscription(YOUTUBE_SOURCE, "b", "Beats")
    private val both = Subscription(YOUTUBE_SOURCE, "lb", "Lofi Beats")
    private val study = Subscription(YOUTUBE_SOURCE, "s", "Lofi study")

    private suspend fun TestGraph.members(id: Long) = groups.grouped().first().membersOf(id).map { it.key }.toSet()

    @Test fun aRuleLeavesOutTheChannelsOfTheGroupsItExcludesButKeepsAddedAndBansWin() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(lofi, both, study, beats))
        lib.db.feed().upsertAll(listOf(lofi, both, study, beats).map { FeedItem(it.source, "i-" + it.creatorId, it.creatorId, it.name, ContentType.VIDEO, "t", "u", publishedAtMillis = 1) })
        val studyGroup = lib.groups.create("Study", members = listOf(study.key))
        val chill = lib.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(studyGroup))
        assertEquals(setOf(lofi.key, both.key), lib.members(chill))
        val m = lib.groups.grouped().first()
        assertEquals(setOf(study.key), m.leftOutOf(chill))
        assertNull(m.reasonOf(chill, study.key))
        assertEquals(listOf("Study"), m.alsoIn(study.key, null))
        assertEquals(setOf(lofi.key, both.key), lib.feedScopeKeys(chill))

        lib.groups.update(lib.db.groups().get(chill)!!, added = listOf(study.key, beats.key), banned = listOf(both.key), excluded = listOf(studyGroup))
        assertEquals(setOf(lofi.key, study.key, beats.key), lib.members(chill))
        assertEquals(GroupReason.ADDED, lib.groups.grouped().first().reasonOf(chill, study.key))
    }

    @Test fun twoGroupsExcludingEachOtherUseEachOthersChannelsBeforeExclusions() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(lofi, beats, both))
        val x = lib.groups.create("X", rule = GroupRule(name, "lofi"))
        val y = lib.groups.create("Y", rule = GroupRule(name, "beats"), excluded = listOf(x))
        lib.groups.update(lib.db.groups().get(x)!!, added = emptyList(), excluded = listOf(y))
        assertEquals(setOf(lofi.key), lib.members(x))
        assertEquals(setOf(beats.key), lib.members(y))
    }

    @Test fun aBannedChannelOfTheExcludedGroupIsNotLeftOut() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(lofi, both))
        val other = lib.groups.create("Other", rule = GroupRule(name, "beats"), banned = listOf(both.key))
        val chill = lib.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(other))
        assertEquals(setOf(lofi.key, both.key), lib.members(chill))
    }

    @Test fun leavingOutASubscriptionDoesNotLeaveOutItsMediaLinkMembers() = runTest {
        val lib = testGraph()
        val pod = Subscription(RSS_SOURCE, "https://p/feed", "The lofi podcast")
        lib.db.subscriptions().insertIgnore(listOf(lofi, pod))
        val link = lib.mediaLinkRepository.newMediaLink(lofi.asMember(), pod.asMember())
        lib.mediaLinkRepository.renameMediaLink(link, "Person")
        val yt = lib.groups.create("YT", members = listOf(lofi.key), sources = setOf(YOUTUBE_SOURCE))
        val chill = lib.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(yt))
        assertEquals(setOf(pod.key), lib.members(chill))
    }

    @Test fun onlyARuleGroupKeepsExclusionsOfOtherUserGroupsAndDeletingAGroupDropsThem() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(lofi))
        val all = lib.groups.create("All", allChannels = true)
        val plain = lib.groups.create("Plain")
        val chill = lib.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(all, plain))
        assertEquals(listOf(GroupExclusion(chill, plain)), lib.db.groups().listExclusions())
        val noRule = lib.groups.create("No rule", excluded = listOf(plain))
        assertTrue(lib.db.groups().exclusionsOf(noRule).isEmpty())
        lib.groups.update(lib.db.groups().get(chill)!!.withRule(null), emptyList(), excluded = listOf(plain))
        assertTrue(lib.db.groups().listExclusions().isEmpty())
        lib.groups.update(lib.db.groups().get(chill)!!.withRule(GroupRule(name, "lofi")), emptyList(), excluded = listOf(plain))
        lib.groups.delete(plain)
        assertTrue(lib.db.groups().listExclusions().isEmpty())
    }

    @Test fun tickingALeftOutChannelAddsItByHand() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(lofi))
        val plain = lib.groups.create("Plain", members = listOf(lofi.key))
        val chill = lib.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(plain))
        lib.groups.setGroupsOf(lofi.key, setOf(plain, chill))
        assertEquals(listOf(GroupMember(chill, lofi.source, lofi.creatorId)), lib.db.groups().membersOf(chill))
        lib.groups.setGroupsOf(lofi.key, setOf(plain))
        assertTrue(lib.db.groups().membersOf(chill).isEmpty())
        assertTrue(lib.db.groups().bansOf(chill).isEmpty())
    }

    @Test fun aBackupKeepsExclusionsByName() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(lofi, study))
        val studyGroup = src.groups.create("Study", members = listOf(study.key))
        src.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(studyGroup))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        val ids = dst.db.groups().list().associate { it.name to it.id }
        assertEquals(listOf(GroupExclusion(ids.getValue("Chill"), ids.getValue("Study"))), dst.db.groups().listExclusions())
        assertEquals(setOf(lofi.key), dst.members(ids.getValue("Chill")))
    }

    @Test fun aNewChannelIsTakenByARuleUnlessAGroupItLeavesOutTakesItToo() = runTest {
        val lib = testGraph()
        val beatsGroup = lib.groups.create("Beats", rule = GroupRule(name, "beats"))
        val chill = lib.groups.create("Chill", rule = GroupRule(name, "lofi"), excluded = listOf(beatsGroup))
        val m = lib.groups.grouped().first()
        val group = m.groups.single { it.id == chill }
        assertTrue(m.ruleTakesNew(group, YOUTUBE_SOURCE, ChannelFacts(listOf("Lofi"))))
        assertTrue(!m.ruleTakesNew(group, YOUTUBE_SOURCE, ChannelFacts(listOf("Lofi Beats"))))
    }

    private suspend fun TestGraph.feedScopeKeys(id: Long): Set<SubKey> = feed.items(FeedFilter(groupId = id)).first().map { SubKey(it.source, it.creatorId) }.toSet()
}
