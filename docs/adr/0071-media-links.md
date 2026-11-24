# 0071: Media links join channels and series across sources and types

Status: accepted, 2026-11-23. Issue #149. Supersedes [0027](0027-linked-creators.md) and amends [0040](0040-linked-creator-matching.md), [0066](0066-series-and-seasons.md) (series are no longer left out of linking) and [0070](0070-tracking-lists.md). Syncs as [0028](0028-device-sync.md) and [0031](0031-selective-sync.md) describe. Amended by [0072](0072-media-graph-service.md) (external ids, service suggestions, coverage).

## Context
Linked creators (0027, 0040) join channels of one person on different sources: one subscription per source, channels only, each subscription in one creator. Followed things are more varied now. A series has a comic adaptation ([0069](0069-image-sources-and-the-reader.md)). A creator has a main channel and a clips channel on the same platform, and streams on a third. The same manga is published on two sources, each missing some chapters. The user wants to join any of these into one view, including things they do not follow, and the app is in alpha, so the old model need not survive.

## Decision

### The media link
- A **media link** joins two or more members into one page and one row. A member is a channel or a series on any source and of any content type, followed or not. One source can have several members (a main channel and a clips channel).
- A member can be in **several media links**. For example, an anime can sit in the work's media link (with its manga) and in its studio's media link. Linking never merges two media links on its own. "Add to <media link>" and "New media link" are separate actions.
- **A layer above subscriptions, not over them.**
  - Members are keyed by source, kind and id, with their name, avatar, url and content type cached on the member row. They have no foreign key to subscriptions.
  - A member is **followed** when a subscription of that key exists. Refresh, notifications, mute, always-archive and the Feed stay per subscription.
  - Unfollowing keeps the member as an unfollowed one, and Follow on a member subscribes it.
  - A media link left with fewer than two members goes away, but only when the user removes a member, never when they unfollow one.
- **An unfollowed member lives on the page only.** It is not refreshed and is not in the Feed, notifications, Updates or groups. The page fetches it when opened (the first page of a channel's uploads, or of a series' latest section), cached like channel and series pages ([0062](0062-cache-spares-the-sources.md)), and refreshes its name and avatar on the member row.
- **Name and avatar.** A new media link takes the name and avatar of the member it was started from. The user can rename it and pick any member's avatar.

### Making one
- Every subscription row, channel page, series page and Browse card for a channel or a series has **Add to media link…**. Its picker lists the media links already made (with a filter), and offers New media link.
- A new media link picks its other members from the subscriptions, or from a search across the sources (prefilled with the title) whose channel and series results can be added without following them.
- The page edits its members: add, remove, reorder (the order of the tabs) and follow or unfollow each one.

### The page
- **Header**: name, avatar, the members as chips with source and type icons, and actions (rename, avatar, preferred source, edit members).
- **Continue**: one button per series member that has history, labelled in its own terms ("Anime · S2 E5", "Manga · Ch. 40 · p. 8/20"). Each one follows [0067](0067-series-continue-from-history.md) within its own series.
- **Tabs** (M3 scrollable tabs):
  - *Recent* merges every member's items newest first: the feed items of followed members, and the fetched first page of unfollowed ones. Copies show once (see below), with source and type chips.
  - Then one tab per member, in member order. A channel tab shows its uploads, as on the channel page. A series tab shows its sections and entries, as on the series page.
- **Tracking** ([0070](0070-tracking-lists.md)) is unchanged. Each series member keeps its own tracked row, and its tab shows that row's status.

### Copies
- **Channels**: two channel members on different sources match their videos as 0040 says.
- **Series**: two series members of the same content type on different sources match entries by entry number (`EntryRef.number`). Sections are ignored, since sources split volumes differently, and a match group holds at most one entry per source.
- Members on the same source never match, and a series never matches a channel or a series of another type. An adaptation is not a copy.
- Copies show once, in the Feed, in Recent and in Continue, from the preferred source (the media link's own pick, else the Source order, as in 0040).
- Sharing progress:
  - Video copies share their position and their finished mark, as in 0040.
  - Series entries matched by number share only the finished mark, because two scans of a chapter or two releases of an episode can differ in page count or length.
- An entry that matches one the media link already knows is not news. It neither notifies nor enters Updates.
- `feed_matches` is keyed by media link and item, because an item can be in two media links. The Feed hides an item that any media link marks as a copy that is not the preferred one. A media link page applies only its own matches.

### Suggestions
- **Channel pairs**: as 0040 (similar names and 3 or more matching videos, on different sources).
- **Series pairs**: two followed series with similar titles (0040's title rule on the series titles), on any sources and of any types. A pair on the same source must be of different types. For a pair of the same type, the evidence includes how many entry numbers both have.
- Suggestions come only from subscriptions, and a dismissed pair is never suggested again. Accepting one opens the Add to media link picker with the pair preselected: a new media link, or the media link that one of them is already in.

### Groups, Subscriptions, stats
- **Groups hold a media link only explicitly.** The group editor lists media links as rows of their own. Ticking one puts all its followed members' items in the group. Ticking a subscription never pulls in a media link. A ban of a subscription wins over a ticked media link. Group rules match subscriptions, not media links. OPML export writes a ticked media link's followed members.
- **Subscriptions** lists every media link as one row, with its members' source and type icons. A subscription that is in any media link is not listed on its own; it shows inside each of its media links. A filter (group, type, source) shows a media link row when any member passes it.
- **Watch stats** count a subscription under its oldest media link (by creation time, then id), so every subscription counts once and the percentages still add up to 100. A media link page shows its own total over all its members, counting each session once.

### Storage, backup, sync
- Tables:
  - `media_links`: id, name, avatar member, created time, preferred source.
  - `media_link_members`: media link, source, kind, ref id, name, avatar, url, content type, position.
  - `group_media_links`: group, media link.
- The migration copies `linked_creators` and `linked_members` into the new tables and drops them. Groups are not converted (alpha).
- Backup format 3 carries media links with their members and the groups' ticked media links. Format 2's `creators` is not read.
- Sync: media links, members and `group_media_links` travel with *Subscriptions and groups*. The dismissed pairs and the Source order stay synced prefs. Match groups are recomputed on each device (0040).

## Alternatives
- **Keep linked creators and add a separate "linked work" for series.** That means two pages, two group paths, two backup shapes and two sync shapes for the same idea, and a creator who also has a series would not fit either.
- **One media link per member.** Grouping and stats would be simpler, but an anime could not be in both its work's and its studio's media link.
- **Members must be followed.** It is simpler, but a user who reads the manga and only wants to look at the anime now and then would have to follow it and mute it.
- **Groups pull every media link of a ticked member** (the 0027 rule). With several media links per member, one tick would pull in unrelated members through chains.
- **Map progress across an adaptation** (anime episode 12 = manga chapter 40). There is no source of truth for it, so it is out of scope.

## Consequences
- 0027 is superseded. 0040's matching, preferred source and suggestions keep working, now per media link and for series as well.
- A database version (the next one on dev) and a backup format bump. Peers sync only at the same version.
- An item in two media links can show "also on" copies from both, and is hidden from the Feed when either one prefers another copy.
- Two copies of a series entry can show different positions, since only the finished mark is shared.
- Joining the tracked rows of two copies of a work is still left to a tracker link (0070).
