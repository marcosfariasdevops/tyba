---
id: 001.3
title: Disliked built-in playlist, mutually exclusive with Liked; dislike in the player and the item menu
wave: 001
depends_on: []
---

## Goal
Grill feature 5 / Q6. Add a third built-in playlist `DISLIKED` ("Disliked") that works like Liked. Like and dislike are mutually exclusive: adding an item to Disliked removes it from Liked, and adding it to Liked removes it from Disliked, whichever path adds it (the like/dislike buttons or the "Save to playlist" dialog). The player gets a Dislike button next to Like, the item menu a Dislike entry next to Like, and the Library's Playlists section lists Disliked.

## Scope
In: the enum value, ordering of built-ins, the exclusivity rule in core with tests, the player action, the item menu entry, the playlists section label and icon, strings.
Not in: the Return YouTube Dislike count (001.4 adds the integration, 002.3 shows the count), any change to `Backup.kt` (it serialises the enum by name, so DISLIKED round-trips with no code change), a database migration (Room stores the enum by name as TEXT; a new value needs no schema change; do not bump the DB version).

## Files
- `core/src/commonMain/kotlin/library/Entities.kt`
- `core/src/commonMain/kotlin/library/Playlists.kt`
- `core/src/commonMain/kotlin/library/PlaylistDao.kt`
- `core/src/commonTest/kotlin/library/PlaylistsTest.kt`
- `ui/src/commonMain/kotlin/PlaylistsSection.kt`
- `ui/src/commonMain/kotlin/player/PlayerActions.kt`
- `ui/src/commonMain/kotlin/Media.kt` (only `ItemMenu`)
- `ui/src/commonMain/composeResources/values/strings_playlists.xml`

## Steps
Context: read `core/src/commonMain/kotlin/library/Playlists.kt`, `PlaylistDao.kt`, `Entities.kt` (`BuiltinPlaylist`, `Playlist`), `core/src/commonTest/kotlin/library/PlaylistsTest.kt`, `ui/src/commonMain/kotlin/player/PlayerActions.kt`, `ui/src/commonMain/kotlin/Media.kt` (`ItemMenu`), `ui/src/commonMain/kotlin/PlaylistsSection.kt` (`playlistLabel`, `PlaylistRow`). `:core` uses explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Entities.kt`: `public enum class BuiltinPlaylist { LIKED, DISLIKED, WATCH_LATER }`.
2. `Playlists.kt`:
   - `builtinNames` gains `BuiltinPlaylist.DISLIKED to "Disliked"`. `ensureBuiltins()` already inserts every entry (idempotent through the unique index), so existing databases get Disliked on the next read.
   - Fix the doc comment of `playlists()`: built-ins first (LIKED, DISLIKED, WATCH_LATER).
   - Exclusivity, in the private `add(id, item)` helper (it runs inside a transaction and is used by both `addToPlaylist` and `toggleBuiltin`, so the "Save to playlist" dialog is covered too): look up `db.playlists().get(id)?.builtin`; when it is `LIKED` the opposite is `DISLIKED` and vice versa; if the opposite built-in exists (`db.playlists().builtin(opposite)`), `deleteEntry(opposite.id, item.source, item.itemId)`. Add a `// why:` comment: like and dislike are mutually exclusive (grill Q6).
3. `PlaylistDao.kt`: both `observe()` and `list()` order by `builtin IS NULL, builtin, createdAtMillis, id`, which sorts built-ins alphabetically by enum name (DISLIKED would come first). Replace `builtin` in the ORDER BY with `CASE builtin WHEN 'LIKED' THEN 0 WHEN 'DISLIKED' THEN 1 WHEN 'WATCH_LATER' THEN 2 ELSE 3 END` so the order is Liked, Disliked, Watch later, then user playlists oldest first.
4. `PlaylistsTest.kt`:
   - `builtinsExistOnFirstRead`: expect `listOf(LIKED, DISLIKED, WATCH_LATER)`, counts `listOf(0, 0, 0)`, `list().size == 3`.
   - New `likeAndDislikeExclude`: like `a` -> `{LIKED}`; `toggleBuiltin(DISLIKED, a)` returns true and `builtinsContaining(a)` is `{DISLIKED}`; `toggleBuiltin(LIKED, a)` -> `{LIKED}`; WATCH_LATER is untouched by either (add it first and check it stays); `addToPlaylist(builtinPlaylist(DISLIKED).id, a)` also removes it from Liked; a user playlist is unaffected by both.
5. `strings_playlists.xml`: add `playlists_disliked` "Disliked", `playlists_dislike` "Dislike", `playlists_undislike` "Remove from Disliked".
6. `PlaylistsSection.kt`: `playlistLabel` maps `DISLIKED -> playlists_disliked`; `PlaylistRow`'s empty-artwork icon maps `DISLIKED -> Icons.Default.ThumbDown`. Both `when`s are exhaustive, so the build fails until these are added.
7. `PlayerActions.kt`: `val disliked = BuiltinPlaylist.DISLIKED in builtins`; insert right after the Like action:
   `Action(if (disliked) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown, if (disliked) Res.string.playlists_undislike else Res.string.playlists_dislike, true) { toggle(BuiltinPlaylist.DISLIKED, Res.string.playlists_disliked) }` (imports `androidx.compose.material.icons.filled.ThumbDown`, `androidx.compose.material.icons.outlined.ThumbDown`). Keep the `Action` class as it is (002.3 extends it).
8. `Media.kt`, `ItemMenu` only: after the Like entry add the Dislike entry the same way (`DISLIKED in builtins`, ThumbDown filled/outlined, `toggleBuiltin(BuiltinPlaylist.DISLIKED, item)`), and update the KDoc line of `ItemMenu` ("channel, like, dislike, watch later, ..."). Touch nothing else in `Media.kt`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*PlaylistsTest*' --tests '*BackupTest*' --tests '*MigrationTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:compileKotlinJvm :ui:compileAndroidMain
grep -q 'LIKED, DISLIKED, WATCH_LATER' core/src/commonMain/kotlin/library/Entities.kt
grep -q 'playlists_disliked' ui/src/commonMain/composeResources/values/strings_playlists.xml
grep -q 'BuiltinPlaylist.DISLIKED' ui/src/commonMain/kotlin/player/PlayerActions.kt
grep -q 'BuiltinPlaylist.DISLIKED' ui/src/commonMain/kotlin/Media.kt
grep -q 'BuiltinPlaylist.DISLIKED' ui/src/commonMain/kotlin/PlaylistsSection.kt
git diff --quiet dev -- core/schemas
```

## Risks
- `Media.kt` is shared with 002.1 (thumbnails) in a later wave; keep this plan's edit inside `ItemMenu`.
- `PlayerActions.kt` is extended by 002.3 (dislike count); keep the `Action` list structure so the count can be attached to the Dislike action.
- If Room's schema export changes (`core/schemas/...`), something other than an enum value was altered: the last acceptance line catches that. The CASE in ORDER BY is a query change only.
- `docs/features/ui/navigation.md` says "Playlists lists Liked and Watch later first"; 003.1 updates the docs, not this plan.
