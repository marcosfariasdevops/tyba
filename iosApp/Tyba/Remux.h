#ifndef TYBA_REMUX_H
#define TYBA_REMUX_H

#include <stdbool.h>
#include <stddef.h>

/// Asked before each packet; false stops the work.
typedef bool (*tyba_proceed)(void *context);

/// Writes the video of the file `video` and the audio of the file `audio` into the Matroska file `out`, without encoding again.
/// Returns 0, or a negative number after it wrote what went wrong into `error`. After a failure `out` holds a part of the video, or nothing.
int tyba_join(const char *video, const char *audio, const char *out, tyba_proceed proceed, void *context, char *error, size_t error_size);

#endif
