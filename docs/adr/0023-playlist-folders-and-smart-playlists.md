# 0023: Playlist folders are tags; smart playlists collect from the feed

Status: accepted, 2026-11-20.

## Context
Users with many playlists want to group them, and want playlists that fill themselves: "every video from channels A, B or C whose title starts with *Hardcore*, longer than 20 minutes".

## Decision
- **Folders are tags.** A playlist can be in any number of folders, built-ins included. Folders do not nest. Library shows them as chips above the playlists; a chip shows that folder's playlists. Deleting a folder keeps its playlists.
- **Smart playlists collect.** A smart playlist stores rules. Whenever the feed writes items (a refresh round or one subscription's refresh), every matching item is appended to each smart playlist and stays there, even after the feed prunes it. Creating a smart playlist or changing its rules also collects the matching items already in the feed, oldest first.
- **Rules.** All parts must hold: the channel is one of the chosen subscriptions (none chosen means every subscription); the type is one of the chosen types (none chosen means any); the title meets every title condition (contains, starts with, ends with, regex, each one case-insensitive and negatable); the duration lies within the optional bounds. A series is a title condition. The source API has no series field.
- **Only subscriptions.** Rules see the subscribed channels' feed, so a smart playlist adds no network traffic.
- **Changed rules flag, they don't delete.** After a rule change, items that no longer match stay, shown as not matching, and one action removes them all. An item the user removes by hand is remembered and never collected again.
- **Content comes from rules.** A smart playlist is not offered in Save to playlist.
- Folders, rules and remembered removals are in the backup.

## Out of scope
Nested folders, rules over channels the user does not follow, rules on description, tags or publish date, OR between title conditions (a regex covers it).

## Update (2026-11-28): regex time budget
A regex with a quantified group that holds a quantifier is refused when saved; a stored regex is matched within about 50 ms per title and counts as no match when it runs out (#370). A negated regex condition keeps the titles it does not match.
