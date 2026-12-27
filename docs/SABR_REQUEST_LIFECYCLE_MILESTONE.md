# SABR request lifecycle metadata milestone

This milestone connects already-decoded RequestIdentifier (part 52) and
SabrRedirect (part 43) metadata to the response session snapshot.

## Security and behavior boundaries

- RequestIdentifier tokens are treated as sensitive opaque values. The session
  store retains only a presence flag and UTF-8 byte length; it never retains,
  logs, persists, or forwards the token.
- Redirect URLs are parsed and reduced to scheme, normalized host, and effective
  port. Path, query, fragment, and credentials are not retained.
- Redirect review distinguishes same-origin, explicitly allowlisted host, and
  untrusted host. Every category remains review-only; no redirect is followed
  and no HTTP request is issued by the UMP processor.
- RequestCancellationPolicy remains passive metadata. Its unknown fields are
  not assigned guessed meanings and no active request is cancelled.
- Reset clears lifecycle metadata with the context and policy stores.

## Verified upstream contracts

The implementation follows the upstream googlevideo definitions:
- `request_identifier.proto`: optional string token, field 1.
- `sabr_redirect.proto`: optional string URL, field 1.
- `request_cancellation_policy.proto`: interval, repeated policy items, and
  no-data timeout; item fields 1 and 2 remain explicitly unknown.

This is a metadata coordination milestone, not native SABR playback or a
transport scheduler. HTTP lifecycle integration and Media3 wiring remain gated
on a separately verified transport contract and device testing.
