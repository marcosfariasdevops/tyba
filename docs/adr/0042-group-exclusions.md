# 0042: A rule group can leave out the channels of other groups

Status: accepted, 2026-11-22. Amends [0033](0033-group-rules.md). Issue #103.

## Context
A rule (ADR 0033) follows a topic, but topics overlap: a "Lo-fi" rule also takes the lo-fi channels the user keeps in "Study". Banning each of them by hand has to be redone for every new channel the rule picks up, and a ban says "never here", not "these belong elsewhere".

## Decision
- **Leave out channels in.** A group with a rule picks, from the other user groups that do not hold all channels, the ones whose channels its rule leaves out. The editor shows one chip per such group in the rule section, only while the group has a rule.
- **Members.** members = (rule matches - left out) + added - banned, where left out is the base channels of each picked group, and a group's **base** is (its rule matches + added) - banned, narrowed by its sources, ignoring that group's own exclusions. Using the base keeps it one step deep: two groups can leave out each other and nothing recurses.
- **Only matches are left out.** A channel added by hand stays, and ticking a left-out channel in the Groups dialog adds it by hand. A ban in the picked group puts the channel back into the rule's matches here.
- **Linked creators (ADR 0027)** go together, as with matches: leaving out one subscription of a creator leaves out all of them.
- **One place.** `GroupedSubscriptions` applies it, so the Feed, the counts, the Subscriptions filter, "also in", the Groups dialog and the subscribe dialog agree.
- **Editor.** A matched channel that is left out stays under Matched, dimmed, with "in <group>". The channel list's Matched, Added and Banned are filter chips that combine (Matched and Added on at first); Banned rows have Unban. Each row opens its channel page over the editor, and Back returns to the draft as it was.
- **Stored** in the new `group_exclusions` table (`groupId`, `excludedGroupId`), Room auto-migration 25 to 26. Deleting either group removes the row; a group that loses its rule, or turns into all channels, keeps none.
- **Sync (ADR 0028)** carries `group_exclusions` with the Subscriptions type, like `group_bans`; both ids are renumbered as `user_groups` refs. The schema version goes up, so devices sync again once all are updated.
- **Backup** carries an optional `excludes` list of group names in each group (names, since ids are new on restore and user group names are unique), so the format version stays 2.

## Consequences
A topic group can hand overlapping channels to a more specific group once, and new channels follow both. A channel can still sit in both groups when it is added to both by hand. Renaming a group does not break exclusions in the database; in a backup they follow the name of the moment.
