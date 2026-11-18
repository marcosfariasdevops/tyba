# desktop-space: grill

No grilling round: the user asked to implement all three phases without stopping (2026-11-18). Decisions taken from the plan they approved:

## Assumptions

- Desktop means the window widths where the desktop header (`LocalShell.current.topNav`) or a wide layout applies; phone and tablet layouts must not regress (check `sh scripts/shots.sh` at all three sizes).
- No prototypes: build the layout described in each item directly, in the existing design language (Spacing, Sizes, MaterialTheme shapes, Scrim/OnScrim, existing components). New Sizes tokens are fine when named and commented like the others.
- Reference pattern for cards: the playlist mosaic cards in `ui/src/commonMain/kotlin/PlaylistsSection.kt` (`PlaylistGrid`, `PlaylistCard`, `Sizes.playlistCard`).
- Panels and detail views float over the UI; never push content (user's standing rule).
- 1. Queue: two panes from 1100dp content width: now-playing as a large card on the left, Up next list (with reorder/remove) on the right. Narrower keeps today's single list.
- 2. List mode: `MediaGrid` list layout stops capping at `Sizes.listMax` and uses 2 columns of rows from ~1400dp; History, Feed and Downloads in list mode inherit it.
- 3. Groups screen: grid of group cards (member channel avatars, channel count, content types, existing reorder and menu actions kept).
- 4. Player side panel ~360dp wide on desktop, rows with thumbnails in Queue and Up next; description and metadata full width under the video.
- 5. Group editor: two columns on wide windows: form (name, types, sources) left, channels as a grid of checkable avatars right. Narrow keeps one column.
- 6. Channel Community: posts in 2-3 columns on wide windows.
- 7. Remote playlist screen: header with mosaic cover, item count and Play all.
- 8. Settings: unchanged (forms stay at formMax for readability).
- Every feature updates or adds screenshot coverage in `desktop/src/jvmTest/kotlin/shots/UiShots.kt` where the screen changes, and keeps `./gradlew check`-style gates green.
