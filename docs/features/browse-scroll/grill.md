# Grill: browse-scroll (#248, #249)

Both issues carry a detailed plan written from usage feedback, so no grilling round was held. The planner applies these assumptions.

## Assumptions
- Paths in the issues predate the module rename: `core/` is now `sharedLogic/`, `ui/` is now `sharedUI/`. Line numbers may have moved; locate by symbol.
- #248.1: with exactly one pinned section on a source page, the shelf is a two-row `LazyHorizontalGrid` that scrolls sideways (same card width). Browse home is unchanged.
- #248.5: desktop horizontal scrolling (Shift+wheel, horizontal wheel/trackpad, mouse drag, hover edge buttons) is one shared modifier/composable used by every horizontal `LazyRow`/`LazyHorizontalGrid` listed in the issue; touch behaviour on Android is unchanged.
- #248.3: `HideSubscribedInSearch` is a synced `Pref`, default off, accessed only via `pref`/`set`/`rememberPref`.
- #248.6: skeletons are built from synchronously known state (installed sources, stored pins); if section titles are not cached with pins, the pin's stored label is used, and adding a cache is allowed.
- #249: trailing placeholders stay while more pages exist (not only while loading), at least one viewport's worth, keyed by absolute index so incoming items take over the slots. One shared helper serves Feed, search results, section pages and channel videos.
- #248 and #249 both change the paged result lists and skeleton helpers (`Media.kt`, `BrowseResults.kt`, `BrowsePages.kt`), so they must not run as overlapping parallel siblings.
- Each implementer commit set ends with `Closes #248` / `Closes #249` on the relevant feature.
- Gate: `sh scripts/check.sh` and `mstack check`. UI verification with the `verify-tyba` skill is done after the batch merges.
