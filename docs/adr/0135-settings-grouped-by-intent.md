# 0135: Settings grouped by what the user wants to do

Status: accepted, 2026-11-30. Issue #483. Supersedes the category list of [0047](0047-list-detail-library-settings-groups.md), the category name of [0055](0055-extensions-sub-pages.md) (Extensions is now Sources) and the place of the per-source history page of [0061](0061-settings-long-lists-as-pages.md) (Library & feed, not Playback). The list-detail layout of 0047 and the sub-pages of 0055 and 0061 stay.

## Context
Settings grew one category per feature as each one landed: 18 categories under six headers (Watching, Reading, Library, Third-party integrations, Devices, App) plus About. Where a row sat said when it was built, not what it is for: history sat under Playback, the reading languages under Language beside the app's language, the age rating under Distractions, SponsorBlock and AniSkip under integrations away from the player they act on, the data saver under App away from downloads, tracking options under Playback › History away from the trackers. Search found every row, but the list itself did not answer "where do I change X". The search also listed rows a platform never shows: the Android-only reachability and battery rows on the desktop, and the desktop-only "Close minimizes" on Android.

## Decision
- **Ten categories, each one intent**, in this order, with the sections (rows under a header) and sub-pages (a tile that opens a page in place) each holds:
  1. **Watching & listening**: Playback (quality, audio only for music, skip silence, normalize, keep awake, comments below the video), Audio language, Subtitles, Gestures, Trusted links; sub-pages SponsorBlock, DeArrow, Return YouTube Dislike and AniSkip under "Third-party integrations".
  2. **Reading**: the comic reader's defaults (Reading, Layout, Display) and the book reader's (Books), as [0104](0104-reader-settings-per-work.md) set them.
  3. **Library & feed**: Subscriptions (add feed, import, export, categories, failed), Notifications, Smart updates, Load more as you scroll, History (with its per-source page), Tracking (AniList, MyAnimeList, track automatically, score scales).
  4. **Content & filters**: Content rating, Reading languages, Titles and descriptions, Hide (Shorts, lives, Up next, Explore, members-only, hidden words and channels).
  5. **Downloads & data**: Archive (with its removed page), Manual downloads, Location, Images, On metered connections, Backup.
  6. **Sources**: the Extensions entry page of 0055 unchanged (search keys, installed, source order, repositories, add).
  7. **Devices & sync**: unchanged.
  8. **Privacy & network**: app lock, search privacy, network (proxy, DNS-over-HTTPS), WireGuard page.
  9. **Appearance & accessibility**: Theme, Layout (interface, start section, close minimizes on desktop, per-screen layouts), App language, Accessibility; sub-page Keyboard shortcuts on desktop.
  10. **About**: version, What's new, license, open source projects, diagnostics, source code.
- **No group headers in the list.** Ten categories read as one list; the overview and the side list split them into four rounded groups without titles (content: 1-4; the app's data: 5-7; the app: 8-9; About), as Android 16's settings does.
- **A section can be a sub-page** (`SettingsSection.page`): its tile, with an icon and a hint, sits on the category's page and opens the section in place with a back arrow, the same `SubPage` as 0055 and 0061. A search hit or a link to such a section opens its page. A category holds the pages its sections open (the section pages, History › Per source, Archive › Removed) in one saved state, so any of them replaces the whole category page and survives a configuration change.
- **A section can be desktop only** (`SettingsSection.desktopOnly`, Keyboard shortcuts): it is neither shown nor searched on Android. A row is flagged `androidOnly` or `desktopOnly` and the search leaves it out on the other platform; the flags are tested against the rows each platform draws.
- **Links into Settings name a section** where the category's first section is not the target (`Navigator.openSettings(section)`): the page opens on that section's header, scrolled into view. App language after a language change, Smart updates from the Feed's refresh strip.
- **Pref keys do not change.** Only where a row is drawn moves, so nothing is migrated. Section names keep their enum names (the open section is saved by name), so a saved state from before the change opens the same section in its new category.
- **What's new** in About opens in place, like the other sub-pages, not as a full-window dialog: one card per version (the newest open, the others folded), its entries grouped by type (Breaking, Added, Changed, Performance, Fixed, Removed, Deprecated, Security; tag notes' Features, Fixes and Breaking changes map onto Added, Fixed and Breaking) with a coloured badge and an icon per type, the `area:` prefix of an entry as a chip, and filter chips by type above the cards. Inline code and links in an entry render as code and as links.

## Alternatives
- **Keep the 18 categories and fix the search only.** The search already worked; the problem was the list.
- **Keep group headers over the ten categories.** With one intent per category the headers would repeat the category names.
- **Every section a sub-page.** Two taps for a switch; sections short enough to read at a glance stay inline, and only the long, self-contained ones (a service with its own server and categories, the shortcut table) are pages.

## Consequences
- Every row moved at most one level; the search, which reads the same registry, finds every row under its new category, and a test holds that every registry entry sits in exactly one category and is drawn on its platform.
- Old screenshots, docs and support answers that name "Settings > Playback" or "Settings > Data saver" are out of date; the docs that describe the present were updated with this change.
