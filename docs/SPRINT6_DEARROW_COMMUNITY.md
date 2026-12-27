# Sprint 6 — DeArrow community contributions

## Delivered in source

- Parse and retain DeArrow title and thumbnail candidates, including original/custom state, vote totals, lock state and candidate UUID.
- Apply only trusted non-original title candidates to the watch-page title; retain the candidate list for explicit user voting.
- Add explicit upvote/downvote actions for title and thumbnail candidates through the documented `POST /api/branding` endpoint.
- Add title submission and timestamp-based thumbnail submission using the current playback position.
- Reuse one randomly generated local UUID stored in app-private preferences; no account, OAuth token, cookie or external identity is required.
- Keep community actions asynchronous and isolated from playback; expose service rejection and verification status in the watch page.
- Add JVM parser tests for trusted/untrusted candidate handling, original entries and invalid thumbnail timestamps.

## API contract and safety boundaries

- Requests send only the public video ID, local random UUID, app user-agent, YouTube service identifier and the explicit title/thumbnail contribution or vote.
- No video bytes, stream URLs, playback headers, account credentials or watch history are submitted.
- New submissions are not automatically treated as trusted or locked. The service may require community verification and can reject requests due to eligibility, rate limits or moderation.
- Thumbnail submissions are timestamps only; the service generates cached preview images asynchronously. A successful submission is not proof that a preview is immediately available.
- The app does not auto-submit, auto-vote, or change the selected title without a trusted candidate.
- This sprint does not implement SponsorBlock segment submission/category voting, DeArrow feed-wide decoration, thumbnail retry/backoff or Return YouTube Dislike voting.

## Verification

- CI must pass Android unit tests, lint and APK assembly on the exact sprint commit.
- Live DeArrow voting/submission responses and generated thumbnail availability still require physical-device/network validation.
- Do not mark those live-service or device gates complete from CI alone.

## Upstream API reference

- DeArrow/SponsorBlock server source: https://github.com/ajayyy/SponsorBlockServer
- Public DeArrow API reference: https://mchangrh.github.io/sb-wiki-mirror/API_Docs_DeArrow.html
