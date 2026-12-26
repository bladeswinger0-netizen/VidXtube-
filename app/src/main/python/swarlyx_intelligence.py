"""Deterministic, privacy-local ranking helpers for Swarlyx.

This module never performs network requests or reads Android storage. Kotlin
supplies an explicit JSON snapshot and remains responsible for persistence.
"""
from __future__ import annotations

import json
import math
from collections import defaultdict
from typing import Any


def _normalise(value: Any) -> str:
    return str(value or "").strip().casefold()


def rank_candidates(profile_json: str, candidates_json: str) -> str:
    """Rank candidates from explicit local preference signals.

    profile:
      {"genres": {"pop": 0.8}, "artists": {"artist id": 1.0},
       "recently_played": ["video id"], "avoid": ["video id"]}
    candidates: [{"id": "...", "artist_id": "...", "genres": [...],
                  "base_score": 0.0}, ...]
    Returns the original candidate objects with a bounded score and stable
    tie-breaking by original order.
    """
    profile = json.loads(profile_json or "{}")
    candidates = json.loads(candidates_json or "[]")
    if not isinstance(profile, dict) or not isinstance(candidates, list):
        raise ValueError("profile must be an object and candidates must be a list")

    genre_weights = {
        _normalise(k): max(0.0, min(1.0, float(v)))
        for k, v in (profile.get("genres") or {}).items()
    }
    artist_weights = {
        _normalise(k): max(0.0, min(1.0, float(v)))
        for k, v in (profile.get("artists") or {}).items()
    }
    recent = {_normalise(v) for v in profile.get("recently_played", [])}
    avoid = {_normalise(v) for v in profile.get("avoid", [])}

    ranked = []
    for index, candidate in enumerate(candidates):
        if not isinstance(candidate, dict):
            continue
        item_id = _normalise(candidate.get("id"))
        if not item_id or item_id in avoid:
            continue
        base = float(candidate.get("base_score", 0.0) or 0.0)
        if not math.isfinite(base):
            base = 0.0
        genre_score = max(
            (genre_weights.get(_normalise(g), 0.0)
             for g in candidate.get("genres", []) if _normalise(g)),
            default=0.0,
        )
        artist_score = artist_weights.get(_normalise(candidate.get("artist_id")), 0.0)
        repeat_penalty = 0.25 if item_id in recent else 0.0
        score = max(-1.0, min(1.0, base * 0.35 + genre_score * 0.4
                              + artist_score * 0.25 - repeat_penalty))
        ranked.append((index, score, candidate))

    ranked.sort(key=lambda row: (-row[1], row[0]))
    return json.dumps(
        [{"score": round(score, 6), "item": item} for _, score, item in ranked],
        separators=(",", ":"),
        ensure_ascii=False,
    )
