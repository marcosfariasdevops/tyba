#ifndef TYBATRANSLATION_H
#define TYBATRANSLATION_H
#include <stddef.h>

// The calls of core/sharedLogic/translation for Swift (app/iosApp/Tyba/LinkedTinyTranslate.swift). Every text is UTF-8 and ends in a zero.

// Loads the model files at the five paths, to translate into `language`, a tag such as pt-BR. Returns the model; or NULL after writing why
// into `reason`, which holds `size` bytes.
void *tyba_translation_load(const char *core, const char *source, const char *source_in, const char *target, const char *target_out,
                            const char *language, char *reason, size_t size);

// Returns the translation, which tyba_translation_text_free frees, or NULL when it failed. One call at a time per model.
char *tyba_translation_translate(const void *model, const char *text);

void tyba_translation_text_free(char *text);

// Frees the model, which no call may be using.
void tyba_translation_free(void *model);

#endif
