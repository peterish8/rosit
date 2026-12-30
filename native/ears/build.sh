#!/usr/bin/env bash
# Builds librosit_ears.so for phones (and for emulators, in debug builds only) and puts it where Gradle packs it.
# Needs: rustup with the version in rust-toolchain.toml, and ANDROID_NDK_HOME pointing at NDK 29.
# The results are committed, so building Rosit itself needs neither. Run this only after changing this folder.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the folder of NDK 29}"
host=$(ls "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt" | head -1)
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$host/bin"
app=../../app/src
# No path of the computer that built it ends up in the file, so two computers make the same one.
export RUSTFLAGS="--remap-path-prefix=$HOME=/home --remap-path-prefix=$(pwd)=/ears -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,--build-id=none"
build() { # rust target, clang prefix, folder, more flags
  local upper; upper=$(tr 'a-z-' 'A-Z_' <<< "$1")
  RUSTFLAGS="$RUSTFLAGS ${4:-}" env "CARGO_TARGET_${upper}_LINKER=$bin/$2-clang" "CC_${1//-/_}=$bin/$2-clang" cargo build --release --locked --target "$1"
  mkdir -p "$3"
  cp "${CARGO_TARGET_DIR:-target}/$1/release/librosit_ears.so" "$3/"
}
build aarch64-linux-android aarch64-linux-android26 $app/main/jniLibs/arm64-v8a
# The engine is written for NEON. Rosit looks for it on a 32-bit phone before it loads this one.
build armv7-linux-androideabi armv7a-linux-androideabi26 $app/main/jniLibs/armeabi-v7a "-C target-feature=+neon"
build x86_64-linux-android x86_64-linux-android26 $app/debug/jniLibs/x86_64
(cd ../.. && sha256sum app/src/main/jniLibs/*/librosit_ears.so app/src/debug/jniLibs/*/librosit_ears.so) > SHA256SUMS
