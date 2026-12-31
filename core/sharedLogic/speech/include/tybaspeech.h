#ifndef TYBASPEECH_H
#define TYBASPEECH_H
#include <stddef.h>

// The calls of core/sharedLogic/speech for Swift (app/iosApp/Tyba/LinkedTinyAsr.swift). Every text is UTF-8 and ends in a zero. Calls about one model or
// its sessions come one at a time.

// Loads the speech model and the voice detector at the two paths. Returns the model; or NULL after writing why into `reason`, which holds
// `size` bytes.
void *tyba_speech_load(const char *speech, const char *activity, char *reason, size_t size);

// Opens a session that recognizes `language`, a code of the model. Returns the session; or NULL after writing why into `reason`.
void *tyba_speech_open(const void *model, const char *language, char *reason, size_t size);

// Hears the next `count` samples: one channel, 16000 a second, each from -1 to 1. Returns 1, or 0 when it failed; then the session is of no more use.
int tyba_speech_hear(void *session, const float *samples, size_t count);

// Says that no sound follows, so that all text becomes final. Returns 1, or 0 when it failed.
int tyba_speech_finish(void *session);

// Returns the text that is final, or with `committed` 0 the text after it that may still change. tyba_speech_text_free frees it. NULL when it failed.
char *tyba_speech_text(const void *session, int committed);

void tyba_speech_text_free(char *text);

// Frees the session.
void tyba_speech_close(void *session);

// Frees the model, whose sessions are closed.
void tyba_speech_free(void *model);

#endif
