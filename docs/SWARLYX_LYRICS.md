# Swarlyx lyrics providers

Swarlyx keeps YouTube Music as its only music catalogue and playback provider.
Lyrics lookup is a separate metadata-only capability.

## Lookup and quality selection

1. LRCLIB exact track lookup.
2. LRCLIB search, guarded by title, artist and duration matching.
3. LyricsPlus V2 aggregator (primary deployment followed by community mirrors).
4. Lyrics.ovh plain-text fallback.

All identity-matched candidates are compared before selection. Word-synced
lyrics outrank line-synced lyrics, which outrank plain text. LRCLIB exact/search
plain results are retained as fallbacks while richer sources are checked; a
plain response can no longer prematurely hide a later synchronized result.
Equal-quality results retain source order, favouring the exact LRCLIB match.

LyricsPlus is queried with title, artist and duration only. No YouTube account
identity, watch history, playback telemetry, cookies or user credentials are
sent. The adapter consumes the public read endpoint only and never submits
community content.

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

lrc.red is under evaluation as an additional timed-lyrics source. Its API
requires an identifying User-Agent containing an app/site link and contact
email, plus a visible link back to lrc.red wherever its lyrics are shown.
Those attribution requirements must be represented in the lyrics UI before
the provider is enabled.

Unison is also under evaluation, not enabled. Its community licence limits
use to individuals, non-profits, public institutions and fully open-source
projects whose lyrics are free to every user. Its API additionally requires
credit to Unison and the lyric submitter. These requirements need a compatible
product/licensing decision and attribution UI before integration.

No scraper is copied into this application. Providers are isolated so a
failure or retirement cannot break YouTube Music playback.
