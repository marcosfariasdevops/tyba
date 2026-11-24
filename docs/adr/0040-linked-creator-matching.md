# 0040: Linked creators suggest links, show one copy per video and prefer a source

Status: accepted, 2026-11-22. Amends [0027](0027-linked-creators.md); amended by [0071](0071-media-links.md) (per media link, series copies, series suggestions). Issue #91.

## Context
ADR 0027 kept linking manual and left the same video on two sources showing twice. A creator who mirrors every upload fills the Feed and the creator page with pairs, each one is watched twice, notifies twice and lands in Updates twice, and the user has to find every pair of subscriptions to link by hand.

## Decision
- **Names and titles are compared normalized**: lower case, diacritics dropped (Unicode NFD), punctuation and symbols turned into spaces, whitespace collapsed. Two names are similar when they are equal with spaces removed, when one is a whole-word prefix of the other (the shorter at least 4 characters), or when their edit-distance similarity is 0.8 or more. Two titles are similar when equal, or at 0.85 or more with the same numbers in the same order ("Episode 10" is not "Episode 11").
- **A video matches another** on a different source when the titles are similar, both durations are known and within 2 s, and both publish times are known and within 3 days. Lives and items without a duration or a date never match.
- **Matching runs only inside a linked creator** (between its members' feed items), and for suggestions between two subscriptions, never across unrelated channels. A match group holds at most one item per source; an item joins the first group (oldest first) whose first item it matches.
- **Suggested links, never silent.** A pair is two subscriptions on different sources with similar names and 3 or more matching feed items, that the link rules of ADR 0027 allow (no shared source between their creators) and that the user has not dismissed. Subscriptions shows a Suggested links entry while there are any; each suggestion lists the matching videos as evidence and offers Link (the normal link, merging creators as 0027 says) or Dismiss. A dismissed pair is remembered and never suggested again.
- **One copy per video.** For a linked creator, matched items show once in the Feed and on the creator page: the copy on the preferred source, with small "also on" source icons for the others. The item menu has "Play on <source>" for each other copy. A Feed or creator-page source filter that leaves out the preferred source shows the copy on a source it keeps.
- **Precomputed groups.** `feed_matches` (database 25) holds each matched item's group, creator and whether it is the preferred copy. It is rebuilt for a creator in the same transaction as every feed write that touches it, and for every creator when links, the source order or a creator's preference change, after a sync batch and after the feed prunes old items. The Feed query only checks one indexed row per item. It is derived, so it is neither synced nor backed up.
- **Preferred source.** A global source order (Settings › Extensions › Source order, up and down; default: RSS, then extensions in install order, which new sources join at the end) and a per-creator override on the creator page ("Prefer <source>" or "Follow the global order", `linked_creators.preferredSource`). An override whose source is not among a group's copies falls back to the order.
- **Watching one copy counts for the others.** Progress, finishing and Mark as watched/unwatched write the same position and finished mark to every matched copy's history row. Watch sessions (Stats) stay on the copy that played.
- **One notification per video.** A new item that matches a copy the feed already has (or an earlier item of the same batch) of the same creator is not news: it neither notifies nor enters the Updates tab.
- **Sync and backup.** The source order and the dismissed pairs are synced prefs (Settings type, so in backups too). The per-creator preference is a column of `linked_creators` (Subscriptions type) and an optional field of a backup's creator. Match groups are recomputed on each device.

## Alternatives
- **Matching at query time.** Every Feed read would compare titles across members; groups written with the feed cost the work once.
- **Linking by itself.** A wrong guess merges two people (0027's reason); a suggestion costs one tap and is never acted on silently.
- **A dedupe flag on `feed_items`.** That table syncs, while the preferred copy depends on this device's view of the links; a local table keeps sync rows as they were.

## Consequences
- Supersedes 0027's "manual linking only" and its "no deduplication" out-of-scope note; every other rule of 0027 stands.
- A mirror whose titles differ more than the threshold, or whose upload went out more than 3 days later, shows twice.
- Part progress of multi-part items is not shared between copies.
