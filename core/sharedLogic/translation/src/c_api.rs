//! The calls of `include/tybatranslation.h`.

use std::ffi::{c_char, c_void, CStr, CString};
use std::ptr::null_mut;
use std::slice::from_raw_parts_mut;

use crate::{explain, Model};

/// # Safety
/// The texts end in a zero, and `reason` holds `size` bytes.
#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub unsafe extern "C" fn tyba_translation_load(
    core: *const c_char,
    source: *const c_char,
    source_in: *const c_char,
    target: *const c_char,
    target_out: *const c_char,
    language: *const c_char,
    reason: *mut c_char,
    size: usize,
) -> *mut c_void {
    let load = || {
        let files = [
            text(core)?,
            text(source)?,
            text(source_in)?,
            text(target)?,
            text(target_out)?,
        ];
        Model::load(files, text(language)?)
    };
    match load() {
        Ok(model) => Box::into_raw(Box::new(model)).cast(),
        Err(why) => {
            if !reason.is_null() {
                explain(&why, from_raw_parts_mut(reason.cast(), size));
            }
            null_mut()
        }
    }
}

/// # Safety
/// `model` came from [`tyba_translation_load`] and is not freed, and `source` ends in a zero.
#[no_mangle]
pub unsafe extern "C" fn tyba_translation_translate(
    model: *const c_void,
    source: *const c_char,
) -> *mut c_char {
    let Some(model) = model.cast::<Model>().as_ref() else {
        return null_mut();
    };
    let translated = text(source).and_then(|source| model.translate(source));
    translated
        .ok()
        .and_then(|translated| CString::new(translated).ok())
        .map_or(null_mut(), CString::into_raw)
}

/// # Safety
/// `text` came from [`tyba_translation_translate`] and is not freed, or is null.
#[no_mangle]
pub unsafe extern "C" fn tyba_translation_text_free(text: *mut c_char) {
    if !text.is_null() {
        drop(CString::from_raw(text));
    }
}

/// # Safety
/// `model` came from [`tyba_translation_load`] and no call uses it, or it is null.
#[no_mangle]
pub unsafe extern "C" fn tyba_translation_free(model: *mut c_void) {
    if !model.is_null() {
        drop(Box::from_raw(model.cast::<Model>()));
    }
}

unsafe fn text<'a>(text: *const c_char) -> Result<&'a str, String> {
    if text.is_null() {
        return Err("a text is missing".into());
    }
    CStr::from_ptr(text)
        .to_str()
        .map_err(|_| "a text is not UTF-8".into())
}
