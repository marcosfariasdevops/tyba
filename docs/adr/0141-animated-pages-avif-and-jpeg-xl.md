# 0141: Animated pages, AVIF and JPEG XL

Status: accepted, 2026-11-30. Issue #477. Amends [0069](0069-image-sources-and-the-reader.md) and [0079](0079-comic-chapter-downloads.md); keeps [0133](0133-reader-tier-b.md).

## Context
[0069](0069-image-sources-and-the-reader.md) left two gaps in the reader. Coil animates GIF and WebP only through `coil-gif`, which is Android only, and the app did not use it on Android either, so an animated page showed its first frame everywhere. Skiko 0.150.2 builds Skia without its AVIF and JPEG XL codecs (`Image.makeFromEncoded` fails on both), so on the desktop such a page showed "This image format is not supported here". Downloaded chapters keep these files as they are ([0079](0079-comic-chapter-downloads.md)).

## Decision

### Telling the formats apart
- `imageFormat` (`sharedUI/src/commonMain/kotlin/ImageFormats.kt`) reads the first 64 bytes: GIF, WebP and animated WebP (the VP8X animation flag), AVIF (an `ftyp` box with the `avif` or `avis` brand, so HEIF is not taken for it) and JPEG XL (codestream or container signature). Each platform adds its decoders ahead of Coil's (`addPlatformDecoders`), and they choose by these bytes, not by the URL.
- A format the platform cannot decode fails with `UnsupportedImageFormat` (`RefuseFormats`), which the reader shows as "This image format is not supported here" with no Retry. Skia's own refusal (HEIF on the desktop) still reads as unsupported too.

### Desktop: animation through Skia's codec
- No new dependency: Skiko's `Codec` already decodes every frame of a GIF or WebP with its timing and disposal. `AnimatedSkiaDecoder` peeks the bytes; a single-frame image goes on to Coil's Skia decoder (which samples it to the size asked for), an animated one becomes an `AnimatedSkiaImage`.
- `AnimatedSkiaImage` is a Coil `Image` drawn at its own size. Each draw reads a Compose state and starts one step in the library's scope: decode the next frame into a bitmap the frames compose in (passing the prior frame when Skia can build on it), copy it into an immutable Skia image, wait out the shown frame's delay, swap it in and bump the state, which redraws the page. A page that is no longer drawn starts no step, so an animation off screen stops by itself, and the frame drawn by a recorded picture stays valid because each frame is its own image.
- Delays of 0 or 10 ms show for 100 ms, as browsers do; the repetition count is kept (forever for the usual loop flag).
- It holds three frames (the compose bitmap, the frame shown and the next one): 40 MB for a 1500x2200 animation, 6.5 MB for a 600x900 one. It is not shareable, so Coil does not keep it in the memory cache: two targets would step it twice as fast.
- zoomimage subsamples only a still page (`OnlyStillPagesSubsample`): its tiles are decoded by Skia from the file and would draw the first frame over the animation once zoomed. On Android zoomimage already declines animated drawables.

### Desktop: AVIF and JPEG XL in pure Java
- AVIF: **javif** (`org.glavo:avif` 0.1.0, MPL-2.0, Maven Central, depends on `java.base` only). JPEG XL: **jxlatte** (MIT, `java.base` only), published only through JitPack, so it is pinned to a commit (`724163904b`) and the JitPack repository resolves that module and nothing else. Both licences allow distribution in a GPL-3.0 app; MPL-2.0 is file-level copyleft, and the jar is used unchanged.
- `JavaImageDecoder` decodes the whole image at its own size into a premultiplied BGRA Skia bitmap, which Coil then treats like any decoded page, so crop and split work unchanged. AVIF of 10 or 12 bits keeps the top 8 bits of each channel; JPEG XL is converted to sRGB unless it carries an ICC profile, as jxlatte's own PNG writer does. Animated AVIF shows its first frame, and jxlatte does not decode animated JPEG XL.
- One decode runs at a time (a semaphore), because a JPEG XL page needs between 160 and 256 MB of heap while it decodes and the desktop heap is capped at 768 MB.
- Measured on this machine (JDK 25, 10 cores) on a synthetic 1500x2200 colour page with line art, tones and noise, best of 4 runs after 2 warm-ups, decode plus conversion to ARGB:

| File | Size | Decoder | Time | Heap peak above base |
|---|---|---|---|---|
| JPEG, quality 88 | 726 KB | Skia (reference) | 34 ms | native |
| AVIF 4:2:0 | 29 KB | javif | 591 ms | 95 MB |
| AVIF 4:4:4, crf 20 | 721 KB | javif | 690 ms | 165 MB |
| JPEG XL VarDCT, quality 85 | 336 KB | jxlatte, 1 thread | 875 ms | 366 MB (needs 160-256 MB live) |
| JPEG XL, recompressed JPEG | 550 KB | jxlatte | 621 ms | 291 MB |

  For comparison, the native decoders in ImageMagick (libjxl 0.11) and FFmpeg (libaom) take 110-240 ms and 140-440 ms for the same files, process start included. The reader preloads the next pages, so a page of these formats usually decodes before it is turned to.
- Size: javif's jar is 900 KB (its unused JavaFX viewer drops out under ProGuard), jxlatte's 240 KB. No native libraries, so the Flatpak, the portable Windows and macOS packages and every architecture get the same decoder.
- ProGuard: neither library uses JNI, `ServiceLoader` or reflection on its own classes (jxlatte's only `getMethod` is on `java.util.Arrays`, for debug logging, and the colour profile resources are read only by its PNG writer, which the app does not call), so shrinking keeps what the decoders reach and no keep rule is needed. The nightly `release-builds` smoke test starts the app but opens no page, so it does not exercise these decoders.

### Android
- `coil-gif`'s `AnimatedImageDecoder` (the platform `ImageDecoder`, API 28+, below the app's minimum of 29) animates GIF and WebP, and zoomimage leaves animated drawables unsubsampled.
- The platform decodes AVIF from Android 12 (API 31). JPEG XL has no platform decoder, and AVIF below Android 12 none either; `RefuseFormats` fails those as unsupported instead of leaving a generic decode error with a Retry that cannot help. The pure-Java decoders are desktop only: a JPEG XL page's 160-256 MB of heap exceeds what many phones give an app.

### Crop, split and slices
- An animated page drawn whole plays. With "Crop borders" on, an animated page plays whole and untrimmed: `regionRequest` sets `allowConversionToBitmap(false)` when it only trims, so Coil skips the trimming transformation for a non-bitmap image instead of drawing its first frame into a bitmap, and a request listener reports the full size so the layout still learns it. Trimming would mean scanning and copying every frame, and Android's animated drawable cannot be cut at all.
- A half of a split wide page and a slice of a tall strip still need a cut bitmap for their geometry, so there an animated page shows its first frame, cut like any page. Coil cannot draw a non-bitmap image into a bitmap outside Android, so these requests carry `StillFrame` and the desktop's animated decoder leaves them to Skia's still decoder; on Android Coil draws the animated drawable's first frame. Animated double-page spreads and animated strips taller than 2.5 times their width are rare.

## Alternatives
- **Native libavif and libjxl through Panama (FFM).** The Flatpak runtime 26.08 ships `libavif.so.16` (with dav1d) and `libjxl.so.0.12`, and NightMonkeys (MIT) wraps them for ImageIO. Decodes would be 3-6 times faster, but the portable Windows and macOS packages have no such libraries, so they would need the pure-Java decoders anyway, and a runtime update can change the library ABI under us.
- **A newer Skiko with Skia's AVIF and JPEG XL codecs.** Skia has both (`SkAvifCodec`, `SkJpegxlCodec`) behind build flags that Skiko does not turn on.
- **Bundled native decoders per platform** (JNI builds of libavif and libjxl). Four native builds to maintain for a rare format.
- **Skip the animation when the page is cropped.** Simpler, but "Crop borders" is set per work, so a whole work would never animate.

## Consequences
- AVIF and JPEG XL pages decode on every desktop package, at about 0.6-0.9 s a page and one at a time; a chapter of them reads slower to start than JPEG but preloading hides most of it.
- Animated pages play on both platforms, except as a split half or a strip slice, where they show their first frame.
- New dependencies: `org.glavo:avif` and `com.github.Traneptora:jxlatte` (desktop), `io.coil-kt.coil3:coil-gif` (Android), and the JitPack repository limited to jxlatte.
- jxlatte comes from JitPack at a pinned commit, with no checksum check beyond what Gradle does for every dependency; a JitPack outage fails a build whose Gradle cache lacks it.
- jxlatte is a work in progress by its author and has no releases; a page it cannot decode shows "This page did not load" with Retry.
