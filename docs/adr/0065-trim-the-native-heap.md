# 0065: Trim the native heap every 30 s on the desktop

Status: accepted, 2026-11-23. Issue #135. Builds on ADR 0063 (memory diagnostics).

## Context
On the desktop the Java heap stays at 40-120 MB while the resident size climbs past 1.2 GB and stays there after playback closes. Four runs of the Memory page on real hardware (Intel GPU, 16 CPUs, Flatpak) split it:
- Browsing alone took the memory outside the JVM from about 320 to 620 MB; a video added about 300 MB more, and closing it gave nothing back (1294 MB six minutes later).
- With `-XX:TrimNativeHeapInterval=30000 -Xlog:trimnative`, each trim returned 3-230 MB (about 70 MB on average), 50-120 MB while browsing and 230 MB right after playback closed, at 4-23 ms each, with swap flat. The resident size then settled at about 780 MB.

So most of the growth was glibc holding on to freed memory, in the arenas of threads that come and go (mpv's decoder threads, QuickJS runs, image decodes), not a leak. `MALLOC_ARENA_MAX=2` (#135) moved the same memory into fewer arenas without returning it.

## Decision
- The desktop app starts with `-XX:TrimNativeHeapInterval=30000`, in the Compose `jvmArgs`, so the Flatpak and the jpackage installers carry it. HotSpot calls `malloc_trim` on its own thread every 30 s.
- The memory report shows swap and resident plus swapped in its timeline, since a page the kernel swaps out leaves the resident figure without being freed (one run on zram looked like a 550 MB release that was half swap). A marker's jump ends at the next marker.

## Alternatives
- **jemalloc via `LD_PRELOAD`.** Returns memory on its own, but adds a native library to every package and its build, for what one JVM flag does.
- **`MALLOC_ARENA_MAX` or `MALLOC_TRIM_THRESHOLD_`.** The first was measured and does not return the memory; both are environment variables each launcher would have to set.
- **Trim on events (playback closed, screen change).** Needs a native call from Kotlin and misses the churn while browsing, which is half the growth.

## Consequences
- Linux builds give freed native memory back within 30 s; the cost is a few ms of a background thread every 30 s.
- Only glibc can trim: on Windows and macOS HotSpot turns the flag off and logs a warning line at start. `scripts/package/portable.sh`, which builds only those two, leaves it out.
- The about 400 MB native and 380 MB JVM baseline that remains is not growth; shrinking it (Skia's caches, decoded images, metaspace) is separate work.
