//! The native methods of `TinyAsrNative` (`core/sharedLogic/src/jvmSharedMain/kotlin/voice/JniTinyAsr.jvmShared.kt`). Texts cross as arrays of UTF-8, since
//! JNI's own strings are a modified UTF-8.

use std::ptr::null_mut;

use jni_sys::{jboolean, jbyte, jbyteArray, jfloatArray, jlong, jobject, jsize, JNIEnv, JNI_FALSE};

use crate::{explain, Dictation, Model};

/// # Safety
/// The JVM calls it: `reason` is an array of its own.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_load(
    env: *mut JNIEnv,
    _this: jobject,
    speech: jbyteArray,
    activity: jbyteArray,
    reason: jbyteArray,
) -> jlong {
    let load = || Model::load(&text(env, speech)?, &text(env, activity)?);
    handed(env, load(), reason)
}

/// # Safety
/// The JVM calls it: `model` came from `load` and outlives the session, and `reason` is an array of its own.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_open(
    env: *mut JNIEnv,
    _this: jobject,
    model: jlong,
    language: jbyteArray,
    reason: jbyteArray,
) -> jlong {
    let model: &'static Model = &*(model as usize as *const Model);
    let open = || model.open(&text(env, language)?);
    handed(env, open(), reason)
}

/// # Safety
/// The JVM calls it: `session` came from `open` and is not closed, and no other call uses it.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_hear(
    env: *mut JNIEnv,
    _this: jobject,
    session: jlong,
    samples: jfloatArray,
) -> jboolean {
    let (Some(length_of), Some(get)) = ((**env).GetArrayLength, (**env).GetFloatArrayRegion) else {
        return JNI_FALSE;
    };
    let length = length_of(env, samples);
    let mut heard = vec![0f32; length as usize];
    get(env, samples, 0, length, heard.as_mut_ptr());
    dictation(session).hear(&heard).is_ok().into()
}

/// # Safety
/// The JVM calls it: `session` came from `open` and is not closed, and no other call uses it.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_finish(
    _env: *mut JNIEnv,
    _this: jobject,
    session: jlong,
) -> jboolean {
    dictation(session).finish().is_ok().into()
}

/// # Safety
/// The JVM calls it: `session` came from `open` and is not closed, and no other call uses it.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_text(
    env: *mut JNIEnv,
    _this: jobject,
    session: jlong,
    committed: jboolean,
) -> jbyteArray {
    let session = dictation(session);
    let text = if committed == JNI_FALSE {
        session.partial()
    } else {
        session.committed().into()
    };
    let (Ok(length), Some(new_array)) = (jsize::try_from(text.len()), (**env).NewByteArray) else {
        return null_mut();
    };
    let array = new_array(env, length);
    // why: null when the JVM is out of memory, whose error is then waiting for the Kotlin side
    if !array.is_null() {
        write(env, array, text.as_bytes());
    }
    array
}

/// # Safety
/// The JVM calls it: `session` came from `open`, and no call uses it.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_close(
    _env: *mut JNIEnv,
    _this: jobject,
    session: jlong,
) {
    drop(Box::from_raw(session as usize as *mut Dictation<'static>));
}

/// # Safety
/// The JVM calls it: `model` came from `load`, and its sessions are closed.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_voice_TinyAsrNative_free(
    _env: *mut JNIEnv,
    _this: jobject,
    model: jlong,
) {
    drop(Box::from_raw(model as usize as *mut Model));
}

const NO_JNI: &str = "the virtual machine lacks a JNI function";

unsafe fn dictation<'a>(session: jlong) -> &'a mut Dictation<'static> {
    &mut *(session as usize as *mut Dictation<'static>)
}

/// What was made, as the number Kotlin keeps; or 0 after writing why there is none.
unsafe fn handed<T>(env: *mut JNIEnv, made: Result<T, String>, reason: jbyteArray) -> jlong {
    match made {
        Ok(made) => Box::into_raw(Box::new(made)) as usize as jlong,
        Err(why) => {
            let mut room = [0; 256];
            explain(&why, &mut room);
            write(env, reason, &room);
            0
        }
    }
}

unsafe fn text(env: *mut JNIEnv, array: jbyteArray) -> Result<String, String> {
    let length = ((**env).GetArrayLength.ok_or(NO_JNI)?)(env, array);
    let mut bytes = vec![0u8; length as usize];
    ((**env).GetByteArrayRegion.ok_or(NO_JNI)?)(
        env,
        array,
        0,
        length,
        bytes.as_mut_ptr().cast::<jbyte>(),
    );
    String::from_utf8(bytes).map_err(|_| "a text is not UTF-8".into())
}

/// Writes `bytes` at the start of `array`, as many as it holds.
unsafe fn write(env: *mut JNIEnv, array: jbyteArray, bytes: &[u8]) {
    let (Some(length_of), Some(set)) = ((**env).GetArrayLength, (**env).SetByteArrayRegion) else {
        return;
    };
    let length = length_of(env, array).min(bytes.len() as jsize);
    set(env, array, 0, length, bytes.as_ptr().cast::<jbyte>());
}
