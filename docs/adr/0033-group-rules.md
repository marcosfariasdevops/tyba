# 0033: A group is a rule, channels added by hand and channels banned

Status: accepted, 2026-11-21. Supersedes [ADR 0029](0029-smart-groups.md). Amended by [0042](0042-group-exclusions.md): a rule can leave out the channels of other groups.

## Context
ADR 0029 gave a user group three ways to choose channels: all channels, a chosen list, or the channels whose name matches. A name-match group could not take one more channel by hand, nor leave out one it matched, and the Groups dialogs could not tick it. Names alone also miss channels whose topic is only in their description, tags or the categories of their videos.

## Decision
- **Two kinds.** A user group holds either **all channels**, or **an optional rule, the channels added by hand and the channels banned**. The 0029 chosen list is this second kind with no rule; a name-match group is it with a rule on Name. Source and type narrowing apply on top, as before.
- **Members.** members = (rule matches + added) - banned. A ban wins over a match and over an add.
- **The rule** checks a choice of fields: **Name** (on by default), **Description** (the channel's description on its source), **Tags** (`Creator.tags`, API 1.22.0) and **Categories** (the source categories of the channel's known items, from `item_categories`). Tags and Categories stay separate fields. With the **Regex** switch off the text is comma-separated terms, and a field matches when it contains any term, ignoring case (Kotlin, Unicode-aware, as in 0029). With it on the text is one regular expression, matched ignoring case against each checked field (each tag and each category on its own); an invalid expression matches nothing and the editor shows the error under the field. A rule with no text or no field checked is no rule.
- **Descriptions and tags are stored on the subscription.** They were only in the channel page cache. `subscriptions.description` (null: not fetched yet) and `subscriptions.tags` are filled when subscribing, by the sweep that already fetches missing avatars (after an import, at start and after a heavy-load round) and whenever the channel page loads. RSS feeds have neither, so their rule looks at the name and categories only.
- **Media links.** Superseded by [ADR 0071](0071-media-links.md): rules match subscriptions only, and adding or banning a subscription does not touch its media links.
- **Stored.** `user_groups` gains `ruleFields`, `ruleText` and `ruleRegex`; added channels stay in `group_members`; bans are the new `group_bans` table. Matching runs in Kotlin wherever a group's channels are read (Feed, counts, Subscriptions filter, "also in", a channel's groups); the Feed passes the member keys to its query.
- **Ticking.** In the Subscriptions "Groups" dialog and the subscribe dialog, ticking a group the channel does not match adds it, unticking a group it matches bans it, ticking a banned channel lifts the ban, and unticking an added one removes the add. Each row says "matched" or "added". An all-channels group cannot be ticked.
- **Editor.** A rule section (field checkboxes, terms or regex, the channels it matches now, before saving), the channel list with Matched and Added filter chips (sparkle: matched, pin: added) and a collapsed Banned section with Unban. Feed and Subscriptions chips of a group with a rule show a small sparkle.
- **Migration** (Room auto-migration 21 to 22): `nameTerms` is renamed `ruleText` (the terms were stored comma-separated, the same text), and a group that had terms gets `ruleFields` = Name. Chosen lists keep their rows as added channels.
- **Sync (ADR 0028)** carries the new columns with `user_groups` and `subscriptions`, and `group_bans` like `group_members`. The schema version goes up, so devices sync again once all are updated.
- **Backup** carries `ruleFields`, `ruleText`, `ruleRegex` and `banned` in each group, all optional, so the format version stays 2; a 0029 backup's `nameTerms` restores as a Name rule. Descriptions and tags are not backed up: the next sweep fetches them again (superseded by [0083](0083-backup-carries-channel-metadata.md)). **OPML export** writes a rule group's current members as a static folder; all-channels groups stay out.

## Consequences
A group can follow a topic and still be corrected by hand. A description or tags fetched after subscribing can bring a channel into a group the user did not tick; a ban takes it out for good. The first start after updating asks each source for every subscription's channel once, paced like the avatar sweep. Terms are separated by commas, so a term cannot hold a comma; a regex can.

## Update (2026-11-28): regex time budget
A regex with a quantified group that holds a quantifier is refused when saved; a stored regex is matched within about 50 ms per title and counts as no match when it runs out (#370).
