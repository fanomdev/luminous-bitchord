"""HTTP surface for the Luminous backend."""
from __future__ import annotations

import logging
import time

from fastapi import APIRouter, Query
from fastapi.responses import JSONResponse

from app import __version__
from app.config import get_settings
from app.models.music import (
    PROVIDER_APPLE,
    PROVIDER_YOUTUBE,
    HealthResponse,
    LyricsResponse,
    ProviderState,
    ProviderStatus,
)
from app.observability import log_event
from app.services import apple, lyrics, youtube
from app.services.cache import cache
from app.services.unify import unified_search

log = logging.getLogger("luminous.api")
router = APIRouter(prefix="/api")

STARTED = time.time()


@router.get("/health", response_model=HealthResponse)
async def health() -> HealthResponse:
    settings = get_settings()
    providers = [
        ProviderStatus(
            provider=PROVIDER_YOUTUBE,
            state=ProviderState.OK if settings.ytmusic_enabled else ProviderState.NOT_CONFIGURED,
            message="ytmusicapi 1.12.4 ready" if settings.ytmusic_enabled else "disabled",
        ),
        ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.OK if settings.apple_music_dev_token.strip() else ProviderState.NOT_CONFIGURED,
            message=(
                "Developer token configured"
                if settings.apple_music_dev_token.strip()
                else "APPLE_MUSIC_DEV_TOKEN / APPLE_DEV_TOKEN is not set"
            ),
        ),
        *lyrics.config_statuses(),
    ]
    return HealthResponse(
        status="ok",
        app=settings.app_name,
        version=__version__,
        timestamp=time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        uptime_seconds=int(time.time() - STARTED),
        providers=providers,
        cache_entries=len(cache),
    )


@router.get("/search")
async def search(
    q: str = Query(..., min_length=1, max_length=200, description="Search query"),
    limit: int = Query(20, ge=1, le=50),
):
    key = f"search:{q.strip().casefold()}:{limit}"
    cached = cache.get(key)
    if cached is not None:
        log_event(log, "search_cache_hit", query=q)
        return cached
    result = await unified_search(q, limit)
    cache.put(key, result)
    return result


@router.get("/explore")
async def explore(country: str = Query("ZZ", min_length=2, max_length=2)):
    """Real charts from YouTube Music; provider failure is reported, never faked."""
    try:
        import asyncio

        charts = await asyncio.wait_for(
            asyncio.to_thread(youtube._get_client().get_charts, country),
            timeout=get_settings().provider_timeout_seconds,
        )
        section = (charts.get("songs") or {}).get("items") or []
        items = [
            {
                "title": it.get("title", ""),
                "artists": ", ".join(a.get("name", "") for a in it.get("artists", [])),
                "video_id": it.get("videoId", ""),
                "artwork": ((it.get("thumbnails") or [{}])[-1].get("url", "")),
            }
            for it in section[:20]
            if it.get("videoId")
        ]
        return {"country": country, "source": PROVIDER_YOUTUBE, "items": items}
    except Exception as exc:
        log_event(log, "explore_failure", error_type=type(exc).__name__)
        return {
            "country": country,
            "source": PROVIDER_YOUTUBE,
            "items": [],
            "error": f"YouTube Music charts unavailable: {type(exc).__name__}",
        }


@router.get("/diagnostics")
async def diagnostics(probe: bool = Query(False)):
    """Connectivity/config diagnostics. Never returns tokens."""
    result: dict = {
        "version": __version__,
        "storefront": get_settings().apple_storefront,
        "apple_configured": bool(get_settings().apple_music_dev_token.strip()),
        "youtube_enabled": get_settings().ytmusic_enabled,
        "provider_timeout_seconds": get_settings().provider_timeout_seconds,
        "cache_entries": len(cache),
    }
    if probe:
        tracks, status = await youtube.search("diagnostic connectivity check", 1)
        result["youtube_probe"] = status.model_dump(mode="json")
        result["youtube_probe"]["returned"] = len(tracks)
    return result


@router.get("/lyrics", response_model=LyricsResponse)
async def get_lyrics(
    title: str = Query(..., min_length=1, max_length=200, description="Track title"),
    artist: str = Query(..., min_length=1, max_length=200, description="Artist name"),
    album: str = Query("", max_length=200, description="Optional album to disambiguate"),
    duration_ms: int = Query(0, ge=0, le=3_600_000, description="Optional duration in milliseconds"),
) -> LyricsResponse:
    """Real lyrics from configured providers only; missing matches stay empty."""
    return await lyrics.get_lyrics(title, artist, album, duration_ms)


@router.get("/providers/status")
async def providers_status(probe: bool = Query(False, description="Run a live YouTube Music search")):
    """Config presence only; no secrets. ?probe=true adds one real ytmusic search."""
    settings = get_settings()
    statuses = [
        ProviderStatus(
            provider=PROVIDER_YOUTUBE,
            state=ProviderState.OK if settings.ytmusic_enabled else ProviderState.NOT_CONFIGURED,
            message="ytmusicapi 1.12.4 ready" if settings.ytmusic_enabled else "disabled",
        ),
        ProviderStatus(
            provider=PROVIDER_APPLE,
            state=ProviderState.OK if settings.apple_music_dev_token.strip() else ProviderState.NOT_CONFIGURED,
            message=(
                "Apple Developer token configured"
                if settings.apple_music_dev_token.strip()
                else "APPLE_MUSIC_DEV_TOKEN / APPLE_DEV_TOKEN is not set"
            ),
        ),
        *lyrics.config_statuses(),
    ]
    result: dict = {"providers": [s.model_dump(mode="json") for s in statuses]}
    if probe:
        tracks, status = await youtube.search("luminous provider probe", 1)
        result["youtube_probe"] = status.model_dump(mode="json")
        result["youtube_probe"]["returned"] = len(tracks)
    return result


@router.get("/artist/{artist_id}")
async def artist(artist_id: str):
    """Apple Music artist by catalog ID; honest error when not configured."""
    data, status = await apple.get_artist(artist_id)
    if data is None:
        code = 404 if status.state == ProviderState.OK else 503
        return JSONResponse(
            status_code=code,
            content={"error": status.message, "provider": status.provider, "state": status.state.value},
        )
    return {"artist": data, "provider": status.provider, "state": status.state.value}


@router.get("/album/{album_id}")
async def album(album_id: str):
    """Apple Music album by catalog ID; honest error when not configured."""
    data, status = await apple.get_album(album_id)
    if data is None:
        code = 404 if status.state == ProviderState.OK else 503
        return JSONResponse(
            status_code=code,
            content={"error": status.message, "provider": status.provider, "state": status.state.value},
        )
    return {"album": data, "provider": status.provider, "state": status.state.value}


@router.post("/cache/clear")
async def clear_cache():
    cache.clear()
    return {"cleared": True}
