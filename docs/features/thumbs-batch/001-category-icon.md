---
id: 001.1
title: Category icon before the category in the video page's channel line
wave: 001
depends_on: []
---

## Goal
Issue #212 (grill Q1). On the video page, show `categoryIcon(category)` before the category label in the channel's supporting line, on that same line: "1.2M views · 2 days ago · [icon] Gaming". Icon plus text, like `CategoryChip`.

## Scope
In: `Details` in `ui/src/commonMain/kotlin/player/PlayerScreen.kt` (the `facts` line under the channel name) and a new UI test.
Not in: `PlayerStats.kt` (it already shows the icon), Subscriptions, any core change, strings (the label comes from `categoryLabelOrSourceName`).

## Files
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/jvmTest/kotlin/PlayerDetailsFactsTest.kt` (new)

## Steps
Context: in `Details`, `facts` is `listOfNotNull(views, relative date, d?.category?.let { categoryLabelOrSourceName(it) }).joinToString(" · ")`. It is used as `supportingContent` of the channel `ListItem` when `name != null`, and as a plain `Text` otherwise. `categoryIcon(category: String): ImageVector` is in `ui/src/commonMain/kotlin/Categories.kt` (internal, same module). `CategoryChip` there shows the look to match (icon at 18.dp). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. In `PlayerScreen.kt`, add:
   ```kotlin
   /** Views, date and category under the channel's name (ADR 0058); the category has its icon before it. Nothing when all three are missing. */
   @Composable
   internal fun DetailsFacts(views: Long?, publishedAtMillis: Long?, category: String?, style: TextStyle, color: Color, modifier: Modifier = Modifier)
   ```
   - Build `lead = listOfNotNull(views?.let { stringResource(Res.string.player_views, compactCount(it)) }, publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ")`.
   - If `lead` is empty and `category` is null, emit nothing.
   - Otherwise draw `Row(modifier, verticalAlignment = Alignment.CenterVertically)` holding:
     - `Text(lead + if (category != null && lead.isNotEmpty()) " · " else "", style, color, maxLines = 1, overflow = Ellipsis)` when there is text to show;
     - when `category != null`: `Icon(categoryIcon(category), null, Modifier.padding(end = 4.dp).size(16.dp).testTag("details-category-icon"), tint = color)`, then `Text(categoryLabelOrSourceName(category), style = style, color = color, maxLines = 1, overflow = Ellipsis)`.
   - The icon is decorative: the label next to it is the text a screen reader reads.
2. In `Details`, replace the `facts` string with a boolean `hasFacts = d?.views != null || d?.item?.publishedAtMillis != null || d?.category != null`.
   - `supportingContent = if (!hasFacts) null else ({ DetailsFacts(d?.views, d?.item?.publishedAtMillis, d?.category, LocalTextStyle.current, LocalContentColor.current) })`.
   - The `else if` branch becomes `DetailsFacts(..., MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(vertical = Spacing.sm))`.
   - Remove imports that are now unused.
3. Test `PlayerDetailsFactsTest` (package `io.gitlab.marcosfariasdev.tyba.ui`, `runComposeUiTest`, see `PlayerStatsTest.kt` for the pattern):
   - `showsIconBeforeCategory`: `DetailsFacts(1200, null, "Gaming", ...)`, then `onNodeWithTag("details-category-icon", useUnmergedTree = true).assertExists()` and `onNodeWithText("Gaming", substring = true).assertExists()`.
   - `noIconWithoutCategory`: `DetailsFacts(1200, null, null, ...)`, then the tag does not exist.
4. End the commit message with `Closes #212`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*PlayerDetailsFactsTest*' --tests '*PlayerStatsTest*' --tests '*PlayerPanesTest*'
```

## Risks
- The `ListItem` supporting slot already sets the text style and color, so read `LocalTextStyle`/`LocalContentColor` there rather than hardcoding them, or the line changes look.
- If `categoryLabelOrSourceName` is not `@Composable`, call it the same way `Details` does today.
