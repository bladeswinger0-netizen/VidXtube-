# Swarlyx lyrics providers

Swarlyx keeps YouTube Music as its only music catalogue and playback provider.
Lyrics lookup is a separate metadata-only capability.

## Lookup and quality selection

1. LRCLIB exact track lookup.
2. LRCLIB search, guarded by title, artist and duration matching.
3. Better Lyrics documented public API: cache-first syllable TTML, then keyless QQ word-timed QRC, then KuGou line-synced LRC.
4. LyricsPlus V2 aggregator (primary deployment followed by community mirrors).
5. Lyrics.ovh plain-text fallback.

All identity-matched candidates are compared before selection. Word-synced
lyrics outrank line-synced lyrics, which outrank plain text. LRCLIB exact/search
plain results are retained as fallbacks while richer sources are checked; a
plain response can no longer prematurely hide a later synchronized result.
Equal-quality results retain source order, favouring the exact LRCLIB match when no richer source wins.

Better Lyrics is accessed only through its documented public API at api.betterlyrics.org.
The default TTML endpoint is cache-first and can require an API key for uncached
requests; no private extension API, session cookie or API key is used. The
documented QQ and KuGou endpoints are attempted as keyless fallbacks. Low
reported TTML match scores are rejected, and returned timestamps are checked
against the requested recording duration. Lyrics displayed from this source
show an in-app credit link to the Better Lyrics project.

LyricsPlus is queried with title, artist and duration only. No YouTube account
identity, watch history, playback telemetry, cookies or user credentials are
sent. The adapter consumes the public read endpoint only and never submits
community content.

## Local lyric search and romanization

Lyrics lines are indexed in a Room FTS4 virtual table on-device. Existing
cached lyrics are backfilled during the 6-to-7 database migration; new lyrics
replace their own indexed lines transactionally. Search never sends lyric
content to a server. Non-Latin line romanization uses Android's bundled ICU transliterator on
Android 10+; Android 8/8.1 safely fall back to Latin diacritic normalization
only. Results are device-local, memory-cached, and controlled by an explicit
player toggle. Unsupported older-device scripts are left unchanged rather
than shown as invented phonetics. Romanization is not translation.

## Timeline handling

LyricsPlus V2 line and word timestamps are retained as supplied. Word-only
responses can establish a line's timestamp from the first valid word timestamp;
words are normalized into chronological order before timeline use. Negative
word timestamps are discarded. Word end positions use supplied durations, then
the next later word start, then a small display-only fallback interval. Plain
results remain untimed. Results must pass the same conservative identity check
before display or caching.

## Source and rights boundaries

The LyricsPlus backend is Apache-2.0 licensed, but its notice states that
lyrics remain the property of their rights holders and that its API does not
grant redistribution permission. Service availability and permitted use must
be reviewed independently of source-code licensing.

Genius page scraping is intentionally not integrated: Genius terms prohibit
automated scraping, and its official developer API exposes song metadata but
does not provide raw lyric text. FantoX's Genius scraper is EPL-2.0 and
explicitly describes educational use; the other supplied legacy scrapers
either have no declared repository licence or are archived. They are research
references, not production dependencies.

lrc.red is not integrated directly, as requested. The Better Lyrics public API
is a separate documented interface and is used without the lrc.red client
endpoint or its contact-email requirement.

Unison is also under evaluation, not enabled. Its community licence limits
use to individuals, non-profits, public institutions and fully open-source
projects whose lyrics are free to every user. Its API additionally requires
credit to Unison and the lyric submitter. These requirements need a compatible
product/licensing decision and attribution UI before integration.

The SimpMusic community lyrics database is not enabled: its public project
describes contributed lyrics as educational/personal, non-commercial use, so
compatibility with this app's distribution model is not established. No
SimpMusic source code or community lyrics are copied.

No scraper is copied into this application. Providers are isolated so a
failure or retirement cannot break YouTube Music playback.


## Android playback and rendering

Swarlyx consumes Better Lyrics' documented public API rather than the browser
extension's private runtime or credentials. TTML parsing preserves nested
formatting spans while collecting only the outermost timed syllable/word unit,
preventing duplicate text and overlapping word cues. The player clock is read
at 20 Hz; active lyric rows are smoothly centered in the viewport, and word
highlighting uses the same playback position and user sync offset.

The browser renderer's clock-following and auto-scroll behavior in
[Braccato](https://github.com/better-lyrics/braccato) is used as an architectural
reference; its TypeScript renderer is not bundled into the Android app.
Better Lyrics remains credited in the lyrics UI. Its API's public cache-first
and keyless fallback boundaries are respected; no extension API key, cookies,
or private endpoints are used.


## Optional Python lyrics engine

The repository now includes `lyrics-service/`, a deployable FastAPI service.
It is deliberately off-device: no Python interpreter, scraper runtime, or
additional native library is added to the Android APK. The service is optional
and uses SQLite WAL caching with bounded input and response sizes.

The Android provider is enabled only when the build receives
`SWARLYX_LYRICS_API_BASE_URL` (or Gradle property
`swarlyxLyricsApiBaseUrl`) pointing to an HTTPS deployment. An unset endpoint
does not disable native Better Lyrics, LRCLIB, LyricsPlus or Lyrics.ovh lookup.
Room remains the device-local cache and cached lyrics remain available offline.

The server runs documented Better Lyrics endpoints and LRCLIB in parallel,
preferring the higher-precision Better Lyrics response. The optional
`syncedlyrics` fallback is disabled by default and must be explicitly enabled
on the server after reviewing its upstream provider terms. No JioSaavn or Genius
scraper, private extension endpoint, account credential, or stream URL is used.
