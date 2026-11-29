# Grill: fix-batch (#423)

Issue texts: `issues.md` in this directory (#361 #395 #360 #421 #396 #397 #398 #399 #391 #384 #420).

## Decisions (user, 2026-11-29)

1. #361 history retention vs selective sync: retention is local to each device. Rows HistoryRetention deletes are not logged as sync deletes (no tombstone), so they never delete history on another device.
2. #361 tombstone expiry for a type left off longer than the tombstone lifetime (90 days): when such a type is turned back on, the device drops trust in its local copy of that type and does a full re-pull of it from a peer that stayed in sync, so rows deleted meanwhile stay deleted. Update the sync ADR (0028/0031) text that describes expiry.
3. #391: the Browse View (density) choice applies on the screen that shows the button: Browse home shelves and the source page, for every content type including Comics. The button stays where it is.
4. Waves: 001 = #361, #360, #421 (parallel); 002 = #395 (depends on #361) plus #396, #397, #398, #399, #391; 003 = #420 (touches Handoff.kt after #360) and #384.
5. #384: if the cause is the environment (locale, fonts, timing), fix the test (pin locale, waitUntil, etc.) without changing LinkedText behaviour.

## Assumptions

- #399 follows the issue's Behaviour section as written (compact height window: no pane margins or rounded frame on the player page).
- #421: a malformed link shows "This pairing link is not valid" (new string resource, every locale file the repo keeps in sync) and starts no pairing server.
- Each item closes its issue with `Closes #<n>` in its last commit.
