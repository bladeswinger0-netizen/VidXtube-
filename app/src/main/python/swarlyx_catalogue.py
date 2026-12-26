"""YouTube Music catalogue adapter for Swarlyx.

Uses the maintained ytmusicapi client for public catalogue and radio requests.
No cookies, OAuth credentials, downloads, or stream URLs are handled here.
Kotlin remains responsible for playback extraction and stream validation.
"""
from __future__ import annotations

import json
import re
from typing import Any

from ytmusicapi import YTMusic

_client: YTMusic | None = None


def _client_instance() -> YTMusic:
    global _client
    if _client is None:
        _client = YTMusic()
    return _client


def _duration_seconds(value: Any) -> int | None:
    if isinstance(value, (int, float)):
        return max(0, int(value))
    if not isinstance(value, str) or not value.strip():
        return None
    if re.fullmatch(r"\d+(?:\.\d+)?", value.strip()):
        return max(0, int(float(value)))
    parts = value.strip().split(":")
    if not all(part.isdigit() for part in parts):
        return None
    total = 0
    for part in parts:
        total = total * 60 + int(part)
    return total if total > 0 else None


def _track(item: dict[str, Any]) -> dict[str, Any] | None:
    video_id = str(item.get("videoId") or "").strip()
    title = str(item.get("title") or "").strip()
    if not re.fullmatch(r"[A-Za-z0-9_-]{11}", video_id) or not title:
        return None
    artists = item.get("artists") or []
    first_artist = artists[0] if artists and isinstance(artists[0], dict) else {}
    thumbnails = item.get("thumbnails") or []
    artwork = None
    for thumb in reversed(thumbnails):
        if isinstance(thumb, dict) and str(thumb.get("url", "")).startswith("https://"):
            artwork = thumb["url"]
            break
    seconds = _duration_seconds(item.get("duration_seconds") or item.get("duration"))
    return {
        "video_id": video_id,
        "title": title,
        "artist_name": str(first_artist.get("name") or "").strip() or None,
        "artist_id": str(first_artist.get("id") or "").strip() or None,
        "artwork_url": artwork,
        "duration_ms": seconds * 1000 if seconds is not None else None,
    }


def _encode(items: list[dict[str, Any]]) -> str:
    tracks = []
    seen = set()
    for item in items:
        if not isinstance(item, dict):
            continue
        parsed = _track(item)
        if parsed is None or parsed["video_id"] in seen:
            continue
        seen.add(parsed["video_id"])
        tracks.append(parsed)
    return json.dumps({"tracks": tracks}, separators=(",", ":"), ensure_ascii=False)


def search_songs(query: str, limit: str = "25") -> str:
    clean = str(query or "").strip()
    if not clean:
        raise ValueError("Music search query cannot be empty")
    count = max(1, min(50, int(limit)))
    results = _client_instance().search(clean, filter="songs", limit=count)
    return _encode(results if isinstance(results, list) else [])


def radio_tracks(video_id: str, limit: str = "25") -> str:
    seed = str(video_id or "").strip()
    if not re.fullmatch(r"[A-Za-z0-9_-]{11}", seed):
        raise ValueError("Radio seed must be a canonical YouTube video ID")
    count = max(1, min(50, int(limit)))
    result = _client_instance().get_watch_playlist(videoId=seed, limit=count)
    tracks = result.get("tracks", []) if isinstance(result, dict) else []
    return _encode(tracks if isinstance(tracks, list) else [])
