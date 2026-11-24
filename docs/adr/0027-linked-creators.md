# 0027: One creator across sources is linked by hand, above its subscriptions

Status: superseded by [0071](0071-media-links.md), 2026-11-23. Was accepted 2026-11-20, amended by [0040](0040-linked-creator-matching.md).

## Context
The PRD kept one subscription per platform and left merging a creator across platforms for later (#40). A creator who posts on YouTube and PeerTube showed as two rows in Subscriptions and two rows in watch stats, and a group had to list both.

## Decision
- **Manual linking only.** The user links a subscription with another from its menu in Subscriptions or from the channel page ("Link with another subscription…"). The app never matches by name or URL: a wrong guess merges two people, and undoing it is work for the user.
- **A layer above subscriptions.** A linked creator (`linked_creators`: name, the member whose avatar it shows) holds two or more subscriptions (`linked_members`). Every subscription stays a subscription: refresh, notifications, mute, always-archive and groups keep working per subscription.
- **Rules.** A subscription is in at most one creator. A creator has at most one subscription per source, so the link picker offers only subscriptions on other sources; linking with a subscription that already has a creator merges the two creators into the first. A new creator takes the name and avatar of the subscription it was started from; the user can rename it and pick another member's avatar. A creator left with one subscription (unlink or unsubscribe) is removed.
- **Subscriptions** lists a creator as one row with its members' source icons. It opens the creator page: the merged known uploads of all members, newest first, with a source chip filter, and the member channels, each opening its own channel page, using its avatar, or unlinking it.
- **Groups.** A group holds a creator when it holds any of its subscriptions: the Feed, the group counts and the Subscriptions filter include the other members. The group editor ticks and unticks a creator's subscriptions together, and the Groups dialog of a creator row sets the groups of all members.
- **Watch stats** sum a creator's subscriptions into one channel row, and every channel row opens its channel page, or the creator page for a creator.
- **Backup** format 2 carries creators with their members in order; a restore drops members that are not subscribed, already in an earlier creator or on a source the creator already has, and creators left with fewer than two.

## Out of scope
Deduplicating the same video uploaded on two sources (both items show in the Feed and on the creator page). Automatic or suggested matching. The creator page shows only the uploads the feed already knows; the members' own channel pages page further back.
