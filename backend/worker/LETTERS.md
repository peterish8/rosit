# rosit-letters Worker

Optional cloud writing, transcription and photo classification for signed-in users. The app works without them: it can write a plain letter itself, keep speech local and use on-device image labeling.

## Routes

All routes are `POST` with `Authorization: Bearer <Google ID token>`.

| Route | Send | Success |
| --- | --- | --- |
| `/letter` | JSON: `requestId` (36-character UUID), `words` (1 to 3000 characters), `voice` (0 diary, 1 text to a friend, 2 short note), optional `allowGroq`, `allowRouter` | `{"text":"Title\nEntry","provider":"cloudflare"}` |
| `/transcribe` | `Content-Type: audio/wav`, 16 kHz mono 16-bit PCM with a 44-byte header, up to 3,840,044 bytes (two minutes) | `{"text":"...","provider":"deepgram"}`, or for silence `{"text":"","silent":true,"provider":"..."}` |
| `/vision` | JSON with one base64 JPEG (up to 2 MB), up to 100 `{id,name}` local buckets and up to 100 `{bucketId,title}` recent memory titles | Up to six image labels and either a matching local bucket ID or a suggested new name |

## Order

Writing:

1. Cloudflare Workers AI `gemma-4-26b-a4b-it`, joined after 6.5 s (or at once on failure) by `gemma-sea-lion-v4-27b-it`.
2. Groq `openai/gpt-oss-20b`, only if this request has `allowGroq: true`.
3. OpenRouter `openrouter/free`, only if the request has `allowGroq` and `allowRouter` both true and OpenRouter is turned on (below).

Speech: Deepgram Nova-3 first (`language=multi`, hints `ta` and `en`, `mip_opt_out=true`), then Groq `whisper-large-v3-turbo` if Deepgram fails, has low confidence, or returns an empty result. The app offers this only after the owner asks to send that one recording.

Vision: Cloudflare Workers AI `@cf/microsoft/resnet-50` classifies the single selected image. The Worker matches its labels against the bucket names and recent titles supplied in that request. It never writes a bucket or memory.

A provider with no key is skipped. A reply that is empty, cut off, badly shaped, a refusal, too long, or in a different script (Tamil or not) counts as a failure and the next one is tried.

**Silence.** If Deepgram returns no words and Groq is available, Groq checks the same recording. Groq's clear silence or a second doubtful silence is returned as silence; a Groq transcript wins if it has words. If Groq fails or is unavailable, an empty Deepgram response is accepted only when Deepgram was the only provider available.

## Limits

- Each route allows 20 requests a minute per network address before sign-in is checked, then 10 a minute per account. Letters, speech and photo suggestions count separately. A letter is checked for its style: a diary always opens "Dear Diary," and the other two never do unless it was said. Cloudflare counts these approximately, per location.
- Letter JSON up to 16,000 bytes. Sizes are counted while the upload streams.
- Vision JSON up to 2,800,000 bytes, image bytes up to 2,000,000, with no more than 100 buckets and 100 recent titles.
- Letter providers: 14.5 s Cloudflare, 8 s Groq, 9 s OpenRouter, 32 s in all. The app should wait 42 s.
- Speech providers: 20 s Deepgram, 15 s Groq, 40 s in all. The app should wait 55 s.
- Vision inference: 20 s for the full request. Each route has separate address and account rate-limit keys.
- After a 429 or 5xx a provider rests for its `Retry-After` time (otherwise 60 s or 30 s). A bad key, no credit or a missing model rests it for 10 minutes. Three timeouts in a row rest it for a minute. A refusal of our input does not. This memory lasts only as long as one Worker instance.
- Free tiers only. Do not enable paid overage. When a free allowance runs out that provider fails and the next is tried. Current Groq limits are on the account's Limits page.

## Errors

The body is `{"error":"<code>"}`. Provider messages are never passed on.

| Status | Code |
| --- | --- |
| 400 | `bad_request`, `bad_audio`, `bad_image` |
| 401 | `unauthorized` |
| 404 | `not_found` |
| 413 | `too_large` |
| 415 | `unsupported_type` |
| 429 | `rate_limited` (with `Retry-After: 60`) |
| 503 | `unavailable` |

## Privacy and consent

- Nothing is stored or logged by the Worker, and Worker observability is off.
- A letter request without `allowGroq: true` stays on Cloudflare. The app must ask for each use before sending either flag.
- Calling `/transcribe` sends the recording to Deepgram and, if needed, Groq. The app must ask for each recording first and say so.
- Calling `/vision` sends one resized photo, local bucket names and recent memory titles to Cloudflare Workers AI after an explicit action. It sends no voice, story body, full library or bucket mutations.
- Deepgram is called with `mip_opt_out=true`. Check Groq's data retention setting in its console.
- OpenRouter is asked for zero data retention, no data collection and zero price. Some endpoints may still keep data for safety review unless the account itself is set to zero data retention only.

## Deploy

Run in `backend/worker`:

```
npx wrangler deploy --config letters.toml --keep-vars
```

Secrets `GROQ_API_KEY`, `DEEPGRAM_API_KEY` and `OPENROUTER_API_KEY` are set with `wrangler secret put` and never live in files.

## Turning OpenRouter on

First, in the OpenRouter account, set privacy to zero data retention endpoints only and check that free models are still available under that setting. Then add this line under `[vars]` in `letters.toml` and deploy:

```
OPENROUTER_ZDR_CONFIRMED = "true"
```

Remove the line to turn it off.
