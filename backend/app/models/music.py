"""Provider-agnostic music models shared by the whole pipeline."""
from __future__ import annotations

import time
import uuid
from enum import Enum
from typing import Any

from pydantic import BaseModel, Field

PROVIDER_YOUTUBE = "youtube_music"
PROVIDER_APPLE = "apple_music"
PROVIDER_LRCLIB = "lrclib"
PROVIDER_MUSIXMATCH = "musixmatch"
PROVIDER_GENIUS = "genius"


class SourceCapability(str, Enum):
    METADATA = "metadata"
    ARTWORK = "artwork"
    PREVIEW = "preview"
    PLAYBACK = "playback"  # only ever set for locally-owned audio


class ProviderState(str, Enum):
    OK = "ok"
    NOT_CONFIGURED = "not_configured"
    DEGRADED = "degraded"
    FAILED = "failed"


class ProviderStatus(BaseModel):
    provider: str
    state: ProviderState
    message: str = ""
    duration_ms: int = 0
    result_count: int = 0
    http_status: int | None = None


class TrackSource(BaseModel):
    """Original identifiers + capabilities from one provider, preserved on merge."""

    provider: str
    source_id: str
    url: str = ""
    capabilities: list[SourceCapability] = Field(default_factory=list)
    extra: dict[str, Any] = Field(default_factory=dict)


class Track(BaseModel):
    id: str
    title: str
    artist: str
    artists: list[str] = Field(default_factory=list)
    album: str = ""
    duration_ms: int = 0
    artwork_url: str = ""
    artwork_source: str = ""
    year: int | None = None
    explicit: bool = False
    preview_url: str = ""
    genre: str = ""
    isrc: str = ""
    sources: list[TrackSource] = Field(default_factory=list)
    providers: list[str] = Field(default_factory=list)
    relevance: float = 0.0
    is_exact_match: bool = False
    popularity: int = 0


class SearchResponse(BaseModel):
    request_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    query: str
    took_ms: int = 0
    timestamp: str = ""
    tracks: list[Track] = Field(default_factory=list)
    providers: list[ProviderStatus] = Field(default_factory=list)
    warnings: list[str] = Field(default_factory=list)
    returned: int = 0

    @classmethod
    def build(cls, **kwargs: Any) -> "SearchResponse":
        kwargs.setdefault("timestamp", time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()))
        obj = cls(**kwargs)
        obj.returned = len(obj.tracks)
        return obj


class LyricsLine(BaseModel):
    """One synced lyric line; time is milliseconds from track start."""

    time_ms: int
    text: str


class LyricsResult(BaseModel):
    """One real provider result. `lyrics_type` is synced | plain | link."""

    track_title: str
    artist_name: str
    album_name: str = ""
    provider: str
    lyrics_type: str
    lyrics_content: str = ""
    lines: list[LyricsLine] = Field(default_factory=list)
    synced: bool = False
    language: str = ""
    duration_ms: int = 0
    attribution: str = ""
    confidence: float = 0.0
    url: str = ""


class LyricsResponse(BaseModel):
    request_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    title: str
    artist: str
    album: str = ""
    duration_ms: int = 0
    took_ms: int = 0
    timestamp: str = ""
    results: list[LyricsResult] = Field(default_factory=list)
    providers: list[ProviderStatus] = Field(default_factory=list)
    warnings: list[str] = Field(default_factory=list)

    @classmethod
    def build(cls, **kwargs: Any) -> "LyricsResponse":
        kwargs.setdefault("timestamp", time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()))
        return cls(**kwargs)


class HealthResponse(BaseModel):
    status: str
    app: str
    version: str
    timestamp: str
    uptime_seconds: int
    providers: list[ProviderStatus]
    cache_entries: int
