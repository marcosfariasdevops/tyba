# Plan #149: media links

Issue: #149 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/149)
Branch: `feat/149-media-links` (docs), then one branch per step below.
Decisions: [ADR 0071](../../docs/adr/0071-media-links.md) (supersedes 0027, amends 0040, 0066, 0070), and [ADR 0072](../../docs/adr/0072-media-graph-service.md) for the external ids this plan adds and the optional service that builds on them (#150, its own plan). Glossary: Media link, Copy, Suggested link, External id.

## Goal
The user joins channels and series of any source and type, followed or not, into one media link with one row in Subscriptions and one page: a Continue per series, a Recent tab merged by date, and a tab per member. Copies (the same video, or the same entry number in two series of one type) show, notify and count once.

## Prior art (UX only, no code)
- TachiyomiSY's "merge" joins one manga across sources and dedupes chapters by number with a source priority. That is the model for series copies here.
- AniList and MyAnimeList relations (adaptation, sequel, spin-off) show that adaptations are related but not the same thing. So an adaptation is never a copy, and progress is not mapped across types.
- Grayjay groups creators across platforms but does not dedupe their uploads. 0040 already does better here.

## Depends on
- #144 core (`ContentType.COMIC`, `EntryRef` names, page progress) for the anime+manga case. Steps 1 to 4 do not need it, because a video series and a podcast series already exercise mixed kinds.
- Dev's database version at the time (29 at writing, #144 may bump it). Take the next one.

## Steps
Core steps use TDD (`test-writer`, then `implementer`), handing each the behaviour below and the public interface.

1. [x] **ADR 0071, glossary, PRD** (this branch).
2. [x] **Core model** (`feat/149-media-links-core`).
   - Rename `LinkedCreator`/`LinkedMember`/`CreatorView`/`CreatorDao` to `MediaLink`/`MediaLinkMember`/`MediaLinkView`/`MediaLinkDao`, and `Creators.kt` to `MediaLinks.kt`.
   - Member key `MemberKey(source, kind: SubscriptionKind, refId)`. Leave room for a **reference member** (0072): no source, keyed by an external id, with a cached name, shown as "not on your sources" and never fetched. In this step only the type allows it; the service creates such members. The member row caches `name`, `avatar`, `url` and `type`, and has no FK to `subscriptions`. `MediaLinkView.members: List<MemberView>`, where `MemberView` is the member plus `subscription: Subscription?` (null means not followed).
   - API:
     - `Library.mediaLinks(): Flow<MediaLinks>` and `mediaLink(id)`.
     - `newMediaLink(a, b): Long`, `addToMediaLink(id, member)`, `removeFromMediaLink(id, key)`, `moveMember(id, key, to)`, `rename`, `setAvatar` and `setPreferredSource`.
     - `MediaLinks.of(key): List<MediaLinkView>`, since a member can be in several.
   - Rules:
     - At least two members.
     - Any mix of sources, kinds and types, and the same key at most once per media link.
     - Unsubscribing keeps the member. Removing a member prunes a media link left with one.
   - `subscriptionRows`: one `Linked` row per media link. A subscription in any media link has no `Single` row, and the filters pass a media link row when any member passes.
   - Database 30 also creates `group_media_links` and `external_ids` and rekeys `feed_matches` by `(linkId, source, itemId)`, so the feature takes one version (steps 2b to 4 add no migration).
   - Migration: copy `linked_creators`/`linked_members` into `media_links`/`media_link_members` (`kind` CHANNEL, name and avatar from the subscription), then drop the old tables. Export the schema JSON.
   - Backup format 3: `mediaLinks` with members (key, name, avatar, url, type, position), the avatar member and the preferred source. Drop `creators`.
   - Sync records: `media_links` and `media_link_members` in *Subscriptions and groups* (`Tables.kt`, `Renumber.kt`).
   - Tests:
     - rules (multi-membership, same source twice, unfollow keeps, remove prunes)
     - `subscriptionRows` with a subscription in two media links
     - migration from 29 (or the current version)
     - backup round trip
     - sync of a new media link between two libraries
2b. [ ] **External ids** (`feat/149-external-ids`, 0072).
   - `external_ids(localKey, scheme, id, origin: URL|EXTENSION|USER|SERVICE, confirmed)`. Local keys cover a media link member, a tracked work (0070) and an entry. It syncs with *Subscriptions and groups* and is in backup.
   - Ids from official URLs: a pure function from an item or channel URL to `scheme:id`, for YouTube channel and Twitch login first. Tests cover each URL shape.
   - API, the version after 1.26.0 (`extension-api`, beta: merge request): optional `Creator.externalIds` and `Series.externalIds` (`Map<String, String>`), runtime parsing, a harness call, and fake-channel declaring some.
   - `Library.externalIds(key)`, `setExternalId` (user, confirmed) and `removeExternalId`. 0070's planned tracker link table is not created; it uses this one.
   - `hashPrefix(scheme, id)` (first 5 hex of SHA-256), as a pure function with a test vector, ready for #150.
   - Tests: URL extraction, extension-declared ids stored with their origin, sync and backup round trip, and that nothing in this step touches the network.
3. [x] **Core copies** (`feat/149-media-links-copies`).
   - `feed_matches` primary key `(linkId, source, itemId)`.
   - `rematchCreators` becomes `rematchMediaLinks`. Channel pairs keep 0040's video rule. Series pairs of the same type on different sources match by `EntryRef.number`, at most one per source per group. Members on the same source, and mixed kinds or types, never match.
   - The Feed query hides an item when any of its matches is not the preferred copy. Media link reads apply only their own link.
   - Progress sharing: video copies share position and finished as now. Series-number copies share only the finished mark (`recordProgress` and Mark watched).
   - Not news: a new entry matching a known copy in a media link is kept out of notifications and Updates.
   - Tests:
     - series match by number across sections
     - same-source members do not match
     - an item in two media links
     - finished shared but position not shared for a series copy
     - Feed hiding
     - no notification for a copy
4. [ ] **Core groups and stats** (`feat/149-media-links-groups`).
   - `group_media_links(groupId, linkId)` in sync and backup. The group read path adds the followed members of ticked media links. Bans win, and rules ignore media links.
   - Remove the implicit pull of 0027 (`GroupDraft` ticking a creator's subscriptions together). OPML export expands ticked media links.
   - Watch stats (`WatchSessions.kt`): a subscription counts under its oldest media link. Add `mediaLinkTotals(id)` that counts each session once.
   - Tests:
     - a ticked media link brings its members in
     - a ticked subscription does not pull its media link
     - a ban wins
     - stats percentages sum to 100 with a subscription in two media links
5. [ ] **Core suggestions** (`feat/149-media-links-suggest`).
   - `CreatorMatching.kt` becomes `LinkSuggestions`. Channel pairs stay as 0040. Series pairs are followed series with similar titles (0040's title rule), on any sources, and of different types when on the same source. Same-type evidence counts the shared entry numbers.
   - Dismissed pairs keep their pref. A pair whose two members already share a media link is not suggested.
   - Tests:
     - an anime and a manga with the same title are suggested
     - two copies with shared numbers are suggested with that evidence
     - a dismissed pair is not suggested again
     - same source and same type is not suggested
6. [ ] **Core page read model** (`feat/149-media-links-page`).
   - `Library.mediaLinkPage(id): Flow<MediaLinkPage>` with:
     - `continues` (one per series member with history, through the 0067 path)
     - `recent` (followed members' feed items, plus the first page of each unfollowed member fetched through `channelInfo`/`seriesInfo` caches, deduped with the same pure match function, Distractions applied)
     - `members` in order, each with error state
   - Opening the page refreshes unfollowed members' cached name and avatar.
   - `followMember(id, key)` subscribes (channel or series follow path).
   - Tests:
     - Recent merges a followed and an unfollowed member
     - Continue per series
     - a failing unfollowed member shows its error without hiding the rest
7. [ ] **UI** (`feat/149-media-links-ui`, M3 adaptive, same pattern as the other list-detail pages).
   - **Add to media link…** in the menus of subscription rows, channel pages, series pages and Browse channel and series cards. The picker is a filterable list of media links plus *New media link*. The new flow picks from subscriptions or searches across sources, prefilled with the title.
   - The media link page replaces `CreatorScreen`:
     - a header with member chips and actions
     - a Continue row
     - `PrimaryScrollableTabRow`: Recent, then one tab per member, reusing the channel and series page bodies
     - Edit members (reorder, remove, follow or unfollow)
   - Subscriptions rows show members' source and type icons. Group editor rows for media links. Suggested links show series evidence.
   - Strings in every locale, including "Media link".
8. [ ] **Fixture** (`harness/fixtures/fake-channel`): a second source with a mirror of the comic work (overlapping chapter numbers, some missing on each side), a clips channel on the first source, and a video series titled like the comic work.
9. [ ] **Verify** with verify-tyba:
   - make a media link of the series, its comic and the clips channel, one of them unfollowed
   - Recent shows all three
   - Continue per series
   - the mirror's chapters show once, from the preferred source, and finishing one marks the other
   - the suggestion for the same-titled series appears
   - a group with the media link ticked shows its members' items
10. [ ] **Manual test list** for the user (Flatpak), consolidated at the end.

## Acceptance
- `./gradlew :core:jvmTest` is green, with the tests listed in each step.
- The verify-tyba journey of step 9 passes on desktop.
- No `LinkedCreator` or `linked_creators` is left in code, strings or docs, except ADRs 0027 and 0040 and the migration.

## Out of scope
- Mapping progress across an adaptation (anime episode to manga chapter).
- Joining the tracked rows of two copies (left to a tracker link, 0070).
- Next entry across copies (the player stays on the playing series' source).
- Member roles (main, clips, adaptation) as labels. With #150 they come from the service's typed relations.
- Everything that talks to the media graph service (lookups, search, the tracker account, proposals, coverage, people pages): #150.
