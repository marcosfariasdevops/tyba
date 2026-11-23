---
id: 001.5
title: Library scope holder for the Feed and Subscriptions, and the on-screen avatar rule
wave: 001
depends_on: []
---

## Goal
`FeedScreen.kt:131-134` and `SubscriptionsScreen.kt:122-127` repeat the same block: a saveable `FeedFilter` selection, `library.scopeChoices()` collected, `selection.within(choices)`, and a write-back during composition (`if (filter.selection != selection) selection = filter.selection`) that applies the Library scope rule "a pick the app no longer offers drops out" (GLOSSARY, `LibraryScope.kt:47-61`). One scope holder returns the reconciled scope and its setter, with the drop applied outside composition. The Subscriptions avatar-on-screen debounce flattens `SubscriptionRow.Single/Linked` inline (`SubscriptionsScreen.kt:147-160`); that flattening becomes a pure function with a test.

## Scope
In scope:
- New `ui/src/commonMain/kotlin/LibraryScopeState.kt`: `LibraryScopeState` (plain snapshot-state holder, one Saver) and `rememberLibraryScope(library)`.
- `FeedScreen.kt`, `SubscriptionsScreen.kt`: use it; `FeedFilterSaver` (`FeedScreen.kt:125`) goes if nothing else uses it (grep shows only these two screens).
- `core/.../library/Creators.kt`: `subscriptionsOnScreen(rows, keys)` beside `SubscriptionRow`; `SubscriptionsScreen` calls it.
- Behaviour unchanged: same selection semantics, the saved instance state format of the selection stays `FeedFilter.saved()` (`LibraryScope.kt:63-75`).

Not in scope: `core/.../library/LibraryScope.kt` and `LibraryScopeTest.kt` (the rule itself stays and is reused as is), `Avatars.kt` (`fetchAvatarsOnScreen` keeps its signature), `GroupsScreen.kt` (001.2), `SourceCache.kt`/`Subscriptions.kt` (001.1), `ui/src/jvmTest/kotlin/TestHost.kt`, `GroupRulesUiTest.kt` (it opens `SubscriptionsScreen`; it must pass unchanged).

## Files
- `ui/src/commonMain/kotlin/LibraryScopeState.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `core/src/commonMain/kotlin/library/Creators.kt`
- `core/src/commonTest/kotlin/library/CreatorsTest.kt`
- `ui/src/jvmTest/kotlin/LibraryScopeStateTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `LibraryScopeState.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`):
   ```kotlin
   /**
    * A Library scope (GLOSSARY) as screen state: the user's picks, reconciled with what the app offers now. [scope] never shows a pick the
    * [choices] no longer offer; [offer] drops such picks for good, outside composition, so they do not come back with the choice.
    */
   @Stable
   internal class LibraryScopeState(selection: FeedFilter = FeedFilter()) {
       /** What the scope bar offers; null until loaded (every pick is kept until then, so a restored one survives the first frame). */
       val choices: ScopeChoices?
       /** The selection within [choices], with its chips and toggles. */
       val scope: LibraryScope
       /** Replaces the selection; picks the choices do not offer drop out. */
       fun set(selection: FeedFilter)
       /** New choices: picks they no longer offer drop out of the stored selection. */
       fun offer(choices: ScopeChoices)

       companion object {
           /** Saves the selection as [FeedFilter.saved] does; the choices are loaded again. */
           val Saver: Saver<LibraryScopeState, Any>
       }
   }

   /** A [LibraryScopeState] that survives recreation and follows [Library.scopeChoices]. */
   @Composable
   internal fun rememberLibraryScope(library: Library): LibraryScopeState
   ```
   Rules: `picked` and `choices` are private `mutableStateOf`; `scope = picked.within(choices)`; `set(s)` stores `s.within(choices).selection`; `offer(c)` sets `choices = c` and `picked = picked.within(c).selection`. `rememberLibraryScope`: `rememberSaveable(saver = LibraryScopeState.Saver) { LibraryScopeState() }` plus `LaunchedEffect(library) { library.scopeChoices().collect(state::offer) }`. The Saver stores `selection.saved()` and restores with `feedFilterOf`.
3. `FeedScreen.kt` (`:129-140`, `:171`, `:209`, `:251`): `val scopeState = rememberLibraryScope(library); val filter = scopeState.scope` replaces `:131-134`; every `selection = X` becomes `scopeState.set(X)` (`:209` twice, `:251` with `FeedFilter()`); `filter.selection` reads stay. Delete `FeedFilterSaver` (`:125`) and the imports that become unused (`scopeChoices`, `within`, `listSaver`, `saved`, `feedFilterOf` if unused).
4. `SubscriptionsScreen.kt` (`:122-127`, `:173-174`): same replacement; `categoryMode = scopeState.choices?.categoryMode ?: CategoryMode.OFF`; `selection.groupId`/`selection.categories` at `:173-174` read `filter.selection`; setters call `scopeState.set(...)`. The avatar effect (`:147-160`) becomes `library.fetchAvatarsOnScreen(subscriptionsOnScreen(latestRows, keys.toSet()))` (keep its `// why:` and the 300 ms debounce).
5. `Creators.kt`, after `subscriptionRows` (`:195-206`):
   ```kotlin
   /** The subscriptions behind the [rows] whose key is in [onScreen]: a single row's subscription, a creator row's members, in row order. */
   public fun subscriptionsOnScreen(rows: List<SubscriptionRow>, onScreen: Set<Any?>): List<Subscription>
   ```
   (`onScreen` holds the grid's visible item keys, which are `Any`; non-row keys such as `"suggested"` match nothing.)
6. Tests.
   - New `ui/src/jvmTest/kotlin/LibraryScopeStateTest.kt`, plain `@Test` (no compose rule): `picksSurviveUntilTheChoicesLoad` (state from a saved selection with group 1 and categories: `scope.selection` keeps them while `choices` is null); `aGroupNoLongerOfferedDropsForGood` (`offer(ScopeChoices(listOf(music)))` drops group 1; `offer` again with group 1 back: still dropped); `categoryModeOffDropsCategories`; `setDropsWhatIsNotOffered` (`set(FeedFilter(groupId = 9))` with choices lacking 9 gives null); `setKeepsWhatIsOffered`; `saverRoundTrip` (`with(LibraryScopeState.Saver) { SaverScope { true }.save(s) }` then `restore`: same selection, choices null).
   - `CreatorsTest.kt`: `subscriptionsOnScreenFlattensRows`: rows [Single(a), Linked(creator of b, c), Single(d)], keys {a's key, creator's key, "suggested"}: result [a, b, c] (members in the creator's order); empty keys -> empty.
   - `FeedChipsTest`, `FeedFrequencyFilterTest`, `FeedPagingTest`, `FeedScrollTest`, `SubscriptionsNavTest`, `LinkedCreatorMatchingTest`, `GroupRulesUiTest`, `LibraryScopeTest` must pass unchanged.
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*CreatorsTest*' --tests '*LibraryScopeTest*' --tests '*AvatarsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*LibraryScopeStateTest*' --tests '*Feed*' --tests '*Subscriptions*' --tests '*LinkedCreatorMatchingTest*' --tests '*GroupRulesUiTest*' --tests '*LayoutSectionsTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f ui/src/commonMain/kotlin/LibraryScopeState.kt
! grep -nE 'scopeChoices\(\)|\.within\(|filter\.selection != selection' ui/src/commonMain/kotlin/FeedScreen.kt ui/src/commonMain/kotlin/SubscriptionsScreen.kt
! grep -rn 'FeedFilterSaver' ui/src
! grep -n 'is SubscriptionRow.Single -> listOf' ui/src/commonMain/kotlin/SubscriptionsScreen.kt
grep -q 'subscriptionsOnScreen(' ui/src/commonMain/kotlin/SubscriptionsScreen.kt
```

## Risks
- Writing snapshot state from `offer` in a `LaunchedEffect` replaces the composition-time write; until the first `offer` the reconciled `scope` already hides nothing (choices null), exactly as today's first frame.
- The holder is a class with snapshot state; the unit test writes it from the test thread on the global snapshot, which is fine without a composition.
- Siblings: 001.1 owns `core/.../library/SourceCache.kt`, `Channel*.kt`, `ExploreSession.kt`, `Subscriptions.kt`, `SubscriptionsTest.kt`; 001.2 owns `GroupsScreen.kt`; 001.4 owns `AdaptiveLayout.kt`, `LibraryScreen.kt`, `SettingsScreen.kt`, `BookmarkPages.kt`; 001.7 owns `Library.kt`, `TestLibrary.kt`. Do not edit them.
