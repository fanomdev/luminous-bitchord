"""YouTube Music metadata adapter (ytmusicapi 1.12.4).

Returns real catalog metadata only. No audio download / ripping is attempted.
"""
from __future__ import annotations

import asyncio
import logging
import re
import threading
from typing import Any

from app.config import get_settings
from app.models.music import (
    PROVIDER_YOUTUBE,
    ProviderState,
    ProviderStatus,
    SourceCapability,
    Track,
    TrackSource,
)
from app.observability import Timer, log_event
from app.services.text import is_relevant, relevance, tokens

log = logging.getLogger("luminous.youtube")

_client = None
_lock = threading.Lock()
_SIZE_RE = re.compile(r"w\d+-h\d+")


def _get_client():
    global _client
    if _client is None:
        with _lock:
            if _client is None:
                from ytmusicapi import YTMusic

                _client = YTMusic()
    return _client


def reset_client() -> None:
    global _client
    with _lock:
        _client = None


def _best_thumbnail(item: dict[str, Any]) -> str:
    thumbs = item.get("thumbnails") or []
    if not thumbs:
        return ""
    best = max(thumbs, key=lambda t: int(t.get("width") or 0) * int(t.get("height") or 0))
    url = best.get("url", "")
    # yt3 accepts larger geometry; this is the same real artwork, not a substitute.
    return _SIZE_RE.sub("w600-h600", url)


def _popularity(views: str) -> int:
    """Parse human view counts ('3.7B', '486M') into a comparable integer."""
    text = (views or "").strip().upper().replace(",", "")
    multipliers = {"K": 1_000, "M": 1_000_000, "B": 1_000_000_000}
    if not text:
        return 0
    try:
        if text[-1] in multipliers:
            return int(float(text[:-1]) * multipliers[text[-1]])
        return int(float(text))
    except ValueError:
        return 0


def _duration_ms(item: dict[str, Any]) -> int:
    secs = item.get("duration_seconds")
    if secs:
        return int(secs) * 1000
    text = item.get("duration") or ""
    parts = [p for p in text.split(":") if p.isdigit()]
    if not parts:
        return 0
    total = 0
    for p in parts:
        total = total * 60 + int(p)
    return total * 1000


def normalize(item: dict[str, Any], query: str) -> Track | None:
    if item.get("resultType") not in ("song", "video"):
        return None
    video_id = item.get("videoId")
    title = (item.get("title") or "").strip()
    if not video_id or not title:
        return None
    artists = [a.get("name", "") for a in (item.get("artists") or []) if a.get("name")]
    artist = ", ".join(artists) or "Unknown artist"
    if not is_relevant(query, title, artist):
        return None

    album = (item.get("album") or {}).get("name", "") or ""
    thumb = _best_thumbnail(item)
    score = relevance(query, title, artist)
    exact = bool(tokens(title)) and bool(tokens(title) <= tokens(query))

    return Track(
        id=f"yt:{video_id}",
        title=title,
        artist=artist,
        artists=artists,
        album=album,
        duration_ms=_duration_ms(item),
        artwork_url=thumb,
        artwork_source="youtube_music",
        explicit=bool(item.get("isExplicit")),
        sources=[
            TrackSource(
                provider=PROVIDER_YOUTUBE,
                source_id=video_id,
                url=f"https://music.youtube.com/watch?v={video_id}",
                capabilities=[
                    SourceCapability.METADATA,
                    SourceCapability.ARTWORK,
                ],
                extra={
                    "views": item.get("views", ""),
                    "video_type": item.get("videoType", ""),
                    "available": bool(item.get("isAvailable", True)),
                },
            )
        ],
        providers=[PROVIDER_YOUTUBE],
        relevance=round(score, 4),
        is_exact_match=exact,
        popularity=_popularity(item.get("views", "")),
    )


async def search(query: str, limit: int = 20) -> tuple[list[Track], ProviderStatus]:
    timer = Timer()
    if not get_settings().ytmusic_enabled:
        return [], ProviderStatus(
            provider=PROVIDER_YOUTUBE,
            state=ProviderState.NOT_CONFIGURED,
            message="YouTube Music adapter disabled by configuration.",
            duration_ms=timer.ms,
        )

    def _call() -> list[dict[str, Any]]:
        return _get_client().search(query, filter="songs", limit=max(limit * 2, 20))

    try:
        raw = await asyncio.wait_for(
            asyncio.to_thread(_call), timeout=get_settings().provider_timeout_seconds
        )
        tracks: list[Track] = []
        parse_errors = 0
        for item in raw:
            try:
                track = normalize(item, query)
                if track:
                    tracks.append(track)
            except Exception as exc:  # one malformed row must not kill the provider
                parse_errors += 1
                log.warning("row_parse_error %s", repr(exc))

        tracks.sort(key=lambda t: (t.relevance, t.is_exact_match, t.popularity), reverse=True)
        tracks = tracks[:limit]
        log_event(
            log,
            "provider_search",
            provider=PROVIDER_YOUTUBE,
            query=query,
            raw=len(raw),
            returned=len(tracks),
            parse_errors=parse_errors,
        )
        return tracks, ProviderStatus(
            provider=PROVIDER_YOUTUBE,
            state=ProviderState.OK,
            duration_ms=timer.ms,
            result_count=len(tracks),
        )
    except Exception as exc:
        log_event(
            log,
            "provider_failure",
            provider=PROVIDER_YOUTUBE,
            query=query,
            error_type=type(exc).__name__,
            error=str(exc)[:200],
        )
        return [], ProviderStatus(
            provider=PROVIDER_YOUTUBE,
            state=ProviderState.FAILED,
            message=f"YouTube Music unavailable: {type(exc).__name__}",
            duration_ms=timer.ms,
        )
