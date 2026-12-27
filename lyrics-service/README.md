# Swarlyx Python Lyrics Engine

Optional off-device FastAPI lyrics provider. It is not bundled in the Android APK,
is not required for playback, and receives only title, artist, optional album,
duration and canonical video ID. It never receives account identity, cookies,
watch history, playback telemetry or stream URLs.

## Run
```bash
python -m venv .venv
. .venv/bin/activate
pip install -r lyrics-service/requirements.txt
uvicorn main:app --app-dir lyrics-service --host 0.0.0.0 --port 8000
```
Endpoints: `GET /healthz` and `GET /v1/lyrics?title=...&artist=...&duration=...`.
Deploy behind HTTPS. Configure builds with environment variable
`SWARLYX_LYRICS_API_BASE_URL=https://your-host.example` or Gradle property
`swarlyxLyricsApiBaseUrl`. Leave unset to disable this provider; native providers
continue working.

## Provider order and safeguards
- Better Lyrics documented public endpoints: TTML, QQ QRC, then KuGou LRC.
- LRCLIB exact lookup is checked against normalized title, artist and duration.
- `syncedlyrics` is an opt-in final timed fallback. Enable with
  `SWARLYX_ENABLE_SYNCEDLYRICS=true`; it runs off the event loop with an 8-second
  timeout. Review upstream provider terms and availability before enabling.
- No JioSaavn/Genius scraper, private extension API, account cookies, or unofficial
  YouTube Music credential flow is included.
- SQLite WAL cache, normalized identity keys, positive and short negative TTLs,
  input limits, bounded provider responses and redirects disabled.

## Tests
`python -m unittest discover -s lyrics-service/tests -v`
