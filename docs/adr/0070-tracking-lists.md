# 0070: Tracking lists, an own tracker ready for MyAnimeList, AniList and Trakt

Status: accepted, 2026-11-23, amended by [0071](0071-media-links.md) and [0072](0072-media-graph-service.md) (one external id table, write-only external trackers) and [0084](0084-tracked-work-tags.md) (personal tags) and [0098](0098-score-scale-per-media-type.md) (a scale per media type). Issue #145. Builds on [0066](0066-series-and-seasons.md) and [0067](0067-series-continue-from-history.md); syncs as [0028](0028-device-sync.md) and [0031](0031-selective-sync.md) describe. Prototype: branch `proto/145-tracking-lists` (Library variant D, series page variant C won).

## Context
Videos are a feed with a history. A series (and, with #144, a manga or comic) is followed over weeks or years, and people keep it in lists: Watching, Plan to watch, Completed, On hold, Dropped, Rewatching, as MyAnimeList, AniList, Trakt and IMDb do, with a score and the dates they started and finished. Tyba only had Follow (new episodes in the Feed) and per-episode history, so a finished show, a show to watch some day and a show given up on all looked the same. The user wants an own tracker now and sync with those sites later, with what was tracked here sent to them retroactively.

## Decision
- **A tracked work** is one row per series, keyed like its subscription by `(source, seriesId)`: title, poster, url, content type, known entry count and ongoing flag (cached from the series), **status**, **score**, **progress** (finished episodes or chapters), **rewatch count**, **started on** and **finished on** (calendar dates, as trackers store them, editable), notes, added and updated times. Tracking and following are separate rows: one is the user's record, the other the Feed's source of new episodes.
- **Statuses**: In progress, Planned, Completed, On hold, Dropped, Again (rewatching or rereading). They map one to one onto AniList's (`CURRENT`, `PLANNING`, `COMPLETED`, `PAUSED`, `DROPPED`, `REPEATING`) and onto MyAnimeList's five plus its `is_rewatching` flag. The UI names them by content type: Watching / Plan to watch / Watched for video, Listening for podcasts, Reading / Plan to read / Read for comics; a list that mixes types uses the generic names.
- **Score** is stored as 0-100 (null: not rated) and shown in the scale picked in Settings: 10 points (default, as MyAnimeList), 10 points with one decimal, 100 points, 5 stars, 3 faces. A synced setting. Every tracker's scale converts from it without loss beyond its own steps.
- **Automatic updates**, so the lists keep themselves:
  - Finishing an episode of a series adds it as In progress if it is not tracked (Settings: *Track series you watch*, on by default), and moves Planned, On hold or Dropped to In progress. Started on is set once, to that day.
  - Progress is the number of finished episodes of the series in history, recounted on every change (marked watched or unwatched included).
  - When progress reaches the known entry count of a series that is not ongoing, In progress becomes Completed and Again becomes Completed with the rewatch count up by one; Finished on is set to that day.
  - Nothing ever moves a work out of Completed or Dropped without the user, except the step above from Dropped back to In progress on a newly finished episode.
- **First run**: series with finished episodes in history become In progress, started on the day of their earliest watch session (else their oldest history row); followed series with nothing watched become Planned. It runs once per device; the rows are the same on every device, so sync merges them.
- **Library** (variant D): the statuses are the first items of Library's list, under a Tracking heading with their counts, then the existing sections under a Library heading. A status opens a poster grid with All / Series / Comics chips (shown when more than one type is tracked), a sort (last update, title, score, date added) and a Statistics action. List-detail as every Library section ([0047](0047-list-detail-library-settings-groups.md)).
- **Series page** (variant C): one button replaces Follow. Not tracked and not followed: *Add to library*. Otherwise it reads the state ("Watching · 8/10 · Following"). It opens the library dialog: status, score, started and finished dates, rewatch count, notes, and a *Follow new episodes* switch that subscribes or unsubscribes. *Remove from library* drops the tracked row and the subscription.
- **Statistics**: counts per status, works and episodes completed in a period, mean score and score distribution, by type. Read from the tracked rows; watch time stays in the existing watch stats.
- **Backup and sync**: the table is backed up in full and syncs with *History and progress* (no new sync switch: it is progress, and splitting it would leave Continue and the lists out of step).
- **External trackers, later** (no code now): a tracker service is a built-in, opt-in integration like [0007](0007-third-party-integrations.md), with login (OAuth for AniList, MyAnimeList and Trakt). A link table maps a tracked work to the service's id, found by title search and confirmed by the user, never silently (as [0040](0040-linked-creator-matching.md) does for creators). On first connect every linked row is pushed with its status, score, progress, dates and rewatch count, which is the retroactive feed; afterwards each change is pushed, and pulled rows merge by the newer update time. IMDb has no public write API: its ratings and watchlist CSV export can be imported, not synced.

## Alternatives
- **Statuses as built-in playlists** (prototype variant B). Reuses playlists, but they hold items, not works, have no score or dates, and mix videos with shows.
- **A fourth navigation destination for the lists.** The PRD keeps three destinations; Library already is the user's own things.
- **Status on the subscription row.** Following and tracking are different choices (a completed show is not followed; a show to watch later need not notify), and a tracker's record must outlive an unfollow.
- **Store instants for start and finish.** Trackers keep dates, a user edits a date, and an instant shifts with the time zone.
- **Derive progress when drawing.** A sync to a tracker needs the number as a value, and a list of posters would count history for every card.

## Consequences
- Database 29 adds the `tracked` table; peers sync only at the same version.
- Comic works (#144) get the reading names and chapter progress with no change here: the content type is already stored.
- A series sampled for one episode is tracked as In progress; the setting turns that off, and Remove from library undoes it.
- Merging the same work from two sources (as media links do, ADR 0071) is not covered; each source's series is its own row until a tracker link joins them.
