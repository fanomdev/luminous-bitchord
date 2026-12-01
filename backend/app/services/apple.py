"""Apple Music catalog adapter (Myp3a/apple-music-api).

Catalog metadata search only. DRM-free downloading is deliberately not used:
the wrapper needs a Widevine device and a user token for that, and bypassing
protection is out of scope. Missing credentials are reported explicitly.
"""
from __future__ import annotations

import asyncio
import logging
import sys
import threading
from pathlib import Path
from typing import Any

from app.config import get_settings
from app.models.music import (
    PROVIDER_APPLE,
    ProviderState,
    ProviderStatus,
    SourceCapability,
    Track,
    TrackSource,
)
from app.observability import Timer, log_event
from app.services.text import is_relevant, relevance, tokens

log = logging.getLogger("luminous.apple")

_VENDOR = Path(__file__).resolve().parents[2] / "vendor"
if str(_VENDOR) not in sys.path:
    sys.path.insert(0, str(_VENDOR))

_client = None
_client_token = ""
_lock = threading.Lock()


def _get_client(dev_token: str, storefront: str):
    global _client, _client_token
    if _client is None or _client_token != dev_token:
        with _lock:
            if _client is None or _client_token != dev_token:
                import applemusic

                _client = applemusic.ApiClient(dev_token, storefront=storefront)
                _client_token = dev_token
    return _client


def reset_client() -> None:
    global _client, _client_token
    with _lock:
        _client = None
        _client_token = ""


def _artwork_url(artwork: Any) -> str:
    url = getattr(artwork, "url", "") or ""
    if not url:
        return ""
    if "{w}" in url:
        return url.replace("{w}", "600").replace("{h}", "600").replace("{c}", "bb").replace("{f}", "jpg")
    return url


def normalize(song: Any, query: str) -> Track | None:
    attrs = getattr(song, "attributes", None)
    if attrs is None:
        return None
    title = (getattr(attrs, "name", "") or "").strip()
    artist = getattr(attrs, "artist_name", "") or "Unknown artist"
    if not title or not is_relevant(query, title, artist):
        return None

    duration = (
        getattr(attrs, "duration_in_millis", 0) or 0
    )
    release = getattr(attrs, "release_date", "") or ""
    year = int(release[:4]) if release[:4].isdigit() else None
    preview = ""
    previews = getattr(attrs, "previews", None) or []
    if previews:
        preview = getattr(previews[0], "url", "") or ""

    source_id = str(getattr(song, "id", "") or "")
    score = relevance(query, title, artist)
    return Track(
        id=f"am:{source_id}",
        title=title,
        artist=artist,
        artists=[artist],
        album=getattr(attrs, "album_name", "") or "",
        duration_ms=int(duration),
        artwork_url=_artwork_url(attrs.artwork),
        artwork_source="apple_music",
        year=year,
        explicit=(str(getattr(attrs, "content_rating", "")).lower() == "explicit"),
        preview_url=preview,
        genre=", ".join(getattr(attrs, "genre_names", []) or []),
        isrc=getattr(attrs, "isrc", "") or "",
        sources=[
            TrackSource(
                provider=PROVIDER_APPLE,
                source_id=source_id,
                url=getattr(attrs, "artist_url", "") or "",
                capabilities=[
                    SourceCapability.METADATA,
                    SourceCapability.ARTWORK,
                    *([SourceCapability.PREVIEW] if preview else []),
                ],
                extra={"isrc": getattr(attrs, "isrc", "") or ""},
            )
        ],
        providers=[PROVIDER_APPLE],
        relevance=round(score, 4),
        is_exact_match=bool(tokens(title)) and bool(tokens(title) <= tokens(query)),
    )


async def search(query: str, limit: int = 20) -> tuple[list[Track], ProviderStatus]:
    timer = Timer()
    settings = get_settings()
    if not settings.apple_music_dev_token.strip():
        return [], ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.NOT_CONFIGURED,
            message=(
                "Apple Music is not configured: set APPLE_MUSIC_DEV_TOKEN in backend/.env. "
                "Catalog search requires an Apple Developer token."
            ),
            duration_ms=timer.ms,
        )

    def _call() -> list[Any]:
        from applemusic.api.catalog import CatalogTypes

        client = _get_client(settings.apple_music_dev_token, settings.apple_storefront)
        return client.catalog.search(query, CatalogTypes.Songs, limit=limit)

    try:
        raw = await asyncio.wait_for(
            asyncio.to_thread(_call), timeout=settings.provider_timeout_seconds
        )
        tracks: list[Track] = []
        parse_errors = 0
        for song in raw:
            try:
                track = normalize(song, query)
                if track:
                    tracks.append(track)
            except Exception as exc:
                parse_errors += 1
                log.warning("row_parse_error %s", repr(exc))
        tracks.sort(key=lambda t: (t.relevance, t.is_exact_match, t.popularity), reverse=True)
        tracks = tracks[:limit]
        log_event(
            log,
            "provider_search",
            provider=PROVIDER_APPLE,
            query=query,
            raw=len(raw),
            returned=len(tracks),
            parse_errors=parse_errors,
        )
        return tracks, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.OK,
            duration_ms=timer.ms,
            result_count=len(tracks),
        )
    except Exception as exc:
        log_event(
            log,
            "provider_failure",
            provider=PROVIDER_APPLE,
            query=query,
            error_type=type(exc).__name__,
            error=str(exc)[:200],
        )
        return [], ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.FAILED,
            message=f"Apple Music unavailable: {type(exc).__name__}: {str(exc)[:120]}",
            duration_ms=timer.ms,
        )


_NOT_CONFIGURED_MESSAGE = (
    "Apple Music is not configured: set APPLE_MUSIC_DEV_TOKEN (or APPLE_DEV_TOKEN) "
    "in backend/.env. Catalog lookups require an Apple Developer token."
)


async def get_artist(artist_id: str) -> tuple[dict[str, Any] | None, ProviderStatus]:
    """Fetch one Apple Music artist by catalog ID, with an honest status."""
    timer = Timer()
    settings = get_settings()
    if not settings.apple_music_dev_token.strip():
        return None, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.NOT_CONFIGURED,
            message=_NOT_CONFIGURED_MESSAGE,
            duration_ms=timer.ms,
        )

    def _call():
        from applemusic.api.catalog import CatalogTypes

        client = _get_client(settings.apple_music_dev_token, settings.apple_storefront)
        return client.catalog.get_by_id(artist_id, CatalogTypes.Artists)

    try:
        obj = await asyncio.wait_for(
            asyncio.to_thread(_call), timeout=settings.provider_timeout_seconds
        )
    except Exception as exc:
        log_event(log, "provider_failure", provider=PROVIDER_APPLE, error_type=type(exc).__name__)
        return None, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.FAILED,
            message=f"Apple Music unavailable: {type(exc).__name__}",
            duration_ms=timer.ms,
        )
    if obj is None:
        return None, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.OK,
            message=f"Artist {artist_id} not found in storefront {settings.apple_storefront}",
            duration_ms=timer.ms,
        )
    return {
        "id": str(getattr(obj, "id", "") or ""),
        "name": getattr(obj, "name", "") or "",
        "url": getattr(obj, "url", "") or "",
        "genres": list(getattr(obj.attributes, "genre_names", []) or []),
        "artwork_url": _artwork_url(getattr(obj, "artwork", None)),
    }, ProviderStatus(
        provider=PROVIDER_APPLE, state=ProviderState.OK, duration_ms=timer.ms
    )


async def get_album(album_id: str) -> tuple[dict[str, Any] | None, ProviderStatus]:
    """Fetch one Apple Music album by catalog ID, with an honest status."""
    timer = Timer()
    settings = get_settings()
    if not settings.apple_music_dev_token.strip():
        return None, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.NOT_CONFIGURED,
            message=_NOT_CONFIGURED_MESSAGE,
            duration_ms=timer.ms,
        )

    def _call():
        from applemusic.api.catalog import CatalogTypes

        client = _get_client(settings.apple_music_dev_token, settings.apple_storefront)
        return client.catalog.get_by_id(album_id, CatalogTypes.Albums)

    try:
        obj = await asyncio.wait_for(
            asyncio.to_thread(_call), timeout=settings.provider_timeout_seconds
        )
    except Exception as exc:
        log_event(log, "provider_failure", provider=PROVIDER_APPLE, error_type=type(exc).__name__)
        return None, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.FAILED,
            message=f"Apple Music unavailable: {type(exc).__name__}",
            duration_ms=timer.ms,
        )
    if obj is None:
        return None, ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.OK,
            message=f"Album {album_id} not found in storefront {settings.apple_storefront}",
            duration_ms=timer.ms,
        )
    return {
        "id": str(getattr(obj, "id", "") or ""),
        "name": getattr(obj, "name", "") or "",
        "artist_name": getattr(obj, "artist_name", "") or "",
        "url": getattr(obj, "url", "") or "",
        "release_date": getattr(obj, "release_date", "") or "",
        "track_count": getattr(obj, "track_count", 0) or 0,
        "genres": list(getattr(obj.attributes, "genre_names", []) or []),
        "artwork_url": _artwork_url(getattr(obj, "artwork", None)),
    }, ProviderStatus(
        provider=PROVIDER_APPLE, state=ProviderState.OK, duration_ms=timer.ms
    )
