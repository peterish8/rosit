# rosit-letters Worker

Two optional helpers for signed-in users. The app works without them: it can write a plain letter itself and the user can always type.

## Routes

Both are `POST` with `Authorization: Bearer <Google ID token>`.

| Route | Send | Success |
| --- | --- | --- |
| `/letter` | JSON: `requestId` (36-character UUID), `words` (1 to 3000 characters), `voice` (0 diary, 1 text to a friend, 2 short note), optional `allowGroq`, `allowRouter` | `{"text":"Title\nEntry","provider":"cloudflare"}` |
| `/transcribe` | `Content-Type: audio/wav`, 16 kHz mono 16-bit PCM with a 44-byte header, up to 3,840,044 bytes (two minutes) | `{"text":"...","provider":"groq"}`, or for silence `{"text":"","silent":true,"provider":"..."}` |

## Order

Writing:

1. Cloudflare Workers AI `gemma-4-26b-a4b-it`, joined after 6.5 s (or at once on failure) by `gemma-sea-lion-v4-27b-it`.
2. Groq `openai/gpt-oss-20b`, only if this request has `allowGroq: true`.
3. OpenRouter `openrouter/free`, only if the request has `allowGroq` and `allowRouter` both true and OpenRouter is turned on (below).

Speech: Groq `whisper-large-v3-turbo`, then Deepgram `nova-3` (`language=multi`, hints `ta` and `en`).

A provider with no key is skipped. A reply that is empty, cut off, badly shaped, a refusal, too long, or in a different script (Tamil or not) counts as a failure and the next one is tried.

**Silence.** Accepted at once when Groq is clearly sure there was no speech. When Groq only suspects it, Deepgram is asked, and silence is reported if Deepgram hears nothing too. If Groq failed, an empty Deepgram reply is an error, not silence. If there is no Groq key, Deepgram decides.

## Limits

- 20 requests a minute per network address before sign-in is checked, then 4 a minute per account. Cloudflare counts these approximately, per location.
- Letter JSON up to 16,000 bytes. Sizes are counted while the upload streams.
- Letter providers: 14.5 s Cloudflare, 8 s Groq, 9 s OpenRouter, 32 s in all. The app should wait 42 s.
- Speech providers: 15 s Groq, 20 s Deepgram, 40 s in all. The app should wait 55 s.
- After a 429 or 5xx a provider rests for its `Retry-After` time (otherwise 60 s or 30 s). A bad key, no credit or a missing model rests it for 10 minutes. Three timeouts in a row rest it for a minute. A refusal of our input does not. This memory lasts only as long as one Worker instance.
- Free tiers only. Do not enable paid overage. When a free allowance runs out that provider fails and the next is tried. Current Groq limits are on the account's Limits page.

## Errors

The body is `{"error":"<code>"}`. Provider messages are never passed on.

| Status | Code |
| --- | --- |
| 400 | `bad_request`, `bad_audio` |
| 401 | `unauthorized` |
| 404 | `not_found` |
| 413 | `too_large` |
| 415 | `unsupported_type` |
| 429 | `rate_limited` (with `Retry-After: 60`) |
| 503 | `unavailable` |

## Privacy and consent

- Nothing is stored or logged by the Worker, and Worker observability is off.
- A letter request without `allowGroq: true` stays on Cloudflare. The app must ask for each use before sending either flag.
- Calling `/transcribe` sends the recording to Groq and possibly Deepgram. The app must ask for each use first and say so.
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
