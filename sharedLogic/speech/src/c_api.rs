//! The calls of `include/tybaspeech.h`.

use std::ffi::{c_char, c_int, c_void, CStr, CString};
use std::ptr::null_mut;
use std::slice::{from_raw_parts, from_raw_parts_mut};

use crate::{explain, Dictation, Model};

/// # Safety
/// The texts end in a zero, and `reason` holds `size` bytes.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_load(
    speech: *const c_char,
    activity: *const c_char,
    reason: *mut c_char,
    size: usize,
) -> *mut c_void {
    let load = || Model::load(text(speech)?, text(activity)?);
    handed(load(), reason, size)
}

/// # Safety
/// `model` came from [`tyba_speech_load`] and outlives the session, `language` ends in a zero, and `reason` holds `size` bytes.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_open(
    model: *const c_void,
    language: *const c_char,
    reason: *mut c_char,
    size: usize,
) -> *mut c_void {
    let open = || {
        let model: &'static Model = model.cast::<Model>().as_ref().ok_or("there is no model")?;
        model.open(text(language)?)
    };
    handed(open(), reason, size)
}

/// # Safety
/// `session` came from [`tyba_speech_open`] and is not closed, no other call uses it, and `samples` holds `count` of them.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_hear(
    session: *mut c_void,
    samples: *const f32,
    count: usize,
) -> c_int {
    let Some(session) = session.cast::<Dictation<'static>>().as_mut() else {
        return 0;
    };
    let samples = if samples.is_null() {
        &[]
    } else {
        from_raw_parts(samples, count)
    };
    session.hear(samples).is_ok().into()
}

/// # Safety
/// `session` came from [`tyba_speech_open`] and is not closed, and no other call uses it.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_finish(session: *mut c_void) -> c_int {
    let session = session.cast::<Dictation<'static>>().as_mut();
    session
        .is_some_and(|session| session.finish().is_ok())
        .into()
}

/// # Safety
/// `session` came from [`tyba_speech_open`] and is not closed, and no other call uses it.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_text(session: *const c_void, committed: c_int) -> *mut c_char {
    let Some(session) = session.cast::<Dictation<'static>>().as_ref() else {
        return null_mut();
    };
    let text = if committed != 0 {
        CString::new(session.committed())
    } else {
        CString::new(session.partial())
    };
    text.map_or(null_mut(), CString::into_raw)
}

/// # Safety
/// `text` came from [`tyba_speech_text`] and is not freed, or is null.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_text_free(text: *mut c_char) {
    if !text.is_null() {
        drop(CString::from_raw(text));
    }
}

/// # Safety
/// `session` came from [`tyba_speech_open`] and no call uses it, or it is null.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_close(session: *mut c_void) {
    if !session.is_null() {
        drop(Box::from_raw(session.cast::<Dictation<'static>>()));
    }
}

/// # Safety
/// `model` came from [`tyba_speech_load`], and its sessions are closed, or it is null.
#[no_mangle]
pub unsafe extern "C" fn tyba_speech_free(model: *mut c_void) {
    if !model.is_null() {
        drop(Box::from_raw(model.cast::<Model>()));
    }
}

/// What was made, for the caller to keep; or null after writing why there is none.
unsafe fn handed<T>(made: Result<T, String>, reason: *mut c_char, size: usize) -> *mut c_void {
    match made {
        Ok(made) => Box::into_raw(Box::new(made)).cast(),
        Err(why) => {
            if !reason.is_null() {
                explain(&why, from_raw_parts_mut(reason.cast(), size));
            }
            null_mut()
        }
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
