# rosit asset provenance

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
| `drawable/ph_*.xml` | Phosphor Icons Regular and Fill, https://github.com/phosphor-icons/core/tree/2b75f3ad12b420c9504ef05df8d2564a28f8500e/assets, SVG path data converted to vector drawables | MIT, `MIT-phosphor.txt` |
| Six-petal flower: `RositFlower`, `drawable/ic_rosit_flower.xml`, launcher icon | Original geometry authored for rosit; nothing traced or imported | Project-owned |
| Envelope and seal: `RositEnvelope` | Original Compose Canvas geometry authored for rosit | Project-owned |

No photography or reference screenshots ship in the app. Playground sample text is debug-only.

## Motion, reduced motion and haptics

Durations live in `RositMotion`: press 120 ms, selection 220 ms, navigation 260 ms, expansion 350 ms,
Photo Tuck 560 ms, envelope 700 ms. They are design starting points, not measured performance.

Reduced motion follows the system animator duration scale (`LocalReducedMotion`). The envelope and
selection change state directly and spinners become static.

`RositHaptic` events (selection, pickup, drop, confirm, reject, record start/stop) use
`View.performHapticFeedback`, so system settings apply. Fire confirm only after persistence.
Haptics have not been verified on hardware.
