# Swarlyx lyrics providers

Swarlyx keeps YouTube Music as its only music catalogue and playback provider.
Lyrics lookup is a separate metadata-only capability.

## Lookup order

1. LRCLIB exact track lookup.
2. LRCLIB search, guarded by title, artist and duration matching.
3. LyricsPlus V2 aggregator (primary deployment followed by documented community mirrors).
4. Lyrics.ovh plain-text fallback.

LyricsPlus is queried with title, artist and duration only. No YouTube account
identity, watch history, playback telemetry, cookies or user credentials are
sent. The adapter consumes the public read endpoint only and never submits
community content.

## Timeline handling

LyricsPlus V2 line and word timestamps are retained as supplied. Word end
positions use supplied durations, then the next supplied word start, then a
small display-only fallback interval. Plain results remain untimed. Results
must pass the same conservative identity check before display or caching.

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

No scraper is copied into this application. Providers are isolated so a
failure or retirement cannot break YouTube Music playback.
