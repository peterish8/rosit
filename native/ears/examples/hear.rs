//! Tries the bridge without a phone: hear <model.tzf> <silero_vad.onnx> <language> <voice.wav> [live]
//! The sound must be 16 kHz, mono, 16-bit, the way Rosit records it.
use rosit_ears::ears::{Live, Pack, Reading};
use std::time::Instant;

fn main() {
    let a: Vec<String> = std::env::args().skip(1).collect();
    if a.len() < 4 { eprintln!("hear <model.tzf> <silero_vad.onnx> <language> <voice.wav> [live]"); std::process::exit(2) }
    let file = std::fs::read(&a[3]).expect("the voice");
    // Only the plain header Rosit writes: the sound starts at byte 44.
    if file.len() < 44 || &file[..4] != b"RIFF" || &file[36..40] != b"data" { eprintln!("not a recording the way Rosit makes them"); std::process::exit(2) }
    let sound = file[44..].to_vec();
    let long = sound.len() as f64 / 32_000.0;
    let from = Instant::now();
    let pack = Pack::open(&a[0], &a[1]).expect("the pack");
    eprintln!("{} opened in {:.2} s", pack.languages(), from.elapsed().as_secs_f64());
    let from = Instant::now();
    let said = if a.get(4).is_some_and(|s| s == "live") {
        let mut l = Live::new(&pack, &a[2], false).expect("the language");
        let mut worst = 0f64;
        for c in sound.chunks(3_200) { let t = Instant::now(); l.hear(c); worst = worst.max(t.elapsed().as_secs_f64()) }
        l.end();
        eprintln!("slowest tenth of a second took {worst:.3} s");
        l.words().0.to_string()
    } else {
        let mut r = Reading::new(&pack, &a[2]).expect("the language");
        for c in sound.chunks(320_000) { r.add(c); while r.next() { eprintln!("read to {:.1} s", r.at() as f64 / 32_000.0) } }
        r.end();
        while r.next() {}
        r.said().to_string()
    };
    let took = from.elapsed().as_secs_f64();
    eprintln!("{long:.1} s of voice in {took:.2} s, {:.1} times as fast as talking", long / took);
    println!("{said}");
}
