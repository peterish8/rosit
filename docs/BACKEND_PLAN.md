# Rosit v2: photos, AI and updates

The plan 2.0 was built from. For how the app works now, read [ARCHITECTURE.md](ARCHITECTURE.md).

## Implementation status

The native v2 app includes local capture, library, diary, drafts, voice, shared buckets, privacy, backups and updates. Automated coverage includes the version 7 migration. A physical-device upgrade, Google sign-in and two-account media transfer still need evidence.

The dedicated rosit-letters Worker uses Cloudflare Workers AI via a binding and checks the existing Convex session. The user must opt in per transcript. A recovery job never sends data. Phone writing comes first and the plain local letter is the fallback. Groq can also write letters once "Let others help if that fails" is on in Settings (off by default), and a recording the owner sends goes to Groq, then Deepgram, to become text (see [the letters Worker](../backend/worker/LETTERS.md)). Personal photo backup, OpenRouter and Gemini API are not enabled. The provider table below describes future options and historical limits, not promises.

## Photos

1. The phone is the main copy. A photo goes into private storage first, and saving never waits for the internet.
2. Cloud backup is off until the owner turns it on. It would reuse the existing Worker, private
   Backblaze B2 bucket and Convex records. Today that backend serves shared buckets only.
3. Encrypt personal photos on the phone before upload. The recovery key needs its own design: losing it loses the backup.
4. Upload in the background, resume after a break, check SHA-256, and mark a photo backed up only after the check.
5. Never delete the phone's copy because a cloud copy exists.

Storage choice: keep B2, since it already works. Cloudflare R2 is the alternative, with 10 GB-month free and free
downloads (https://developers.cloudflare.com/r2/pricing/). B2 has free downloads up to three times the stored data
(https://www.backblaze.com/cloud-storage/pricing); its free storage amount still needs checking.

## AI, in order

| Order | Provider | Used for | Free limit | Privacy |
| --- | --- | --- | --- | --- |
| 1 | ML Kit and Android on the phone | Photo labels, speech, letters on supported phones | No account | Stays on the phone |
| 2 | Cloudflare Workers AI | Speech, letters | 10,000 Neurons a day | No retention for standard use, no training |
| 3 | Groq | Speech, letters | Per model; the account page is final | Turn zero data retention on |
| 4 | OpenRouter | Letters | 50 requests a day, 20 a minute | Keep the training setting off |
| 5 | Gemini API, free tier | Last resort | Shown in AI Studio | Google may use content, so opt-in only |
| End | Plain letter on the phone | Always works | None | Stays on the phone |

Sources: https://developers.cloudflare.com/workers-ai/platform/pricing/,
https://developers.cloudflare.com/workers-ai/platform/data-usage/, https://console.groq.com/docs/rate-limits,
https://console.groq.com/docs/your-data, https://openrouter.ai/pricing,
https://ai.google.dev/gemini-api/docs/pricing, https://ai.google.dev/gemini-api/docs/rate-limits.

Starting models: `@cf/openai/whisper-large-v3-turbo` for speech, `@cf/google/gemma-4-26b-a4b-it` for letters, then
`openai/gpt-oss-20b` on Groq. Compare them on invented Tamil, English and mixed samples before choosing.

### Keys and fallback

- Keys are Worker secrets. They never go in the app, the repository or chat.
- Cloudflare uses the Worker's own AI binding, so it needs no extra key.
- Each fallback is a different provider. Extra keys for one provider do not add free quota on Groq or Gemini.
- The app calls one signed-in Worker route with a request id, so a retry can not create two letters.
- Limits per try: 20 s for letters, 60 s for speech. On 429, respect `retry-after` and move on.
- After three failures in a row, skip that provider for 10 minutes. Do not retry a bad request elsewhere.
- Log provider, time taken and error type. Never log words, photos, voice or keys.
- Accept a reply only if it has a title and a body of sensible length. Otherwise use the next one.

## Models on the phone

- Photo labels are bundled with the app and need no download.
- Speech packs and Gemini Nano show as ready, downloadable, downloading or missing. Downloads start only on a tap.
- Gemini Nano works on some recent phones and only while the app is on screen (https://developers.google.com/ml-kit/genai).
- Missing models never block saving. The recording stays, and the owner can type.

## When something is slow or fails

1. Words, voice and photos are in a draft before any AI starts.
2. After 8 seconds: "This is taking longer than usual. It will carry on in the background."
3. The draft shows working, ready or failed. A notification says only that a letter is ready.
4. A failure keeps the draft and offers Try again and Keep my words.
5. Offline, no permission, full storage, damaged photo and missing model each get their own message.

## Updating without losing data

- Same application id (`com.peterish8.rosit`), same production signing key, higher version code (20 or more).
- The database moves from 7 to 8 by adding two tables. No old table is changed.
- Before the first upgrade, the database is copied to private storage. Photos stay where they are.
- Before release, test a real version 7 library with photos, drafts, buckets, settings and a PIN on a phone.
- GitHub builds 1.1.0 to 1.3.0 used a test certificate. Android will not update those in place: export an encrypted
  backup, check that it restores, and only then reinstall.
- The release workflow builds the app and verifies the production candidate before publication.

## Follow-up

Keep additional cloud providers and encrypted photo backup disabled pending provider-specific approval and recovery testing.
