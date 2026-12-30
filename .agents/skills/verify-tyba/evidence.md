# Evidence

`build/verify/<run>/` holds `journey.txt` (a copy of what ran), `transcript.txt` (one line per step with ok/FAIL and timing), the PNG and tree pairs, `final.png`, `final.tree.txt`, `gradle.log`, and `library.db` (plus `-wal` and `-shm`; keep the three together). A journey with `frames`, `fling`, `turns` or `heap` also writes `perf.txt`: the first composition's time, each `heap`, and per label the frames, total wall time, the UI thread's CPU time, worst, 95th percentile and frames over 16 ms. The perf journeys (`journeys/perf-*.journey`) time tab switches, the Feed and History scrolls, the reader and opening the player; [performance](../../../docs/performance.md) has the method and the current numbers. Run one at a time; the CPU time is steadier than the wall time on a shared machine. `JOURNEY_JFR=1 journey.sh …` also records the steps with JFR into `journey.jfr` (read it with `jfr view hot-methods` or `jfr print --events jdk.NativeMethodSample`).

Side effects: query the library the journey left behind, read-only:

```sh
python3 -I .agents/skills/verify-tyba/scripts/sql.py build/verify/<run> "SELECT name FROM sqlite_master WHERE type='table'"
```

Proof standards:
- Drive the user's path: what they click, starting from where they would start. Never use internal setters, `e.graph.*` calls or test-only routes.
- Capture the action and the result: a `shot` before the decisive click and one after it, not just the final screen.
- Re-observe a mutation from a second view (subscribe in Browse, then find it in Subscriptions) **and** in `library.db` (`subscriptions`, `group_members`, `playlist_items`, `settings`, …).
- Look at the PNGs yourself before you claim anything. A PASS only means every target appeared.
- The fake engine, download host, offline start-up and, under `seed first-run`, the offline official repo are the only stand-ins, and each sits at a production boundary: mpv, the filesystem and muxer, the network. A claim about playback, real downloads or a live source needs the live path or the user's test of a GitHub release, so say that, and do not count a journey as proof of it.
- Live screenshots (`live.sh shot <name> <label>`) capture the **active** window. Check that the PNG shows Tyba before you cite it.
