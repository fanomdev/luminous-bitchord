"""Real end-to-end backend checks. No mocks: hits the live server + live providers."""
from __future__ import annotations

import json
import sys
import urllib.parse
import urllib.request

BASE = "http://127.0.0.1:8000"


def get(path: str):
    with urllib.request.urlopen(BASE + path, timeout=45) as r:
        return r.status, json.load(r)


def main() -> int:
    failures = 0

    status, health = get("/api/health")
    print(f"[health] {status} status={health.get('status')} version={health.get('version')}")
    print("  providers:", [(p["provider"], p["state"]) for p in health["providers"]])
    if status != 200 or health.get("status") != "ok":
        failures += 1

    queries = [
        ("blinding lights", "Blinding Lights"),
        ("joji", "Joji"),
        ("doja cat", "Doja"),
        ("Billie Eilish Birds of a Feather", "BIRDS OF A FEATHER"),
        ("Taylor Swift Cruel Summer", "Cruel Summer"),
        ("Kendrick Lamar HUMBLE", "HUMBLE"),
    ]
    for q, expect in queries:
        path = "/api/search?q=" + urllib.parse.quote(q) + "&limit=10"
        status, data = get(path)
        tracks = data.get("tracks", [])
        titles = [t["title"] for t in tracks[:5]]
        artists = [t["artist"] for t in tracks[:5]]
        hit = any(
            expect.casefold() in t.casefold()
            for t in [*titles, *artists]
        )
        print(f"[search] {q!r}: HTTP {status}, {data.get('returned')} results, took={data.get('took_ms')}ms")
        print(f"  titles: {titles}")
        print(f"  artists: {artists}")
        print("  providers:", [(p["provider"], p["state"], p["result_count"]) for p in data["providers"]])
        if data.get("warnings"):
            print("  warnings:", data["warnings"])
        if status != 200 or not tracks or not hit:
            failures += 1
            print("  !! FAIL: expected real match for", expect)
        # Source attribution + preserved identifiers must be present.
        for t in tracks[:3]:
            if not t.get("sources") or not t.get("providers") or not t["sources"][0].get("source_id"):
                failures += 1
                print("  !! FAIL: missing source attribution on", t.get("title"))

    status, diag = get("/api/diagnostics?probe=true")
    print(f"[diagnostics] {status}: {json.dumps(diag, ensure_ascii=False)[:400]}")
    if status != 200:
        failures += 1

    print(f"\nFAILURES: {failures}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
