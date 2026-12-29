//! What Rosit needs from tinyasr, without any Java in it: open a pack, hear a voice while it is going on, or read a
//! finished recording piece by piece. One language at a time.

use std::sync::Arc;
use std::time::Instant;

use tinyasr::{DEFAULT_BEAM, Event, Models, Options, SAMPLE_RATE, Session, Transcription, Word};

/// Words as they are read: a space before each, except where the writing has none.
fn join(out: &mut String, words: &[Word]) {
    for w in words {
        if !out.is_empty() && !w.join {
            out.push(' ');
        }
        out.push_str(&w.text);
    }
}

/// 16-bit little-endian sound as the numbers the recognizer wants. An odd last byte is left out.
pub fn samples(bytes: &[u8]) -> Vec<f32> {
    bytes.chunks_exact(2).map(|b| i16::from_le_bytes([b[0], b[1]]) as f32 / 32768.0).collect()
}

/// The cores that are as fast as the fastest one, and how many. Work split over fast and slow cores waits for the slow.
#[cfg(any(target_os = "android", target_os = "linux"))]
fn settle_on_fast_cores() -> usize {
    let speed: Vec<u32> = (0..)
        .map_while(|i| std::fs::read_to_string(format!("/sys/devices/system/cpu/cpu{i}/cpu_capacity")).ok())
        .map(|s| s.trim().parse().unwrap_or(0))
        .collect();
    let top = speed.iter().copied().max().unwrap_or(0);
    if top == 0 {
        return 1;
    }
    // SAFETY: the set is plain bits, made empty first; the call only reads it, and 0 is the calling thread.
    unsafe {
        let mut set: libc::cpu_set_t = std::mem::zeroed();
        let mut n = 0;
        for (i, _) in speed.iter().enumerate().filter(|(i, s)| *i < libc::CPU_SETSIZE as usize && **s * 10 >= top * 9) {
            libc::CPU_SET(i, &mut set);
            n += 1;
        }
        if n > 0 && libc::sched_setaffinity(0, size_of::<libc::cpu_set_t>(), &set) == 0 { n } else { 1 }
    }
}
#[cfg(not(any(target_os = "android", target_os = "linux")))]
fn settle_on_fast_cores() -> usize {
    1
}

/// An opened pack. Call it, and everything made from it, from one thread: that thread is put on the fast cores here.
pub struct Pack(Arc<Models>);

impl Pack {
    pub fn open(model: &str, vad: &str) -> Result<Pack, String> {
        let mut m = Models::load_file(model, vad)?;
        m.set_threads(settle_on_fast_cores().min(4));
        Ok(Pack(Arc::new(m)))
    }
    pub fn languages(&self) -> String {
        self.0.langs().join(",")
    }
    /// The models as a borrow that lives as long as the owner kept beside it.
    /// # Safety: the caller keeps the returned owner until after what borrowed from it is gone.
    unsafe fn lend(&self) -> (Arc<Models>, &'static Models) {
        let own = self.0.clone();
        let p = Arc::as_ptr(&own);
        (own, unsafe { &*p })
    }
}

/// A voice that is still going. Fields are dropped in order: the session before the models it borrows.
pub struct Live {
    s: Session<'static>,
    settled: String,
    forming: String,
    _own: Arc<Models>,
}

impl Live {
    /// `sparing`: does less re-reading, for a phone that only just keeps up.
    pub fn new(p: &Pack, language: &str, sparing: bool) -> Result<Live, String> {
        // SAFETY: the owner is kept in the same struct, after the session.
        let (own, m) = unsafe { p.lend() };
        let from = Instant::now();
        let opt = Options { clock: Some(Box::new(move || from.elapsed().as_secs_f64())), low_cpu: sparing, ..Options::default() };
        Ok(Live { s: Session::new(m, language, opt)?, settled: String::new(), forming: String::new(), _own: own })
    }
    fn take(&mut self, events: Vec<Event>) -> bool {
        let mut fresh = false;
        for e in events {
            match e {
                Event::Commit(w) => { join(&mut self.settled, &w); self.forming.clear(); fresh = true }
                Event::Replace(w) => { self.settled.clear(); join(&mut self.settled, &w); fresh = true }
                Event::Partial { open, tail } => {
                    let mut now = String::new();
                    join(&mut now, &open);
                    join(&mut now, &tail);
                    fresh |= now != self.forming;
                    self.forming = now;
                }
                Event::Eou { .. } => {}
            }
        }
        fresh
    }
    /// True when the words changed.
    pub fn hear(&mut self, sound: &[u8]) -> bool {
        let e = self.s.push(&samples(sound));
        self.take(e)
    }
    /// The voice has ended: everything heard is settled.
    pub fn end(&mut self) {
        let e = self.s.finish();
        self.take(e);
        if !self.forming.is_empty() {
            let rest = std::mem::take(&mut self.forming);
            if !self.settled.is_empty() { self.settled.push(' ') }
            self.settled.push_str(&rest);
        }
    }
    /// What will not change any more, then what still may.
    pub fn words(&self) -> (&str, &str) {
        (&self.settled, &self.forming)
    }
}

/// A finished recording.
pub struct Reading {
    t: Transcription<'static>,
    said: String,
    _own: Arc<Models>,
}

impl Reading {
    pub fn new(p: &Pack, language: &str) -> Result<Reading, String> {
        // SAFETY: the owner is kept in the same struct, after the transcription.
        let (own, m) = unsafe { p.lend() };
        Ok(Reading { t: Transcription::new(m, language, DEFAULT_BEAM)?, said: String::new(), _own: own })
    }
    pub fn add(&mut self, sound: &[u8]) {
        self.t.push(&samples(sound));
    }
    pub fn end(&mut self) {
        self.t.finish();
    }
    /// Reads one piece, at most twenty seconds of voice. False when it needs more sound, or is done.
    pub fn next(&mut self) -> bool {
        match self.t.next() {
            Some(w) => { join(&mut self.said, &w); true }
            None => false,
        }
    }
    pub fn said(&self) -> &str {
        &self.said
    }
    /// How many bytes of the sound have been read so far.
    pub fn at(&self) -> i64 {
        (self.t.position().max(0.0) as f64 * SAMPLE_RATE as f64 * 2.0) as i64
    }
}
