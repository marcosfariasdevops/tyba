# Grill: open-issues batch (#273)

The user asked to start all open issues at once and did not want another round of questions; the issue texts on the forge are the spec. Grilling was skipped; the points below are assumptions the planner applies.

## Assumptions

- Paths in the issue texts predate the module rename: `core/` is now `sharedLogic/`, `ui/` is now `sharedUI/`. Line numbers may have moved; locate code by name.
- #253, #251, #250, #252, #224: implement as each issue's own Plan section says. Tests first where the issue lists tests.
- #252: if `HistoryEntry` lacks the series id, add it with a Room migration (schema export updated).
- #250: per-type scale defaults music POINT_10, comics STARS_5, others POINT_10; an existing user-set global value seeds every type once. Use `pref`/`set`/`rememberPref`, no forwarding functions.
- #182: split into several plans across waves (e.g. OAuth login + Settings › Integrations per service; write-only push sync using the #173 stored records; "Link to AniList/MyAnimeList" action). Client ids come from `local.properties` / CI properties (e.g. `anilist.clientId`, `mal.clientId`); none are registered yet, so the code must build and its tests pass without them (feature hidden or disabled when the id is missing), and the HTTP side is tested against a fake server, no live calls. Read ADR 0070 and ADR 0072 first; a contradiction needs a new ADR.
- #271: the machine has /dev/kvm and an Android SDK at `sdk.dir` in local.properties but no system images. Use a Gradle managed device for the generator; generating and committing `baseline-prof.txt` is part of the plan if the managed device runs here, otherwise the module, journey and benchmarks land and generation is left as a documented step. Acceptance must not require the emulator.
- #269 / #259 (flaky MediaLink tests) are out of this batch; a separate agent fixes them on PR #270.
- UI follows Material 3 adaptive guidelines, same patterns as existing screens.
- Gradle: run as `flock /tmp/tyba-gradle.lock ./gradlew ...` (machine ~12 GB; at most two builds at once). Acceptance commands should be targeted module tests (e.g. `./gradlew :sharedLogic:jvmTest --tests ...`), not the full gate; CI runs the full gate.
