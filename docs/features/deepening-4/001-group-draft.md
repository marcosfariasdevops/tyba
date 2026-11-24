---
id: 001.2
title: GroupDraft state holder for the group editor
wave: 001
depends_on: []
---

## Goal
`GroupEditorScreen` (`ui/src/commonMain/kotlin/GroupsScreen.kt:434-634`) holds 13 `rememberSaveable`/`remember` fields (`:460-472`), the 8-way dirty comparison (`:474-475`), the membership rules `siblings`/`isMember`/`toggle`/`leftOut`/`listed` (`:480-512`: rule matches, groups left out per ADR 0042, added, banned, media link siblings per ADR 0027 (superseded by ADR 0071), source filter), and the save (create vs update, `IllegalArgumentException` to error text, `:522-532`). `GroupsScreen` learns `dirty` through `onDirty` + `LaunchedEffect` + `DisposableEffect` (`:140-150`, `:476-477`). Move all of it into a plain `GroupDraft` state holder (snapshot state, one `Saver`, no other Compose in its interface), unit-tested without a compose rule; the editor renders the draft and `GroupsScreen` reads `draft.isDirty`.

## Scope
In scope:
- New `ui/src/commonMain/kotlin/GroupDraft.kt`: `GroupDraft`, `ChannelFilter` (moved), the Saver.
- `GroupsScreen.kt`: `GroupsScreen` owns the draft of the open editor; `GroupEditorScreen` renders a draft. The seven `*Saver` vals (`:421-427`) and the `ChannelFilter` enum (`:429-432`) leave this file (the enum's `label` becomes an extension here, like `ChannelFilter.icon` at `:636-640`).
- Behaviour is unchanged (grill decision 3): same fields, same dirty rule, same membership rules, same save calls, same error text, same test tags.

Not in scope:
- `core/` (`Groups.kt`, `ReadModels.kt`, `Creators.kt`): read only. `Creators.kt` belongs to sibling 001.5.
- `SubscriptionsScreen.kt`, `SubscribeDialog.kt`, the Groups dialog (`ChannelPicker.kt`): not edited.
- `GroupRulesUiTest.kt` and `GroupsPanesTest.kt` are not edited: they must pass unchanged, so `GroupEditorScreen(library, groupId, onDone = {})` (test calls at `GroupRulesUiTest.kt:75,101,168`) keeps compiling and working.

## Files
- `ui/src/commonMain/kotlin/GroupDraft.kt`
- `ui/src/commonMain/kotlin/GroupsScreen.kt`
- `ui/src/jvmTest/kotlin/GroupDraftTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. Create `GroupDraft.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`):
   ```kotlin
   /** Which kinds of channel the editor's list shows, combined; channels in none of them (the ones to add from) always show. */
   internal enum class ChannelFilter { MATCHED, ADDED, BANNED }

   /**
    * The group editor's draft of the user group [groupId] (null: a new one): the fields being edited, the group as it was opened, and the
    * rules the channel list and the save follow (ADR 0033 ticks, ADR 0042 groups left out, ADR 0027 a creator's subscriptions go together).
    * Plain snapshot state, so the editor renders it and [GroupsScreen] asks [isDirty] before dropping it. Nothing reads [model] until [load].
    */
   @Stable
   internal class GroupDraft(val groupId: Long?) {
       /** False until the first [load]; the editor shows only its bar until then. */
       val loaded: Boolean
       var name: String          // setting it clears [error]
       var types: Set<ContentType>
       var sources: Set<String>
       var allChannels: Boolean
       var fields: Set<RuleField>
       var ruleText: String
       var regex: Boolean
       val added: Set<SubKey>    // changed only by toggle
       val banned: Set<SubKey>   // changed only by toggle and unban
       var excluded: Set<Long>
       var filters: Set<ChannelFilter>
       var query: String
       /** The last save's refusal, shown under the name; null when none. */
       val error: String?

       /**
        * Gives the latest read model, with each channel's item categories already in it. The first call takes the group as it is in [model]
        * as the draft's starting point (a new group starts empty, with fields {NAME}, filters {MATCHED, ADDED}); later calls only refresh the
        * channels and groups the rules read.
        */
       fun load(model: GroupedSubscriptions)

       /** The rule the fields make, null while it cannot match anything. */
       val rule: GroupRule?
       /** Something differs from the group as it was opened. */
       val isDirty: Boolean
       /** The user groups this group's rule can leave out (ADR 0042): not all-channels, not this group. */
       val others: List<Group>
       /** The channels the rule matches, with their linked ones, before groups left out. */
       val ruleMatched: Set<SubKey>
       /** Left-out match -> the names of the excluded groups holding it; empty without a rule. */
       val leftOutIn: Map<SubKey, List<String>>
       fun isMember(key: SubKey): Boolean
       /** The same as ticking in the Groups dialog (ADR 0033): a member leaves (a match is banned), else it joins (a non-match is added). */
       fun toggle(key: SubKey)
       /** Takes [key] and its linked subscriptions off the ban list. */
       fun unban(key: SubKey)
       fun leftOut(key: SubKey): Boolean
       fun isAdded(key: SubKey): Boolean     // key in added with siblings
       /** The members, in subscription order. */
       val members: List<Subscription>
       /** The subscriptions the list shows under [filters] (banned ones are never here). */
       val listed: List<Subscription>
       /** The banned subscriptions, when [ChannelFilter.BANNED] is on; else empty. */
       val bannedListed: List<Subscription>
       /** Creates or updates the group; false with [error] set when the library refuses it (IllegalArgumentException). */
       suspend fun save(library: Library): Boolean

       companion object {
           /** Saves the edited fields and the group as opened, so a recreated editor is as dirty as before. */
           val Saver: Saver<GroupDraft, Any>
       }
   }
   ```
   Port the rules exactly from `GroupsScreen.kt:449-515`; `model` is a private `mutableStateOf<GroupedSubscriptions?>`:
   - Start (first `load`): `start = model.groups.firstOrNull { it.id == groupId } ?: Group(name = "", position = model.groups.size)`; `startAdded` from `model.members` of `groupId`, `startBanned` from `model.bans`, `startExcluded = groupId?.let(model::excludesOf).orEmpty()` (`:454-457`); the editable fields take those values, `fields = start.ruleFields.ifEmpty { setOf(RuleField.NAME) }` (`:458`). Keep the opened values: name, types, sources, allChannels, `start.rule` (the `Group.rule` extension, null for an all-channels group), added, banned, excluded.
   - `rule = GroupRule(fields, ruleText, regex).takeIf { it.isActive }`; `isDirty` is the comparison at `:474-475` against the opened values.
   - `ruleMatched = rule?.let(model::matching).orEmpty()`, `leftOutIn` as at `:483-486`, `matched = ruleMatched - leftOutIn.keys`, `addedAll`/`bannedAll` with `model.links.siblings`, `inSources`, `isMember`, `toggle`, `leftOut`, `listed` (`:505-511`), `bannedListed` (`:512`), `members` (`:503`). Wrap `ruleMatched` and `leftOutIn` in `derivedStateOf` so a keystroke in the name field does not rerun the rule over every channel (today they are `remember`ed on their inputs).
   - `save`: exactly `:524-530`: `groupId == null` -> `library.createGroup(name, types, sources, allChannels, added, if (allChannels) null else rule, banned, excluded)`; else `library.updateGroup(base.copy(name = name, types = types, sources = sources, allChannels = allChannels).withRule(if (allChannels) null else rule), added, banned, excluded)` where `base` is the group in the latest model (`model.groups.first { it.id == groupId }`, falling back to the opened `start`). `catch (e: IllegalArgumentException) { error = e.errorText(); return false }`.
   - Saver: a `listSaver`/`Saver` of plain lists and strings only (enum names, `SubKey` as two strings, as `KeysSaver` does at `:423`): `groupId`, `loaded`, the opened values (with `start.rule` as fields/text/regex or null) and every editable field; `error` is not saved (it is `remember`, not saveable, today). A restored draft has `loaded == true` and keeps its opened values; its next `load` only refreshes the model.
3. `GroupsScreen.kt`:
   - `GroupsScreen`: drop `var dirty` (`:140`); keep `selected` (`:139`). Hold the open draft: `val draft = selected?.let { id -> key(id) { rememberSaveable(saver = GroupDraft.Saver) { GroupDraft(id.takeIf { it != NEW_GROUP }) } } }` (or an equivalent that makes a fresh draft per opened id and survives recreation). `discardingDraft` reads `draft?.isDirty == true`; `closeEditor` only sets `selected = null`; the discard dialog's confirm (`:167`) no longer touches `dirty`. The editor call (`:149`) becomes `GroupEditor(library, draft, onDone = ::closeEditor, onLeave = ::leaveEditor)`.
   - `GroupEditorScreen`: two entry points (a different name for the draft one, so `GroupEditorScreen(library, null, ...)` is never ambiguous):
     ```kotlin
     /** The editor of group [groupId] (a new one when null) with a draft of its own; [onDone] runs after saving, [onLeave] is the back arrow. */
     @Composable
     fun GroupEditorScreen(library: Library, groupId: Long?, onDone: () -> Unit, onLeave: (() -> Unit)? = onDone)
     /** The editor of [draft]; [GroupsScreen] keeps the draft so it can ask before dropping unsaved changes. */
     @Composable
     internal fun GroupEditor(library: Library, draft: GroupDraft, onDone: () -> Unit, onLeave: (() -> Unit)? = onDone)
     ```
     The first makes `rememberSaveable(saver = GroupDraft.Saver) { GroupDraft(groupId) }` and calls `GroupEditor`; the body of today's `GroupEditorScreen` moves into `GroupEditor`. The `onDirty` parameter, the `LaunchedEffect(dirty)` and the `DisposableEffect` go. The second collects `groupedSubscriptions()` and `channelCategories()` as today (`:440-442`), and calls `LaunchedEffect(model, categories) { draft.load(model.copy(channelCategories = categories)) }` once `model` is non-null; while `!draft.loaded` it shows the bar only (`:445-447`). Every read and write of a field goes through `draft` (`draft.name = it`, `draft.toggle(key)`, `draft.unban(sub.key)` at `:618`, the rule section's callbacks, filters, query). Keep `pickerRows` and its `remember` in the UI: `remember(draft.listed, draft.members, draft.query) { ... }` and `remember(draft.bannedListed, draft.query) { ... }`. `ChannelRow` arguments at `:605-608`: matched badge `key in draft.ruleMatched && (member || draft.leftOut(key))`, added badge `draft.isAdded(key) && member`, also-in `model.alsoIn(key, draft.groupId) - draft.leftOutIn[key].orEmpty().toSet()`, left-out names `if (member) emptyList() else draft.leftOutIn[key].orEmpty()`. The save button: `scope.launch { if (draft.save(library)) onDone() }`; the name field shows `draft.error`.
   - Remove the seven Savers (`:421-427`) and the enum (`:429-432`); add `private val ChannelFilter.label: StringResource get() = when (this) { MATCHED -> Res.string.groups_filter_matched; ADDED -> Res.string.groups_filter_added; BANNED -> Res.string.groups_filter_banned }` and use `f.label` where `stringResource(f.label)` is today. Drop imports that become unused (`listSaver`, `DisposableEffect`, ...).
4. Tests, new `ui/src/jvmTest/kotlin/GroupDraftTest.kt`, plain `@Test` with `runBlocking` (no compose rule). Build models with the ui test `testLibrary(db)` (`TestHost.kt`), `db.subscriptions().insertIgnore(...)`, `library.createGroup(...)` and `library.groupedSubscriptions().first()`; make a draft, `load(model)`, assert:
   - `aNewDraftIsCleanUntilEdited`: new draft: `isDirty` false, `fields == setOf(NAME)`, `filters == setOf(MATCHED, ADDED)`; `name = "x"` -> dirty; `name = ""` -> clean again.
   - `anOpenedGroupStartsFromItsRow`: group with rule, sources, types, members, bans, exclusion: every field equals the row; not dirty; changing each of name, types, sources, allChannels, rule text, added (via toggle), banned (via toggle), excluded makes it dirty.
   - `toggleBansAMatchAndAddsAPick`: rule "lofi" on NAME over "Lofi beats" and "Alpha": Lofi is a member; `toggle(lofi)` -> not a member, in `banned`; `toggle(lofi)` again -> member, not banned; `toggle(alpha)` -> member, in `added`.
   - `linkedSubscriptionsGoTogether`: link two subscriptions into one media link (as `MediaLinkMatchingTest` does; ADR 0071 later removed this pull); toggling one adds/bans for both (`isMember` of both flips).
   - `sourcesNarrowMembership`: `sources = setOf("a.ext")`: a matched channel on another source is not a member and not in `members`.
   - `groupsLeftOutHideTheirChannels`: ADR 0042: group B holds X; editing A with a rule matching X and `excluded = {B.id}`: `leftOut(X)` true, `isMember(X)` false, `leftOutIn[X] == listOf("B")`, X listed only while `MATCHED in filters`.
   - `listedFollowsTheFilters`: banned channels are never in `listed` and are in `bannedListed` only with `BANNED`; a channel neither matched nor added is always listed.
   - `saveCreatesOrUpdates`: new draft saved -> a group row with the fields; opened draft saved -> the row updated, members/bans/exclusions replaced; `save` returns true and `error` stays null.
   - `aRefusedSaveKeepsTheErrorUntilTheNameChanges`: a name the library refuses (an existing group's name, if `createGroup` rejects duplicates; else the blank name, whichever `Groups.kt` `cleanName` refuses with `IllegalArgumentException`): `save` false, `error` non-null; `name = "other"` clears it.
   - `saverRoundTrip`: edit a few fields, `val saved = with(GroupDraft.Saver) { SaverScope { true }.save(draft) }!!`, `GroupDraft.Saver.restore(saved)!!`: same fields, same `isDirty`, `loaded` true.
5. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*GroupDraftTest*' --tests '*GroupRulesUiTest*' --tests '*GroupsPanesTest*' --tests '*SettingsGroupsTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f ui/src/commonMain/kotlin/GroupDraft.kt
! grep -nE 'onDirty|DisposableEffect|rememberSaveable\(stateSaver' ui/src/commonMain/kotlin/GroupsScreen.kt
! grep -nE 'private val (TypesSaver|StringsSaver|KeysSaver|FieldsSaver|IdsSaver|FiltersSaver)' ui/src/commonMain/kotlin/GroupsScreen.kt
! grep -nE '^import androidx\.compose\.(ui|foundation|material)' ui/src/commonMain/kotlin/GroupDraft.kt
grep -q 'draft.isDirty' ui/src/commonMain/kotlin/GroupsScreen.kt
```

## Risks
- `derivedStateOf` read outside composition (in the unit test) works on the global snapshot; write fields from the test thread only, as the test does.
- The draft survives recreation through its Saver; a process restore with a group deleted meanwhile falls back to the opened row on save, and `updateGroup` ignores an id it no longer finds (as today).
- `GroupsScreen` now creates the draft before the model loads; the editor must not read rule results until `loaded` (the getters may assume a model).
- Siblings: 001.5 owns `Creators.kt`, `FeedScreen.kt`, `SubscriptionsScreen.kt`; 001.4 owns `AdaptiveLayout.kt`, `LibraryScreen.kt`, `SettingsScreen.kt`, `BookmarkPages.kt` and their pane tests; 001.3 owns the player UI and `core/.../player/*`; 001.1 owns `core/.../library/SourceCache.kt`, `Channel*.kt`, `ExploreSession.kt`, `Subscriptions.kt`; 001.7 owns `DevicesSettings.kt` and `TestLibrary.kt`. Do not edit them, and do not edit `ui/src/jvmTest/kotlin/TestHost.kt`.
