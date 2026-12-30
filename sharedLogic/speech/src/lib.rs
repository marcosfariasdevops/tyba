//! What the app asks of TinyASR: load a model, open a session in one language, hear sound, read the text, free. `jni` gives it to the JVM
//! and Android and `c_api` to Swift. No panic leaves this library, since one that reached the app would end it.

pub mod c_api;
#[cfg(not(target_os = "ios"))]
mod jni;

use std::panic::{catch_unwind, set_hook, AssertUnwindSafe};
use std::sync::Once;

use tinyasr::{Event, Models, Options, Session, Word};

/// A speech model and the voice detector, in memory.
pub struct Model(Models);

impl Model {
    /// Loads the files at the paths `speech` and `activity`.
    pub fn load(speech: &str, activity: &str) -> Result<Model, String> {
        static QUIET: Once = Once::new();
        // why: a panic's message can quote what the person said, which must not reach the log
        QUIET.call_once(|| set_hook(Box::new(|_| {})));
        // why: the work stays on the thread that calls, as the library does by default: more threads help only on a phone's big cores, which
        // the caller would have to be bound to
        guarded(|| Ok(Model(Models::load_file(speech, activity)?)))
    }

    /// A session that recognizes `language`, a code of this model.
    pub fn open(&self, language: &str) -> Result<Dictation<'_>, String> {
        guarded(|| {
            let session = Session::new(&self.0, language, Options::default())
                // why: the library's own words are advice to a programmer, longer than a reason may be
                .map_err(|_| "the model does not have this language")?;
            Ok(Dictation {
                session: Some(session),
                committed: Text::default(),
                partial: Text::default(),
            })
        })
    }
}

/// One session and the text it wrote.
pub struct Dictation<'m> {
    /// None once it failed, since a panic leaves it half changed.
    session: Option<Session<'m>>,
    committed: Text,
    partial: Text,
}

impl<'m> Dictation<'m> {
    /// Hears the next samples: one channel, 16 kHz, from -1 to 1.
    pub fn hear(&mut self, samples: &[f32]) -> Result<(), String> {
        self.follow(|session| session.push(samples))
    }

    /// No sound follows: all text becomes final.
    pub fn finish(&mut self) -> Result<(), String> {
        self.follow(Session::finish)
    }

    /// The text that is final. It only grows.
    pub fn committed(&self) -> &str {
        &self.committed.text
    }

    /// The text after the final one, which may still change, with the space between the two at its start.
    pub fn partial(&self) -> String {
        let gap = self.partial.spaced && !self.committed.text.is_empty();
        format!("{}{}", if gap { " " } else { "" }, self.partial.text)
    }

    fn follow(&mut self, call: impl FnOnce(&mut Session<'m>) -> Vec<Event>) -> Result<(), String> {
        let mut session = self.session.take().ok_or("the session failed before")?;
        let events = guarded(|| Ok(call(&mut session)))?;
        self.session = Some(session);
        for event in events {
            match event {
                Event::Commit(words) => self.committed.add(&words),
                Event::Replace(words) => self.committed = Text::of(&words),
                Event::Partial { open, tail } => {
                    self.partial = Text::of(&open);
                    self.partial.add(&tail);
                }
                Event::Eou { .. } => {}
            }
        }
        Ok(())
    }
}

/// Words written one after the other.
#[derive(Default)]
struct Text {
    text: String,
    /// Whether a space goes between the text before this one and its first word, as in most languages and not in Chinese.
    spaced: bool,
}

impl Text {
    fn of(words: &[Word]) -> Text {
        let mut text = Text::default();
        text.add(words);
        text
    }

    fn add(&mut self, words: &[Word]) {
        for word in words {
            if self.text.is_empty() {
                self.spaced = !word.join;
            } else if !word.join {
                self.text.push(' ');
            }
            self.text.push_str(&word.text);
        }
    }
}

fn guarded<T>(call: impl FnOnce() -> Result<T, String>) -> Result<T, String> {
    catch_unwind(AssertUnwindSafe(call))
        .unwrap_or_else(|_| Err("the speech recognition library stopped".into()))
}

/// Writes `reason` into `room`, cut to fit, with a zero after it.
fn explain(reason: &str, room: &mut [u8]) {
    let Some(last) = room.len().checked_sub(1) else {
        return;
    };
    let length = reason.len().min(last);
    room[..length].copy_from_slice(&reason.as_bytes()[..length]);
    room[length] = 0;
}

#[cfg(test)]
mod tests {
    use super::*;

    fn word(text: &str, join: bool) -> Word {
        Word {
            text: text.into(),
            start: 0.0,
            end: 0.0,
            join,
        }
    }

    fn written(committed: &[Word], partial: &[Word]) -> (String, String) {
        let dictation = Dictation {
            session: None,
            committed: Text::of(committed),
            partial: Text::of(partial),
        };
        (dictation.committed().into(), dictation.partial())
    }

    #[test]
    fn words_get_spaces_between_them_and_none_at_the_start() {
        let (one, two) = (
            [word("Bom", false), word("dia.", false)],
            [word("Tudo", false)],
        );
        assert_eq!(("Bom dia.".into(), " Tudo".into()), written(&one, &two));
        assert_eq!((String::new(), "Bom dia.".into()), written(&[], &one));
        assert_eq!(("Bom dia.".into(), String::new()), written(&one, &[]));
    }

    #[test]
    fn a_language_without_spaces_gets_none() {
        let (one, two) = ([word("你", true), word("好", true)], [word("吗", true)]);
        assert_eq!(("你好".into(), "吗".into()), written(&one, &two));
    }
}
