//! The calls Swift makes, on the machine or simulator that runs the test; `scripts/package/TranslationSmoke.java` makes Java's.

use std::env;
use std::ffi::{c_char, c_void, CStr, CString};
use std::fs;
use std::ptr::null;
use std::thread;

use tybatranslation::c_api::{
    tyba_translation_free, tyba_translation_load, tyba_translation_text_free,
    tyba_translation_translate,
};

/// The model at the paths, or why it did not load.
fn load(files: [&str; 5], language: &str) -> Result<*mut c_void, String> {
    let [core, source, source_in, target, target_out] =
        files.map(|file| CString::new(file).unwrap());
    let language = CString::new(language).unwrap();
    let mut reason = [0 as c_char; 64];
    let model = unsafe {
        tyba_translation_load(
            core.as_ptr(),
            source.as_ptr(),
            source_in.as_ptr(),
            target.as_ptr(),
            target_out.as_ptr(),
            language.as_ptr(),
            reason.as_mut_ptr(),
            reason.len(),
        )
    };
    if model.is_null() {
        Err(unsafe { CStr::from_ptr(reason.as_ptr()) }
            .to_str()
            .unwrap()
            .into())
    } else {
        Ok(model)
    }
}

fn translate(model: *const c_void, text: &str) -> String {
    let text = CString::new(text).unwrap();
    unsafe {
        let translated = tyba_translation_translate(model, text.as_ptr());
        assert!(!translated.is_null(), "no translation");
        let kept = CStr::from_ptr(translated).to_str().unwrap().to_owned();
        tyba_translation_text_free(translated);
        kept
    }
}

#[test]
fn files_that_are_not_there_say_why() {
    let reason = load(["nowhere/core"; 5], "pt").unwrap_err();
    assert!(!reason.is_empty());
}

#[test]
fn files_that_hold_no_model_say_why() {
    let file = env::temp_dir().join("tyba-not-a-model");
    fs::write(&file, b"TTPACK03 and nothing of a model").unwrap();
    let reason = load([file.to_str().unwrap(); 5], "pt").unwrap_err();
    assert!(!reason.is_empty());
}

#[test]
fn nothing_is_safe_to_translate_with_and_to_free() {
    unsafe {
        assert!(tyba_translation_translate(null(), null()).is_null());
        tyba_translation_text_free(std::ptr::null_mut());
        tyba_translation_free(std::ptr::null_mut());
    }
}

/// `TYBA_TRANSLATION_MODELS` names the folder of the model files (`scripts/package/device-library.sh translation models`).
#[test]
#[ignore = "needs the model files"]
fn a_model_translates() {
    let folder = env::var("TYBA_TRANSLATION_MODELS").expect("TYBA_TRANSLATION_MODELS");
    let files =
        ["core", "en", "en_in", "pt", "pt_out"].map(|name| format!("{folder}/{name}.ttpack"));
    let translating = move || {
        let model = load(files.each_ref().map(String::as_str), "pt-BR").unwrap();

        assert_eq!("Bom dia!", translate(model, "Good morning!"));
        // why: more than one chunk of the model, and characters outside the first plane
        let long = "The elven mage sets out on a journey 🧝 with her new friends. ".repeat(10);
        assert!(translate(model, &long).len() > long.len() / 2);
        assert_eq!("", translate(model, ""));

        unsafe { tyba_translation_free(model) };
    };
    // why: a background thread of an iOS app has a stack of 512 KB, a quarter of what Rust gives a thread, and running out of it ends the app
    thread::Builder::new()
        .stack_size(512 * 1024)
        .spawn(translating)
        .unwrap()
        .join()
        .unwrap();
}
