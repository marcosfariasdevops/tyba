---
id: 001.5
title: ItemStatusTest waits for the combine instead of reading a stale cached value
wave: 001
depends_on: []
---

## Goal
`fb verify deepening-2 001` fails on `dev`: `ItemStatusTest.doneDownloadIsDownloaded` fails at line 36 (4 of 4 runs on `dev`). The test upserts one row per `DownloadStatus` for the same item into one library. After the DONE row, the shared cached flow still holds `downloaded = true`, and `first()` for the next (non-DONE) status reads that stale value before the combine has seen the new row. The production lookup is fine; the test reads too early.

## Scope
In scope:
- `core/src/commonTest/kotlin/library/ItemStatusTest.kt`: rewrite `doneDownloadIsDownloaded` so each assertion waits for the flow to reflect its own write.

Not in scope:
- Any change to `ItemStatus.kt` or `Library.kt`.

## Files
- `core/src/commonTest/kotlin/library/ItemStatusTest.kt`

## Steps
1. In `doneDownloadIsDownloaded`, give each status its own item id (`"i-$s"`), so no earlier row's value can leak into a later assertion; extend the `download(...)` helper with an `id` parameter defaulting to `"i"`.
2. For the DONE status: wait with `first { it.downloaded }` as today.
3. For a non-DONE status: after upserting it, also upsert a DONE row for a sentinel item (`"sentinel-$s"`) and wait until the sentinel shows `downloaded` (`lib.itemStatus("s", "sentinel-$s").first { it.downloaded }`). The combine has then seen the non-DONE row too; assert `lib.itemStatus("s", "i-$s").first().downloaded == false` with the status as the message.
4. Run the test 5 times with `--rerun`; all must pass.
5. Commit: `test(core): ItemStatusTest waits for the lookup to see each download row`.

## Acceptance
```
for i in 1 2 3 4 5; do ./gradlew -q :core:jvmTest --tests '*ItemStatusTest*' --rerun || exit 1; done
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
```

## Risks
- If the sentinel row and the tested row land in separate combine emissions, the sentinel's emission still comes after the tested row's write, so the later value includes both: the wait is sound.
