//! What the app asks of TinyTranslate: load the files of one direction, translate a text, free. `jni` gives it to the JVM and Android and
//! `c_api` to Swift. No panic leaves this library, since one that reached the app would end it.

pub mod c_api;
#[cfg(not(target_os = "ios"))]
mod jni;

use std::panic::{catch_unwind, set_hook, AssertUnwindSafe};
use std::sync::Once;
use std::thread::available_parallelism;

use tinytranslate::{ctrl_mask_for_locale, TranslateOptions, Translator};

/// The model of one direction, in memory.
pub struct Model {
    translator: Translator,
    options: TranslateOptions,
}

impl Model {
    /// Loads the files at the paths `core`, source, source encoder, target and target decoder. `language` is the target's tag, whose
    /// region or script picks the variant (`pt-PT`, `zh-Hant`).
    pub fn load(files: [&str; 5], language: &str) -> Result<Model, String> {
        static QUIET: Once = Once::new();
        // why: a panic's message can quote the text being translated, which must not reach the log
        QUIET.call_once(|| set_hook(Box::new(|_| {})));
        let [core, source, source_in, target, target_out] = files;
        guarded(|| {
            let mut translator =
                Translator::load_files(core, source, source_in, target, target_out)?;
            // why: half of the processors, so the app stays usable, and at most four, since a small model gains nothing from more
            translator
                .set_threads(available_parallelism().map_or(1, |n| (n.get() / 2).clamp(1, 4)));
            let options = TranslateOptions {
                ctrl_mask: ctrl_mask_for_locale(language),
                ..Default::default()
            };
            Ok(Model {
                translator,
                options,
            })
        })
    }

    /// The translation of `text`, plain text of any length.
    pub fn translate(&self, text: &str) -> Result<String, String> {
        guarded(|| Ok(self.translator.translate_with_options(text, self.options)))
    }
}

fn guarded<T>(call: impl FnOnce() -> Result<T, String>) -> Result<T, String> {
    catch_unwind(AssertUnwindSafe(call))
        .unwrap_or_else(|_| Err("the translation library stopped".into()))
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
