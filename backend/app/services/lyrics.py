"""Modular multi-source lyrics engine.

Every result comes from a real provider response; no lyrics are ever
fabricated. Providers with no configured credential are reported honestly.
"""
from __future__ import annotations

import asyncio
import logging
import re
from typing import Any

import httpx

from app.config import get_settings
from app.models.music import (
    PROVIDER_GENIUS,
    PROVIDER_LRCLIB,
    PROVIDER_MUSIXMATCH,
    LyricsLine,
    LyricsResult,
    LyricsResponse,
    ProviderState,
    ProviderStatus,
)
from app.observability import Timer, log_event
from app.services import text
from app.services.cache import cache

log = logging.getLogger("luminous.lyrics")

_HEADERS = {
    "User-Agent": "Luminous/2.0 (backend lyrics client)",
    "Accept": "application/json",
}
_LRC_RE = re.compile(r"\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]")
_VARIANTS = (
    "sped up", "slowed", "live", "remix", "reverb", "cover", "karaoke",
    "instrumental", "acoustic", "feat", "ft",
)
_VARIANT_RE = re.compile(r"\b(" + "|".join(re.escape(v) for v in _VARIANTS) + r")\b")
_MIN_SCORE = 0.35
_LRCLIB_ATTRIBUTION = "Lyrics from LRCLIB (https://lrclib.net), licensed CC BY-SA 4.0."


def _variants(value: str) -> set[str]:
    """Flag live/remix/sped/slowed/feat-style variants in a raw title."""
    return set(_VARIANT_RE.findall(text.fold(value)))


def _seconds(value: Any) -> float:
    try:
        return float(value or 0)
    except (TypeError, ValueError):
        return 0.0


def _score(title: str, artist: str, album: str, duration_ms: int, row: dict[str, Any]) -> float:
    """Real match score in [0, 1] from title/artist/album/duration + variant penalty."""
    cand_title = row.get("trackName") or row.get("name") or row.get("title") or ""
    cand_artist = row.get("artistName") or row.get("artist") or ""
    cand_album = row.get("albumName") or row.get("album") or ""
    parts = [
        (0.50, text.similarity(title, cand_title)),
        (0.35, text.similarity(artist, cand_artist)),
    ]
    if album and cand_album:
        parts.append((0.15, text.similarity(album, cand_album)))
    if duration_ms and row.get("duration"):
        delta = abs(_seconds(row.get("duration")) * 1000 - duration_ms)
        parts.append((0.10, max(0.0, 1.0 - delta / 30_000)))
    score = sum(w * s for w, s in parts) / sum(w for w, _ in parts)
    score -= 0.25 * len(_variants(cand_title) - _variants(title))
    return round(max(0.0, min(1.0, score)), 4)


def parse_lrc(value: str) -> list[LyricsLine]:
    """Parse `[mm:ss.xx] text` lines into [{time_ms, text}], ignoring metadata tags."""
    lines: list[LyricsLine] = []
    for raw in (value or "").splitlines():
        match = _LRC_RE.match(raw.strip())
        if not match:
            continue
        fraction = (match.group(3) or "0").ljust(3, "0")[:3]
        time_ms = int(match.group(1)) * 60_000 + int(match.group(2)) * 1000 + int(fraction)
        content = raw.strip()[match.end():].strip()
        if content:
            lines.append(LyricsLine(time_ms=time_ms, text=content))
    return lines


def config_statuses() -> list[ProviderStatus]:
    """Credential presence only; never returns a secret value."""
    settings = get_settings()
    return [
        ProviderStatus(
            provider=PROVIDER_LRCLIB,
            state=ProviderState.OK,
            message="Public API, no credential required",
        ),
        ProviderStatus(
            provider=PROVIDER_MUSIXMATCH,
            state=ProviderState.OK if settings.musixmatch_api_key.strip() else ProviderState.NOT_CONFIGURED,
            message=(
                "MUSIXMATCH_API_KEY configured"
                if settings.musixmatch_api_key.strip()
                else "MUSIXMATCH_API_KEY is not set"
            ),
        ),
        ProviderStatus(
            provider=PROVIDER_GENIUS,
            state=ProviderState.OK if settings.genius_access_token.strip() else ProviderState.NOT_CONFIGURED,
            message=(
                "GENIUS_ACCESS_TOKEN configured"
                if settings.genius_access_token.strip()
                else "GENIUS_ACCESS_TOKEN is not set"
            ),
        ),
    ]


async def lrclib_search(
    title: str, artist: str, album: str = "", duration_ms: int = 0
) -> tuple[list[LyricsResult], ProviderStatus]:
    timer = Timer()
    settings = get_settings()
    params: dict[str, str] = {"track_name": title, "artist_name": artist}
    if album:
        params["album_name"] = album
    try:
        async with httpx.AsyncClient(timeout=settings.provider_timeout_seconds, headers=_HEADERS) as client:
            response = await asyncio.wait_for(
                client.get("https://lrclib.net/api/search", params=params),
                timeout=settings.provider_timeout_seconds,
            )
        response.raise_for_status()
        rows = response.json()
        if not isinstance(rows, list):
            raise ValueError("unexpected LRCLIB response")
    except Exception as exc:
        log_event(log, "lyrics_provider_failure", provider=PROVIDER_LRCLIB, error_type=type(exc).__name__)
        return [], ProviderStatus(
            provider=PROVIDER_LRCLIB,
            state=ProviderState.FAILED,
            message=f"LRCLIB unavailable: {type(exc).__name__}",
            duration_ms=timer.ms,
        )

    candidates = []
    for row in rows:
        if not isinstance(row, dict) or row.get("instrumental"):
            continue
        score = _score(title, artist, album, duration_ms, row)
        if score < _MIN_SCORE:
            continue
        synced = row.get("syncedLyrics") or ""
        plain = row.get("plainLyrics") or ""
        if not synced and not plain:
            continue
        candidates.append((score, row, synced, plain))

    if not candidates:
        return [], ProviderStatus(
            provider=PROVIDER_LRCLIB,
            state=ProviderState.OK,
            message="No matching lyrics found",
            duration_ms=timer.ms,
        )

    candidates.sort(key=lambda c: (c[0], bool(c[2])), reverse=True)
    score, row, synced, plain = candidates[0]
    lines = parse_lrc(synced)
    content, lyrics_type = (synced, "synced") if lines else (plain, "plain")
    result = LyricsResult(
        track_title=row.get("trackName") or row.get("name") or title,
        artist_name=row.get("artistName") or row.get("artist") or artist,
        album_name=row.get("albumName") or row.get("album") or "",
        provider=PROVIDER_LRCLIB,
        lyrics_type=lyrics_type,
        lyrics_content=content,
        lines=lines,
        synced=bool(lines),
        duration_ms=int(_seconds(row.get("duration")) * 1000),
        attribution=_LRCLIB_ATTRIBUTION,
        confidence=score,
    )
    return [result], ProviderStatus(
        provider=PROVIDER_LRCLIB,
        state=ProviderState.OK,
        duration_ms=timer.ms,
        result_count=1,
    )


async def musixmatch_search(
    title: str, artist: str, album: str = "", duration_ms: int = 0
) -> tuple[list[LyricsResult], ProviderStatus]:
    timer = Timer()
    settings = get_settings()
    key = settings.musixmatch_api_key.strip()
    if not key:
        return [], ProviderStatus(
            provider=PROVIDER_MUSIXMATCH,
            state=ProviderState.NOT_CONFIGURED,
            message="MUSIXMATCH_API_KEY is not set",
            duration_ms=timer.ms,
        )

    base = "https://api.musixmatch.com/ws/1.1/"
    common = {"apikey": key, "format": "json"}
    try:
        async with httpx.AsyncClient(timeout=settings.provider_timeout_seconds, headers=_HEADERS) as client:
            search = await asyncio.wait_for(
                client.get(base + "track.search", params={
                    **common, "q_track": title, "q_artist": artist,
                    "page_size": 5, "f_has_lyrics": 1,
                }),
                timeout=settings.provider_timeout_seconds,
            )
            search.raise_for_status()
            tracks = (((search.json().get("message") or {}).get("body") or {}).get("track_list")) or []

            selected: tuple[float, dict[str, Any]] | None = None
            for item in tracks:
                track = item.get("track") or {}
                row = {
                    "trackName": track.get("track_name") or "",
                    "artistName": track.get("artist_name") or "",
                    "albumName": track.get("album_name") or "",
                    "duration": track.get("track_length") or 0,
                }
                score = _score(title, artist, album, duration_ms, row)
                if score >= _MIN_SCORE and (selected is None or score > selected[0]):
                    selected = (score, track)
            if selected is None:
                return [], ProviderStatus(
                    provider=PROVIDER_MUSIXMATCH,
                    state=ProviderState.OK,
                    message="No matching Musixmatch track found",
                    duration_ms=timer.ms,
                )

            score, track = selected
            fetched = await asyncio.wait_for(
                client.get(base + "track.lyrics.get", params={
                    **common, "track_id": track.get("track_id"),
                }),
                timeout=settings.provider_timeout_seconds,
            )
            fetched.raise_for_status()
            lyrics = (((fetched.json().get("message") or {}).get("body") or {}).get("lyrics")) or {}
    except Exception as exc:
        log_event(log, "lyrics_provider_failure", provider=PROVIDER_MUSIXMATCH, error_type=type(exc).__name__)
        return [], ProviderStatus(
            provider=PROVIDER_MUSIXMATCH,
            state=ProviderState.FAILED,
            message=f"Musixmatch unavailable: {type(exc).__name__}",
            duration_ms=timer.ms,
        )

    content = (lyrics.get("lyrics_body") or "").strip()
    if not content:
        return [], ProviderStatus(
            provider=PROVIDER_MUSIXMATCH,
            state=ProviderState.OK,
            message="Musixmatch returned no lyrics for this track",
            duration_ms=timer.ms,
        )
    copyright_text = (lyrics.get("lyrics_copyright") or "").strip()
    result = LyricsResult(
        track_title=track.get("track_name") or title,
        artist_name=track.get("artist_name") or artist,
        album_name=track.get("album_name") or "",
        provider=PROVIDER_MUSIXMATCH,
        lyrics_type="plain",
        lyrics_content=content,
        lines=[],
        synced=False,
        language=lyrics.get("lyrics_language") or "",
        duration_ms=int(_seconds(track.get("track_length")) * 1000),
        attribution=(copyright_text + " " if copyright_text else "") + "via Musixmatch",
        confidence=score,
    )
    return [result], ProviderStatus(
        provider=PROVIDER_MUSIXMATCH,
        state=ProviderState.OK,
        duration_ms=timer.ms,
        result_count=1,
    )


async def genius_search(
    title: str, artist: str, album: str = "", duration_ms: int = 0
) -> tuple[list[LyricsResult], ProviderStatus]:
    timer = Timer()
    settings = get_settings()
    token = settings.genius_access_token.strip()
    if not token:
        return [], ProviderStatus(
            provider=PROVIDER_GENIUS,
            state=ProviderState.NOT_CONFIGURED,
            message="GENIUS_ACCESS_TOKEN is not set",
            duration_ms=timer.ms,
        )

    try:
        async with httpx.AsyncClient(timeout=settings.provider_timeout_seconds, headers=_HEADERS) as client:
            response = await asyncio.wait_for(
                client.get(
                    "https://api.genius.com/search",
                    params={"q": f"{title} {artist}"},
                    headers={"Authorization": f"Bearer {token}"},
                ),
                timeout=settings.provider_timeout_seconds,
            )
            response.raise_for_status()
            hits = ((response.json().get("response") or {}).get("hits")) or []
    except Exception as exc:
        log_event(log, "lyrics_provider_failure", provider=PROVIDER_GENIUS, error_type=type(exc).__name__)
        return [], ProviderStatus(
            provider=PROVIDER_GENIUS,
            state=ProviderState.FAILED,
            message=f"Genius unavailable: {type(exc).__name__}",
            duration_ms=timer.ms,
        )

    for hit in hits:
        item = hit.get("result") or {}
        row = {
            "trackName": item.get("title") or "",
            "artistName": (item.get("primary_artist") or {}).get("name") or "",
        }
        score = _score(title, artist, album, duration_ms, row)
        if score < _MIN_SCORE:
            continue
        snippet = (item.get("snippet") or "").strip()
        result = LyricsResult(
            track_title=item.get("title") or title,
            artist_name=row["artistName"] or artist,
            provider=PROVIDER_GENIUS,
            lyrics_type="link",
            lyrics_content=snippet,
            lines=[],
            synced=False,
            attribution="Link only: Genius search returns no full lyrics; open the URL to read them.",
            confidence=round(score * 0.6, 4),
            url=item.get("url") or "",
        )
        return [result], ProviderStatus(
            provider=PROVIDER_GENIUS,
            state=ProviderState.OK,
            duration_ms=timer.ms,
            result_count=1,
        )
    return [], ProviderStatus(
        provider=PROVIDER_GENIUS,
        state=ProviderState.OK,
        message="No matching Genius link found",
        duration_ms=timer.ms,
    )


async def get_lyrics(
    title: str, artist: str, album: str = "", duration_ms: int = 0
) -> LyricsResponse:
    """Aggregate independent providers, rank synced > plain > link, cache results."""
    timer = Timer()
    q_title, q_artist, q_album = (title or "").strip(), (artist or "").strip(), (album or "").strip()
    duration_ms = int(duration_ms or 0)
    response = LyricsResponse.build(
        title=q_title, artist=q_artist, album=q_album, duration_ms=duration_ms
    )
    if not q_title or not q_artist:
        response.warnings.append("title and artist are required")
        return response

    key = f"lyrics:{text.fold(q_title)}|{text.fold(q_artist)}|{text.fold(q_album)}|{duration_ms}"
    cached = cache.get(key)
    if cached is not None:
        log_event(log, "lyrics_cache_hit", title=q_title, artist=q_artist)
        cached["request_id"] = response.request_id
        cached["took_ms"] = timer.ms
        return LyricsResponse(**cached)

    outcomes = await asyncio.gather(
        lrclib_search(q_title, q_artist, q_album, duration_ms),
        musixmatch_search(q_title, q_artist, q_album, duration_ms),
        genius_search(q_title, q_artist, q_album, duration_ms),
        return_exceptions=True,
    )

    results: list[LyricsResult] = []
    statuses: list[ProviderStatus] = []
    for provider, outcome in zip(
        (PROVIDER_LRCLIB, PROVIDER_MUSIXMATCH, PROVIDER_GENIUS), outcomes
    ):
        if isinstance(outcome, BaseException):
            log_event(log, "lyrics_provider_failure", provider=provider, error_type=type(outcome).__name__)
            statuses.append(ProviderStatus(
                provider=provider,
                state=ProviderState.FAILED,
                message=f"{provider} request failed: {type(outcome).__name__}",
            ))
            continue
        provider_results, status = outcome
        results.extend(provider_results)
        statuses.append(status)

    rank = {"synced": 0, "plain": 1, "link": 2}
    results.sort(key=lambda r: (rank.get(r.lyrics_type, 3), -r.confidence))
    response.results = results
    response.providers = statuses
    response.took_ms = timer.ms
    response.warnings = [f"{s.provider}: {s.message}" for s in statuses if s.state != ProviderState.OK]

    cache.put(key, response.model_dump(mode="json"), ttl=get_settings().lyrics_cache_ttl_seconds)
    log_event(
        log,
        "lyrics_complete",
        title=q_title,
        artist=q_artist,
        took_ms=timer.ms,
        returned=len(results),
        providers=[{"name": s.provider, "state": s.state.value} for s in statuses],
    )
    return response
