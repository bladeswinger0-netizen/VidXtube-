# Sprint 7 — SponsorBlock contributions and DeArrow preview

## Delivered in source

- Add explicit SponsorBlock segment submission using the documented JSON-body `POST /api/skipSegments` contract.
- Validate local UUID, video ID, supported category, finite non-negative start/end range and optional video-duration boundary.
- Add category correction voting through `POST /api/voteOnSponsorTime` with `UUID`, `userID` and `category` parameters.
- Add watch-page controls to mark start/end from the live playhead, edit precise seconds, choose a category and submit only after validation.
- Add category-vote controls for loaded segments; existing up/down segment voting remains available.
- Render trusted DeArrow timestamp thumbnail previews with bounded three-attempt retry/backoff, image content-type/size checks and redirects disabled.
- Keep all community submissions user-initiated and failures isolated from playback.
- Add JVM tests for submission validation and category-vote URL construction.

## Boundaries

- A successful submission does not mean SponsorBlock accepted, verified or published a segment. Auto-moderation, rate limits, duplicate checks and community voting remain authoritative.
- DeArrow thumbnail generation is asynchronous; preview retries are bounded and do not block playback.
- RYD voting is not included: the current public API exposes a challenge/solution flow, and a safe implementation requires validating that proof-of-work contract rather than guessing or bypassing it.
- Feed-wide DeArrow application and persistent thumbnail caching remain future work.
- No cookies, OAuth, account identity, stream URLs or playback headers are sent.

## Verification

- CI must pass unit tests, Android lint and APK assembly on the exact sprint commit.
- Live SponsorBlock submission/category-vote behavior and DeArrow preview generation require physical-device/network validation.
- Do not mark runtime or moderation gates complete based on CI alone.

## Upstream API references

- SponsorBlock API docs: https://github.com/ajayyy/SponsorBlock/wiki/API-Docs
- SponsorBlock API/about: https://api.sponsor.ajay.app/about/
- Return YouTube Dislike API: https://returnyoutubedislikeapi.com/swagger/index.html
