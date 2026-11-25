---
id: 001.3
title: Fix the verify-tyba series journey for the library dialog
wave: 001
depends_on: []
---

## Goal
Issue #174. `.claude/skills/verify-tyba/journeys/series.journey` fails at line 17 (`click Follow`): since #145 the series page has no Follow button. It has the library button (`LibraryButton` in `ui/src/commonMain/kotlin/TrackingDialog.kt:116`), "Add to library", which opens the library dialog; Save then asks to follow ("Follow Fixture Show", `SubscribeDialog.kt`), and the button reads the state. Rewrite the journey from that step on, as `tracking-desktop.journey` and `media-links.journey` do. Delete the string that is no longer used. The commit ends with `Closes #174`.

## Scope
In scope: the journey file, and the unused `series_follow` string in every locale.

Not in scope:
- Any Kotlin change, and `series_follow_title` (still used by `SubscribeDialog.kt:69`) and `series_following` (used by `TrackingDialog.kt:128`).
- Do not touch `strings_data.xml` (sibling 001.1) or `gradle/*` and `core/*` (siblings).

## Files
- `.claude/skills/verify-tyba/journeys/series.journey`
- `ui/src/commonMain/composeResources/values/strings_series.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_series.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_series.xml`

## Steps
1. Confirm the string is unused: `grep -rn 'Res.string.series_follow\b' ui androidApp desktopApp --include=*.kt` gives nothing (`series_follow_title` and `series_following` are other names).
2. Replace the journey with:
   ```
   # ADR 0066 and 0070 (#145): the Browse "Latest episodes" section lists the series card and season 2 episodes; the card opens the series page;
   # add it to the library and follow it from the library dialog, then find it in Subscriptions.
   size desktop
   seed showcase
   click Browse
   click Fake Channel
   click Latest episodes
   expect-card Fixture Show
   expect-card Fixture Show · S2 E3
   shot latest-episodes
   card Fixture Show
   expect Fixture Show
   expect Season 2
   shot series-page
   click Season 2
   expect-card S2 E3
   shot season-2
   expect Add to library
   click Add to library
   expect Score
   shot library-dialog
   click Save
   expect Follow Fixture Show
   shot follow-dialog
   click Subscribe
   expect Plan to watch · 0/7 · Following
   shot following
   click Feed
   subscriptions
   expect Fixture Show
   shot subscriptions
   ```
3. Remove `<string name="series_follow">...</string>` from the three `strings_series.xml` files. Keep `series_following` and `series_follow_title`.
4. Run the journey: `.claude/skills/verify-tyba/scripts/journey.sh .claude/skills/verify-tyba/journeys/series.journey series-174`. It takes the Gradle lock itself, so never wrap it in `flock`. Read `build/verify/series-174/transcript.txt`. On a failure, read `FAILED-line-<n>.tree.txt` and fix the step's text from the tree, keeping the same user path. Look at the `following` and `subscriptions` PNGs yourself.
5. Commit with `Closes #174`.

## Acceptance
```sh
.claude/skills/verify-tyba/scripts/journey.sh .claude/skills/verify-tyba/journeys/series.journey series-174
! grep -n '^click Follow$' .claude/skills/verify-tyba/journeys/series.journey
grep -q '^click Add to library$' .claude/skills/verify-tyba/journeys/series.journey
! grep -n 'name="series_follow"' ui/src/commonMain/composeResources/values/strings_series.xml ui/src/commonMain/composeResources/values-pt/strings_series.xml ui/src/commonMain/composeResources/values-zh/strings_series.xml
grep -q 'name="series_follow_title"' ui/src/commonMain/composeResources/values/strings_series.xml
grep -q 'name="series_following"' ui/src/commonMain/composeResources/values/strings_series.xml
```

## Risks
- After `click Season 2` the library button might be scrolled away. If `expect Add to library` fails there, move the four library steps before `click Season 2`, keeping the same shots.
- The count "0/7" is the fixture's episode count, as `tracking-desktop.journey` shows. If the fixture changed, take the text from the tree, not a guess.
- The first journey run in a fresh worktree compiles for 1-2 minutes.
