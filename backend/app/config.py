"""Environment-driven configuration. No credentials live in source or the APK."""
from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic import AliasChoices, Field
from pydantic_settings import BaseSettings, SettingsConfigDict

_ENV_FILE = Path(__file__).resolve().parents[1] / ".env"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=str(_ENV_FILE), env_file_encoding="utf-8", extra="ignore"
    )

    app_name: str = "Luminous API"
    version: str = "2.0.0"
    host: str = "0.0.0.0"
    port: int = 8000

    # Apple Music. Empty developer token => provider reported as NOT CONFIGURED.
    # Both env spellings are accepted; value is never rendered in logs/reprs.
    apple_music_dev_token: str = Field(
        "",
        validation_alias=AliasChoices("APPLE_MUSIC_DEV_TOKEN", "APPLE_DEV_TOKEN"),
        repr=False,
    )
    apple_storefront: str = "us"

    # Lyrics providers. Empty key/token => provider reported as NOT CONFIGURED.
    musixmatch_api_key: str = Field("", repr=False)
    genius_access_token: str = Field("", repr=False)
    lyrics_cache_ttl_seconds: int = 300

    # ytmusicapi 1.12.4 works unauthenticated for catalog/metadata search.
    ytmusic_enabled: bool = True
    provider_timeout_seconds: float = 12.0

    cache_ttl_seconds: int = 120
    cache_max_entries: int = 512

    cors_origins: str = "*"
    log_level: str = "INFO"


@lru_cache
def get_settings() -> Settings:
    return Settings()
