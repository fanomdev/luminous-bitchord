"""Unified search: independent providers, normalized merge, dedupe and ranking."""
from __future__ import annotations

import asyncio
import logging
from collections import OrderedDict

from app.models.music import (
    PROVIDER_APPLE,
    ProviderState,
    SearchResponse,
    Track,
)
from app.observability import Timer, log_event
from app.services import apple, youtube
from app.services.text import dedupe_key

log = logging.getLogger("luminous.unify")


def _merge_group(group: list[Track], query: str) -> Track:
    """Merge provider variants of one recording without losing source identity."""
    canonical = max(
        group,
        key=lambda t: (
            t.is_exact_match,
            t.relevance,
            bool(t.album),
            bool(t.artwork_url),
        ),
    )
    apple_track = next((t for t in group if PROVIDER_APPLE in t.providers), None)

    merged = canonical.model_copy(deep=True)
    # Apple tends to carry richer album/genre/year metadata; keep both artworks honest.
    if apple_track:
        merged.album = merged.album or apple_track.album
        merged.year = merged.year or apple_track.year
        merged.genre = merged.genre or apple_track.genre
        merged.isrc = merged.isrc or apple_track.isrc
        if not merged.artwork_url and apple_track.artwork_url:
            merged.artwork_url = apple_track.artwork_url
            merged.artwork_source = apple_track.artwork_source

    sources: OrderedDict[str, object] = OrderedDict()
    providers: list[str] = []
    for t in group:
        for src in t.sources:
            sources.setdefault(f"{src.provider}:{src.source_id}", src)
        for p in t.providers:
            if p not in providers:
                providers.append(p)

    merged.sources = list(sources.values())
    merged.providers = providers
    merged.is_exact_match = any(t.is_exact_match for t in group)
    merged.relevance = round(
        max(t.relevance for t in group) + 0.20 * (len(providers) - 1), 4
    )
    return merged


async def unified_search(query: str, limit: int = 20) -> SearchResponse:
    timer = Timer()
    q = (query or "").strip()
    if not q:
        return SearchResponse.build(query=q, warnings=["Empty query."])

    yt_task = asyncio.create_task(youtube.search(q, limit))
    am_task = asyncio.create_task(apple.search(q, limit))
    (yt_tracks, yt_status), (am_tracks, am_status) = await asyncio.gather(
        yt_task, am_task, return_exceptions=False
    )

    groups: OrderedDict[str, list[Track]] = OrderedDict()
    for track in [*yt_tracks, *am_tracks]:
        groups.setdefault(dedupe_key(track.title, track.artist), []).append(track)

    merged = [_merge_group(g, q) for g in groups.values()]
    merged.sort(
        key=lambda t: (
            t.relevance,
            t.is_exact_match,
            len(t.providers),
            t.popularity,
        ),
        reverse=True,
    )
    merged = merged[:limit]

    warnings: list[str] = []
    for status in (yt_status, am_status):
        if status.state != ProviderState.OK:
            warnings.append(f"{status.provider}: {status.message}")

    response = SearchResponse.build(
        query=q,
        tracks=merged,
        providers=[yt_status, am_status],
        warnings=warnings,
        took_ms=timer.ms,
    )
    log_event(
        log,
        "search_complete",
        query=q,
        took_ms=timer.ms,
        returned=len(merged),
        providers=[
            {"name": s.provider, "state": s.state.value, "ms": s.duration_ms, "count": s.result_count}
            for s in response.providers
        ],
    )
    return response
