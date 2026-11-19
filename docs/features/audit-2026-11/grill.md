# audit-2026-11: grill

Source: a whole-repo audit (2026-11-18). The user asked to implement findings 1-8 as written. No grill round: each finding already names the defect, the case and the fix; the questions that would change a plan are settled by the assumptions below.

## Findings to implement

1. **Resumed download mixes two files and is marked DONE** (`core/src/commonMain/kotlin/download/Fetch.kt:29-37`, `download/Artifact.kt:22-26`). A retry re-resolves streams and resumes `<base>.part` with a Range request. Nothing checks the retry serves the same file: a different-size stream either appends its bytes after the old ones, or answers 416, which line 34 treats as complete. Fix: keep the total size of the first response (`setProgress` already stores `totalBytes`; or a sidecar), compare with the total in `Content-Range` on resume, accept 416 as complete only when `part.length()` equals the known total; on mismatch delete the part and restart from 0. Applies to the single file and to the video/audio parts. Test in `FetchTest`.
2. **Grants outlive uninstall** (`extension/Repos.kt:80-82`, `extension/Manual.kt:94-95`, `extension/Repos.kt:132`). `grants` has no FK to `extensions`, so `uninstall` and `removeRepo` (cascade deletes extensions) leave grants; a later unsigned install with the same id gets them without a prompt. Fix: delete grants in `uninstall`; in `removeRepo`, delete grants of each extension from that repo (`installedFrom`); in `installUnsigned` with `existing == null`, delete grants for that id. Keep restore behaviour (backup grants apply to a later repo install). Test next to `ManualTest`.
3. **Downgrade offered as update** (`ui/src/commonMain/kotlin/ExtensionSettings.kt:158`, `extension/Repos.kt:61-77`). UI compares versions with `!=`; `install()` never compares. Fix: `install()` refuses `semver(new) < semver(installed)` with `ExtensionRejected`; UI offers only strictly newer (make a public comparison helper in core, e.g. `isNewerVersion(a, b)`). Test in `ReposTest`/`TrustTest`.
4. **Feed reload on every write, table never pruned** (`download/Manager.kt:152`, `download/Rules.kt:118`, `library/Feed.kt:47,67`). `queueAlwaysArchive` runs over the whole feed + downloads + subscriptions on every feed write even when no subscription has always-archive. Fix: return early when no subscription has `alwaysArchiveSinceMillis`; at the end of `refresh()`, delete feed items with `fetchedAtMillis < now - 90 days`. Remove or update the `shortcut:` comment about pruning. Tests in `ManagerTest`/`FeedTest`.
5. **Long Retry-After shows as "timed out"** (`extension/RateLimit.kt:43-50,63-66`). `nextAt` takes the raw Retry-After (e.g. 3600 s); calls wait and hit the 30 s call timeout. Fix: in `acquire` (or `RateLimitedHttp`), when the wait exceeds `CALL_TIMEOUT_MILLIS`, throw `ExtensionRejected("rate limited by <host>; try again in N min")` at once. Test in `RateLimitTest`.
6. **Repo list ignores a changed key** (`ui/src/commonMain/kotlin/ExtensionSettings.kt:100-112`). The trusted-repo listing uses `previewRepo(...).index` without checking `.key`; a `Mismatch` repo still lists extensions. Fix: skip that repo's extensions and show the existing `ext_key_mismatch` note (with the repo host) instead.
7. **Zip total size uncapped** (`extension/Manual.kt:60-67`). `unzip` caps each entry at 16 MB but not the sum. Fix: one running total, reject over `MAX_BYTES`. Test in `ManualTest`.
8. **Duplicate host check** (`extension/Chat.kt:81-85`, `extension/Http.kt:33-37`). Extract one `hostAllowed(host: String, domains: List<String>)` in `Http.kt`, used by both `isAllowed` and `isAllowedChatUrl`. Existing tests must stay green.

## Assumptions

- Prune window for feed items: 90 days by `fetchedAtMillis`. History, playlists and downloads are separate tables, so nothing the user saved is lost.
- No DB schema change unless a fix truly needs one (prefer existing columns; a schema change needs a Room auto-migration and a new schema JSON).
- New user-visible strings get all three locales (en, pt-BR, zh-CN).
- Acceptance per feature: the relevant `./gradlew :core:jvmTest --tests ...` (or `:ui:` for UI) plus `sh scripts/check.sh` for the wave.
