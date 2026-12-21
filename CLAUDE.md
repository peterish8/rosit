# Claude instructions for rosit

Read and follow [AGENTS.md](AGENTS.md) for this repository. It is the shared source of project instructions for product behavior, privacy, visual design, accessibility, release signing, versioning, and updater verification. Follow the linked product and release documents as well.

In particular, when the user asks for the real app or an update, produce the production-signed release with production services; never substitute a debug or test APK or mark one as the latest stable release. Preserve existing installations and disclose any unverified functionality or signing migration requirement.

For Quick Camera, use the [design, acceptance checks, and lessons](.planning/docs/QUICK_CAMERA.md). Keep candidate device evidence distinct from signed upgrade evidence and preserve keyboard caption entry wherever on-device dictation is unavailable.

For App lock and screen capture, use the privacy rules in [AGENTS.md](AGENTS.md). Verify PIN authorization in both directions and keep screenshot policy independent of the selected unlock method.

Quick Camera tile capture must never load existing memories or drafts while Rosit is locked. Allow up to 20 new photos and a caption without a Rosit PIN.
