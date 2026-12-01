# LUMINOUS Gateway — Cloudflare Worker

Public HTTPS API in front of all providers. Provider credentials live **only** as Worker
secrets; nothing sensitive is compiled into the APK.

Live endpoint: **https://luminous-gateway.ayanbasit269.workers.dev**

## Architecture

```
Android (HTTPS) → Cloudflare Worker → Apple Music REST (secret token)
                                    → YouTube Music (ytmusic-api)
                                    → LRCLIB / Musixmatch / Genius (secrets where needed)
                                    → normalized JSON
```

The Python FastAPI app in `../backend` remains the local/dev engine (`run.bat`, port 8000).
The Worker implements the same normalized contract so a separate Python host is not required.
This is deliberate: a standard JS Worker cannot execute FastAPI/ytmusicapi directly.

## Endpoints

| Endpoint | Meaning |
|---|---|
| `GET /api/health` | Worker + provider configuration status |
| `GET /api/search?q=&limit=` | Parallel Apple + YouTube search, dedupe, rank, attribution |
| `GET /api/lyrics?title=&artist=&album=&duration_ms=` | Multi-source lyrics (LRCLIB, Musixmatch, Genius), synced lines, attribution |
| `GET /api/providers/status?probe=true` | Config status + live provider probe |
| `GET /api/artist/:id`, `GET /api/album/:id` | Apple catalog metadata (honest error when unconfigured) |
| `GET /api/diagnostics` | Alias of provider status |

## Deploy / secrets

Authentication was done with `CLOUDFLARE_API_TOKEN` supplied by the user (never written to disk).

```bat
cd cloudflare
npm install
npx wrangler deploy
```

Set only credentials you actually possess — Wrangler reads each value from a prompt, never from source:

```bat
npx wrangler secret put APPLE_DEV_TOKEN
npx wrangler secret put MUSIXMATCH_API_KEY
npx wrangler secret put GENIUS_ACCESS_TOKEN
```

Current deployment: **none of those three provider credentials exist in this environment**, so
they were **not** uploaded. Apple/Musixmatch/Genius report `not_configured` and LRCLIB +
YouTube Music work with no key. The Cloudflare API token is a deployment credential, not a
provider secret, and is intentionally not bound to the Worker.

## Verification

```bat
set WORKER_URL=https://luminous-gateway.ayanbasit269.workers.dev
python tests\worker_test.py
```

Last live run: 0 failures — 5 real searches, synced lyrics (35 LRC lines for
"Blinding Lights" by The Weeknd), provider status and live probe. A browser-like User-Agent
is used because workers.dev bot protection rejects the default Python client.

## Notes

- Responses carry permissive CORS; there is no client-side secret to protect.
- Lyrics are cached per isolated worker for `LYRICS_CACHE_TTL` seconds.
- Genius returns a **link only**; it never claims full licensed lyrics.
