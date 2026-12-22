# rosit asset provenance

Most of this record was written for 1.x, whose files are now in `archive/v1/`. The current app also ships Hanken Grotesk (`font/hanken_*.ttf`, SIL OFL 1.1, licence in `third_party/licenses/OFL-hanken-grotesk.txt`). The source of the sky, sea, cloud, sun and moon pictures and films in `drawable-nodpi/` and `raw/` is not recorded here yet.

Fetched 2026-12-05. Licence texts are in [third_party/licenses](../third_party/licenses) and ship in
the APK under `assets/licenses`. Font files are unmodified, renamed to Android resource names.

| Asset (in `app/src/main/res`) | Source | Licence | SHA-256 |
| --- | --- | --- | --- |
| `font/fraunces.ttf` | Fraunces variable, https://github.com/google/fonts/tree/4662aa00aa3cbe69de11428b65ead922c2ab9683/ofl/fraunces | SIL OFL 1.1, `OFL-fraunces.txt` | `177ff6c0f14e5550a3c624247cd1189611d4eb65d000b14944c63d967958abbb` |
| `font/dm_sans.ttf` | DM Sans variable, https://github.com/google/fonts/tree/4662aa00aa3cbe69de11428b65ead922c2ab9683/ofl/dmsans | SIL OFL 1.1, `OFL-dmsans.txt` | `8cd08d97e89c24d0aa92edd2f0f4c8ee6195eee9b7c9f154865a58b02f0c1c0d` |
| `font/caveat.ttf` | Caveat variable, https://github.com/google/fonts/tree/4662aa00aa3cbe69de11428b65ead922c2ab9683/ofl/caveat | SIL OFL 1.1, `OFL-caveat.txt` | `0bdb6b660482d31531b3945849fba5916b3ef8695da7024a9e6b9ee3c4157988` |
| `font/noto_sans_tamil.ttf` | Noto Sans Tamil variable, https://github.com/google/fonts/tree/4662aa00aa3cbe69de11428b65ead922c2ab9683/ofl/notosanstamil | SIL OFL 1.1, `OFL-notosanstamil.txt` | `aa3a9b321f4b0bb2c40203ffbde9af89713227866e0e13f76e5b9eeea727cf88` |

| Asset | Source | Licence |
| --- | --- | --- |
| `drawable/ph_*.xml` | Phosphor Icons **Duotone** only, npm `@phosphor-icons/core` **2.1.1** (`assets/duotone`), https://registry.npmjs.org/@phosphor-icons/core/-/core-2.1.1.tgz, tarball SHA-256 `313332be6190b724da24107addd781799b48bf76b13963f24501112ffe1baadd`. SVG path data converted to vector drawables, the 20% second tone kept as `fillAlpha`. | MIT, `MIT-phosphor.txt` (identical to the 2.1.1 package `LICENSE`) |
| Six-petal flower: `RositFlower`, `drawable/ic_rosit_flower.xml`, launcher icon | Original geometry authored for rosit; nothing traced or imported | Project-owned |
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
