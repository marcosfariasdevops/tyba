# Spike result: libmpv in Compose Desktop, inside a Flatpak

**Verdict: PASS.** Compose Multiplatform Desktop (JVM 21) plays video through libmpv, drawn inside the Compose window with Compose UI on top, all running under `flatpak run` with tight permissions. All three criteria pass. Separate audio and video only stay in sync when they are joined with an **EDL**, not with `audio-files` (see risk 1).

Run date: 2026-11-17. Machine: a Fedora 45 VM (i7-13620H, virtio GPU with no 3D, so no hardware decode), GNOME Wayland, with the app on XWayland.

## Results (`flatpak run`, final run in `evidence/run.log`)

| # | Stream | Result | Evidence |
|---|---|---|---|
| 1a | Separate video-only and audio-only MP4 URLs (GPAC on-demand vectors, H.264 1280x720 + AAC), joined with an **EDL** (`edl://!new_stream;…`, the same method mpv's ytdl_hook uses) | **PASS** | time-pos advanced 8.00 s in 8 s, max \|avsync\| 0.005 s, seek to 300 s landed at 303.9 s, 5 dropped frames |
| 1a′ | Same two URLs via `audio-files` (`change-list audio-files append`) | FAIL (diagnostic) | Starts **7.4 s out of sync** (avsync 7.47, then video catches up at about 1.65x). After a seek it is in sync (\|avsync\| < 0.0002). It reproduces when warm and is deterministic. |
| 1b | DASH `.mpd` (Akamai `bbb_30fps.mpd`, mpv picked 3840x2160 H.264 + AAC 48 kHz) | **PASS** | advanced 8.07 s, max \|avsync\| 0.046 s, seek to 317 s landed at 320.1 s. Frame drops: 0 on a quiet VM, 102 under load (4K software decode) |
| 2 | Live HLS (Unified Streaming live demo, `scte35.isml/.m3u8`, 720p25 + AAC) | **PASS** | advanced 8.04 s, max \|avsync\| 0.002 s, demuxer-cache-duration about 9 s, 13 dropped frames. No seek (live) |
| 3 | Podcast MP3 (newest NPR Planet Money enclosure from its RSS feed, served through podtrac/swap.fm tracking redirects) | **PASS** | advanced 8.02 s, mp3 44.1 kHz, seek to the midpoint of a 2671 s file worked |

The first live test stream (Akamai `cph-p2p-msl…/2000341`) is dead: its variant playlist returns 404. Unified Streaming's live demo replaced it.

Evidence in `evidence/`:
- `run.log`: properties every second. The `SPIKE [...]` lines carry time-pos, avsync, frame-drop-count, demuxer-cache-duration, video-params, audio-params and hwdec-current.
- `<case>-mpv.png`: mpv `screenshot-to-file … video` taken through the render API.
- `<case>-window.png`: a host capture of the Compose window (ImageMagick `import` of the XWayland window). It shows the video inside the window with a Compose `Text` overlay drawn on top.

## Approach

- **Binding: `mpv_kmp` 0.1.0** (`com.guyuuan.kmp.mpv:core` and `:compose` from Maven Central). It is JNA over the libmpv client and render API. It is usable, with one bug to work around (below). Its Gradle plugin is **not** used: that plugin only copies the *host's* libmpv, and the Flatpak builds its own.
- **Embedding: the render API in software mode** (mpv_kmp's default on desktop). libmpv renders `bgr0` straight into a Skia bitmap, which a Compose `Canvas` draws. It is a normal Compose node, so overlays, clipping and z-order just work. No `wid`, no separate window, no heavyweight AWT canvas. mpv_kmp also has a hardware mode (a JOGL `GLCanvas` inside `SwingPanel`), which was not tested here because the VM has no GL.
- **libmpv in the Flatpak:** flatpak-builder modules against `org.freedesktop.Platform//26.08`:
  - libass 0.17.5
  - libplacebo v7.387.0 (OpenGL, no Vulkan)
  - mpv v0.42.0 (`-Dlibmpv=true -Dcplayer=false`, no Lua or JS)
  - **FFmpeg comes from the runtime**: 8.1.3, the full build through the `codecs-extra` extension, with dash, hls, h264, hevc, vp9, av1 (dav1d), aac, opus, mp3 and https. Nothing extra had to be built for codecs.
- **App:** `gradle createDistributable` (a jpackage app image with a jlink'd JRE) is copied into `/app/tyba`. JNA loads `/app/lib/libmpv.so` through `-Dmpv.kmp.native.dir=/app/lib`.

**libmpv version:** mpv v0.42.0 (client API 2.6), FFmpeg 8.1.3, libplacebo 7.387.0.

**Size:** `.flatpak` bundle 56 MB, installed 142 MB:
- 82 MB is the jlink'd JRE.
- 56 MB is the app jars. About 6 MB of that is JOGL/gluegen natives for 9 platforms, pulled in by mpv_kmp. Skiko is most of the rest.
- libmpv, libplacebo and libass together are about 3.8 MB.

**Permissions (finish-args):** `--share=network --socket=pulseaudio --device=dri --socket=x11 --share=ipc`. No filesystem access. Screenshots go to the app's own `~/.var/app/<id>/data`.
- `--socket=x11`, not `fallback-x11`: JDK 21 AWT is X11-only, and `fallback-x11` would hide X11 on a Wayland session.
- No `--socket=wayland`: nothing would use it.

**CPU** (whole JVM, % of one core, software decode, render scaled to a 1270x690 window): 720p25 live HLS 54–64%, 720p25 separate A/V 59–90%, **4K30 DASH 108–133%**, MP3 4–12%.
- A real 1080p stream was not measured. Expect somewhere between the 720p and 4K figures.
- The software path costs an extra RGB conversion and copy per frame on the CPU, on top of decoding.

## Problems found and fixed

1. **mpv_kmp's locale bug on Linux:** it calls `setlocale(4, "C")`. Category 4 is `LC_NUMERIC` on macOS but `LC_MONETARY` on glibc, so `mpv_create` refuses to start ("Non-C locale detected"). The fix is `forceCNumericLocale()` in `Main.kt`, which calls `setlocale(1, "C")` through JNA before the player is created. Worth an upstream fix.
2. `audio-files` is a `:`-separated path list, so setting it to a URL splits at `https:`. Use `change-list audio-files append`, or better, an EDL.
3. mpv 0.42 needs libplacebo ≥ 7.387. Without Lua the `ytdl` option does not exist, so don't set it.
4. On XWayland, `java.awt.Robot` captures the root window, which is black. Window screenshots are taken from the host with `import -window <title>`.

## Caveats and risks for the real app

1. **Separate A/V must use an EDL.** Plain `audio-files` with remote URLs starts about 7 s out of sync, deterministically with this pair. Extensions that return separate streams should be turned into an `edl://` URL. That is what mpv's own ytdl_hook does for YouTube. Re-test with DASH-style on-demand files at real YouTube bitrates.
2. **No GPU path was proven.** Two things here are VM limits, not Flatpak limits:
   - Skiko logs "Cannot create Linux GL context" and falls back to software rendering.
   - mpv's `hwdec-current=no`.
   On real hardware, test: VA-API hwdec with `--device=dri` (mpv_kmp defaults to `hwdec=auto-copy`), Skiko on OpenGL, and mpv_kmp's hardware (JOGL `GLCanvas` in `SwingPanel`) mode. That mode puts a heavyweight canvas in the layout, which brings z-order and overlay limits.
3. **Software render cost:** 4K software decode plus software render already drops frames under load. The software path is fine for audio, 720p and probably 1080p, but 4K/HDR needs hwdec plus the GL path.
4. **HiDPI was not tested:** the VM reports scale 1.0. The software path renders at the Canvas pixel size, so at 2x it draws 4x the pixels on the CPU.
5. **Wayland:** the app runs on XWayland only (JDK 21 has no Wayland toolkit). Fractional scaling on XWayland can blur. A future JDK Wayland toolkit is untested.
6. **mpv_kmp is very new** (0.1.0, one maintainer, released 2026-10). It also has a process-wide `Mpv` singleton, Kermit logging and the JOGL dependency even in software mode. Raw JNA against the client API would be about 300 lines if it needs replacing. The render-to-bitmap code is about 140 lines.
7. **Flatpak build:** mpv, libplacebo and libass are built from source on every runtime bump. That takes about 3 minutes here, and the `.flatpak-builder` cache keeps it cheap. libplacebo pulls git submodules (glad, jinja, fast_float) at build time.

## Reproduce

```sh
./build.sh            # gradle createDistributable -> flatpak-builder --install -> flatpak run (all cases) -> evidence/
./build.sh 1a-edl 2   # run selected cases, in this order
```

It needs JDK 21 and gradle in `~/.local/bin`, `org.flatpak.Builder`, user runtimes `org.freedesktop.Sdk//26.08` and `Platform//26.08` with `codecs-extra`, and ImageMagick `import` on the host for the window shots.

It exits 1 while the diagnostic `1a-separate-av` (`audio-files`) case fails. That case is kept on purpose as evidence for risk 1. The pass criteria are `1a-edl-separate-av`, `1b`, `2` and `3`.
