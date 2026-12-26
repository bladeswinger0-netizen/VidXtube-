# YouTube repository research and integration audit

Date: 2026-12-22
Target: VidxSrot : Peak only

## Scope and integration rules

This audit covers the 18 repositories supplied for VidxSrot and additional active Android/Kotlin YouTube client projects. The app remains YouTube-only. No AY+ Srot code, branding, player architecture, or music-app integrations are in scope.

The repository is licensed GPL-3.0-or-later. A repository's public availability is not permission to copy its code. Before source reuse, preserve required notices, confirm file-level licensing, record provenance, and verify dependency/build compatibility. Repositories without an explicit license are reference-only; no source code from them is copied.

Python, PHP, JavaScript, and C# scrapers are not directly embeddable in this Android/Kotlin app. Their API contracts, parsing strategies, test fixtures, and reliability patterns can inform native Kotlin implementations, but a language port is a separate implementation.

## Supplied repositories

| Repository | What it provides | Decision |
|---|---|---|
| [dinaraparanid/yt-url-extractor-kt](https://github.com/dinaraparanid/yt-url-extractor-kt) | Kotlin/Android Ktor extension for extracting YouTube media URLs, metadata, DASH/HLS manifests and deciphered formats. GPL-3.0; last pushed 2023-11-18. | Study only. It overlaps NewPipeExtractor and is older; do not add a second competing extractor or legacy Ktor stack without a concrete capability gap. |
| [ScrapingBee/youtube-scraper-api](https://github.com/ScrapingBee/youtube-scraper-api) | Cookbook for a hosted paid API: search videos/channels/playlists, metadata and subtitles. Requires a ScrapingBee bearer key; search consumes credits. README states MIT for cookbook material, but the hosted service remains commercial. | Do not make the app depend on a paid third-party API. Use its response-field and filter documentation as comparison material only. |
| [vsmutok/ytscrape](https://github.com/vsmutok/ytscrape) | Active Python InnerTube client with typed immutable models, search filters, pagination, video/channel metadata, comments/replies and transcripts. MIT; Python 3.10+. | Strong design reference for typed results, pagination, bounded results, localization, retries and fixture-driven tests. Not an Android runtime dependency. |
| [hridaydutta123/the-youtube-scraper](https://github.com/hridaydutta123/the-youtube-scraper) | Python scripts for video descriptions and comments; includes older Python bytecode and parallel scripts. No explicit repository license found; last pushed 2024-05-20. | Reference-only; no source reuse. Comments are not a core playback/search dependency. |
| [cosmoduende/r-youtube-personal-history-analysis](https://github.com/cosmoduende/r-youtube-personal-history-analysis) | R analysis of a user's Google Takeout YouTube watch history. Last pushed 2020-09-23; no explicit license found. | Not an in-app extractor. Could inform a separate local-only history analysis feature, outside current core work. |
| [Yimura/Scraper](https://github.com/Yimura/Scraper) | Zero-dependency JavaScript scraper for video/channel/playlist search with language and type options. MIT; last pushed 2022-11-15. | Historical parser reference only. Too old to be a primary provider; no JavaScript runtime added. |
| [ahmedshahriar/youtube-comment-scraper](https://github.com/ahmedshahriar/youtube-comment-scraper) | Python comment-to-CSV script based on youtube-comment-downloader; default 100 recent comments. Apache-2.0; last pushed 2022-03-03. | Not required for current search/player defects. Possible future comments reference, not a core dependency. |
| [snakx/YouTubeApiSharp](https://github.com/snakx/YouTubeApiSharp) | C#/.NET Standard private API wrapper with search, channel/playlist and decipher/download classes. MIT; last pushed 2021-06-19. | Stale and wrong runtime. Historical protocol reference only. |
| [smahesh29/Web-Scraping-Python](https://github.com/smahesh29/Web-Scraping-Python) | Collection of unrelated Python scraping examples; YouTube component exports trending-video details to XLSX. MIT; last pushed 2023-02-05. | No useful reusable Android component. |
| [ramahueesha/youtube-most-watched-timestamp-scraper-heatmap](https://github.com/ramahueesha/youtube-most-watched-timestamp-scraper-heatmap) | Single-purpose extraction of YouTube heatmap/key-moment timestamps. No explicit license found; last pushed 2025-12-08. | Possible optional video-insight feature later; not a search, playlist or playback fix. No source reuse without a license. |
| [palahsu/YouTubeScraper](https://github.com/palahsu/YouTubeScraper) | Python video metadata/comment scraper. README explicitly asks for a YouTube Data API v3 key. No explicit license found; last pushed 2021-03-20. | Does not meet the no-extra-key native-client requirement; no source reuse. |
| [FaiezWaseem/PhpYoutubeScrapper](https://github.com/FaiezWaseem/PhpYoutubeScrapper) | PHP scraper claiming homepage, video, channel tabs, search pagination and comments. README describes manually copying browser Authorization and Cookie values. No explicit license found; last pushed 2024-02-04. | Do not transplant. Manual session-cookie handling creates account-security and maintenance risks; no source reuse. |
| [EnsembleData/ensembledata-python](https://github.com/EnsembleData/ensembledata-python) | MIT Python SDK for a hosted social-data service. Requires an EnsembleData API token and may charge usage units. | Do not add a mandatory paid service or transmit user searches to a third party. API contract is comparison material only. |
| [dhohirpradana/Python-Youtube-Search-Scraper](https://github.com/dhohirpradana/Python-Youtube-Search-Scraper) | Python/Selenium/Firefox browser-scroll scraper; MIT; last pushed 2023-05-22. | Browser automation is unsuitable as the app's normal search engine and adds fragile runtime requirements. |
| [misterzaidxpy/tubescrape](https://github.com/misterzaidxpy/tubescrape) | Active Python InnerTube toolkit with search filters, video/channel/playlist/Shorts, channel tabs, playlist pagination, transcripts, comments and retry-capable HTTP client. MIT; last pushed 2026-11-19. | Strong reference for explicit page tokens, deduplication, bounded page walks, parser separation, retry classification and typed models. Not a runtime dependency. |
| [Swag666baby/babytube](https://github.com/Swag666baby/babytube) | Node wrapper around pytube for metadata and video/audio downloading. No explicit license found; last pushed 2023-12-19. | Not compatible with Android/Kotlin architecture; download-oriented behavior is not in current product scope. |
| [hansputera/youtube-finder](https://github.com/hansputera/youtube-finder) | Small Python search endpoint explicitly derived from DrKain/scrape-youtube; last pushed 2021-07-24. No explicit license found. | Historical reference only; no source reuse. |
| [whitehatboy005/Youtube-video-scrap-Details](https://github.com/whitehatboy005/Youtube-video-scrap-Details) | Small GUI wrapper around yt-dlp for displaying video details. No explicit license found; last pushed 2025-02-10. | No new capability beyond the yt-dlp fallback already present in VidxSrot. No source reuse. |

## Additional high-value projects reviewed

| Repository | Relevant implementation | Decision |
|---|---|---|
| [MetrolistGroup/innertubex](https://github.com/MetrolistGroup/innertubex) | Kotlin Multiplatform InnerTube library with search/browse/playlist APIs, continuation models, stream extraction, cipher handling, token-provider contracts and SABR/UMP. GPL-3.0; active through 2026-12-15. | Highest-priority library evaluation. Do not add blindly: verify Android/JVM target, Kotlin/Gradle compatibility, dependencies, license notices, API stability and whether its music-focused page APIs fit this video app. |
| [libre-tube/LibreTube](https://github.com/libre-tube/LibreTube) | Mature GPL-3.0 Android YouTube client with search paging, playlist repositories, Media3 player and SABR. Active through 2026-12-16. | High-priority Android reference for lifecycle, playlist/search UX and SABR. Reuse only selected code after file-level license/provenance review. |
| [InfinityLoop1308/PipePipe](https://github.com/InfinityLoop1308/PipePipe) | GPL-3.0 Android client and separately maintained extractor ecosystem; active through 2026-12-21. Includes UMP/SABR protocol work. | High-priority protocol and extractor reference. Keep extractor dependency/build compatibility audit separate from app UI. |
| [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow) | GPL-3.0 Jetpack Compose YouTube client; active through 2026-12-21. Search paging requests one page at a time, deduplicates results and bounds repeated empty loads; playlist repository pages and caches remote playlists. | High-priority reference for paging, playlist continuation, deduplication and UX regression tests. Do not copy music-only/recommendation features into VidxSrot. |
| [TeamNewPipe/NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) | GPL-3.0 extraction library already used by VidxSrot as v0.27.1. SearchExtractor and PlaylistExtractor expose initial and continuation pages. Upstream dev branch was active on 2026-12-21. | First integration choice for search and playlist improvements because it is already in the app. Evaluate a stable version update separately; do not silently switch to an unstable branch. |

## Concrete findings in VidxSrot before this audit

The previous search implementation called fetchPage() once, read initialPage, filtered the items to STREAM, and returned List<Video>. It had no continuation contract and discarded PLAYLIST and CHANNEL results. The UI therefore had no way to request more search pages or show playlist search results.

The playback extractor uses NewPipeExtractor for progressive, audio-only, paired video/audio and HLS resources, with yt-dlp as a fallback. Its DASH_MERGED label describes paired direct resources; it is not an MPD/DASH manifest implementation. Existing fallback behavior must be preserved while evaluating new stream protocols.

## Native integrations now made on the VidxSrot branch

The following are original Kotlin integrations built on the existing NewPipeExtractor dependency, rather than vendored Python/PHP/JavaScript code:

- Added typed SearchContinuation, YouTubeSearchPage, YouTubePlaylistSearchPage, YouTubePlaylistSummary, YouTubePlaylistPage and YouTubePlaylistVideoPage models.
- Reworked YouTubeSearchRepository to request video-only search pages and playlist-only search pages separately, returning continuation state instead of silently stopping at page one.
- Added YouTube playlist URL validation and initial playlist loading through PlaylistInfo/PlaylistExtractor.
- Added playlist continuation loading through PlaylistInfo.getMoreItems.
- Added UI sections for playlist results and video results, explicit load-more actions, and in-app playlist browsing.
- Kept network calls on Dispatchers.IO; the UI requests further pages on demand rather than walking an unbounded result set.

These changes are not verified until CI passes and runtime extraction is exercised against current YouTube responses. Search result volume still depends on YouTube's own response and may be constrained by age checks, region, client context, unavailable items or server changes.

## Integration priorities and acceptance criteria

1. **Search** — video and playlist filters; continuation pages; deduplication; no duplicate requests; graceful empty/blocked pages; useful error and retry states. Add channel search as a distinct typed result rather than coercing channels into video cards.
2. **Playlists** — search results; open playlist; metadata and owner; page-by-page videos; unavailable/deleted item handling; bounded page loads; duplicate suppression; back navigation.
3. **Channels** — search, channel identity, videos/Shorts/live/playlists tabs and continuation.
4. **Extraction** — compare NewPipeExtractor updates, InnerTubeX, LibreTube and PipePipe; preserve direct/HLS/yt-dlp fallbacks; do not claim SABR until real manifest/token/session and Media3 integration is complete.
5. **Playback lifecycle** — actual PiP surface, actions, foreground MediaSession, restoration of active item and position, no ghost sessions. Requires automated tests plus later physical-device validation.
6. **Reliability** — response-size bounds, cancellation, timeouts, transient retry/backoff, continuation-loop protection, stable typed models and fixture tests.

## Security and privacy constraints

- No hard-coded third-party API tokens, paid scraping credentials, copied browser cookies or account Authorization headers.
- No automatic proxy rotation or identity spoofing to bypass restrictions.
- Keep user searches and watch history local unless a clearly explained, user-approved feature requires otherwise.
- Never log signed stream URLs, cookies, visitor/session secrets or PoTokens.
- Do not add view-count ranking or inferred user-interest tracking as a hidden default.


## Additional downloader research supplied on 2026-12-22

| Repository / topic | Findings | Decision |
|---|---|---|
| [shohan-001/youtube-downloader](https://github.com/shohan-001/youtube-downloader) | MIT-licensed Python application built around yt-dlp; supports MP4/MP3 selection, format choices, playlists, selective items and VPS use. The project is not an Android/Kotlin library and its README's desktop/server setup is not directly portable. | Use only as a feature/UX reference for format metadata, playlist selection, progress and failure states. Do not add its Python runtime or a remote VPS dependency to the Android app. |
| [audio-downloader-from-youtube topic](https://github.com/topics/audio-downloader-from-youtube) | GitHub topic index, not a library. Its current results include Python/Flask yt-dlp applications and small HTML tools; the tag alone does not establish quality, compatibility or licensing. | Discovery source only; evaluate each repository independently. |
| [downloader-for-youtube topic](https://github.com/topics/downloader-for-youtube) | GitHub topic index spanning Kotlin, Python, Dart, C#, and other implementations. Results include multi-site downloaders and unrelated desktop tools. | Discovery source only; no topic-level code integration. |
| [deniscerri/ytdlnis](https://github.com/deniscerri/ytdlnis) | Actively maintained Kotlin Android downloader using yt-dlp; GPL-3.0; repository activity observed through 2026-12-21. It is a full application with its own UI, persistence, task management and download lifecycle—not a small extraction dependency. | High-value Android reference for download task UX, format selection, progress, queueing, retries and Android background work. Do not transplant its app wholesale or replace VidxSrot's Media3 player. Any source reuse requires file-level provenance and GPL notices. |
| [cuongpm/youtube-dl-android](https://github.com/cuongpm/youtube-dl-android) | Older MIT-licensed Kotlin Android downloader using youtube-dl, MVVM, Room-era persistence and an offline player. | Historical architecture reference only; the yt-dlp wrapper already in VidxSrot is the more relevant extraction foundation. |
| [shohan-001/universal-video-downloader](https://github.com/shohan-001/universal-video-downloader) | Python/Eel desktop tool using yt-dlp and FFmpeg for many websites, playlist downloads and audio conversion. It is not the same repository as shohan-001/youtube-downloader. | No runtime integration: multi-site scope, Python/Eel desktop assumptions and FFmpeg packaging do not fit the YouTube-only Android client. |

## Cross-project conclusions from the new batch

- The strongest native Android downloader reference is YTDLnis, but it is a separate GPL-3.0 application rather than a drop-in library. We should study its download-task lifecycle and format UX without importing its app structure.
- The supplied shohan downloader and the Python InnerTube projects are useful for product requirements and parser/test design, not direct Kotlin dependencies.
- The stale Kotlin Ktor extractor is GPL-3.0 and last pushed in 2023; it duplicates the role of the current NewPipe + yt-dlp extraction stack and is not a sound second provider.
- InnerTubeX remains the strongest Kotlin-native candidate for a deeper search/browse/SABR evaluation. Its documented API covers continuation-bearing search and playlist pages as well as stream extraction, but its GPL-3.0 license, Kotlin Multiplatform targets, HTTP stack, player/token dependencies and API stability must be checked against this project's exact build before adoption.
- Download support, if enabled as a VidxSrot feature, must be a separately scoped, user-visible module with explicit format/size selection, cancellable tasks, bounded concurrency, storage permissions, integrity checks and clear failure states. It must not be conflated with background playback or stream caching. Only download content the user is authorized to save, and do not bypass YouTube access restrictions.

## Search and playlist engineering implications

The currently pinned NewPipeExtractor v0.27.1 already defines separate YouTube filters for videos, channels and playlists. The native implementation currently requests video-only and playlist-only pages. Channel search is therefore a concrete missing first-party discovery path, not a reason to embed a Python scraper or pay for a hosted scraper API.

The ytscrape and tubescrape projects reinforce several implementation requirements that should be ported as original Kotlin logic: typed result variants, explicit opaque continuation state, sequential page requests, stable de-duplication, bounded pagination, cancellation propagation, retry only for transient failures, and tests for empty/repeated continuation pages. A lazy all-pages iterator is not appropriate for the Android UI; page-at-a-time loading keeps memory and network work bounded.

## Download feature boundary

No downloader code has been added by this audit. Existing yt-dlp support is currently an extraction fallback used to play streams; it is not a complete download manager. A download manager requires a separate product decision and separate verification, including storage destination, notifications, resumability, partial-file cleanup, format/container compatibility, and permission/error UX. It must not be advertised as available until those paths are implemented and tested.
