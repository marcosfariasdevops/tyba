# smart-updates

Plans for [#20](https://gitlab.com/marcosFariasDev/tyba/-/work_items/20) "[Performance] Smart updates implementation". Decisions: [grill](../smart-updates-color/grill.md), section "Decisions: smart updates (#19)". One branch (`feat/20-smart-updates`), waves run in order in the same worktree, so this index is kept by hand.

| id | title | wave | parallel group | depends_on | status |
|---|---|---|---|---|---|
| 001.1 | Watch tiers, upload cadence and the refresh round | 001 | 001.1 | - | done |
| 002.1 | Heavy load per source and its effects | 002 | 002.1 | 001.1 | done |
| 003.1 | Update prefs and per-source stats | 003 | 003.1 | 002.1 | done |
| 004.1 | Feed strip, source-limit text, Settings > Updates | 004 | 004.1 | 003.1 | done |

- **Wave 001**: 001.1.
- **Wave 002**: 002.1.
- **Wave 003**: 003.1.
- **Wave 004**: 004.1.

## Readings chosen for ambiguities

- Watch-tier score: each history entry of the channel adds `0.5^(age / 14 days)`; the tier comes from the newest view (30 days / 182 days). The score only orders channels inside a tier; ties keep `addedAtMillis` order, which keeps an import file's order (import stamps `now + index`).
- "Known uploads" are the channel's `feed_items` with a `publishedAtMillis`; the cadence gap is the median of consecutive gaps of the distinct publish times.
- Skip rule: due at `max(tier due, last upload + 2/3 gap)`, but never later than `last check + 30 days`. A never-checked channel is always due.
- A source limit (the `Pacer` would make the next call wait past the call timeout, or the server asked for a long wait) stops that source's round: the channel that hit it shows "Source limit, retrying at HH:mm" (not a failure), the rest of the source keeps its state, and one retry of that source runs at that time.
- "Pacer backed off repeatedly" = 3 or more refusals (429/503) from the source during the round.
- Heavy load is decided at the start of a round from the size trigger and the previous round's result, and stored per source; it is cleared when a round ends below every trigger.
- Thumbnail step: one step below the quality that applies now (Data saver already merged in), never below Low, so Data saver stays the ceiling.
- Avatars under heavy load: the sweep for that source waits for the round, runs one call at a time with a pause, and only for channels refreshed without error; the Subscriptions screen also asks for avatars of channels on screen. After an import that is the only avatar path for the new channels until they are refreshed.
- The feed strip shows while a round is running and at least one source in it is under heavy load; the counts are that source's done/total for the round.
- Stats are device-local (`device.updates.stats.<source>`), the toggle and cadences are synced settings.
- "Last full refresh" = the end of the last round in which every subscription of the source was checked.

## Verification

- `./gradlew :core:jvmTest :ui:jvmTest :desktop:compileKotlinJvm` green after merging `dev` (new: `SmartUpdatesTest`, `HeavyLoadTest`, `UpdateStatsTest`, `UpdatesSettingsTest`, smart/limit cases in `FeedTest` and `RateLimitTest`). `FeedPagingTest` timed out once while core and ui tests ran together and passed on rerun.
- Manual: feed strip during a heavy round, Refresh all, source-limit text and retry, Settings > Updates link to the extension page, avatars on screen after a 300+ import.
