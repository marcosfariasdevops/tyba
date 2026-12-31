#ifndef TYBA_REMUX_H
#define TYBA_REMUX_H

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

/// Asked often, with how many bytes are written so far, on the thread that called; false stops the work.
typedef bool (*tyba_proceed)(void *context, int64_t written);

/// Told of each stream: its number, its kind (`video`, `audio` or another name), its height and its bits per second, each 0 when unknown.
typedef void (*tyba_found)(void *context, int index, const char *type, int height, int64_t bitrate);

/// Told, after the streams, of each one that a program has: FFmpeg makes a program of each variant of an HLS manifest.
typedef void (*tyba_member)(void *context, int program, int index);

// Each function below returns 0, or a negative number after it wrote what went wrong into `error`. After a failure `out` holds a part of the video, or nothing.

/// Writes the video of the file `video` and the audio of the file `audio` into the Matroska file `out`, without encoding again.
int tyba_join(const char *video, const char *audio, const char *out, tyba_proceed proceed, void *context, char *error, size_t error_size);

/// Tells `found` the streams of the HLS or DASH manifest at `url`, then `member` which are in which program. Everything it opens is `http`, through the HTTP proxy `proxy`.
int tyba_streams(const char *url, const char *proxy, tyba_found found, tyba_member member, tyba_proceed proceed, void *context, char *error, size_t error_size);

/// Writes the `count` streams with the numbers in `indexes` of the manifest at `url` into the Matroska file `out`, without encoding again.
int tyba_save(const char *url, const char *proxy, const int32_t *indexes, int count, const char *out, tyba_proceed proceed, void *context, char *error, size_t error_size);

#endif
