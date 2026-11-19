---
id: 001.1
title: Resumed download never mixes two files
wave: 001
depends_on: []
---

## Goal
A retried download that resumes `<base>.part` (or `.video.part` / `.audio.part`) must only append bytes from the same file. Today `fetchTo` sends `Range: bytes=<have>-` and trusts the answer: a different-size stream on retry either appends its bytes after the old ones, or answers 416, which is taken as "complete", and the row ends DONE with a corrupt file.

## Scope
In scope: `fetchTo` remembers the total size of the file it started, checks it on resume, and restarts from byte 0 when it cannot prove the server serves the same file. Applies to every `fetchTo` caller (single file, video/audio parts, subtitles). Temp sidecar files are cleaned up wherever `.part` files are.

Not in scope: manifest (HLS/DASH) downloads (`host.manifests.fetch`), checksums/ETags, any DB schema change, `ManagerTest.kt` (another sibling edits it; do not touch it).

## Files
- `core/src/commonMain/kotlin/download/Fetch.kt`
- `core/src/commonMain/kotlin/download/Artifact.kt`
- `core/src/commonMain/kotlin/download/Store.kt`
- `core/src/commonTest/kotlin/download/FetchTest.kt`
- `core/src/commonTest/kotlin/download/ArtifactTest.kt`

## Steps
1. In `Fetch.kt` add `internal fun totalFile(part: File): File = File(part.path + ".total")`: a sidecar holding the full size (decimal text) of the file being fetched into `part`.
2. Rewrite `fetchTo` (keep its public signature and KDoc, update the KDoc to describe the check) as at most two attempts:
   - `have = part.length()` if it exists, else 0; `known = totalFile(part).takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull()`.
   - If `have > 0 && known == null`: the part cannot be verified; delete `part` and the sidecar, set `have = 0` (no Range header).
   - Send the request (headers, plus `Range: bytes=$have-` when `have > 0`), then on the response:
     - `416` and `have > 0`: if `have == known` return `have` (truly complete). Otherwise delete `part` and the sidecar and restart from 0 (second attempt).
     - non-success: throw `IOException("HTTP <code> for <url>")` as today.
     - `206`: parse `Content-Range` (`bytes <start>-<end>/<total>`). If it is missing, unparseable, the total is `*`, `start != have`, or `total != known`: delete `part` and the sidecar and restart from 0 without reading the body. Otherwise append; progress total is `known`.
     - `200` (server ignored Range, or a fresh start): write from 0 (overwrite, as today). If `contentLength()` is non-null write it to the sidecar, else delete the sidecar.
   - Return the restart signal out of `execute { }` (e.g. return `-1L` or a sealed result) and loop at most twice; the second attempt has `have == 0`, so it cannot restart again. A 416 on a request without Range stays an HTTP error.
3. In `Artifact.kt`, delete the sidecars once their parts are consumed: `totalFile(v)` and `totalFile(a)` next to `v.delete(); a.delete()`; `totalFile(sub)` wherever `sub` is deleted or renamed; `totalFile(part)` after `part.renameTo(file)`.
4. In `Store.kt` `deleteFiles`, also delete `"$base.part.total"`, `"$base.video.part.total"` and `"$base.audio.part.total"` (extend the existing `listOf(...)`).
5. Update `FetchTest`:
   - `fullDownload`: also assert the sidecar holds `100000`.
   - `resumes`: write the sidecar (`100000`) before the call and answer with header `Content-Range: bytes 10-99999/100000` (use `headersOf(HttpHeaders.ContentLength to listOf(...), HttpHeaders.ContentRange to listOf(...))`).
   - `rangeNotSatisfiableMeansComplete`: write the sidecar `100000`; assert exactly one request.
   - New `resumeOfADifferentFileRestarts`: part has 10 bytes of `data`, sidecar `100000`; the mock answers a Range request with 206 and `Content-Range: bytes 10-49999/50000`, and a request without Range with 200 and a different 50 000-byte body. Assert the result equals the new body exactly and length 50 000.
   - New `rangeNotSatisfiableWithWrongSizeRestarts`: part has 10 bytes, sidecar `100000`; 416 for a Range request, 200 with full `data` otherwise. Assert the file equals `data`.
   - New `partWithoutKnownTotalRestarts`: part has 10 bytes and no sidecar; assert the request carries no Range header and the file equals `data`.
6. In `ArtifactTest` add a case with `Content-Length` set on the mock responses (Single and Separate) asserting no `*.total` file remains in `dir` afterwards.
7. Commit per step group (fetch logic + tests, cleanup + tests).

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*FetchTest*' --tests '*ArtifactTest*' --tests '*ManagerTest*' --tests '*StoreTest*' --offline -q
```
The new `FetchTest` cases `resumeOfADifferentFileRestarts` and `rangeNotSatisfiableWithWrongSizeRestarts` prove the fix.

## Risks
- Parts left by an older build have no sidecar and restart from 0 once: intended (they cannot be verified).
- The mock engine's `respond(String)` may not set `Content-Length`; tests that need a sidecar must set the header explicitly.
- Do not read the body before deciding to restart, or the bytes get written to the wrong offset.
