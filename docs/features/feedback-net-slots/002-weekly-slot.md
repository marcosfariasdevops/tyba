---
id: 002.1
title: Learn a channel's weekly posting slot and check right after it
wave: 002
depends_on: [001.3]
---

## Goal
Issue #210 (grill Q4, Q8). A channel that posts on the same weekday at the same time is checked only in a window after that slot, not by its typical gap. Settings > Updates shows the slot in the channel's line, for example "Tuesdays ~18:00". It sits in wave 002 because it edits `UpdatesSettingsTest.kt`, which 001.3 changed.

## Scope
In: slot detection and the slot schedule (`SmartUpdates.kt`); `ChannelSignals` and `ChannelUpdate` carry the slot; `planRound` and `channelUpdates` use it; the channel line in `UpdatesSettings.kt`; strings in all three locales; tests; GLOSSARY and PRD lines.
Not in: the gap-based cadence (`uploadCadence` and `nextCheckAt(lastCheck, cadence)` stay for channels without a slot); `UploadFrequency.kt`; the background check interval; opening a channel page by hand (it already refreshes at once; don't change it).

## Files
- `core/src/commonMain/kotlin/library/SmartUpdates.kt`
- `core/src/commonMain/kotlin/library/UpdateStats.kt`
- `core/src/commonTest/kotlin/library/WeeklySlotTest.kt` (new)
- `ui/src/commonMain/kotlin/UpdatesSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_updates.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_updates.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_updates.xml`
- `ui/src/jvmTest/kotlin/UpdatesSettingsTest.kt`
- `GLOSSARY.md`, `docs/PRD.md` (Updates bullet)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME` if there is no `local.properties`). Comments: only `// why:`; KDoc on public or internal API (`:core` is `explicitApi()`). `java.time` is fine in `commonMain` (JVM and Android API 26+).

1. Detection in `SmartUpdates.kt`:
   - `public data class WeeklySlot(val day: java.time.DayOfWeek, val minuteOfDay: Int)`.
   - Constants: `SLOT_SAMPLE = 6`, `SLOT_MIN_MATCHES = 4`, `SLOT_TOLERANCE_MINUTES = 120`.
   - `public fun weeklySlot(publishedAt: Collection<Long>, zone: ZoneId = ZoneId.systemDefault()): WeeklySlot?`:
     - Take the newest 6 distinct times, in local time in `zone`. Fewer than 4 → null.
     - For each upload as an anchor, its members are the uploads on the same weekday with `|minuteOfDay - anchor| <= 120`.
     - Take the anchor with the most members (a tie goes to the newer anchor). With at least 4 members, return the weekday and the median minute of the members; else null.
2. Schedule:
   - Constants: `SLOT_FIRST_CHECK_MILLIS = 30 min`, `SLOT_STEP_MILLIS = 1 h`, `SLOT_WINDOW_MILLIS = 6 h`.
   - `public fun nextSlotCheckAt(lastCheck: Long?, lastUpload: Long?, slot: WeeklySlot, zone: ZoneId = ZoneId.systemDefault()): Long`:
     - `lastCheck == null` → 0.
     - Let `S` be the latest slot occurrence at or before `lastCheck` (`ZonedDateTime`: step back with `minusWeeks(1)`, so DST is right).
     - The window of `S` has checks at `S + 30 min + k h` for `k = 0..5` (all ≤ S + 6 h). The window is done once `lastUpload >= S - 2 h` (this week's upload landed).
     - If the window is not done and a window check is later than `lastCheck`, the answer is the first such check.
     - Otherwise it is the first check of the next window, `S.plusWeeks(1) + 30 min`, or the weekly safety check if that comes first.
     - The safety check is `S + 3 d 12 h` (the midpoint between two windows), taken when it is after `lastCheck` and that occurrence's safety check hasn't happened yet. `// why: one check outside the windows each week catches an off-slot upload or a moved slot, and needs no stored state`.
   - `public fun nextCheckAt(lastCheck: Long?, cadence: UploadCadence?, slot: WeeklySlot?, zone: ZoneId = ZoneId.systemDefault()): Long` = `if (slot != null) nextSlotCheckAt(lastCheck, cadence?.lastUploadMillis, slot, zone) else nextCheckAt(lastCheck, cadence)`. KDoc.
   - `ChannelSignals` gains `val slot: WeeklySlot? = null` (last, defaulted, so `SmartUpdatesTest` compiles as is).
   - `channelSignals()` fills it with `uploads[k]?.let { weeklySlot(it) }`.
   - `planRound` gains `zone: ZoneId = ZoneId.systemDefault()` (last) and calls the new `nextCheckAt` with `signalOf(sub).slot`. Source-limit retries and `lastError` keep their precedence.
   - `UpdateStats.kt`: `ChannelUpdate` gains `val slot: WeeklySlot? = null`, and `channelUpdates` passes `s.slot` and uses the new `nextCheckAt`. Commit.
3. `WeeklySlotTest.kt` (fixed zones, for example `ZoneId.of("America/Sao_Paulo")` and `UTC`; build instants with `ZonedDateTime.of(...)`):
   - 6 Tuesdays at 18:00 ±40 min → `WeeklySlot(TUESDAY, ~1080)`.
   - 4 of 6 on Tuesday → slot; 3 of 6 → null.
   - Same weekday but 4 h apart → null.
   - The same instants read in a different zone change the weekday or minute.
   - Schedule:
     - Last check before the window → `S + 30 min`.
     - Inside the window with no upload → the next hourly step.
     - The upload landed at `S + 10 min` with the last check at `S + 30 min` → the next window, or the safety check if earlier.
     - The safety check comes at `S + 3 d 12 h` after a window.
     - Never checked → 0.
     - A DST change week keeps 18:00 local.
   - `planRound` leaves a slot channel out between windows and takes it inside one. Commit.
4. UI `UpdatesSettings.kt`:
   - In `channelCadenceLine`, a slot comes first: `stringResource(Res.string.updates_channel_slot, tier, slotDay(slot.day), slotTime(slot.minuteOfDay), next)`.
   - `slotDay` maps each `DayOfWeek` to `Res.string.updates_slot_monday`..`updates_slot_sunday`.
   - `slotTime` = `DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(LocalTime.of(m / 60, m % 60))`, the same style as `clockTime`.
   - Without a slot the line stays as today.
5. Strings (every locale the app ships: `values`, `values-pt`, `values-zh`, file `strings_updates.xml`):

   | key | en | pt | zh |
   |---|---|---|---|
   | `updates_channel_slot` | `%1$s · posts %2$s ~%3$s, next check %4$s` | `%1$s · posta %2$s por volta das %3$s, próxima verificação %4$s` | `%1$s · %2$s %3$s 左右发布，下次检查%4$s` |
   | `updates_slot_monday` | Mondays | às segundas | 每周一 |
   | `updates_slot_tuesday` | Tuesdays | às terças | 每周二 |
   | `updates_slot_wednesday` | Wednesdays | às quartas | 每周三 |
   | `updates_slot_thursday` | Thursdays | às quintas | 每周四 |
   | `updates_slot_friday` | Fridays | às sextas | 每周五 |
   | `updates_slot_saturday` | Saturdays | aos sábados | 每周六 |
   | `updates_slot_sunday` | Sundays | aos domingos | 每周日 |

   Commit.
6. UI test in `UpdatesSettingsTest.kt`: `aChannelWithAWeeklySlotShowsItInItsLine`. `setContent { TestHost(testLibrary()) { Text(channelCadenceLine(ChannelUpdate(Subscription("yt", "a", "A"), UNWATCHED, UploadCadence(7 * DAY, NOW - DAY), NOW + 3_600_000, slot = WeeklySlot(DayOfWeek.TUESDAY, 18 * 60)), NOW)) } }`, then assert a node with text containing `str(Res.string.updates_slot_tuesday)`. Also assert that a `ChannelUpdate` without a slot still shows the cadence text. Reuse the fixed `NOW` from 001.3 if it is there. Commit.
7. Docs: add a GLOSSARY entry "Weekly slot" (4 of the last 6 uploads, the window, the safety check), and one clause in the PRD Updates bullet about checking right after a channel's weekly slot. The last commit message ends with `Closes #210`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*WeeklySlotTest*' --tests '*SmartUpdatesTest*' --tests '*UpdateStatsTest*' --tests '*RefreshTest*' --tests '*HeavyLoadTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*UpdatesSettingsTest*' --tests '*StringResourcesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin :desktopApp:compileKotlin
```

## Risks
- Hourly checks need refresh rounds that often. With a long Settings > Notifications interval, the round cadence limits how soon a window check happens; that is unchanged behaviour.
- The slot uses the device's zone, so a slot learned in one zone moves when the device travels. That is acceptable, since it is recomputed every round.
- `planRound`'s new `zone` param must stay last and defaulted, so existing callers and tests compile unchanged.
