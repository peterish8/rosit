# Rosit's own ears

A small bridge between Rosit and [tinyasr](https://github.com/dkaraush/tinyasr), which turns a voice into words on the phone.

- `src/ears.rs`: open a language pack, hear a voice while it goes on, read a finished recording piece by piece. No Java in it.
- `src/lib.rs`: the same, for `Ears` in `v2/OwnHearing.kt`. A fault in the engine comes back as "no words" and does not close the app.
- `examples/hear.rs`: tries it on a computer: `cargo run --release --example hear -- pack.tzf silero_vad.onnx en voice.wav live`.
- `build.sh`: builds the libraries and puts them in `jniLibs`. They are committed, so building Rosit needs no Rust. `SHA256SUMS` says what they must be.

Keep the tinyasr pin at or after 29 December 2026. Older commits are GPL-3.0. If the pin moves, update `Cargo.lock`, change `PACKS` and the sizes and checksums in `OwnHearing.kt`, and run `build.sh`, so the engine and the packs stay together. `sha256sum -c native/ears/SHA256SUMS` checks the committed libraries from the top folder.
