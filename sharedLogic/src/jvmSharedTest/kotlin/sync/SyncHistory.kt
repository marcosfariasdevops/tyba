package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlin.random.Random

/** What a person does on one device; each picks its target among what the device shows, and does nothing when there is none. */
internal enum class Act {
    FOLLOW,
    UNFOLLOW,
    RENAME_CHANNEL,
    FEED,
    WATCH,
    UNWATCH,
    NEW_PLAYLIST,
    RENAME_PLAYLIST,
    DELETE_PLAYLIST,
    ADD_ENTRY,
    REMOVE_ENTRY,
    NEW_FOLDER,
    RENAME_FOLDER,
    DELETE_FOLDER,
    FILE,
    UNFILE,
    NEW_GROUP,
    RENAME_GROUP,
    DELETE_GROUP,
    ADD_MEMBER,
    REMOVE_MEMBER,
}

/** A switch a history turns off and on. The feed goes with the follows: rows dropped for want of a follow are not asked for again by turning follows on. */
internal enum class Switch(vararg val types: SyncType) {
    FOLLOWS(SyncType.SUBSCRIPTIONS, SyncType.FEED),
    PLAYLISTS(SyncType.PLAYLISTS),
    HISTORY(SyncType.HISTORY),
}

internal sealed interface Step {
    /** [pick] and [other] choose the targets, [id] names what is made (so it stays the same while a history shrinks), [count] how many at once. */
    data class Do(val device: Int, val act: Act, val pick: Int, val other: Int, val id: Long, val count: Int = 1) : Step

    /**
     * One connection between [from] and [to] until both are caught up. Before page [page] of changes goes (either way; 0: never),
     * [meanwhile] happens, and with [drop] the connection is lost there.
     */
    data class Sync(val from: Int, val to: Int, val page: Int = 0, val drop: Boolean = false, val meanwhile: List<Step> = emptyList()) : Step

    /** The app of [device] starts again. */
    data class Restart(val device: Int) : Step

    /** [device] turns [switch] off, or back on when it is off. */
    data class Toggle(val device: Int, val switch: Switch) : Step

    /** Every switch on and every pair synced until nothing moves; then the devices are checked. */
    data object Settle : Step
}

/** [links] are the pairs of devices that ever connect; with a line, the third device hears of the first only through the second. */
internal data class SyncHistory(val devices: Int, val links: List<Pair<Int, Int>>, val pageSize: Int, val steps: List<Step>) {
    override fun toString(): String = "devices=$devices links=$links pageSize=$pageSize\n" + steps.joinToString("\n") { "  $it" }
}

/** The history of [seed]: the same one on every run. */
internal fun historyOf(seed: Long): SyncHistory = Generator(Random(seed)).history()

// why: a history sticks to a few kinds of thing, so that it does enough to each for changes to meet
private val FOCI = listOf(
    listOf(Act.NEW_PLAYLIST, Act.NEW_PLAYLIST, Act.ADD_ENTRY, Act.ADD_ENTRY, Act.ADD_ENTRY, Act.RENAME_PLAYLIST, Act.DELETE_PLAYLIST, Act.REMOVE_ENTRY),
    listOf(Act.NEW_PLAYLIST, Act.ADD_ENTRY, Act.NEW_FOLDER, Act.NEW_FOLDER, Act.FILE, Act.FILE, Act.FILE, Act.UNFILE, Act.RENAME_FOLDER, Act.DELETE_FOLDER, Act.DELETE_PLAYLIST),
    listOf(Act.FOLLOW, Act.FOLLOW, Act.NEW_GROUP, Act.NEW_GROUP, Act.ADD_MEMBER, Act.ADD_MEMBER, Act.ADD_MEMBER, Act.REMOVE_MEMBER, Act.RENAME_GROUP, Act.DELETE_GROUP, Act.UNFOLLOW),
    listOf(Act.FOLLOW, Act.FOLLOW, Act.UNFOLLOW, Act.RENAME_CHANNEL, Act.FEED, Act.FEED, Act.WATCH, Act.WATCH, Act.UNWATCH),
    Act.entries,
)

private class Generator(private val random: Random) {
    private val devices = if (random.nextInt(5) < 2) 2 else 3
    private val links = when {
        devices == 2 -> listOf(0 to 1)
        random.nextInt(4) == 0 -> listOf(0 to 1, 1 to 2)
        else -> listOf(0 to 1, 1 to 2, 0 to 2)
    }

    // why: small pages give many places to drop at; the app's own size is met with actions that change more than one page at once
    private val pageSize = listOf(3, 3, 5, PAGE)[random.nextInt(4)]
    private val acts = FOCI[random.nextInt(FOCI.size)]

    fun history(): SyncHistory = SyncHistory(devices, links, pageSize, List(8 + random.nextInt(32)) { steps() }.flatten())

    private fun steps(): List<Step> = when (random.nextInt(100)) {
        in 0..62 -> listOf(act())

        in 63..86 -> sync(nested = true).let { s ->
            // why: what a cut left half done is merged by name at the next start, so a start often follows
            if (s.drop && random.nextBoolean()) listOf(s, Step.Restart(if (random.nextBoolean()) s.from else s.to)) else listOf(s)
        }

        in 87..90 -> listOf(Step.Restart(random.nextInt(devices)))

        in 91..96 -> listOf(toggle())

        else -> listOf(Step.Settle)
    }

    private fun toggle() = Step.Toggle(random.nextInt(devices), Switch.entries[random.nextInt(Switch.entries.size)])

    private fun act(): Step.Do {
        val act = acts[random.nextInt(acts.size)]
        val bulk = act == Act.FOLLOW || act == Act.FEED || act == Act.ADD_ENTRY
        val count = when {
            !bulk -> 1
            pageSize == PAGE -> if (random.nextInt(12) == 0) PAGE + random.nextInt(PAGE) else 1
            random.nextInt(3) == 0 -> 4 + random.nextInt(12)
            else -> 1
        }
        // why: ids decide which of two same-named rows stays, so neither the older nor the newer one always does
        return Step.Do(random.nextInt(devices), act, random.nextInt(1_000), random.nextInt(1_000), random.nextLong(1_000, 1L shl 50), count)
    }

    private fun sync(nested: Boolean): Step.Sync {
        val (x, y) = links[random.nextInt(links.size)]
        val (from, to) = if (random.nextBoolean()) x to y else y to x
        if (!nested || random.nextInt(2) == 0) return Step.Sync(from, to)
        val meanwhile = List(random.nextInt(3)) {
            when (random.nextInt(10)) {
                0 -> (0 until devices).firstOrNull { d -> d != from && d != to }?.let { d -> Step.Restart(d) } ?: act()
                1 -> toggle()
                2, 3 -> sync(nested = false).takeIf { s -> setOf(s.from, s.to) != setOf(from, to) } ?: act()
                else -> act()
            }
        }
        return Step.Sync(from, to, page = 1 + random.nextInt(6), drop = random.nextInt(3) != 0, meanwhile = meanwhile)
    }
}
