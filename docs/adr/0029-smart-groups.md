# 0029: Smart groups hold the channels whose name matches

Status: Superseded by [0030](0030-group-rules.md).

## Context
A user group is either all channels or a chosen channel list, optionally narrowed by type and source ([grill](../features/library/grill.md)). A group like "Minecraft" or "Lo-fi" had to be kept up by hand: every new subscription that belongs in it had to be ticked. Smart playlists already collect items by rules ([ADR 0023](0023-playlist-folders-and-smart-playlists.md)); groups had no rule over channels.

## Decision
- **A third way to choose channels.** A group takes its channels from all channels, a chosen list, or **channels whose name matches**: one or more terms, and a subscription is in when its name, or the name of the linked creator it belongs to, contains any term, ignoring case. Source and type narrowing apply on top, as for the other two kinds.
- **Stored as a rule, never as members.** `user_groups.nameTerms` holds the terms (empty for the other kinds); a name-match group stores no `group_members` rows. Membership is computed wherever a group's channels are read: the Feed, group counts, the Subscriptions filter, the editor's "also in" and a channel's groups. A new or renamed subscription joins or leaves at once.
- **Matching runs in Kotlin, not in SQL.** SQLite folds case for ASCII only; Kotlin's case-insensitive `contains` also matches "Música" with "música". The Feed passes the matched subscriptions to its query.
- **Linked creators (ADR 0027).** As for a chosen list, a group that holds one subscription of a creator holds all of them.
- **Not ticked by hand.** The Subscriptions "Groups" dialog and the subscribe dialog show a name-match group as on or off by its rule and do not let the user tick it; core never writes members for it.
- **Auto categories** stay as they are: a category is never a name-match group.
- **Sync (ADR 0028)** carries the new column with the rest of `user_groups`; the schema version goes up (Room auto-migration 20 to 21, the column defaults to empty), so devices sync again once all are updated.
- **Backup** carries `nameTerms` in each group; the format version stays 2, since the field is optional. An older app restoring such a backup ignores the field and gets an empty chosen-list group. **OPML export** leaves name-match groups out, as it does all-channels groups: OPML has no rules.

## Consequences
A user can make a group once and leave it. A term that is too short can catch channels the user did not mean; the editor lists the channels the rule matches before saving. Terms are separated by commas, so a term cannot hold a comma.
