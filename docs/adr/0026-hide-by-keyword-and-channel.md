# 0026: Hide by keyword and by channel

Status: accepted, 2026-11-20. Extends [0022](0022-distractions.md), which listed this as out of scope. Amended by [0140](0140-reader-next-and-previous-visit-one-release-per-entry.md): the reader's next and previous visit one release of each entry, and skip what the Distractions rules hide.

## Context
Switches for Shorts and lives do not cover what a user wants gone for taste or sanity: a spoiler word, a recurring series, a channel that keeps showing up in search.

## Decision
- Settings → Distractions → Hidden words holds entries. Each is a plain word or phrase (whole-word, case-insensitive, diacritics-insensitive) or a regex (searched anywhere in the text as written, case-insensitive; no diacritic folding). Each entry has a regex toggle and a toggle to also match the channel name; the title is always matched. An empty entry or a regex that does not compile is refused when it is added. A stored regex that does not compile anyway (a hand-edited backup) matches nothing.
- Hidden words apply to the Feed, search, Explore sections, Up next, the collection of smart playlists and new-upload notifications. They also apply to subscribed channels: that is the point of a word.
- Hidden channels apply to search, Explore and Up next only. They never touch the Feed, notifications or smart playlists, which only hold subscriptions, and a subscribed channel is never hidden: subscribing lifts the hiding (the entry stays listed and applies again after an unsubscribe). Hide this channel is offered in the item menu and on a channel page for channels the user is not subscribed to; Settings → Distractions lists them to show again.
- A channel page the user opened shows everything, words and channel alike, except what the Shorts and lives switches already hide (0022). Opening a channel is an explicit ask; hiding it behind a word would look like a bug.
- The Feed matches words after SQL, because regex and diacritic folding are not available in the database. To keep paging full the feed reads `limit` rows, then double, until `limit` items survive, SQL runs out, or 32 pages were read; a short read emits nothing. With no word set the query is unchanged. Search and Explore already filter the loaded page, as for Shorts.
- A smart playlist does not collect an item a word hides. Items it already collected stay; removing a word does not collect retroactively until the next refresh or a rule edit.
- Storage: two synced prefs (`distractions.hiddenWords`, `distractions.hiddenChannels`, JSON lists), so no Room change. Backups carry synced prefs already, so both lists travel in the existing backup format; the format version stays 1 because no field was added, and BackupTest round-trips both.
- Diacritic folding covers the Latin letters with diacritics and combining marks; commonMain has no Unicode normalizer. Other scripts match exactly, ignoring case.

## Out of scope
A per-group or scheduled hiding, hiding by source, a count of hidden items.

## Update (2026-11-28): regex time budget
A regex with a quantified group that holds a quantifier is refused when saved; a stored regex is matched within about 50 ms per title and counts as no match when it runs out (#370).
