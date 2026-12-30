# rosit asset provenance

Most of this record was written for 1.x, whose files are now in `archive/v1/`. The current app also ships Hanken Grotesk (`font/hanken_*.ttf`, SIL OFL 1.1, licence in `third_party/licenses/OFL-hanken-grotesk.txt`); the fonts and stickers from 1.x left the app in 2.1.1. The source of the sky, sea, cloud, sun and moon pictures and films in `drawable-nodpi/` and `raw/` is not recorded here yet.

Fetched 2026-12-05. Licence texts are in [third_party/licenses](../third_party/licenses) and ship in
the APK under `assets/licenses`. Font files are unmodified, renamed to Android resource names.

| Asset | Source | Licence |
| --- | --- | --- |
| `drawable/ph_*.xml` | Phosphor Icons **Duotone** only, npm `@phosphor-icons/core` **2.1.1** (`assets/duotone`), https://registry.npmjs.org/@phosphor-icons/core/-/core-2.1.1.tgz, tarball SHA-256 `313332be6190b724da24107addd781799b48bf76b13963f24501112ffe1baadd`. SVG path data converted to vector drawables, the 20% second tone kept as `fillAlpha`. | MIT, `MIT-phosphor.txt` (identical to the 2.1.1 package `LICENSE`) |
| `jniLibs/*/librosit_ears.so` | Built from `native/ears` with tinyasr, commit `c2e03f26442ab2e4b9e14c3919a85eede2f86d84`. Language packs are fetched from the same commit on a tap and are not in the app | Apache 2.0, see `third_party/licenses/NOTICE-rosit-ears.txt` |
| Six-petal flower: `RositFlower`, now only in `archive/v1/` | Original geometry authored for rosit; nothing traced or imported | Project-owned |
| Envelope and seal: `RositEnvelope` | Original Compose Canvas geometry authored for rosit | Project-owned |
| `archive/v1/docs/assets/rosit-readme-cover.svg`, `archive/v1/docs/assets/rosit-data-paths.svg` | Original SVG artwork authored for the repository README; no external images or traced artwork | Project-owned |

Two adjustments to the converted set, both noted in each file's header comment:

- Pure line glyphs (`plus`, `minus`, `check`, `x`, `arrow_left`, `dots_three`, `list`, `caret_*`) keep the
  line layer only; their second tone is a bare square that reads as a button behind the glyph.
- `ph_heart_on` is the duotone `heart` with both layers at full opacity, for the selected favourite state.

No photography or reference screenshots ship in the app. Playground sample text is debug-only.

## Motion, reduced motion and haptics

Durations live in `RositMotion`: press 120 ms, selection 220 ms, navigation 260 ms, expansion 350 ms,
Photo Tuck 560 ms, envelope 700 ms. They are design starting points, not measured performance.

Reduced motion follows the system animator duration scale (`LocalReducedMotion`). The envelope and
selection change state directly and spinners become static.

`RositHaptic` events (selection, pickup, drop, confirm, reject, record start/stop) use
`View.performHapticFeedback`, so system settings apply. Fire confirm only after persistence.
Haptics have not been verified on hardware.
