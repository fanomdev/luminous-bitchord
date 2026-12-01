"""Structured, secret-safe logging for the search pipeline."""
from __future__ import annotations

import json
import logging
import time
from contextlib import contextmanager

from app.config import get_settings

_SECRETS = ("token", "authorization", "cookie", "api_key", "apikey", "password", "secret")


def configure_logging() -> None:
    logging.basicConfig(
        level=getattr(logging, get_settings().log_level.upper(), logging.INFO),
        format="%(asctime)s %(levelname)s %(name)s %(message)s",
    )


def redact(value: object) -> object:
    """Recursively drop any key that could hold a credential."""
    if isinstance(value, dict):
        return {
            k: ("<redacted>" if any(s in str(k).lower() for s in _SECRETS) else redact(v))
            for k, v in value.items()
        }
    if isinstance(value, (list, tuple)):
        return [redact(v) for v in value]
    return value


def log_event(logger: logging.Logger, event: str, **fields: object) -> None:
    logger.info(
        "%s %s",
        event,
        json.dumps(redact(fields), ensure_ascii=False, default=str),
    )


class Timer:
    """Wall-clock timer in milliseconds."""

    def __init__(self) -> None:
        self._start = time.perf_counter()

    @property
    def ms(self) -> int:
        return int((time.perf_counter() - self._start) * 1000)


@contextmanager
def timed(logger: logging.Logger, event: str, **fields: object):
    timer = Timer()
    try:
        yield timer
    finally:
        log_event(logger, event, duration_ms=timer.ms, **fields)
