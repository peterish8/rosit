# Release verification record

This record distinguishes source review, automated checks, emulator runs, physical-device checks, performance measurements, and release delivery. Update it against the exact revision being assessed. Do not infer a passing check from source presence or from another revision.


## 2.5.0 production release

- [PR #43](https://github.com/peterish8/rosit/pull/43) merged as `ce065ef4bf225f4c550a99a73f446c9be51242a5` after its checks passed. No server was deployed, and the library stays at Room 13.
- On the merge, the release job passed. The debug job failed twice, on `largeAndStill` and then on `aFailedDownloadLeavesThePhonesOwnInUse`. The second failed again in the first publishing attempt, which published nothing. That test looked for a download that had already stopped. The cause of the first is thought to be a tap on a photo that was not on the page yet; it was not seen again here. [PR #44](https://github.com/peterish8/rosit/pull/44) corrects both tests.
- Found after publishing: when words come from "Listen again" or from writing online, the page that asks how to write them can stay empty if it turns before the next step of the motion. The recording and its words are kept in the draft. 2.4.0 has the same code. PR #44 corrects it, so 2.5.0 does not have the fix.
- The [publishing run](https://github.com/peterish8/rosit/actions/runs/52686687556) passed on its second attempt with the same source. It built, tested and signed its own files and tagged [v2.5.0](https://github.com/peterish8/rosit/releases/tag/v2.5.0) at the merge. The signed files were not tried before they were public, because they can not be fetched from Actions here.
- Before publishing, 2.5.0 was installed over 2.4.0 on an Android 14 emulator. Both were built from their release source and signed with the same throwaway key. It was the same installation. Two made-up memories and a draft, put straight into the library, were the same after 2.5.0 had started, and nothing crashed. The emulator was too slow to use the app: both versions were reported as not responding, and no page was seen. No lock, bucket, photo or recording was in it.
- The three public APKs were downloaded again. Each matches its checksum and GitHub's digest, has the production signer, package `com.peterish8.rosit`, version 2.5.0 (36), only its own ABIs and the hearing library for each, and is not debuggable:
  - `rosit.apk`: `b47db4e62a9f5f792216543ae7aede49f3877b253c212488185aa170c81448a0`
  - `rosit-arm64-v8a.apk`: `a54c5de44b8c0e377f19d2b4c5c446b6096f66e8fff177f5705d94dbf97eb200`
  - `rosit-armeabi-v7a.apk`: `2f368932756e57cedf27305c74f9f2d7325e31be41be219567ccdd7351381a2b`
- After publishing, the public `rosit.apk` was installed over the public 2.4.0 on the same emulator. It was the same installation, the installed file has the digest above, and Rosit started and stayed running. No memories were in it that time, so what is said above about kept memories comes from the builds made here.
- The hearing was checked with computer voices, on a computer and with both phone libraries in emulation. Not verified: a physical phone, real voices, Tamil speech, TalkBack, the speed and battery use of hearing on a phone, the phone's own way on the same recordings, and the update through Settings.

## 2.4.0 production release

- [PR #40](https://github.com/peterish8/rosit/pull/40) merged as `5bb7ce2ed95805bae57350adac057c0c829ef403`. The PR's checks and [main's Android checks](https://github.com/peterish8/rosit/actions/runs/52452432771) passed. Locally, 210 debug tests and 210 release tests passed and one optional model test was skipped in each, with release lint, 78 backend tests and the backend type check. No server was deployed.
- A first [signing build](https://github.com/peterish8/rosit/actions/runs/52452474541) with `publish=false` failed 21 screen tests on its first attempt and passed on its second. The cause is a message that the test environment can drop between two tests; the fix is in [PR #41](https://github.com/peterish8/rosit/pull/41).
- The owner chose to publish without the upgrade test and to try the update themselves. The [publishing run](https://github.com/peterish8/rosit/actions/runs/52456275147) used `publish=true`, so it built, tested and signed its own files. It tagged [v2.4.0](https://github.com/peterish8/rosit/releases/tag/v2.4.0) at the merge.
- The three public APKs were downloaded again. Each matches its checksum and GitHub's digest, has the production signer, package `com.peterish8.rosit`, version 2.4.0 (35) and only its own ABIs, and is not debuggable:
  - `rosit.apk`: `b223192cdd00975c20eba51632cc483eaa50d1c03a00d42bfd2703ccca7b6667`
  - `rosit-arm64-v8a.apk`: `73a7d83919ffc250a38934b91440c0e7fab0c19b79d8feddc748f41118184a42`
  - `rosit-armeabi-v7a.apk`: `7ed11a254636e6b2a5b06070f29c9393011c7b156f5c49f120adf08c88b140ef`
- Before publishing, a library made by the published 2.3.2 was opened by the 2.4.0 code in a host test. It went from Room 12 to 13 and every row stayed the same.
- After publishing, the public `rosit.apk` was installed over the published 2.3.2 on an Android 14 emulator, with made-up data. It was the same installation, the lock came back, another PIN did not open it and the same PIN did. The memory, its bucket and the draft were there with their words, the library went from Room 12 to 13 with every row the same, and nothing crashed. That memory held no photo or recording.
- The software emulator closed by itself three times on this machine, twice with 2.3.2 open or starting and once while 2.4.0 was starting for the first time. With another graphics driver (`swangle_indirect`) it stayed up through the whole test, so the closing is put down to the emulator.
- Not verified: a physical phone, how the movement feels, a real microphone interruption, video playback, TalkBack, gallery permission changes during a scan, Google sign-in, letters written online, and the update through Settings.

## 2.3.2 production release

- [Journal changes](https://github.com/peterish8/rosit/pull/36) and the [remaining work](../handoffs/HANDOFF-2026-12-27-journal-remaining.md) shipped from f162ec4bb578099f06d26514525b2d1aa3f61ac8. [Android checks](https://github.com/peterish8/rosit/actions/runs/52148010504) passed after retrying a typed-word cycling screen test. [Backend checks](https://github.com/peterish8/rosit/actions/runs/52148010510) passed. Local debug and release each passed 169 tests and skipped one optional model test.
- [Signing run](https://github.com/peterish8/rosit/actions/runs/52149796041) produced three APKs with the previous production signer, expected package and ABIs, debugging disabled and version code 34. Each checksum matched. All six GitHub asset digests matched before publishing [v2.3.2](https://github.com/peterish8/rosit/releases/tag/v2.3.2) as latest. Each APK grew by 69,680 bytes over 2.3.1.
- The owner waived the emulator run. The signed upgrade, data retention, microphone interruptions, permission changes and live online writing remain unverified on a phone.

## 2.3.1 production release

- [PR #34](https://github.com/peterish8/rosit/pull/34) merged as `f65494ad222920fd7cabd7002299d0ba87506ba3`. [Main checks](https://github.com/peterish8/rosit/actions/runs/52105686637) and [production signing](https://github.com/peterish8/rosit/actions/runs/52105690719) passed. The [latest release](https://github.com/peterish8/rosit/releases/tag/v2.3.1) used those exact artifacts, with tag v2.3.1 at the merge.
- The final local debug and release runs each passed 155 tests. One measurement was skipped in each because its models were unavailable. On the same revision, the local release search test initially saw different tints for the same ordered results. Two hosted chat screen tests failed on the first PR run. Full reruns passed. Main and signing passed on their first runs.
- The three APKs passed checksum, production signer, package, version 2.3.1 (33) and native ABI checks. All six release asset digests matched before publication. SHA-256 values follow.
  - `rosit.apk` — `51ea2a7ebe7a89732eeebff1c9f6845e3599c34546afecd25fc7ede79b4eafb8`
  - `rosit-arm64-v8a.apk` — `cf3215b755f3d69c8c16616f99a706a1abf0e0c4f610937e3dd37959495481ac`
  - `rosit-armeabi-v7a.apk` — `fbb857fc96069e421e1df4f26aca79f6021d71684d51a4ea409213e6d45c7f73`
- On Android 15, the signed universal APK upgraded published 2.3.0 (32) in place. The existing app lock opened with the same PIN. Both synthetic memories appeared on Home, the bucket retained its member and the draft retained its words. On that draft, selecting Diary then Original and reopening restored the typed text.
- The downloaded public universal APK matched the candidate. A second Android 15 emulator updated from 2.3.0 through Settings and the system installer. The installed package was version 33 and matched the ARM64 digest. Install permission was returned to default.
- Physical devices, ARMv7 installation, real video playback and live online rewriting were not checked.

## 2.2.6 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51824706885), source `cce0c8b`. The [three published APKs](https://github.com/peterish8/rosit/releases/tag/v2.2.6) are those same files, version 2.2.6 (31), original production key:
  - `rosit.apk`, any phone: `922448a07c8192ecc18c3eed7c82ff4ea4a1f3a008c7bc5286a8bdd41b4dc73d`
  - `rosit-arm64-v8a.apk`: `c223469f36e6eb4f76dfc3f94b09f37aa604cc0ff7b8db38b275914176ca7c3b`
  - `rosit-armeabi-v7a.apk`: `8c33fa585df51489cc6ee7ed3c79ddf7085ac826a9ac4a9f84a99d65c699ca57`
- Release tests, release lint and production signing passed in that build.
- Upgrade on an Android 15 emulator, published 2.2.5 to `rosit.apk`: it opened to the PIN screen with no crash, and the saved files, database row counts and PIN file were unchanged. No server change.
- Not verified: anything past the PIN screen, a physical phone, Google sign-in, automatic renewal, the password page, buckets, invitations, joining, and two real accounts.

## 2.2.4 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51781207278), source `8404374`. The [three published APKs](https://github.com/peterish8/rosit/releases/tag/v2.2.4) are those same files, version 2.2.4 (29), original production key. GitHub's checksums of the draft matched the checked files before it was made public:
  - `rosit.apk`, any phone: `a3461b0b942ded1b48da068d87a8f5fe330593a5dbce23fa5dd755bff2c68d14`
  - `rosit-arm64-v8a.apk`: `5cb403bc6aee1e333d61ddecf981677a3f992a8f57eb5c6a109680776ebc7ced`
  - `rosit-armeabi-v7a.apk`: `03f7bf5ad08c421cb463851399adeb9de3e6683d5c0bca63d63fe16a88c057df`
- Release tests, release lint and production signing passed in that build. Each APK holds only the processor libraries it should.
- Convex production and the letters Worker were deployed before the release. The media Worker did not change. Both servers answered a signed-out request as they should.
- Not verified: the signed upgrade over 2.2.3. The owner chose to publish without it, and the release notes say so. It has no database change. Also not verified: a physical phone, a real camera or microphone, Google sign-in on a release build, online restyling, two real accounts, private media, the photo widget, reconnection, and server usage.

## 2.2.3 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51370006355), source `3126a2f`. The [three published APKs](https://github.com/peterish8/rosit/releases/tag/v2.2.3) are those same files, version 2.2.3 (28), original production key. GitHub's checksums of the public files match:
  - `rosit.apk`, any phone, 38.8 MB: `d672961073ab18be5af1ab6633571dd95f245efd437c8ec46b47481087cf6a5c`
  - `rosit-arm64-v8a.apk`, 25.7 MB: `6bd7646b85c49c0efdc57e7d9a09a4ff7df3b705ad6e71d39f6d63df2c6e2c62`
  - `rosit-armeabi-v7a.apk`, 24.1 MB: `c8be9c6118210d29bcdb5b1b3e3af7a2c06bbc02e9a4ca1acb840ebccc5d439a`
- The full debug tests, release tests and release lint passed online on `e077be5`, the last code before the merge.
- Signed upgrade on an Android 15 emulator, published 2.2.2 to `rosit.apk`: a memory with its photo and voice, a draft and the PIN stayed, and the lock came back when the screen went off.
- On that phone: the widget placed with 2.2.2 changed to the night sky by itself. Its Talk button asked for the PIN, then opened "Talk or write?". Android's record showed no new use of the microphone. Dragging and touching the waves moved the voice, and Android logged one small vibration for each touch.
- Before that, published 2.2.1 to 2.2.2 on another emulator: it installed and asked for its PIN. What is inside was not looked at.
- Not verified: a physical phone, how the small touches feel, Faster screens by eye on a phone (tests only), the widget on other launchers or on its side, the 32-bit file on a phone, a real microphone, live words, Google sign-in, and letters written online.

## 2.2.2 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51266441553), source `2963904`: release lint, release tests and production signing passed. The [three published APKs](https://github.com/peterish8/rosit/releases/tag/v2.2.2) are those same files, version 2.2.2 (27), original production key. GitHub's checksums of the public files match:
  - `rosit.apk`, any phone, 38.8 MB: `1d1865d485d03da08286fc5daf84bb2922b31b5ba24697cba2d24dd6b4796fcd`
  - `rosit-arm64-v8a.apk`, 25.7 MB: `b6ca7b9e20f249299a43be27aabe557d2ec346c459cd219e47d0f8c504ffbd6f`
  - `rosit-armeabi-v7a.apk`, 24.1 MB: `5d7c84e215424640c606881f410dfb655e5284f39e7a22389bea4070d1676eeb`
- Not verified: the signed upgrade over 2.2.1. The owner chose to publish without it, and the release notes say so. It has no database change. Everything listed under 2.2.1 as not verified is still open.

## 2.2.1 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51241076489), source `495bfd5`. The [three published APKs](https://github.com/peterish8/rosit/releases/tag/v2.2.1) are those same files, version 2.2.1 (26), original production key. GitHub's checksums matched the tested files before the release was made public:
  - `rosit.apk`, any phone, 38.8 MB: `505ce3ea8c000842e86d877a2a3031981cca105f498ec7b17d5c1a7239e59901`
  - `rosit-arm64-v8a.apk`, 25.7 MB: `8ee037ea344dc5155e2b3b628705d8e023d96d4eee8ac795324b1bff8cfefeac`
  - `rosit-armeabi-v7a.apk`, 24.1 MB: `3ad4235f635fa0a8773b40a96a8492fd3deb20ea2c1570b06405e686a1f6729a`
- All debug tests, all 75 release tests and release lint passed on `3f2b511`, with the three real search models. After the last small changes the Books, backup and upgrade tests passed again here, and the online checks and the release build ran on the final code.
- Signed upgrade on an Android 15 emulator, published 2.2.0 to `rosit.apk`: three memories, two drafts, the PIN and a kept book stayed. Two thoughts were added to that book. One stayed after the app was closed before Save, the other was kept with Save.
- The first small update, on a second Android 15 emulator with 2.2.0: Updates showed the changes and the size of the 64-bit file (24.5 MB as the phone counts it), downloaded it and installed it. The installed file has the checksum of `rosit-arm64-v8a.apk`. The memory, three drafts and the PIN stayed, and Updates said it is the newest.
- Not verified: the 32-bit file on a phone, a physical phone, a real microphone, a spoken thought and its "Writing…" light on a phone (tests and pictures only), live words, Google sign-in, and letters written online.

## 2.2.0 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51230876416), source `7769e04`. The [three published APKs](https://github.com/peterish8/rosit/releases/tag/v2.2.0) are those same files, version 2.2.0 (25), original production key. GitHub's checksums of the public files match:
  - `rosit.apk`, any phone, 38.8 MB: `59a264aec94c543fdc74d9c2163640706681239b207fa26bcb9bab13a64eac06`
  - `rosit-arm64-v8a.apk`, 25.7 MB: `fd80ef863c4100acd5d27c69dc840b623d113bff24c0f839adb4a7ebd32fc00b`
  - `rosit-armeabi-v7a.apk`, 24.1 MB: `1e52b5bb9747d932c6eb158fa7e9429fec7ca3508861a7d025707ed954efa077`
- 74 debug and 74 release tests and release lint passed, with the three real search models.
- Signed upgrade on an Android 15 emulator, published 2.1.1 to `rosit.apk`: the memory, drafts and PIN stayed. The 64-bit file then installed over it and opened the memory. Updates said it is the newest.
- On that phone with a test build made shortly before the last changes to Settings and the update page: a ring set by "In ten minutes" came at its exact minute on a sleeping phone with a PIN, woke the screen, sounded, and ended by itself. A call held at the ear stayed on for 31 seconds with a 15 second screen limit. The sea moved on Settings and on choosing photos, by day and in the evening light.
- Not verified: a phone choosing its small file from a real release (a unit test covers the choice; the next release is the first chance), the update page with a real release, the 32-bit file on a phone, a physical phone, a real microphone, live words, Google sign-in, and letters written online.

## 2.1.1 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51210277103), source `8f22fde`, first attempt. The [published APK](https://github.com/peterish8/rosit/releases/tag/v2.1.1) is that same file, version 2.1.1 (24), original production key, SHA-256 `649757fe0302bda1586b603d5b50c4c2c58aa6503fff6d83e785c4e7492a91d6`.
- 62 debug and 62 release tests passed, with the three real search models. Screen pictures from before and after differ by date, by random memory ids and by the moment they were taken, so sameness rests on the code: no drawing, layout or motion line changed.
- Signed upgrade on an Android 15 emulator, published 2.1.0 to this APK: one memory, a draft, the PIN and screenshot protection stayed. The widget's link, sharing a memory as a card and a photo shared into Rosit worked.
- Not verified: the same list as 2.1.0 below, and the home-screen widget itself placed on a launcher.

## 2.1.0 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51135318130), source `c8aa754`, second attempt: release lint, tests and production signing passed. The first attempt stopped at `packageRelease` without a reason. The [published APK](https://github.com/peterish8/rosit/releases/tag/v2.1.0) is that same file, version 2.1.0 (23), original production key, SHA-256 `01e83845be06bbb7b1b4ce310eb12f5c3abbdabcf1848dc4087b152744ea5e74`. The public download was checked against it. It carries everything meant for 2.0.2, which was never published.
- 60 debug and 60 release tests passed, with the three real search models in the release run.
- Signed upgrade on an Android 15 emulator, published 2.0.1 to this APK, made-up data: two memories, a bucket, a draft, the PIN and the screenshot setting carried over. A recording cut off by an emulator crash came back as a draft.
- On that phone: a new memory, the memory menu, the calendar, Books with the real photo picker, the real 23 MB Light download, and search by meaning in memories and in books.
- In-app update from the unpublished 2.0.2 candidate: found, downloaded, installed and opened as 2.1.0 with its memory, draft and PIN.
- Not verified: Google sign-in, letters and recordings written online, the online photo suggestion, a physical phone, a real microphone or camera, folder backup on a device (tests only), Balanced and Best on a phone, and the speed of any search model on a phone.

## 2.0.0 production release

- [Hosted build](https://github.com/peterish8/rosit/actions/runs/51045991819), source `866fceb`: release lint, unit and screen tests, and production signing passed. The [published APK](https://github.com/peterish8/rosit/releases/tag/v2.0.0) is that same file, version 2.0.0 (20), signed with the original production key, SHA-256 `f841b1a096df9c5a89dbfb9fb77c0d7ac3740f054b446eeca0c502d8bfb9fc60`. The public download was checked against it.
- Android and backend checks passed on `866fceb`. The Android checks workflow builds the older root app, not `rosit-v2`; the release workflow covers `rosit-v2`.
- Signed upgrade on a hosted Android 14 emulator, published 1.3.9 to this APK, synthetic data: a photo memory, an unfinished draft, a bucket, the PIN and app lock all carried over. A wrong PIN was refused.
- In-app update from published 1.3.9: Settings found 2.0.0, downloaded it and installed it, and the app opened as 2.0.0. On one of two runs Google Play Protect asked for an app scan first and the install was not completed; the second run installed without that prompt.
- App lock without a Rosit PIN now needs the phone's own lock before lock or screenshot settings change, and the nightly call link starts listening only for a call Rosit placed. Both are covered by app tests, not device runs.
- The letters service is deployed and refuses requests without sign-in. OpenRouter is off.
- Not verified: letters written online while signed in, two-account sharing, a physical phone, the microphone on a real device, the system share sheet, the camera, and a nightly call at its set time.

## 1.3.3 production release

- [Hosted candidate](https://github.com/peterish8/rosit/actions/runs/47824699635), source `a2454e2`: release lint and unit tests, production signing, package/version and production signer verification passed. The APK is version 1.3.3 (7), non-debuggable, with SHA-256 `b1608c7cd72b61c094ac71efc83ace27281a70668457309e2b07ea5b1d416940`.
- [Android checks](https://github.com/peterish8/rosit/actions/runs/47824953035) passed build, lint and unit checks and API 26/API 35 debug instrumentation on `66f891a`; this includes the same app code as the candidate, plus documentation changes. These are not signed-release install or live-account tests.
- Production Convex and Worker responded to unauthenticated requests with sign-in required and HTTP 401 respectively. This does not validate signed-in access.
- Google sign-in, two-account sharing, media playback, cleanup, physical-device install, and the in-app updater are not verified on this candidate. It was published as a stable release at the owner’s request; these verification gaps remain open.
- Test-signed v1.1.0, v1.2.0, v1.3.0 and v1.3.2 were marked prereleases; the stable channel now points to v1.3.3. A move from a test signer requires a verified encrypted backup and restore.

## 1.3.2 test build

- Version name 1.3.2, version code 6. The debug APK uses development sharing services and the same test signing certificate as v1.3.0.
- Local `lintDebug`, `testDebugUnitTest`, `assembleDebug`, and `assembleDebugAndroidTest` passed. The APK package, version, signature, and SHA-256 were inspected.
- The welcome and large-text instrumentation tests were compiled but not run: the emulator was unavailable. Live Google sign-in, sharing, visual and accessibility checks, physical-device testing, and an in-app update install remain unverified for this revision.
- This test-signed APK cannot update the original production-signed v1.0.0 installation. The production-signed release and backend verification remain separate work.

## Production audit 2026-12-07

| Gate | Evidence | Result |
| --- | --- | --- |
| Original signing key | Certificates from downloaded APKs and a locally signed 1.3.1 candidate | The candidate uses the original v1.0.0 key. v1.1.0 and v1.3.0 use the workstation test key. |
| Signed upgrade | API 35 emulator, local 1.3.1 candidate over the published v1.0.0 release | Android accepted the in-place upgrade and the test note remained visible. The test used synthetic app data. |
| Backup and restore | Release-variant repository and archive tests, API 35 document picker | Tests cover staged-media retry, restored drafts and archive compatibility. A signed candidate wrote to the chosen Documents folder. After clearing app-private data on the disposable emulator, a fresh launch restored the saved note using that folder and its recovery password. |
| Transfer from the test signer | Published v1.3.0 and a production-signed candidate on an API 35 emulator | v1.3.0 exported a v1 encrypted archive. Android refused the in-place update due to the different signer. A fresh install of the production-signed candidate imported the archive and displayed the original note. |
| Hosted production candidate | [GitHub Actions build](https://github.com/peterish8/rosit/actions/runs/47808538656) on `285568b` | Passed. The extracted APK checksum and original signing certificate were verified after download. The downloaded APK launched on API 35 and restored the synthetic test-signer library. Publication was skipped. |
| Hosted checks | [Android](https://github.com/peterish8/rosit/actions/runs/47808539391) and [backend](https://github.com/peterish8/rosit/actions/runs/47808539566) on `285568b` | Passed. Android instrumentation passed on API 26 and 35. |
| Production metadata | Convex deployment and live anonymous request | Deployment succeeded and rejected anonymous bucket access with the expected application error. |
| Backend validation | `npm run typecheck`, `npm test`, `npm audit --omit=dev`, Worker dry run | Passed. Backend tests cover retirement, incomplete retry and membership checks. |
| Production media gateway | Cloudflare Worker deployment and live anonymous request | Worker deployed with bucket-scoped B2 credentials and a 15-minute cleanup schedule. An anonymous media request returned HTTP 401 with `authentication_required`. |
| Sign-in, media and publication | Live production review | Signed two-account sign-in and media transfer, scheduled cleanup, and public release are pending. |

## 1.3.0 test release snapshot

| Gate | Evidence | Result |
| --- | --- | --- |
| Android 1.3.0 validation | JDK 21: `lintDebug`, `testDebugUnitTest`, `assembleDebug`; APK signer and manifest inspection | Passed on source `b833166`. APK is version code 4 and matches the v1.2.0 local test signer. |
| Hosted Android checks | [GitHub Actions run](https://github.com/peterish8/rosit/actions/runs/47799201191) on `b833166` | Passed: build, lint, JVM tests, release assembly, and API 26/API 35 instrumentation. |
| Backend validation | [GitHub Actions run](https://github.com/peterish8/rosit/actions/runs/47799017731) on `3278bd3`; `npm run typecheck`, `npm test` | Passed; 31 tests and `npm audit --omit=dev`. Backend source is unchanged in the follow-up CI-only commit. |
| Backblaze B2 storage smoke | Disposable random object, B2 S3 upload/HEAD/read, `b2 file info`, exact-version cleanup | Passed; two versions removed and a final read returned 404. |
| Latest published Android release | [GitHub release](https://github.com/peterish8/rosit/releases/tag/v1.3.0) | `v1.3.0` (version code 4), published with `rosit.apk` and its SHA-256 file. |
| Release signing | Local Android debug keystore, compared with the v1.2.0 signer | Same signer as v1.2.0. v1.1.0 also uses the workstation test key. |
| Signed update workflow | [Previous hosted release run](https://github.com/peterish8/rosit/actions/runs/47768644944) | Keystore password verification failed. Automatic release-on-push is disabled; the signed workflow is manual after a valid dedicated key is configured. |
| Development Worker deployment | Source changes and live B2 smoke | Updated Worker source is not deployed. The B2 storage smoke does not verify the Worker-to-Convex scheduled-cleanup path; production services are not configured. |
| Folder recovery after reinstall | Source and automated coverage | Encrypted rolling backups are implemented. Android requires selecting the folder again after reinstall before the app can read it. |
| Physical-device, TalkBack and performance checks | Device evidence | Pending. |

The v1.3.0 test APK can update v1.1.0 and v1.2.0 using the same workstation test signer. Switching to the production signer requires a fresh installation. See [release automation setup](../../RELEASE_AUTOMATION.md) for backup and restore guidance.

## 2026-12-07 v1.3.0 release artifact

- Source commit: `b833166` (tag `v1.3.0`)
- Package ID: `com.peterish8.rosit`
- Version name and code: 1.3.0 (4)
- Release: https://github.com/peterish8/rosit/releases/tag/v1.3.0
- APK SHA-256: `829d856ee67e36f508191ba410ef0fd7e272ce35badb0f76a2a1b46d95956302`
- Signer certificate SHA-256: `80d7ab5166b3a89c9829a8a1809bb6ad4e849797a4bbdf56f096c75059595f6b` (same local test signer as v1.2.0)
- Installation/upgrade smoke: pending when 1.3.0 was published. The production audit above records a later emulator transfer from 1.3.0.
- Development Worker: source is included in the release commit but has not been deployed; the disposable B2 smoke does not verify Convex membership or scheduled cleanup.

## Earlier verification snapshot

| Gate | Evidence | Result |
| --- | --- | --- |
| Build, lint, unit tests, release assembly | [Hosted run](https://github.com/peterish8/rosit/actions/runs/47538189273) on `dc85f01` | Passed |
| Instrumentation, API 26 x86_64 | [Hosted run](https://github.com/peterish8/rosit/actions/runs/47538189273) | 5 passed |
| Instrumentation, API 35 x86_64 | [Hosted run](https://github.com/peterish8/rosit/actions/runs/47538189273) | 5 passed |
| Room migration coverage | Instrumentation test and Room schema history | Room 5→6 passed on the candidate API 35 emulator. Earlier migration paths still need validation. |
| 25-point UX review | `archive/v1/.planning/docs/UX_QUALITY_CHECKLIST.md` | Partial candidate review below |
| Accessibility on running build | Emulator/device evidence | Home at 150% text and dark mode passed on the candidate API 35 emulator. Full TalkBack and mixed-language traversal are open. |
| Performance budget | Device, dataset, build, sample count, latency/frame timing | Pending measurement |
| Signed APK, signer, checksum, install smoke | v1.0.0 asset | Passed on API 26 and 35 emulators |
| App updates card and release read | v1.1.0 asset | Check reached GitHub and read the published release. Download, checksum, signer and installer were not exercised; the release key could not be unlocked here and GitHub's unnamed rate limit refused the next check. |
| Physical device | Device and OS details | Not run |

## Check record

For each run, record the commit, exact command or workflow URL, outcome, and any skipped work.

| Date | Commit | Environment | Command / workflow | Outcome and notes |
| --- | --- | --- | --- | --- |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | Windows, JDK 21, Android SDK 36 | `gradlew.bat --console=plain --max-workers=2 lint test assembleDebug assembleDebugAndroidTest assembleRelease` | Passed. 38 debug and 38 release unit-test executions. Debug, test, and unsigned minified release APKs assembled. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 35 emulator, x86_64 | `adb shell am instrument -w -r com.peterish8.rosit.test/androidx.test.runner.AndroidJUnitRunner` | 5 passed. Covers Room 5→6, playground theme switch, onboarding skip, first written memory and receipt after restart, and resolving a stored photo. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 35 emulator, debug APK with disposable data | ADB UI actions and screenshot review | Note save, receipt recovery, Home reopen, Trash restore, and Home at 150% text with dark mode passed. Home showed one primary capture control. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 26 emulator, x86_64 | `adb shell am instrument -w -r com.peterish8.rosit.test/androidx.test.runner.AndroidJUnitRunner` | The same 5 tests passed. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 26 emulator, temporary device credential | Android credential UI via ADB | Cancelling kept Welcome and Home gated. The valid OS credential unlocked the app. Temporary credential and app data were cleared afterward. |
| 2026-12-05 | `dc85f01` | Windows, JDK 21 | `gradlew.bat clean lint test assembleDebug assembleDebugAndroidTest assembleRelease` | Passed. 82 unit-test executions, 0 failures. Lint: 0 errors, 44 warnings, 5 hints. |
| 2026-12-05 | `dc85f01` | API 26 and 35 emulators, signed release APK | Clean install, scripted save, restart, reopen | Passed on both. |
| 2026-12-05 | `dc85f01` | API 35 emulator, APK downloaded from the release | SHA-256, signer, version, clean install, same smoke | Passed. |
| 2026-12-05 | `5ce3e6b` | Windows, JDK 21 | `gradlew :app:testDebugUnitTest --tests com.peterish8.rosit.features.updates.*` | Passed. Version order, release names, checksum parsing, notes, sizes, dates, file digest, release JSON and HTTPS-only asset rules. |
| 2026-12-05 | `5ce3e6b` | Windows, JDK 21 | `gradlew :app:testDebugUnitTest :app:lintDebug` | Passed. 57 unit-test executions, 0 failures; lint 0 errors, 64 warnings, 7 hints. |
| 2026-12-05 | `5ce3e6b` | Windows, JDK 21 | `gradlew :app:assembleRelease` and test-signer `apksigner` | Built minified release, signed for install, checksum `c624d0cd697244977e7f71369325d49c81061fff50d60481911558222f5ba8af`, published as `v1.1.0`. |
| 2026-12-05 | `5ce3e6b` | API 26 emulator, v1.1.0 release APK over the debug build | Settings → App updates, hold to sort, remove from bucket, trash and restore | Card showed 1.1.0 (2); the check reached GitHub and said up to date. Hold to sort, remove from a bucket, trash and restore passed. |
| 2026-12-05 | `5ce3e6b` | API 26 emulator, second update check | Settings → App updates → Check again | GitHub's unnamed rate limit refused the request; the card said "GitHub is busy on this network". Download, checksum, signer and installer paths were not exercised. |

## UX and accessibility review

Use one row per major flow and attach evidence. Score the 25 applicable checklist items as passed, failed, or awaiting evidence. Report the passed count, applicable count, and any inapplicable items with a reason. Keep source-only findings separate from automated semantics checks and observed TalkBack behavior.

| Flow | Build and device | Passed / applicable | Findings and evidence gaps |
| --- | --- | --- | --- |
| Dear You to durable save | Candidate debug, API 35 emulator | 6 / 25, 0 inapplicable | Observed passes 1, 2, 3, 4, 15, 20. Permission, error, assistive, locale, and hardware paths still need evidence. |
| Skip to usable Home | Candidate debug, API 35 emulator | 5 / 25, 0 inapplicable | Observed passes 1, 2, 3, 7, 12. Instrumentation found all four destinations and the empty Home capture action. |
| Capture/import and retry | Candidate debug, API 35 emulator | 2 / 25, 0 inapplicable | Automated passes 15 and 20 for a note and stored photo. Real cross-app shares, partial retries, and picker denial need an independent runtime pass. |
| Notes, search, and revisit | Candidate debug, API 35 emulator | 6 / 25, 0 inapplicable | Observed passes 1, 2, 3, 4, 15, 24. The note reopened after two restarts. Trash confirmed the action and provided recovery. Search coverage is at the repository level. |
| Lock, backup, and restore | Candidate debug and JVM tests | 2 / 25, 0 inapplicable | Automated passes 15 and 22 for encrypted backup round trip and invalid credentials. Native unlock, idle relock, and the complete UI restore route await device execution. |
| Keepsakes and reminders | Candidate source and JVM tests | 0 / 25, 0 inapplicable | Eligibility and exclusions have automated coverage. Export sharing, notification permission and taps, widget, and background recap behavior await runtime evidence. |

## Performance record

Measure on a named device with build type, OS, dataset/library size, cold or warm state, sample count, median and tail latency, and frame timing where applicable. Targets in `archive/v1/.planning/docs/PERFORMANCE_BUDGET.md` are hypotheses until measured.

| Interaction | Device / OS / build | Dataset and state | Samples | Measurement | Target | Result |
| --- | --- | --- | --- | --- | --- | --- |
| First durable save | API 35 x86_64 emulator, candidate debug | Clean app data, one typed note | 1 | 24.7 s from Welcome screenshot to durable receipt screenshot, including ADB and UI dump time | <30 seconds shortest path | Scripted sample only. Human activation and persistence latency are unmeasured. |
| Cached bucket open | | | | | <200 ms | Pending |
| Typical note save | | | | | <150 ms | Pending |
| Local search | | | | | <200 ms | Pending |
| Import / photo view | | | | | Responsive progress / frame timing | Pending |

## Release artifact record

Fill these fields only after testing the artifact built from the selected source commit. Never put signing credentials or key material in this document.

- Source commit: `dc85f013b8f48c5482e76dbae9a7777dc259e99a` (tag `v1.0.0`)
- Package ID: `com.peterish8.rosit`
- Version name and code: 1.0.0 (1)
- Artifact path or release URL: https://github.com/peterish8/rosit/releases/tag/v1.0.0
- APK SHA-256: `0b79b8b951c6cbd0c9cd1253f1c4e23f7b0935f01ca393187fb91b96c7c550f3`
- Signer certificate SHA-256: `68d6c0aa366ce74dfa88391486bd945462f791f17398584c94b251748c4b30f2`
- Install/upgrade and save/reopen smoke: clean install passed. No earlier release exists, so upgrade is untested.
- Downloaded asset matches tested APK: yes. After the repository was made public, anonymous requests to the versioned and latest links returned the APK with the same SHA-256.
- Open limitations: no physical device; TalkBack, performance budgets and the 25-point UX review are incomplete; notifications, widget, background recaps, export sharing, cross-app drop and pre-v5 Room migrations are unverified.

## 2026-12-06 local 1.2.0 candidate

- Source: uncommitted working tree on `d5d6021`, versionName `1.2.0`, versionCode 3. Firebase project `rosit-shared-memories` and Android registration exist; Firebase services and shared buckets are not integrated.
- `gradlew.bat --console=plain --max-workers=2 lint test assembleDebug assembleDebugAndroidTest assembleRelease` passed for the first candidate; the greeting and instrumentation-label changes were made during that run. A subsequent `assembleDebug assembleDebugAndroidTest` passed with those changes. The release APK and initial lint/unit result have not been rerun against the final greeting edit.
- API 26 emulator: same-signer `adb install -r` succeeded over the existing 1.1.0 debug install, version 1.2.0 (3) displayed in package metadata, and existing Home memory content remained visible. This is not a signed production upgrade test.
- First-run instrumentation is not run against this emulator because its setup clears the app database. Full flow, dark theme, TalkBack, physical-device, performance, signed release and update delivery remain unverified.

## 2026-12-06 onboarding and component follow-up

- Rebuilt the welcome reel as a 3.5-second photo-and-envelope illustration with solid surfaces; exported light/dark H.264 and still posters. Reduced motion uses the poster, and playback is muted, lifecycle-aware and non-looping. Reviewed exported still frames in both themes; actual physical-device video performance and complete frame-by-frame playback remain unverified.
- On API 26, `WelcomeMotionSmokeTest` passed two targeted tests covering the welcome action with motion enabled and the visible actions with reduced motion. The test did not clear the app library. Full onboarding, TalkBack, small screens and other API levels are still open.
- After the owner chose a unified cherry component palette with sage as the secondary accent, `:app:assembleDebug :app:testDebugUnitTest` passed. The API 26 emulator showed the updated Keepsakes grid and retained the existing library after same-signer upgrade. No physical-device or exhaustive 25-point review has been performed.
- Version remains the unreleased 1.2.0 (3) candidate. Firebase and shared bucket features are not integrated; no production update has been published.

- Follow-up after overlapping onboarding edits: corrected the Android player aspect ratio and accessibility description to match the 720 × 800 photo-and-envelope video currently selected by the Remotion composition. `:app:assembleDebug :app:testDebugUnitTest` passed, and both targeted API 26 welcome-motion smoke tests passed on the rebuilt app. Lint was not rerun after this two-line correction.

Correction: the selected Android resources are the 720 × 1280 art-directed clips and posters, not the separate photo-and-envelope exports. Playback aspect and description were aligned with the selected assets before commit; the last two-line correction requires fresh runtime verification.

## v1.3.8 (12) production candidate · 2026-12-21

- Source `30e86d158d88deab6e16c7276a0b483de8351741`. [Production signing run](https://github.com/peterish8/rosit/actions/runs/50841720938) passed with publication disabled.
- APK SHA-256 `e82e2e1aca9e0628bd92f16dcedf8f571315355bfc01448bc57e766cb6b02a71`. Package `com.peterish8.rosit`, version 1.3.8 (12), non-debuggable, signer SHA-256 `68d6c0aa366ce74dfa88391486bd945462f791f17398584c94b251748c4b30f2` matches v1.3.7. Workflow validated production service configuration.
- Revyl Android 14 Pixel 7 emulator: installed the signed candidate over public v1.3.7 (11) without clearing data. Reopened the seeded note, photo and bucket membership, and the unfinished draft with its staged photo and title. This covers the synthetic fixtures, not every possible user library.
- On the signed candidate, captured two photos, typed a caption, saved, and reopened one memory showing two photos. Dictate returned “Dictation couldn’t finish. Try again or type your caption.” Spoken recognition and physical-device dictation remain unverified. The emulator did not provide a working speech input test.
- A separate debug build on Revyl verified a five-digit Rosit PIN, incorrect-PIN rejection when changing screenshot access, both screenshot toggle states, and unlocking after process restart with the custom PIN. These checks do not establish system screenshot enforcement. Device credential and physical screen-off behavior remain unverified.
- Screenshots use synthetic test data. [Camera](evidence/v1.3.8/quick-camera.png), [typed caption](evidence/v1.3.8/typed-caption.png), [dictation error](evidence/v1.3.8/dictation-error.png), [saved memory](evidence/v1.3.8/two-photo-memory.png), [upgraded draft](evidence/v1.3.8/upgraded-draft.png), [privacy settings on debug](evidence/v1.3.8/privacy-settings-debug.png).
- Published as [v1.3.8](https://github.com/peterish8/rosit/releases/tag/v1.3.8) with explicit approval to ship with the dictation limitation. The latest-release API, tag source, downloaded APK and checksum matched the tested candidate.
