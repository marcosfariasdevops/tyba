//! The calls Swift makes, on the machine or simulator that runs the test; `scripts/package/SpeechSmoke.java` makes Java's.

use std::env;
use std::ffi::{c_char, c_int, c_void, CStr, CString};
use std::fs;
use std::panic::take_hook;
use std::ptr::{null, null_mut};
use std::thread;

use tybaspeech::c_api::{
    tyba_speech_close, tyba_speech_finish, tyba_speech_free, tyba_speech_hear, tyba_speech_load,
    tyba_speech_open, tyba_speech_text, tyba_speech_text_free,
};

/// What `call` made, or the reason it wrote.
fn made(call: impl FnOnce(*mut c_char, usize) -> *mut c_void) -> Result<*mut c_void, String> {
    let mut reason = [0 as c_char; 64];
    let made = call(reason.as_mut_ptr(), reason.len());
    if made.is_null() {
        Err(unsafe { CStr::from_ptr(reason.as_ptr()) }
            .to_str()
            .unwrap()
            .into())
    } else {
        Ok(made)
    }
}

fn load(speech: &str, activity: &str) -> Result<*mut c_void, String> {
    let (speech, activity) = (
        CString::new(speech).unwrap(),
        CString::new(activity).unwrap(),
    );
    made(|reason, size| unsafe {
        tyba_speech_load(speech.as_ptr(), activity.as_ptr(), reason, size)
    })
}

fn open(model: *const c_void, language: &str) -> Result<*mut c_void, String> {
    let language = CString::new(language).unwrap();
    made(|reason, size| unsafe { tyba_speech_open(model, language.as_ptr(), reason, size) })
}

fn text(session: *const c_void, committed: c_int) -> String {
    unsafe {
        let text = tyba_speech_text(session, committed);
        assert!(!text.is_null(), "no text");
        let kept = CStr::from_ptr(text).to_str().unwrap().to_owned();
        tyba_speech_text_free(text);
        kept
    }
}

#[test]
fn files_that_are_not_there_say_why() {
    assert!(!load("nowhere/en.tzf", "nowhere/silero_vad.onnx")
        .unwrap_err()
        .is_empty());
}

#[test]
fn files_that_hold_no_model_say_why() {
    let file = env::temp_dir().join("tyba-not-a-speech-model");
    fs::write(&file, b"TZF7 and nothing of a model").unwrap();
    let file = file.to_str().unwrap();
    assert!(!load(file, file).unwrap_err().is_empty());
}

#[test]
fn nothing_is_safe_to_use_and_to_free() {
    assert!(!open(null(), "en").unwrap_err().is_empty());
    unsafe {
        assert_eq!(0, tyba_speech_hear(null_mut(), null(), 0));
        assert_eq!(0, tyba_speech_finish(null_mut()));
        assert!(tyba_speech_text(null(), 1).is_null());
        tyba_speech_text_free(null_mut());
        tyba_speech_close(null_mut());
        tyba_speech_free(null_mut());
    }
}

/// `TYBA_SPEECH_MODELS` names the folder of the model files and the recording (`scripts/package/device-library.sh speech models`).
#[test]
#[ignore = "needs the model files"]
fn a_model_writes_what_it_hears() {
    let folder = env::var("TYBA_SPEECH_MODELS").expect("TYBA_SPEECH_MODELS");
    let samples: Vec<f32> = fs::read(format!("{folder}/english.pcm"))
        .unwrap()
        .as_chunks()
        .0
        .iter()
        .map(|sample| f32::from(i16::from_le_bytes(*sample)) / 32768.0)
        .collect();
    let recognizing = move || {
        let model = load(
            &format!("{folder}/en-es-it-pt.tzf"),
            &format!("{folder}/silero_vad.onnx"),
        )
        .unwrap();
        // why: the library silences panics when it loads, and with them why an assertion here fails
        drop(take_hook());
        assert!(!open(model, "ja").unwrap_err().is_empty());
        let session = open(model, "en").unwrap();

        let (mut committed, mut wrote) = (String::new(), false);
        for piece in samples.chunks(800) {
            assert_eq!(1, unsafe {
                tyba_speech_hear(session, piece.as_ptr(), piece.len())
            });
            let now = text(session, 1);
            assert!(now.starts_with(&committed), "final text changed");
            committed = now;
            // why: on a device much slower than the sound, as an emulated one, the text comes only at the pauses, already final
            wrote |= !committed.is_empty() || !text(session, 0).is_empty();
        }
        assert!(wrote, "no text while the person speaks");
        assert_eq!(1, unsafe { tyba_speech_finish(session) });

        let said = text(session, 1);
        assert!(said.contains("what you can do for your country"), "{said}");
        assert_eq!("", text(session, 0));
        unsafe {
            tyba_speech_close(session);
            tyba_speech_free(model);
        }
    };
    // why: a background thread of an iOS app has a stack of 512 KB, a quarter of what Rust gives a thread, and running out of it ends the app
    thread::Builder::new()
        .stack_size(512 * 1024)
        .spawn(recognizing)
        .unwrap()
        .join()
        .unwrap();
}
