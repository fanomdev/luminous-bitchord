"""Real end-to-end checks against a running Worker (local or deployed)."""
from __future__ import annotations

import json
import os
import sys

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
import urllib.parse
import urllib.request

BASE = os.environ.get("WORKER_URL", "http://127.0.0.1:8787")


def get(path: str, timeout: int = 45):
    req = urllib.request.Request(BASE + path, headers={
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120 Safari/537.36",
    })
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, json.load(r)


def main() -> int:
    failures = 0

    status, health = get("/api/health")
    print(f"[health] {status} {health.get('app')} runtime={health.get('runtime')}")
    print("  providers:", [(p["provider"], p["state"]) for p in health["providers"]])
    if status != 200:
        failures += 1

    for query, expect in [
        ("blinding lights", "Blinding Lights"),
        ("Joji Glimpse of Us", "Glimpse of Us"),
        ("Billie Eilish Birds of a Feather", "BIRDS OF A FEATHER"),
        ("Doja Cat Agora Hills", "Agora Hills"),
        ("Taylor Swift Cruel Summer", "Cruel Summer"),
    ]:
        path = "/api/search?q=" + urllib.parse.quote(query) + "&limit=10"
        status, data = get(path)
        titles = [t["title"] for t in data.get("tracks", [])[:5]]
        artists = [t["artist"] for t in data.get("tracks", [])[:5]]
        hit = any(expect.casefold() in (t + " " + a).casefold() for t, a in zip(titles, artists))
        print(f"[search] {query!r}: HTTP {status}, {data.get('returned')} results, {data.get('took_ms')}ms")
        print(f"  {titles}")
        print("  providers:", [(p["provider"], p["state"], p["result_count"]) for p in data["providers"]])
        if data.get("warnings"):
            print("  warnings:", data["warnings"])
        if status != 200 or not data.get("returned") or not hit:
            failures += 1
            print("  !! FAIL")

    status, lyrics = get("/api/lyrics?title=" + urllib.parse.quote("Blinding Lights") +
                         "&artist=" + urllib.parse.quote("The Weeknd") +
                         "&duration_ms=200000")
    results = lyrics.get("results", [])
    print(f"[lyrics] {status}: {len(results)} candidates")
    for r in results[:3]:
        print(f"  {r['provider']} type={r['lyrics_type']} synced={r['synced']} lines={len(r['lines'])} confidence={r['confidence']}")
        print(f"    {r['attribution']}")
    if status != 200 or not results:
        failures += 1
        print("  !! FAIL")

    status, explore = get("/api/explore")
    items = explore.get("items", [])
    print(f"[explore] {status}: {len(items)} real items, source={explore.get('source')}")
    if items:
        print(f"  first: {items[0].get('title')} / {items[0].get('artists')}")
    if status != 200 or not items:
        failures += 1
        print("  !! FAIL")

    status, diag = get("/api/providers/status?probe=true")
    print(f"[diagnostics] {status}: {json.dumps(diag, ensure_ascii=False)[:400]}")
    if status != 200:
        failures += 1

    print(f"\nFAILURES: {failures}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
