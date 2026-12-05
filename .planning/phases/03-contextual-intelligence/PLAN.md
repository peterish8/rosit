# Phase 03 · Contextual intelligence

**Requires** 02  
**Covers** INT-01, INT-02

## Work

1. Build a deterministic local context and ranking pipeline for suggested titles, buckets, people, groupings, and questions. Base inputs on explicit preferences, saved memories, and suggestion history. Offer an existing friend tag when a note matches a known name and require user confirmation. Filter hidden content before ranking, apply relevance and cooldown rules, and show at most one prominent proactive question.
2. Add What Roshini knows with review, edit, reset, and disable controls. Persist dismissals and exclusions for memories and people. Adapt Home to the content available, including large libraries imported on day one.
3. Offer Story Behind the Photo after a successful save. Ask one contextual question based on the memory, accept optional text or voice, and allow immediate dismissal. Keep the saved photo available independently of the answer.
4. Build Memory Whisper with explicit permission, recording, processing, editable result, saving, and recoverable error states. Prefer verified on-device recognition. Test English, Tamil, and bias hints based on confirmed names where the recognizer supports them. Preserve the original transcript and any successfully recorded audio. Provide separate or manual paths when audio capture and recognition cannot run together.

## Acceptance

- Deterministic tests confirm provenance, ranking, relevance, suppression, and exclusion of hidden memories and people. Dismissed prompts stay dismissed.
- A user can save a photo without answering a prompt and can add a story later. Preference edits change subsequent eligible prompts.
- On representative devices, verify supported recognition and document unavailable languages or features. Denied microphone access, no speech, cancellation, interruptions, and missing recognition preserve a usable capture or editing path.
