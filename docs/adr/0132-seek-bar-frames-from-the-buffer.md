# 0132: The seek bar previews frames from what is already buffered

Status: accepted, 2026-11-30, amended by [0143](0143-android-seek-bar-frames-from-hls-and-dash-segments.md) (Android HLS and DASH). Issue #392.

## Context
Hovering (desktop) or dragging (Android) the seek bar showed the time, chapter and segment, no picture. Sources rarely offer storyboards, and a frame fetched from the source would add network traffic per hover. Both engines already hold the part of the video around the playhead: mpv in its demuxer cache (64 MiB ahead, 16 MiB back), Media3 in its loaded samples, which Tyba could not read.

## Decision
- Over the part the bar paints as buffered (from the seekable start up to the buffered position) a small frame stands above the label; elsewhere the label shows alone. Live streams show no frame.
- The frame is the keyframe at or before the pointed time, 256 px wide, not the exact frame: decoding up to the exact frame costs a whole GOP (120-300 ms for 1080p H.264, about 240 ms for AV1 measured) against one picture for the keyframe.
- Shared logic (`SeekPreview`, `sharedLogic/src/commonMain/kotlin/player/SeekPreview.kt`): times round down to 1 s, the last 32 frames are kept, one grab runs at a time and only the latest request waits behind it, at least 60 ms after the previous grab. Each platform gives a `FrameGrabber` through `PlayerPlatform.frames`; it decodes only data the engine holds and returns null where that is gone.
- Desktop: the playing mpv writes its cache from the keyframe before the time into a local clip (`dump-cache`), and a second, hidden libmpv handle (no video output, no audio, one decoder thread, `vf=scale=256`) opens the clip paused and takes a JPEG screenshot of its first picture, then stops. Measured on a 1080p H.264 stream served over HTTP to mpv 0.41 in the Flatpak: dump 1-2 ms (a 1.5 MB clip), decode and screenshot 11-18 ms; 1080p AV1 25-63 ms. The hidden handle starts off the main thread when the first video opens (66-68 ms), so the first hover takes 20-21 ms instead of the 82-318 ms it took with the handle started on that hover. The hidden handle adds about 1 MB idle and 25 MB resident once it has decoded (85 MB while a clip stays open, so it stops after each frame).
- Android: a progressive video stream from the web plays through a 200 MB least-recently-used disk cache (`SimpleCache` in the app's cache folder), and `MediaMetadataRetriever` reads the sync frame before the time from the cached bytes only (a miss ends the read, it never reaches the network), or from the file itself for a download. The cache folder is `playback` in the app's cache directory, the same directory as the image cache, so Android's Clear cache (and Clear storage) in the app's system settings empties it; the app has no cache control of its own. HLS and DASH sources show no frame on Android yet (#481).

## Consequences
- Previews add no network request and cost no frame of playback; the desktop dump holds mpv's demuxer for 1-4 ms.
- The preview steps from keyframe to keyframe, every 2-5 s on typical streams.
- Android writes the progressive streams it plays to disk, up to 200 MB, and Android may clear that cache at any time.
- A part that mpv has dropped from its back cache, or that Media3's cache has evicted, shows the label only, though the bar still paints it buffered.

## Alternatives
- Re-open the source in a second player or fetch a storyboard: adds network traffic, which the issue rules out.
- `--stream-record` on desktop: writes the whole stream to disk as it plays and breaks at every seek.
- Media3's frame extractor: it is part of the transformer and effect modules, a large dependency for one picture; `MediaMetadataRetriever` is on every Android version Tyba supports.
- An exact-frame preview: 10 times slower to decode, over the 200 ms target on longer GOPs.
