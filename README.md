# LUMINOUS — Android music application (v3: Cloudflare gateway + lyrics + glass)

A native Kotlin / Jetpack Compose music app backed by a FastAPI service that
unifies **YouTube Music** (ytmusicapi 1.12.4) and **Apple Music** metadata.

## Layout

```
backend/   FastAPI service, provider adapters, unified search, lyrics, diagnostics
cloudflare/ TypeScript Worker — public HTTPS gateway with server-side secrets
android/   Kotlin/Compose app (Media3, Room, DataStore, Retrofit, Coil, Liquid Glass)
docs/      Final delivery reports
deliverables/  Built APKs
tools/     one-off install/probe scripts (not shipped)

Live API: https://luminous-gateway.ayanbasit269.workers.dev
See cloudflare/README.md and docs/PHASE3_DELIVERY_REPORT.md.
```

## Run the backend

```bat
cd backend
pip install -r requirements.txt
copy .env.example .env
run.bat                       REM binds 0.0.0.0:8000
```

Test it: `GET /api/health`, `GET /api/search?q=blinding%20lights&limit=10`,
`GET /api/explore`, `GET /api/diagnostics?probe=true`. Interactive docs at `/docs`.

### Apple Music credentials

Copy `backend/.env.example` to `.env` and set `APPLE_MUSIC_DEV_TOKEN` to a real
Apple Developer token. Without it, the Apple provider is reported to the app as
`not_configured` with an explicit warning — it never silently returns an empty
result, and a YouTube-only result set still works.

## Run/build the Android app

```bat
cd android
gradlew assembleDebug
gradlew assembleRelease
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.
Copies are in `deliverables/`.

### Connecting Android → backend

* Emulator: default `http://10.0.2.2:8000` works out of the box.
* Physical device: open **Settings → Backend connection**, enter your computer's
  LAN address (e.g. `http://192.168.1.10:8000`), tap **Save**, then
  **Test connection**. The backend must be started with `--host 0.0.0.0` and
  Windows Firewall must allow Python on port 8000. For real deployments use HTTPS.

No credentials or provider tokens are compiled into the APK.

## What is honest about playback

Provider results are **metadata only**. ytmusicapi does not provide a licensed
audio-streaming API here, and the Apple Music wrapper's download path requires a
Widevine device and user token — neither is used. The app only plays audio you
import yourself (Storage Access Framework) through Media3, plus Apple preview
clips when a token is configured. No DRM is bypassed and no lossless quality is
claimed without verified file metadata.

See `docs/FINAL_DELIVERY_REPORT.md` for verification results and limitations.
