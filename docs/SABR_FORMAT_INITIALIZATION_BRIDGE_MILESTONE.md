# SABR format initialization bridge milestone

Status: protocol metadata is now correlated with completed media segments; Media3 playback is not yet enabled.

## What changed

- Added a bounded in-memory registry for verified FORMAT_INITIALIZATION_METADATA (UMP part 42).
- Keys entries by the complete decoded FormatId tuple (itag, last-modified value, xtags); itag-only matching is intentionally rejected.
- Preserves MIME type, byte ranges, timing metadata, and opaque FormatStream bytes without interpreting or rewriting the stream.
- Completed MEDIA segments now carry a defensive copy of matching initialization metadata when the MEDIA_HEADER supplies an exact matching FormatId.
- Registry limits: 128 entries, 256 KiB per opaque FormatStream, 1 MiB aggregate; state clears on processor reset.

## Safety and compatibility boundaries

- No MP4/WebM parsing, decompression, transmuxing, or codec inference.
- No Media3 DataSource/MediaSource wiring or HTTP requests in this milestone.
- Missing or incomplete FormatId means no association; the implementation does not guess based on itag alone.
- Existing progressive/HLS playback remains the supported runtime path.

## Validation

Unit coverage checks exact identity matching, defensive byte copies, replacement accounting, entry/byte limits, reset, and processor-to-segment association.
