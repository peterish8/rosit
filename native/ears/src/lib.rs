//! The bridge between Rosit and tinyasr. The Kotlin side is `Ears` in app/src/main/java/com/peterish8/rosit/v2/OwnHearing.kt.
//!
//! Handles are plain numbers that Kotlin gives back; 0 means "it did not work". Kotlin calls everything from one thread
//! and frees each handle once. No sound and no words are ever logged.

pub mod ears;

use std::panic::{AssertUnwindSafe, catch_unwind};

use ears::{Live, Pack, Reading};
use jni_sys::{JNIEnv, jboolean, jbyteArray, jclass, jint, jlong, jstring};

/// A fault stays here. What it was working on is not used again: Kotlin frees it and says that no words came.
fn guard<T>(otherwise: T, run: impl FnOnce() -> Option<T>) -> T {
    catch_unwind(AssertUnwindSafe(run)).ok().flatten().unwrap_or(otherwise)
}

/// # Safety: env is the calling thread's, s is a string of it or null.
unsafe fn text(env: *mut JNIEnv, s: jstring) -> Option<String> {
    if s.is_null() {
        return None;
    }
    unsafe {
        let n = ((**env).GetStringLength?)(env, s);
        let mut out = vec![0u16; n as usize];
        ((**env).GetStringRegion?)(env, s, 0, n, out.as_mut_ptr());
        String::from_utf16(&out).ok()
    }
}
/// UTF-16 both ways: Java's own UTF-8 is not the usual one, and an emoji or a rare letter would break in it.
unsafe fn string(env: *mut JNIEnv, s: &str) -> Option<jstring> {
    let wide: Vec<u16> = s.encode_utf16().collect();
    unsafe { Some(((**env).NewString?)(env, wide.as_ptr(), wide.len() as jint)) }
}
unsafe fn sound(env: *mut JNIEnv, bytes: jbyteArray, n: jint) -> Option<Vec<u8>> {
    if bytes.is_null() {
        return None;
    }
    unsafe {
        let n = n.clamp(0, ((**env).GetArrayLength?)(env, bytes));
        let mut out = vec![0u8; n as usize];
        ((**env).GetByteArrayRegion?)(env, bytes, 0, n, out.as_mut_ptr() as *mut i8);
        Some(out)
    }
}
fn give<T>(made: Result<T, String>) -> Option<jlong> {
    made.ok().map(|t| Box::into_raw(Box::new(t)) as jlong)
}
/// # Safety: h is 0 or came from `give` as a T and was not freed.
unsafe fn held<'a, T>(h: jlong) -> Option<&'a mut T> {
    unsafe { (h as *mut T).as_mut() }
}
unsafe fn free<T>(h: jlong) {
    if h != 0 {
        guard((), || { drop(unsafe { Box::from_raw(h as *mut T) }); None })
    }
}
/// Between the settled words and the ones still forming.
const SPLIT: char = '\u{1f}';

macro_rules! bridge {
    ($($name:ident($env:ident $(, $a:ident: $t:ty)*) $(-> $r:ty)? $body:block)*) => { $(
        /// # Safety: called by Java, with its own environment and handles from this file.
        #[unsafe(no_mangle)]
        pub unsafe extern "system" fn $name($env: *mut JNIEnv, _: jclass $(, $a: $t)*) $(-> $r)? { $body }
    )* };
}

bridge! {
    Java_com_peterish8_rosit_v2_Ears_open(env, model: jstring, vad: jstring) -> jlong {
        guard(0, || unsafe { give(Pack::open(&text(env, model)?, &text(env, vad)?)) })
    }
    Java_com_peterish8_rosit_v2_Ears_languages(env, pack: jlong) -> jstring {
        guard(std::ptr::null_mut(), || unsafe { string(env, &held::<Pack>(pack)?.languages()) })
    }
    Java_com_peterish8_rosit_v2_Ears_close(_env, pack: jlong) { unsafe { free::<Pack>(pack) } }

    Java_com_peterish8_rosit_v2_Ears_live(env, pack: jlong, language: jstring, sparing: jboolean) -> jlong {
        guard(0, || unsafe { give(Live::new(held(pack)?, &text(env, language)?, sparing != 0)) })
    }
    // The words when they changed, null when they did not, and an empty string for a fault: a voice always has the split.
    Java_com_peterish8_rosit_v2_Ears_hear(env, live: jlong, bytes: jbyteArray, n: jint) -> jstring {
        let r = catch_unwind(AssertUnwindSafe(|| unsafe {
            let l = held::<Live>(live)?;
            if !l.hear(&sound(env, bytes, n)?) { return Some(None) }
            let (settled, forming) = l.words();
            Some(string(env, &format!("{settled}{SPLIT}{forming}")))
        }));
        match r {
            Ok(Some(s)) => s.unwrap_or(std::ptr::null_mut()),
            _ => guard(std::ptr::null_mut(), || unsafe { string(env, "") }),
        }
    }
    Java_com_peterish8_rosit_v2_Ears_endLive(env, live: jlong) -> jstring {
        guard(std::ptr::null_mut(), || unsafe { let l = held::<Live>(live)?; l.end(); string(env, l.words().0) })
    }
    Java_com_peterish8_rosit_v2_Ears_freeLive(_env, live: jlong) { unsafe { free::<Live>(live) } }

    Java_com_peterish8_rosit_v2_Ears_reading(env, pack: jlong, language: jstring) -> jlong {
        guard(0, || unsafe { give(Reading::new(held(pack)?, &text(env, language)?)) })
    }
    Java_com_peterish8_rosit_v2_Ears_add(env, reading: jlong, bytes: jbyteArray, n: jint) -> jboolean {
        guard(0, || unsafe { let r = held::<Reading>(reading)?; r.add(&sound(env, bytes, n)?); Some(1) })
    }
    Java_com_peterish8_rosit_v2_Ears_endReading(_env, reading: jlong) -> jboolean {
        guard(0, || unsafe { held::<Reading>(reading)?.end(); Some(1) })
    }
    // 1: read a piece, ask again. 0: more sound is needed, or it is done. -1: a fault.
    Java_com_peterish8_rosit_v2_Ears_next(_env, reading: jlong) -> jint {
        guard(-1, || unsafe { Some(held::<Reading>(reading)?.next() as jint) })
    }
    Java_com_peterish8_rosit_v2_Ears_said(env, reading: jlong) -> jstring {
        guard(std::ptr::null_mut(), || unsafe { string(env, held::<Reading>(reading)?.said()) })
    }
    Java_com_peterish8_rosit_v2_Ears_at(_env, reading: jlong) -> jlong {
        guard(0, || unsafe { Some(held::<Reading>(reading)?.at()) })
    }
    Java_com_peterish8_rosit_v2_Ears_freeReading(_env, reading: jlong) { unsafe { free::<Reading>(reading) } }
}
