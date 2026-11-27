---
id: 001.4
title: HelpButton gains an optional Learn more action
wave: 001
depends_on: []
---

## Goal
Issue #255 (grill Q8, ADR 0094). The `HelpButton` ? keeps its overview (rich tooltip, or bottom sheet on a compact touch window) and can take an optional "Learn more" action that opens a dedicated page. Other ? buttons stay unchanged until they pass the action.

## Scope
In: `HelpButton` in `Help.kt`, one string in all three locales, tests.
Not in: wiring any caller (004.2 wires the tunnel's), the tunnel info page (001.6).

## Files
- `sharedUI/src/commonMain/kotlin/Help.kt`
- `sharedUI/src/commonMain/composeResources/values/strings.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings.xml`
- `sharedUI/src/jvmTest/kotlin/HelpButtonTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`. Strings: no escaped apostrophes (`StringResourcesTest.noEscapedApostrophes`); use ’ or rephrase.

1. Strings, after `help_for` in each `strings.xml`:
   - values: `<string name="help_learn_more">Learn more</string>`
   - values-pt: `Saiba mais`
   - values-zh: `了解更多`
   - Commit.

2. `Help.kt`: change the signature to `internal fun HelpButton(title: String, text: String, modifier: Modifier = Modifier, learnMore: (() -> Unit)? = null)`. Update the KDoc: "[learnMore], when given, adds a Learn more action that opens the dedicated page."
   - Tooltip branch: pass `action = learnMore?.let { go -> { TextButton({ scope.launch { tip.dismiss() }; go() }, Modifier.testTag("help-learn-more")) { Text(stringResource(Res.string.help_learn_more)) } } }` to `RichTooltip` (Material 3's rich tooltip action slot), keeping title, caret and text.
   - Sheet branch: after the body `Text`, when `learnMore != null`, add `TextButton({ sheet = false; learnMore() }, Modifier.align(Alignment.End).testTag("help-learn-more")) { Text(stringResource(Res.string.help_learn_more)) }` inside the sheet's `Column`.
   - Import `androidx.compose.material3.TextButton` and `androidx.compose.ui.Alignment`.
   - Commit.

3. `HelpButtonTest.kt`: add tests that host a bare button.
   - Setup: `setContent { TestHost(testLibrary(), shell = testShell(expanded = desktop), desktop = desktop) { HelpButton("Title", "Body", learnMore = { opened++ }) } }`. Click the node with content description `help_for` of "Title".
   - Desktop: after the tooltip shows (`help-text`), click `help-learn-more`; `opened == 1` and `help-text` disappears (waitUntil).
   - Compact (`desktop = false`): same for the sheet.
   - Without `learnMore`, no node tagged `help-learn-more` exists after opening.
   - Keep the existing tests unchanged.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*HelpButtonTest*' --tests '*StringResourcesTest*'
```

## Risks
- `RichTooltip`'s `action` parameter is positional after `title` in some M3 versions; pass it by name.
- A persistent tooltip may need a click outside to close on some versions; the explicit `tip.dismiss()` covers it.
