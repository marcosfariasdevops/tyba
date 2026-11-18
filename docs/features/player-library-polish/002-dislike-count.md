---
id: 002.3
title: Return YouTube Dislike count next to the player's Dislike button
wave: 002
depends_on: [001.3, 001.4]
---

## Goal
Grill Q7, player side. When the Return YouTube Dislike integration is on (001.4: `IntegrationSwitch.RYD`, `Library.dislikeVotes(item)`), the player shows the item's dislike count next to the Dislike button that 001.3 added. Only for YouTube items (`dislikeVotes` already returns null for anything `youtubeVideoId` does not recognise), read-only, no voting.

## Scope
In: `PlayerActions.kt` (fetch once per item, show the count on the Dislike action in both the full and compact action rows), one string.
Not in: like counts, counts in lists or the item menu (never: RYD gets the full video id, ADR 0008, so it is only called for the item open in the player), caching across items, settings (001.4 did them).

## Files
- `ui/src/commonMain/kotlin/player/PlayerActions.kt`
- `ui/src/commonMain/composeResources/values/strings_integrations.xml`

## Steps
Prerequisites on `dev`: 001.3 (Dislike action exists in `PlayerActions`) and 001.4 (`dislikeVotes`, `IntegrationSwitch.RYD`). Context: read `ui/src/commonMain/kotlin/player/PlayerActions.kt` (the private `Action` class, the `actions` list, the compact `IconButton` row and the full `FilledTonalButton` row), `core/src/commonMain/kotlin/integrations/Integrations.kt` (`integrationSwitch`, `dislikeVotes`, `Votes`), `ui/src/commonMain/kotlin/ChannelScreen.kt` (`internal fun compactCount(n: Long): String`, reuse it: `import io.gitlab.marcosfariasdev.tyba.ui.compactCount`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `strings_integrations.xml`: add `ryd_dislikes` "%1$s dislikes" (the accessible label of the count).
2. `PlayerActions.kt`:
   - `private class Action(..., val count: String? = null, val countLabel: String? = null, ...)`; keep the other fields and their order so the existing constructions still compile (put the new fields before `onClick` with defaults, and pass `onClick` as the trailing lambda as today).
   - Fetch once per item and whenever the switch flips:
     ```kotlin
     val ryd by remember(library) { library.integrationSwitch(IntegrationSwitch.RYD) }.collectAsState(false)
     val votes by produceState<Votes?>(null, n.item, ryd) { value = if (ryd) library.dislikeVotes(n.item) else null }
     ```
   - The Dislike action gets `count = votes?.dislikes?.let(::compactCount)` and `countLabel = votes?.dislikes?.let { stringResource(Res.string.ryd_dislikes, compactCount(it)) }` (compute the label in composition, outside `buildList` if needed).
   - Full row (`FilledTonalButton`): after the label `Text`, when `count != null`, add `Spacer(Modifier.width(ButtonDefaults.IconSpacing))` and `Text(count, Modifier.semantics { contentDescription = countLabel })`.
   - Compact row (`IconButton`s, used in fullscreen): when `count != null`, follow that action's `IconButton` with `Text(count, style = MaterialTheme.typography.labelMedium, modifier = Modifier.semantics { contentDescription = countLabel })`, in the same `Row`.
   - Nothing changes when the switch is off, the item is not on YouTube, or the lookup fails (`votes` stays null).
3. Manual check (optional, needs network): turn on Return YouTube Dislike in Settings > Third-party integrations, open a YouTube video; the Dislike button shows e.g. "Dislike 12K". Do not add a screenshot that hits the network.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*IntegrationsTest*'
grep -q 'dislikeVotes' ui/src/commonMain/kotlin/player/PlayerActions.kt
grep -q 'IntegrationSwitch.RYD' ui/src/commonMain/kotlin/player/PlayerActions.kt
grep -q 'compactCount' ui/src/commonMain/kotlin/player/PlayerActions.kt
grep -q 'name="ryd_dislikes"' ui/src/commonMain/composeResources/values/strings_integrations.xml
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/PlayerActions.kt
```

## Risks
- `PlayerScreen.kt` and `SidePanel.kt` belong to 002.2 in this wave, `Media.kt` to 002.1: touch only `PlayerActions.kt` and the one string file.
- `produceState` keyed on `n.item` restarts the lookup per item; it must not be keyed on the whole `NowPlaying` (that changes on every load step and would refetch).
- The UiShots seed leaves RYD off and has no network, so no existing screenshot changes.
