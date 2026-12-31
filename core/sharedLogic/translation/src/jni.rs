//! The native methods of `TinyTranslateNative` (`core/sharedLogic/src/jvmSharedMain/kotlin/translation/device/JniTinyTranslate.jvmShared.kt`). Texts cross
//! as arrays of UTF-8, since JNI's own strings are a modified UTF-8.

use std::ptr::null_mut;

use jni_sys::{jbyte, jbyteArray, jlong, jobject, jobjectArray, jsize, JNIEnv};

use crate::{explain, Model};

/// # Safety
/// The JVM calls it: `files` holds five arrays, and `reason` is an array of its own.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_translation_device_TinyTranslateNative_load(
    env: *mut JNIEnv,
    _this: jobject,
    files: jobjectArray,
    language: jbyteArray,
    reason: jbyteArray,
) -> jlong {
    let load = || {
        let mut paths: [String; 5] = Default::default();
        for (index, path) in paths.iter_mut().enumerate() {
            let array = ((**env).GetObjectArrayElement.ok_or(NO_JNI)?)(env, files, index as jsize);
            *path = text(env, array)?;
        }
        Model::load(paths.each_ref().map(String::as_str), &text(env, language)?)
    };
    match load() {
        Ok(model) => Box::into_raw(Box::new(model)) as usize as jlong,
        Err(why) => {
            let mut room = [0; 256];
            explain(&why, &mut room);
            write(env, reason, &room);
            0
        }
    }
}

/// # Safety
/// The JVM calls it: `model` came from `load` and is not freed.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_translation_device_TinyTranslateNative_translate(
    env: *mut JNIEnv,
    _this: jobject,
    model: jlong,
    source: jbyteArray,
) -> jbyteArray {
    let model = &*(model as usize as *const Model);
    let Ok(translated) = text(env, source).and_then(|source| model.translate(&source)) else {
        return null_mut();
    };
    let (Ok(length), Some(new_array)) = (jsize::try_from(translated.len()), (**env).NewByteArray)
    else {
        return null_mut();
    };
    let array = new_array(env, length);
    // why: null when the JVM is out of memory, whose error is then waiting for the Kotlin side
    if !array.is_null() {
        write(env, array, translated.as_bytes());
    }
    array
}

/// # Safety
/// The JVM calls it: `model` came from `load`, and no call uses it.
#[no_mangle]
pub unsafe extern "system" fn Java_io_gitlab_marcosfariasdev_tyba_sharedlogic_translation_device_TinyTranslateNative_free(
    _env: *mut JNIEnv,
    _this: jobject,
    model: jlong,
) {
    drop(Box::from_raw(model as usize as *mut Model));
}

const NO_JNI: &str = "the virtual machine lacks a JNI function";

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
