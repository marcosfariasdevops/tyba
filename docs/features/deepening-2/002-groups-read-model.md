---
id: 002.3
title: Groups read model carries members and counts; one source-name resolver
wave: 002
depends_on: [001.4]
---

## Goal
`GroupedSubscriptions` (`core/.../library/ReadModels.kt`) carries each group's members and count, computed once with `Group.includes(source, member)` (the rule `filterFeed` already uses), so `GroupsScreen` and `SubscriptionsScreen` stop recomputing membership. One `sourceName(...)` resolver replaces the five copies of "RSS label, else the installed extension's name, else a fallback".

Why wave 2 and after 001.4: 001.4 edits `FeedScreen.kt` (badges) in wave 1; this item edits its source-name line.

## Scope
In scope:
- `ReadModels.kt`: members/counts on `GroupedSubscriptions`, and `sourceName`.
- `GroupsScreen.kt` (group list: count, avatars, source names; editor: source chip labels), `SubscriptionsScreen.kt` (group filter and source label), `FeedScreen.kt` (source sheet label, around line 236), `FailedSubscriptionsScreen.kt` (line ~55), `ChannelScreen.kt` (line ~180).

Visible change (by the grill's rule): a group's card count and avatars now respect the group's source filter, as the feed and the Subscriptions page already do. An all-channels group restricted to RSS shows the RSS subscriptions' count, not every subscription.

Not in scope:
- The group editor's picking logic (`startKeys`, `picked`, `alsoIn`): it edits explicit membership and keeps reading `members`.
- `SubscriptionsScreen`'s groups dialog (`groupsBySubscription`, explicit memberships): unchanged.
- Extension names localised through `LocalExtensionTexts` (Browse, Explore): not these call sites.
- In `FeedScreen.kt` only the source-label line and, if it helps, `grouped?.extensions`; the badges belong to 001.4 (merged).

## Files
- `core/src/commonMain/kotlin/library/ReadModels.kt`
- `core/src/commonTest/kotlin/library/ReadModelsTest.kt` (new)
- `ui/src/commonMain/kotlin/GroupsScreen.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/FailedSubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `ReadModels.kt`:
   ```kotlin
   public data class GroupedSubscriptions(
       val groups: List<Group>,
       val members: List<GroupMember>,
       val subscriptions: List<Subscription>,
       val extensions: List<InstalledExtension>,
   ) {
       /** Group id -> the subscriptions it shows, in [subscriptions] order: every subscription for an all-channels group, else its picked members; both narrowed by the group's sources ([Group.includes]). */
       public val membersByGroup: Map<Long, List<Subscription>> by lazy { ... }
       /** Empty for an unknown id. */
       public fun membersOf(groupId: Long): List<Subscription> = membersByGroup[groupId].orEmpty()
       public fun countOf(groupId: Long): Int = membersOf(groupId).size
   }

   /** The name to show for [source]: [rssLabel] for RSS, else the installed extension's name, else [missing] (the id unless the screen has its own "missing" text). */
   public fun sourceName(source: String, extensions: List<InstalledExtension>, rssLabel: String, missing: String = source): String
   ```
   `membersByGroup`: build the explicit member set per group once (`members.groupBy { it.groupId }` to `SubKey` sets), then for each group `subscriptions.filter { g.includes(it.source, it.key in picked) }`. Keep `groupedSubscriptions()` and the other flows as they are.
3. UI:
   - Add one composable helper in `SubscriptionsScreen.kt` (internal): `@Composable internal fun sourceLabel(source: String, extensions: List<InstalledExtension>, missing: String = source): String = sourceName(source, extensions, stringResource(Res.string.source_rss), missing)`. Use it at every call site below.
   - `GroupsScreen.kt` list: `count = grouped.countOf(g.id)` for every group (drop the `if (g.allChannels) subs.size else count` choice), `avatars = grouped.membersOf(g.id)`; the "all channels" / "no channels" / "n channels" label keeps its `when` but reads the new count; `sourceNames` via `sourceLabel`. Editor (line ~328): chip label via `sourceLabel`; drop the local `rssLabel` vals once unused.
   - `SubscriptionsScreen.kt`: read `library.groupedSubscriptions()` for groups and filtering: `inGroup = if (group == null) subs else grouped.membersOf(group.id)` (keep `library.subscriptions.all()` if it orders differently from `grouped.subscriptions`; then filter `subs` by `membersOf(...)` keys instead). Keep `groupsBySubscription()` for the dialog. Label: `sourceLabel(sub.source, extensions, stringResource(Res.string.subs_source_missing, sub.source))`. Drop the `includes` import if unused.
   - `FeedScreen.kt` source sheet: `sourceLabel(s, installed)`.
   - `FailedSubscriptionsScreen.kt`: `sourceLabel(sub.source, extensions, stringResource(Res.string.subs_source_missing, sub.source))`.
   - `ChannelScreen.kt`: `val sourceName = sourceLabel(route.source, extensions)`.
4. Tests, new `core/src/commonTest/kotlin/library/ReadModelsTest.kt` (plain data, no Library needed; plus one flow test with `testLibrary()`):
   - `explicitGroupMembers`: members a, b -> `membersOf` is [a, b] in subscription order, `countOf == 2`.
   - `allChannelsGroup`: every subscription.
   - `sourcesNarrowBoth`: an explicit group with sources {rss} and members on rss and youtube -> only the rss one; an all-channels group with sources {rss} -> every rss subscription.
   - `unknownGroupIsEmpty`.
   - `agreesWithFilterFeed`: for each group, the members' keys equal the creators `filterFeed(items, group, keys, FeedFilter())` keeps from one item per subscription.
   - `sourceNameRules`: RSS -> the label; installed -> its name; missing -> the id, or the given `missing`.
   - `flowCarriesMembers`: `testLibrary()`, insert subscriptions, a group and members, `groupedSubscriptions().first().countOf(id)`.
5. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ReadModelsTest*' --tests '*FeedTest*' --tests '*GroupsTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
grep -q 'fun sourceName' core/src/commonMain/kotlin/library/ReadModels.kt
test -z "$(grep -nE 'extensions\.firstOrNull \{ it\.id ==|installed\.firstOrNull \{ it\.id ==' ui/src/commonMain/kotlin/GroupsScreen.kt ui/src/commonMain/kotlin/SubscriptionsScreen.kt ui/src/commonMain/kotlin/FeedScreen.kt ui/src/commonMain/kotlin/FailedSubscriptionsScreen.kt ui/src/commonMain/kotlin/ChannelScreen.kt)"
! grep -n 'members.filter { it.groupId == g.id }' ui/src/commonMain/kotlin/GroupsScreen.kt
```

## Risks
- `by lazy` in a data class is fine for equality (only constructor fields count) but must not be serialised; nothing serialises this class.
- `FailedSubscriptionsTest` and desktop shots read these labels; the text is unchanged, so they should stay green.
- The groups list count change is visible in desktop `UiShots`; screenshots are not compared byte for byte, so no test change is expected.
