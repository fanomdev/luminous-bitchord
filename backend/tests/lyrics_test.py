"""Live backend check for the lyrics engine. No mocks: hits 127.0.0.1:8000."""
from __future__ import annotations

import json
import sys
import urllib.error
import urllib.parse
import urllib.request

BASE = "http://127.0.0.1:8000"


def get(path: str) -> tuple[int, dict]:
    try:
        with urllib.request.urlopen(BASE + path, timeout=60) as r:
            return r.status, json.load(r)
    except urllib.error.HTTPError as exc:
        return exc.code, json.loads(exc.read().decode("utf-8", "replace"))


def check(name: str, ok: bool, detail: str = "") -> int:
    print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f": {detail}" if detail else ""))
    return 0 if ok else 1


def main() -> int:
    failures = 0

    query = urllib.parse.urlencode({"title": "Blinding Lights", "artist": "The Weeknd"})
    status, data = get("/api/lyrics?" + query)
    print(f"[lyrics] HTTP {status}: {json.dumps(data, ensure_ascii=False)[:500]}")
    failures += check("lyrics endpoint HTTP 200", status == 200)
    results = data.get("results", [])
    providers = data.get("providers", [])
    failures += check("lyrics returns results", isinstance(results, list) and len(results) > 0,
                      f"count={len(results)}")
    failures += check("lyrics returns provider statuses", len(providers) >= 1,
                      f"providers={[(p.get('provider'), p.get('state')) for p in providers]}")
    real = [r for r in results if r.get("lyrics_content") and r.get("attribution")]
    failures += check("lyrics content is real + attributed", len(real) > 0,
                      f"real={len(real)}")
    for r in results:
        failures += check("lyrics_type honest", r.get("lyrics_type") in ("synced", "plain", "link"),
                          f"provider={r.get('provider')} type={r.get('lyrics_type')}")
        if r.get("lyrics_type") == "synced":
            failures += check("synced lines parsed", bool(r.get("lines")),
                              f"lines={len(r.get('lines', []))}")
        if r.get("lyrics_type") == "link":
            failures += check("link result does not claim full lyrics",
                              "link" in r.get("attribution", "").lower())
    body = json.dumps(data).lower()
    failures += check("no secret material in response", "apikey" not in body and "authorization" not in body)

    status, status_data = get("/api/providers/status")
    print(f"[providers/status] HTTP {status}: {json.dumps(status_data, ensure_ascii=False)[:500]}")
    failures += check("providers/status HTTP 200", status == 200)
    states = {p.get("provider"): p.get("state") for p in status_data.get("providers", [])}
    required = {"youtube_music", "apple_music", "lrclib", "musixmatch", "genius"}
    failures += check("all providers reported", required <= set(states), f"states={states}")
    for name in ("apple_music", "musixmatch", "genius"):
        failures += check(f"{name} reported not_configured without credentials",
                          states.get(name) == "not_configured", f"state={states.get(name)}")
    failures += check("provider status leaks no secrets",
                      "apikey" not in json.dumps(status_data).lower())

    print(f"\nFAILURES: {failures}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
