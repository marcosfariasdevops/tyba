# Media links

A media link (ADR 0006) joins channels and series from any source and of any type into one page: a header with the link's name and its actions, Recent (one Continue per series that has history, then every member's items, copies shown once from the preferred source), then one tab per member (its source, Follow, its own page and its items) and About (each followed member's description under its name and source). Members can be followed or not; a group can tick a media link to take in its followed members.

## Sub-features

- `ml-suggest`: Subscriptions shows "Suggested links: N" for followed series with similar titles, on any sources and types.
- `ml-new`: a suggestion's Link opens Add to media link… with the pair preselected ("New media link with … and …"), which opens the new page.
- `ml-add-member`: More options, then Add member, searches the sources (prefilled with the name) or picks from the subscriptions; a found channel joins unfollowed.
- `ml-recent`: Recent merges followed members' feed items with the fetched first page of unfollowed ones.
- `ml-continue`: one Continue per series member with history ("Video · S1 E1", "Comic · Vol. 1 Ch. 1 · p. 2/6").
- `ml-copies`: chapters with the same number on two comic members show once; the preference button ("Plays from …") picks the copy; Mark as watched marks both.
- `ml-group`: the group editor lists media links under "Media links"; ticking one puts its followed members' items under that group's Feed chip.

## How to get to it (user POV)

- Feed, then `Subscriptions`, then `Suggested links: N`, then `Link`.
- Subscriptions: a media link is one row (its members are not listed on their own); a click opens its page.
- Menus of subscription rows, channel and series pages and Browse cards: `Add to media link…`.
- Page: header button `Edit members`; `More options` holds `Add member`, `Rename` and `Avatar` (when two members have one); the preference button (tag `link-preference`) sits under the actions.

## Driving it with journey.sh

Preconditions:

- `seed showcase`. Searching `Fixture Comic` in Browse finds three works with that title: the comic `cm1` (Fake Channel, chapters 1, 2, 3, 10, 10.5, 11), the video series `sr2` (Fake Channel, S1 E1-3, S2 E1-2, section "Shows") and the mirror comic `fs-cm1` (Fake Sources, chapters 1, 3, 4, 10, 10.5, 12 in Arc 1-3; its card reads "Fixture Comic, Fake Comics"). `clips` finds the unfollowed channel "Fake Channel Clips" (`fc-clips`, Clip 1-4). Following a series stores only its latest section in the Feed (cm1: 10, 10.5, 11; fs-cm1: 10.5, 12; sr2: S2 E1-2), so the only copy is chapter 10.5. The seed dates the fixtures' items from now, so Recent's window holds them, and its history holds chapters 1 to 3 of cm1, so cm1 offers Continue.

- **Follow.** Search the mirror first, because a source page searches only that source, and widen the search, because Browse opens on Videos and asks only the video sources. Commands: `submit Fixture Comic`, `click Search everywhere`, `scroll Fixture Comic, Fake Comics`, `card Fixture Comic, Fake Comics`, `click Follow`, `nth 2 Follow` (the dialog's button), `expect Following`; then `click Browse`, `desc Clear search`, `click Fake Channel`, and `click Shows` (sr2); `click Browse`, `click Fake Channel`, `click Comics` (cm1), each followed by `card Fixture Comic` and the same two clicks.
- **Suggestion.** Commands: `subscriptions`, `click Suggested links: 3`, `expect Similar titles · 1 shared chapters`. The third pair is sr2 (Video) and cm1 (Comic), both on Fake Channel.
- **Make the link.** Commands: `nth 3 Link`, `tag link-picker-new`, `expect-desc Fixture Comic, Comic on Fake Channel` (a member's tab).
- **Unfollowed member.** Commands: `desc More options`, `click Add member`, `clear`, `submit clips`, `click Fake Channel Clips`, `expect-desc Fake Channel Clips, Channel on Fake Channel, Not followed`. The mirror: `desc More options`, `click Add member` again, then `tag link-picker-sub` (the only subscription left that matches the name).
- **Recent.** `expect-card Clip 1`, `expect-card Episode 2`, `expect-card Chapter 12`.
- **Continue.** Commands: `tag link-tab-member 1` (sr2), `card Episode 1, S1 E1`, `hover`, `desc Pause`, `key Escape` (shrinks the player to the mini player), `desc Close`, `expect Video · S1 E1`; then `tag link-tab-member 2`, `card Chapter 1`, `key Home`, `key Left`, `desc Close the reader`, `expect Comic · Vol. 1 Ch. 1 · p. 2/6`.
- **Copies.** Commands: `tag link-tab-recent`, `scroll Chapter 10.5`, `more Chapter 10.5`, `expect Play on Fake Sources`, `click Mark as read`; the mirror's copy shows the read mark under `tag link-tab-member 4` (`scroll Fixture Comic, Comic on Fake Sources` first: the tabs scroll away with the list), `click Arc 3`. Then `tag link-preference`, `click Prefer Fake Sources`, `expect Plays from Fake Sources`: the single 10.5 card turns to "Vol. 3 Ch. 10.5" and its menu offers `Play on Fake Channel`. The Feed follows the same preference: `scroll Show Chapters`, `desc Show Chapters`, `scroll Chapter 10.5` (a work's entries fold into one card; `tag feed-media-COMICS` shows a card per work instead).
- **Group.** Commands: `subscriptions`, `tag subs-more`, `click Manage groups`, `tag create-fab`, `fill Name|Fixture`, `scroll Ticking one puts its followed members in the group`, `tag media-link-row`, `click Save`, `click Feed`, `tag feed-filter-action`, `click Fixture`, `tag feed-filter-apply`. Shows S2 E1-2 and chapters 10, 10.5 (once), 11 and 12, and no clips.
- **Stored.** `media_link_members` has 4 rows (sr2 VIDEO, cm1 COMIC, fc-clips CHANNEL, fs-cm1 COMIC); `media_links.preferredSource` is `fake-sources`; `history` has `finished=1` for both `cm1-c10.5` and `fs-cm1-c10.5`; `feed_matches` holds the 10.5 pair with `preferred=1` on the mirror; `group_media_links` holds the Fixture group and `group_members` has no rows for it.
- **Proof.** `journeys/media-links.journey`.

## Gotchas

- Every work is titled "Fixture Comic", so tabs and picker rows share that text. Use `tag link-tab-member <n>` (member order: sr2, cm1, clips, mirror), `nth` and `more`, not `click Fixture Comic`. On Subscriptions, though, `click Fixture Comic` opens the media link, because it is the only row with that name once all three works are members.
- Add member's search field is prefilled with the link's name. `clear` empties it before `submit`.
- A card's More menu stays open and swallows the next click. Spend that click on something harmless (`tag link-tab-recent`).
- The source label differs by screen: Browse cards say "Fake Comics" (the source), while the link's tabs, Subscriptions and the preference menu say "Fake Sources" (the extension).
- Playback is the fake engine. A claim about real playback belongs to the user's test of a GitHub release.
