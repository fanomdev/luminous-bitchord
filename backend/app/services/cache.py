"""Tiny TTL cache: search responses are immutable snapshots."""
from __future__ import annotations

import threading
import time
from collections import OrderedDict
from typing import Any

from app.config import get_settings


class TTLCache:
    def __init__(self) -> None:
        self._data: OrderedDict[str, tuple[float, Any]] = OrderedDict()
        self._lock = threading.Lock()

    def get(self, key: str) -> Any | None:
        default_ttl = get_settings().cache_ttl_seconds
        with self._lock:
            item = self._data.get(key)
            if not item:
                return None
            created, ttl, value = item
            if time.time() - created > (default_ttl if ttl is None else ttl):
                self._data.pop(key, None)
                return None
            self._data.move_to_end(key)
            return value

    def put(self, key: str, value: Any, ttl: int | None = None) -> None:
        with self._lock:
            self._data[key] = (time.time(), ttl, value)
            self._data.move_to_end(key)
            max_entries = get_settings().cache_max_entries
            while len(self._data) > max_entries:
                self._data.popitem(last=False)

    def clear(self) -> None:
        with self._lock:
            self._data.clear()

    def __len__(self) -> int:
        with self._lock:
            return len(self._data)


cache = TTLCache()
