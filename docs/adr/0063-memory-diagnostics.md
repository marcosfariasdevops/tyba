# 0063: Memory diagnostics kept on the device

Status: accepted, 2026-11-23. Builds on the crash reports (Settings › About). Issues #136, #135.

## Context
Native memory grows on the desktop while the Java heap stays small (#135), and the measurements so far come from a VM without a GPU, where Skia and mpv draw in software. Telling the app's own growth from the VM's needs the same numbers from real hardware, gathered by someone who is not at a terminal with `jcmd` and `/proc`.

## Decision
- **Settings › About › Diagnostics** replaces the Crash reports row and holds two pages: Crash reports, as before, and **Memory**.
- **A sample every 10 s, always on**, on every platform: `/proc/self/status` where there is one (Linux, Android: resident size and its anonymous, file and shared parts, peak, swap, threads), the Java heap, and the platform's own figures: on the desktop memory outside the heap, direct buffers and, on Windows and macOS, the process size from the OS; on Android PSS by kind (graphics included) and the native heap.
- **Markers** in the same history: app start, the screen opened (the route's name only), playback opened and closed, the first video frame with mpv's decoder, Media3's video decoder, Android's trim requests, and a marker the user adds.
- **Setup facts** for the report: version, OS, Flatpak or not, JVM and its flags, CPUs, RAM, the GPU vendor and driver from `/sys/class/drm`, Compose's render API, mpv's hardware decoding.
- **Stored in `<data dir>/diagnostics/memory.log`**, about 6 hours (2500 entries), one text line each, so a run that ended (or crashed) is still there at the next start.
- **Copy report** gives a short text for an issue: this run's figures (now, min, max), each marker with the resident size before it and the most within a minute after, and one row a minute for 90 minutes. **Share/Save** writes the whole history.
- **Native memory tracking** is a switch on the desktop: it leaves `diagnostics/native-tracking`, and the Flatpak and portable launchers add `-XX:NativeMemoryTracking=summary` at the next start when it is there. Each sample then carries the JVM's committed total and its larger categories, and `outside-jvm` (resident minus that total) estimates what the native libraries hold. The runtime image gains `jdk.management` for the DiagnosticCommand MBean this reads, and `jdk.jfr`, without which JDK 25 lists only `jfrConfigure` on that MBean. The Flatpak launcher skips AOT training in a session with tracking on, since JDK 25 crashes in the NMT summary while it records (ADR 0035).
- **Nothing leaves the device** unless the user copies or exports it, as with crash reports.

## Alternatives
- **Behind a switch.** A sample costs a file read and a short append every 10 s; the run worth reading is usually one nobody planned to record.
- **NMT always on.** It costs memory and some speed in every run for a split only a memory investigation needs.
- **A separate diagnostic build.** It drifts from what users run and needs a rebuild for each question.

## Consequences
- A report from any machine shows the render path and decoder next to the numbers, so a VM's figures are not taken for a real machine's.
- The native installers' launchers (MSI shortcut, jpackage packages) start the JVM themselves and ignore the NMT switch; the page says when a restart has not applied it.
- The runtime image grows by `jdk.management` and `jdk.jfr`.
- After an update, a session with tracking on starts without the AOT cache; the next session without tracking trains it.
