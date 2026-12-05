# Phase 00 · Art direction

**Requires** None  
**Covers** ART-01, ART-02

Use the [Roshini design specification](../../../DESIGN.md) for the reference interpretation, visual rules, and component review.

## Work

1. Audit the workspace, existing instructions and assets, JDK, Android SDK, Gradle, emulator, and physical-device access. Use official documentation to validate stable Kotlin, AGP, Compose BOM, and AndroidX combinations. Confirm API 26 as the minimum or document the constraint that changes it.
2. Initialize a lean native Android project if the audit confirms a greenfield workspace. Use Kotlin, Compose, Material 3, a Gradle version catalog, and a debug build target. Confirm that the app launches before building feature screens.
3. Review accessible references for onboarding, journaling, photo collections, and motion. Record source URL, observation, and intended application for each inspected reference. Start with the brief's Floret, Retro, Cosmos, Pinterest, Mininote, Finch, How We Feel, Day One, and Partiful references.
4. Define semantic Cherry Letters and Midnight Letters tokens. Use Warm Paper `#FFF8F0`, Porcelain `#FFFCF8`, Ballet Pink `#F5DCE3`, Cherry Jam `#A8324B`, and Cocoa Ink `#38272E` as light anchors. Take the full semantic palette from the brief. Bundle licensed Fraunces and DM Sans, reserve Caveat for decorative captions, and verify Tamil fallback. Set a 4dp spacing grid, 20dp screen gutters, and 48dp minimum targets. Use Phosphor Regular and Fill icons.
5. Create the six-petal Little Keepsakes flower and envelope direction. Track asset provenance and licenses. Document motion durations, reduced-motion alternatives, and semantic haptic events.
6. Build a debug-only playground with buttons, inputs, navigation, sheets, selection and memory cards, loading, empty, error, and success states. Show the light and dark treatments and iterate on the shared primitives before applying them to screens.

## Acceptance

- A debug build compiles, launches on an available Android target, and opens the playground.
- The playground demonstrates both themes, disabled states, long text, mixed Tamil and English, font scaling, contrast, and reduced motion.
- Design references, system tokens, illustration provenance, and motion rules are documented with any device or asset constraints.
