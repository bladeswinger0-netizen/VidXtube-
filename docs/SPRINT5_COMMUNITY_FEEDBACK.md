# Sprint 5 — SponsorBlock community feedback

## Delivered in source

- Preserve the UUID and category returned for each SponsorBlock segment in watch-session state.
- Add explicit upvote/downvote actions to the player settings' SponsorBlock panel.
- Generate one random local UUID for the SponsorBlock voter identity and store it only in app-private preferences. No account, OAuth, cookies or external identity is used.
- Submit votes with the documented `POST /api/voteOnSponsorTime` endpoint and `type=1` (upvote) / `type=0` (downvote).
- Validate segment UUID and local voter ID before constructing a request.
- Keep vote failures isolated from playback and display a concise result in the settings panel.
- Add pure URL-construction tests for both vote directions and malformed identities.

## Boundaries

- Votes are sent only after the user explicitly taps Upvote or Downvote.
- No vote is sent automatically when a segment is skipped.
- This batch does not implement segment submission, category-change voting, DeArrow voting or RYD voting.
- CI validates compilation and tests only. Live SponsorBlock vote behavior still needs manual network/device verification; moderation, duplicate-vote and rate-limit responses remain possible.

## API reference

SponsorBlock documents `POST /api/voteOnSponsorTime` with `UUID`, `userID` and `type` parameters. The app uses the documented numeric vote values and treats non-2xx responses as a visible, non-fatal failure.
