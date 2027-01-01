"""Parallel on-device provider fan-out around the MIT-licensed syncedlyrics package."""

import concurrent.futures
import json
import re

PROVIDERS = ["Musixmatch", "NetEase", "Lrclib", "Megalobiz", "Genius"]


def _search_one(syncedlyrics, query, provider):
    try:
        result = syncedlyrics.search(
            query,
            enhanced=True,
            providers=[provider],
        )
        return provider, result.strip() if result else None
    except Exception:
        # A single provider must never prevent the others from being queried.
        return provider, None


def _quality(result):
    if not result:
        return 0
    if re.search(r"<\d{1,2}:\d{2}(?:[.:]\d{1,3})?>", result):
        return 3  # Enhanced, word-level karaoke timing.
    if re.search(r"(?m)^\[\d{1,2}:\d{2}", result):
        return 2  # Line-synchronized LRC.
    return 1  # Plain-text fallback (Genius and other provider responses).


def get_lyrics(title, artist):
    title = (title or "").strip()
    artist = (artist or "").strip()
    if not title:
        return json.dumps({"lyrics": None, "provider": None})

    query = " ".join(part for part in (title, artist) if part)
    try:
        import syncedlyrics

        # The library itself walks providers sequentially. Fan out one-provider
        # searches here so regional catalogs are queried concurrently instead.
        results = []
        with concurrent.futures.ThreadPoolExecutor(max_workers=len(PROVIDERS)) as pool:
            futures = {
                pool.submit(_search_one, syncedlyrics, query, provider): provider
                for provider in PROVIDERS
            }
            for future in concurrent.futures.as_completed(futures):
                provider, lyrics = future.result()
                if lyrics:
                    results.append((provider, lyrics))

        if not results:
            return json.dumps({"lyrics": None, "provider": None})

        provider_order = {name: index for index, name in enumerate(PROVIDERS)}
        provider, best = max(
            results,
            key=lambda item: (
                _quality(item[1]),
                -provider_order[item[0]],
                min(len(item[1]), 12000),
            ),
        )
        return json.dumps({"lyrics": best, "provider": provider})
    except Exception:
        # Python runtime and provider failures are non-fatal; Kotlin continues
        # through native LRCLIB and YouTube Music InnerTube.
        return json.dumps({"lyrics": None, "provider": None})


def romanize_lines(encoded_lines):
    """Precompute Hindi/Gurmukhi-to-ITRANS display strings off the UI thread."""
    try:
        from indic_transliteration import sanscript
        from indic_transliteration.sanscript import transliterate

        source_lines = json.loads(encoded_lines)
        converted = []
        for line in source_lines:
            text = str(line or "")
            scheme = None
            for character in text:
                codepoint = ord(character)
                if 0x0900 <= codepoint <= 0x097F:
                    scheme = sanscript.DEVANAGARI
                    break
                if 0x0A00 <= codepoint <= 0x0A7F:
                    scheme = sanscript.GURMUKHI
                    break
            if scheme is None:
                converted.append(None)
                continue
            result = transliterate(text, scheme, sanscript.ITRANS).strip()
            converted.append(result if result and result != text else None)
        return json.dumps({"lines": converted}, ensure_ascii=False)
    except Exception:
        return json.dumps({"lines": [None for _ in json.loads(encoded_lines)]})
