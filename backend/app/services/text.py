"""Text normalization + relevance scoring shared by adapters and the unifier."""
from __future__ import annotations

import re
import unicodedata

_STOP = {
    "the", "a", "an", "and", "of", "in", "on", "at", "to", "for", "with",
    "feat", "ft", "vs", "live", "official", "music", "video", "audio",
    "cover", "remix", "version", "edit", "mix",
}
_NOISE_RE = re.compile(r"[\[\(](?:official|lyrics?|audio|music video|hd|hq|4k|live|cover|karaoke)[^\]\)]*[\]\)]", re.I)
_WORD_RE = re.compile(r"[^\w]+", re.UNICODE)


def fold(value: str) -> str:
    value = unicodedata.normalize("NFKD", value or "")
    value = "".join(c for c in value if not unicodedata.combining(c))
    return value.casefold().strip()


def tokens(value: str) -> set[str]:
    value = _NOISE_RE.sub(" ", fold(value))
    return {t for t in _WORD_RE.split(value) if len(t) > 1 and t not in _STOP}


def slug(value: str) -> str:
    return " ".join(sorted(tokens(value)))


def dedupe_key(title: str, artist: str) -> str:
    """Stable key for matching the same recording across providers."""
    return f"{fold(title)}|{fold(artist).split(',')[0]}"


def similarity(a: str, b: str) -> float:
    """Cheap token-overlap similarity in [0, 1]."""
    ta, tb = tokens(a), tokens(b)
    if not ta or not tb:
        return 0.0
    return len(ta & tb) / len(ta | tb)


def relevance(query: str, title: str, artist: str) -> float:
    """How well a candidate matches a free-text query.

    Full query ("the weeknd blinding lights") and track-only queries
    ("blinding lights", "joji") both score well.
    """
    q = tokens(query)
    if not q:
        return 0.0
    t, a = tokens(title), tokens(artist)
    hay = t | a
    overlap = len(q & hay) / len(q)

    score = overlap
    # Exact contiguous title phrase is the strongest signal.
    if fold(query) in fold(title) or fold(title) in fold(query):
        score += 0.35
    # Artist tokens appearing anywhere in the query matter for "artist song" searches.
    if a and a <= q:
        score += 0.25
    # Penalize obvious covers / karaoke unless the user asked for them.
    noise = {
        "cover", "karaoke", "instrumental", "tabata", "slowed", "reverb",
        "tribute", "parody", "performed", "style", "mashup", "remix",
    }
    if (t & noise) and not (q & noise):
        score -= 0.50
    return max(0.0, min(1.6, score))


def is_relevant(query: str, title: str, artist: str, threshold: float = 0.24) -> bool:
    return relevance(query, title, artist) >= threshold
