# rosit tech stack

| Layer | Implementation |
| --- | --- |
| Android app | Kotlin 2.2.20, Jetpack Compose BOM 2025.10.01, Material 3, Navigation Compose 2.9.5, Lifecycle 2.9.4 |
| Android build | Gradle wrapper 8.14.3, Android Gradle Plugin 8.11.0, KSP 2.2.20-2.0.4, JDK 21 in CI, JVM target 17, compile and target SDK 36, minimum API 26 |
| Storage and jobs | Room 2.8.3, DataStore 1.1.7, app-private media, WorkManager 2.10.5, Kotlin coroutines 1.10.2 |
| Media and device integration | CameraX 1.5.1, Coil 3.3.0, Android recording and playback, photo picker, Storage Access Framework, platform speech recognition |
| Device and shared account protection | AndroidX Biometric 1.1.0, Android Keystore, Credential Manager and its Play Services adapter 1.3.0, Google ID library 1.1.1 |
| Shared backend | TypeScript, Convex queries and mutations, direct Google OIDC ID tokens, Cloudflare Workers with Wrangler, Backblaze B2 private object storage, aws4fetch signing for S3 requests |
| Testing and delivery | JUnit 4, Robolectric, AndroidX instrumentation, Vitest with convex-test, GitHub Actions, R8, apksigner, GitHub Releases |
| Onboarding asset tooling | Remotion 4.0.548 and React 19.3.1 in a separate package. Android plays bundled renders with still-image fallbacks. |

Use JDK 21 and Android SDK Platform 36 for local Android verification. Backend CI uses Node.js 22 and installs from the lockfile with `npm ci`. The Gradle catalog and lockfiles own dependency versions. Firebase Auth, Analytics, Crashlytics, and App Check are absent from the current Android dependencies and backend authentication path.

Sources [Android catalog](../gradle/libs.versions.toml) · [app build](../app/build.gradle.kts) · [Gradle wrapper](../gradle/wrapper/gradle-wrapper.properties) · [backend manifest](../backend/package.json) · [backend lockfile](../backend/package-lock.json) · [motion manifest](../motion/rosit-onboarding/package.json)
