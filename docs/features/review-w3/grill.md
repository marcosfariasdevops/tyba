# Grill: review fixes, wave 3 (#411)

Items: #358, #359, #364, #368, #369, #382. The issue texts are the specs; decisions already recorded there:

- #369: NEW repos come unticked in the restore dialog (same-key stays ticked, different-key stays unticked). Amend ADR 0013.
- #369: a preset DoH resolver from a backup or a peer applies as today; a custom URL from a backup or a peer is held as pending until the user confirms it (showing the URL); a URL typed on this device needs no confirmation. Amend ADR 0024.

## Assumptions (no grilling round: nothing open changes a plan)

- #358 depends on the cursor work from #357 (merged in wave 2); it builds on that cursor.
- #368: a `tyba://pair` link not from the in-app scanner shows a confirmation "Pair with <name> at <address>?" before the server starts or dials. The hello before membership is known carries the device name only (ADR 0028).
- #368: unadmitted slots are capped per source IP; when full, the oldest unadmitted connection is evicted.
- #359: a device removal is recorded apart from its `sync_devices` row (a tombstone a rename/hello cannot undo); the planner picks the storage, with a migration if needed.
- #359: a session that ends in Bye or an exception within a short window counts as a failed dial for backoff (ADR 0102).
- #382 runs last, after the sync and player changes, so their new tests use the same virtual-time pattern. Tests never assert on wall-clock time.
- CI is the only gate: implementers run only the tests they changed, plus `:<module>:detekt` and `:<module>:lintAndroidMain` (or the module's Android lint task) when touching Compose or catch blocks.
