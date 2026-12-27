from __future__ import annotations
import asyncio, hashlib, json, os, re, time
from contextlib import asynccontextmanager
from typing import Any
import aiosqlite
import httpx
from fastapi import FastAPI, HTTPException, Query

DB_PATH = os.getenv("SWARLYX_LYRICS_DB", "swarlyx_lyrics.sqlite3")
CACHE_TTL = max(300, int(os.getenv("SWARLYX_LYRICS_CACHE_TTL", "604800")))
NEGATIVE_TTL = 300
ENABLE_SYNCEDLYRICS = os.getenv("SWARLYX_ENABLE_SYNCEDLYRICS", "false").lower() == "true"
MAX_BYTES = 1_500_000
USER_AGENT = "SwarlyxLyricsEngine/1.0 (+https://github.com/bladeswinger0-netizen/VidXtube-)"
NOISE_TAGS = re.compile(r"\s*(?:\((?:official\s+(?:music\s+)?video|official\s+audio|lyrics?(?:\s+video)?|visuali[sz]er|audio|hd|4k)\)|\[(?:official\s+(?:music\s+)?video|official\s+audio|lyrics?(?:\s+video)?|visuali[sz]er|audio|hd|4k)\])\s*", re.I)
FEAT_SUFFIX = re.compile(r"\s+(?:feat\.?|ft\.?)\s+[^-]+$", re.I)

def clean_title(title: str) -> str:
    return re.sub(r"\s+", " ", FEAT_SUFFIX.sub("", NOISE_TAGS.sub(" ", title))).strip()

def normalize(value: str) -> str:
    return re.sub(r"[^\w]+", " ", value.casefold(), flags=re.UNICODE).strip()

def cache_key(title: str, artist: str, duration: int) -> str:
    canonical = "|".join((normalize(clean_title(title)), normalize(artist), str(round(duration / 5) * 5)))
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()

def valid_match(title: str, artist: str, duration: int, candidate_title: str,
                candidate_artist: str, candidate_duration: float | None) -> bool:
    if normalize(clean_title(title)) != normalize(clean_title(candidate_title)): return False
    if normalize(artist) != normalize(candidate_artist): return False
    if candidate_duration is not None and duration > 0:
        if abs(int(candidate_duration * 1000) - duration * 1000) > 8000: return False
    return True

async def fetch_better(client: httpx.AsyncClient, title: str, artist: str, album: str,
                       duration: int, video_id: str) -> dict[str, Any] | None:
    for endpoint, fmt in (("/getLyrics", "ttml"), ("/qq/getLyrics", "qrc"), ("/kugou/getLyrics", "lrc")):
        params = {"s": title, "a": artist, "al": album, "d": str(duration)}
        if endpoint == "/getLyrics" and video_id: params["videoId"] = video_id
        try:
            response = await client.get("https://api.betterlyrics.org" + endpoint, params=params)
            if response.status_code != 200 or len(response.content) > MAX_BYTES: continue
            payload = response.json()
            lyrics = payload.get("ttml") or payload.get("lyrics")
            score = payload.get("score")
            if not isinstance(lyrics, str) or not lyrics.strip(): continue
            if score is not None and (not isinstance(score, (int, float)) or score < 0.80): continue
            return {"format": fmt, "source": "betterlyrics", "endpoint": endpoint, "lyrics": lyrics}
        except (httpx.HTTPError, ValueError, TypeError): continue
    return None

async def fetch_lrclib(client: httpx.AsyncClient, title: str, artist: str,
                       duration: int) -> dict[str, Any] | None:
    params = {"track_name": title, "artist_name": artist}
    if duration > 0: params["duration"] = str(duration)
    try:
        response = await client.get("https://lrclib.net/api/get", params=params)
        if response.status_code != 200 or len(response.content) > MAX_BYTES: return None
        data = response.json()
        seconds = data.get("duration")
        candidate_duration = float(seconds) if isinstance(seconds, (int, float)) else None
        if not valid_match(title, artist, duration, str(data.get("trackName", "")),
                           str(data.get("artistName", "")), candidate_duration): return None
        synced, plain = data.get("syncedLyrics"), data.get("plainLyrics")
        if isinstance(synced, str) and synced.strip(): return {"format": "lrc", "source": "lrclib", "lyrics": synced}
        if isinstance(plain, str) and plain.strip(): return {"format": "plain", "source": "lrclib", "lyrics": plain}
    except (httpx.HTTPError, ValueError, TypeError): return None
    return None

async def fetch_syncedlyrics(title: str, artist: str) -> dict[str, Any] | None:
    if not ENABLE_SYNCEDLYRICS: return None
    try:
        import syncedlyrics
        result = await asyncio.wait_for(asyncio.to_thread(
            syncedlyrics.search, f"{title} {artist}", synced_only=True), timeout=8.0)
        if isinstance(result, str) and result.strip():
            return {"format": "lrc", "source": "syncedlyrics", "lyrics": result}
    except Exception: return None
    return None

@asynccontextmanager
async def lifespan(_: FastAPI):
    async with aiosqlite.connect(DB_PATH) as db:
        await db.execute("PRAGMA journal_mode=WAL")
        await db.execute("""CREATE TABLE IF NOT EXISTS lyrics_cache (
            cache_key TEXT PRIMARY KEY, response_json TEXT NOT NULL,
            expires_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)""")
        await db.execute("CREATE INDEX IF NOT EXISTS idx_lyrics_cache_expiry ON lyrics_cache(expires_at)")
        await db.commit()
    yield

app = FastAPI(title="Swarlyx Lyrics Engine", version="1.0.0", lifespan=lifespan)

@app.get("/healthz")
async def healthz() -> dict[str, str]:
    return {"status": "ok", "service": "swarlyx-lyrics"}

@app.get("/v1/lyrics")
async def get_lyrics(title: str = Query(..., min_length=1, max_length=180),
                     artist: str = Query(..., min_length=1, max_length=180),
                     album: str = Query("", max_length=180),
                     duration: int = Query(0, ge=0, le=86400),
                     video_id: str = Query("", max_length=16)) -> dict[str, Any]:
    clean = clean_title(title)
    if not clean or not artist.strip(): raise HTTPException(status_code=422, detail="A usable title and artist are required")
    key, now = cache_key(clean, artist, duration), int(time.time())
    async with aiosqlite.connect(DB_PATH) as db:
        cursor = await db.execute("SELECT response_json FROM lyrics_cache WHERE cache_key=? AND expires_at>?", (key, now))
        row = await cursor.fetchone()
        if row: return json.loads(row[0])
    timeout = httpx.Timeout(4.5, connect=2.0)
    async with httpx.AsyncClient(timeout=timeout, headers={"User-Agent": USER_AGENT}, follow_redirects=False,
                                 limits=httpx.Limits(max_connections=4, max_keepalive_connections=2)) as client:
        better, lrclib = await asyncio.gather(
            fetch_better(client, clean, artist.strip(), album.strip(), duration, video_id),
            fetch_lrclib(client, clean, artist.strip(), duration), return_exceptions=True)
        result = better if isinstance(better, dict) else (lrclib if isinstance(lrclib, dict) else None)
        if result is None: result = await fetch_syncedlyrics(clean, artist.strip())
    response = result or {"format": "none", "source": "none", "lyrics": ""}
    response["cached"] = False
    async with aiosqlite.connect(DB_PATH) as db:
        await db.execute("INSERT OR REPLACE INTO lyrics_cache VALUES(?,?,?,?)",
                         (key, json.dumps(response, ensure_ascii=False),
                          now + (CACHE_TTL if result else NEGATIVE_TTL), now))
        await db.execute("DELETE FROM lyrics_cache WHERE expires_at<?", (now - 86400,))
        await db.commit()
    return response
