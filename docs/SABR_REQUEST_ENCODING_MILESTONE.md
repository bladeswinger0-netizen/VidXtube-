# Schema-backed SABR request encoding milestone

## Verified upstream schema

The request encoder is based on the upstream `LuanRT/googlevideo` proto definitions:
- `video_streaming/video_playback_abr_request.proto`
- `video_streaming/client_abr_state.proto`
- `video_streaming/streamer_context.proto`
- `misc/common.proto` (`FormatId`)

The request is a protobuf POST body. It is **not** wrapped in an outer UMP part. The response advertises `application/vnd.yt-ump`; upstream sends `application/x-protobuf` as the request content type.

## Implemented verified subset

- `VideoPlaybackAbrRequest.client_abr_state` field 1
- `video_playback_ustreamer_config` field 5
- `selected_audio_format_ids` field 16
- `selected_video_format_ids` field 17
- `streamer_context` field 19, containing `client_info` field 1
- `ClientAbrState.player_time_ms` field 28, viewport width/height fields 18/19 and playback rate field 35
- `FormatId.itag` field 1
- `StreamerContext.ClientInfo` fields 1, 12, 13, 16–19

All encoded messages are size-bounded. Inputs validate positive format IDs, non-negative playback time, positive viewport dimensions, and finite positive playback rate.

## Deliberate exclusions

This first encoder does not emit buffered ranges, playback cookies, proof-of-origin tokens, SABR contexts, server-provided policies, SSAP/DAI data, or undocumented fields. It does not mint, store, log or replay credentials. The typed request model has no credential-bearing fields.

## Verification boundary

Golden-byte and validation tests cover the implemented subset. This is a protocol encoding primitive, **not** evidence that a request is eligible for a given stream or accepted by the service. Native SABR playback remains disabled pending a supported extractor descriptor, session lifecycle, response handling, Media3 integration and real-device validation. Progressive and HLS remain the supported playback paths.
