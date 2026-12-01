/**
 * LUMINOUS public API gateway (Cloudflare Worker).
 *
 * All provider credentials are bound as Worker secrets and never reach the APK.
 * No Python runtime is required here: this Worker implements the normalized API
 * directly, while the FastAPI service in ../backend remains the local/dev engine.
 */
import YTMusic from "ytmusic-api";

export interface Env {
  APPLE_DEV_TOKEN?: string;
  APPLE_USER_TOKEN?: string;
  MUSIXMATCH_API_KEY?: string;
  GENIUS_ACCESS_TOKEN?: string;
  APPLE_STOREFRONT: string;
  LYRICS_CACHE_TTL: string;
}

type ProviderState = "ok" | "not_configured" | "degraded" | "failed";
type ProviderStatus = { provider: string; state: ProviderState; message: string; duration_ms: number; result_count: number };
type Source = { provider: string; source_id: string; url: string; capabilities: string[]; extra?: Record<string, unknown> };
type Track = {
  id: string; title: string; artist: string; artists: string[]; album: string;
  duration_ms: number; artwork_url: string; artwork_source: string; preview_url: string;
  explicit: boolean; year: number | null; genre: string; isrc: string;
  sources: Source[]; providers: string[]; relevance: number; is_exact_match: boolean; popularity: number;
};
type LyricsLine = { time_ms: number; text: string };

const CORS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,POST,OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, X-Request-Id",
};

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });
}

const memory = new Map<string, { expires: number; value: unknown }>();
function cached<T>(key: string, ttl: number, loader: () => Promise<T>): Promise<T> {
  const hit = memory.get(key);
  if (hit && hit.expires > Date.now()) return Promise.resolve(hit.value as T);
  return loader().then((value) => {
    if (memory.size > 512) memory.clear();
    memory.set(key, { expires: Date.now() + ttl * 1000, value });
    return value;
  });
}

const fold = (s: string) =>
  (s || "").normalize("NFKD").replace(/[\u0300-\u036f]/g, "").toLowerCase().trim();
const STOP = new Set(["the", "a", "an", "and", "of", "in", "on", "at", "to", "for", "with", "feat", "ft", "vs", "live", "official", "music", "video", "audio", "cover", "remix", "version", "edit", "mix"]);
const tokens = (s: string) =>
  new Set(fold(s).replace(/[\[\(](?:official|lyrics?|audio|hd|hq|live|cover|karaoke)[^\]\)]*[\]\)]/gi, " ").split(/[^\w]+/).filter((t) => t.length > 1 && !STOP.has(t)));
function relevance(query: string, title: string, artist: string): number {
  const q = tokens(query);
  if (!q.size) return 0;
  const hay = new Set([...tokens(title), ...tokens(artist)]);
  let overlap = 0;
  q.forEach((t) => { if (hay.has(t)) overlap++; });
  let score = overlap / q.size;
  if (fold(query).includes(fold(title)) || fold(title).includes(fold(query))) score += 0.35;
  const a = tokens(artist);
  if (a.size && [...a].every((t) => q.has(t))) score += 0.25;
  const noise = ["cover", "karaoke", "instrumental", "tribute", "parody", "performed", "style", "mashup", "slowed", "tabata", "remix", "sped", "reverb", "reupload"];
  const low = fold(title);
  const noisy = noise.some((n) => low.includes(n)) || /\blive\b/.test(low);
  if (noisy && ![...q].some((t) => noise.includes(t))) score -= 0.9;
  if (low === fold(query)) score += 0.6;
  return Math.max(0, Math.min(1.6, score));
}
const isRelevant = (q: string, t: string, a: string) => relevance(q, t, a) >= 0.24;
const dedupeKey = (t: string, a: string) => `${fold(t)}|${fold(a).split(",")[0]}`;
const ms = (started: number) => Date.now() - started;

let ytClient: any = null;
async function youtube() {
  if (!ytClient) ytClient = await new (YTMusic as any)().initialize();
  return ytClient;
}

/* ---------------- Apple Music ---------------- */
async function appleSearch(query: string, limit: number, env: Env): Promise<{ tracks: Track[]; status: ProviderStatus }> {
  const started = Date.now();
  if (!env.APPLE_DEV_TOKEN) {
    return { tracks: [], status: { provider: "apple_music", state: "not_configured", message: "APPLE_DEV_TOKEN secret is not configured on the Worker.", duration_ms: 0, result_count: 0 } };
  }
  try {
    const url = `https://amp-api.music.apple.com/v1/catalog/${encodeURIComponent(env.APPLE_STOREFRONT || "us")}/search?term=${encodeURIComponent(query)}&types=songs&limit=${limit}&l=en`;
    const res = await fetch(url, {
      headers: { Authorization: `Bearer ${env.APPLE_DEV_TOKEN}`, origin: "https://music.apple.com" },
      signal: AbortSignal.timeout(12000),
    });
    if (!res.ok) throw new Error(`Apple HTTP ${res.status}`);
    const body: any = await res.json();
    const rows = body?.results?.songs?.data ?? [];
    const tracks: Track[] = [];
    for (const row of rows) {
      try {
        const a = row.attributes ?? {};
        const title = a.name ?? "";
        const artist = a.artistName ?? "Unknown artist";
        if (!title || !isRelevant(query, title, artist)) continue;
        const art = (a.artwork?.url ?? "").replace("{w}", "600").replace("{h}", "600").replace("{c}", "bb").replace("{f}", "jpg");
        const id = String(row.id ?? "");
        tracks.push({
          id: `am:${id}`, title, artist, artists: [artist], album: a.albumName ?? "",
          duration_ms: a.durationInMillis ?? 0, artwork_url: art, artwork_source: "apple_music",
          preview_url: a.previews?.[0]?.url ?? "", explicit: String(a.contentRating ?? "").toLowerCase() === "explicit",
          year: Number(String(a.releaseDate ?? "").slice(0, 4)) || null, genre: (a.genreNames ?? []).join(", "), isrc: a.isrc ?? "",
          sources: [{ provider: "apple_music", source_id: id, url: a.artistUrl ?? "", capabilities: ["metadata", "artwork"] }],
          providers: ["apple_music"], relevance: Number(relevance(query, title, artist).toFixed(4)),
          is_exact_match: [...tokens(title)].length > 0 && [...tokens(title)].every((t) => tokens(query).has(t)), popularity: 0,
        });
      } catch { /* one bad row must not kill the provider */ }
    }
    tracks.sort((x, y) => y.relevance - x.relevance || Number(y.is_exact_match) - Number(x.is_exact_match));
    return { tracks: tracks.slice(0, limit), status: { provider: "apple_music", state: "ok", message: "Catalog search OK", duration_ms: ms(started), result_count: tracks.length } };
  } catch (e: any) {
    return { tracks: [], status: { provider: "apple_music", state: "failed", message: `Apple Music unavailable: ${e?.message ?? "error"}`, duration_ms: ms(started), result_count: 0 } };
  }
}

/* ---------------- YouTube Music ---------------- */
async function youtubeSearch(query: string, limit: number): Promise<{ tracks: Track[]; status: ProviderStatus }> {
  const started = Date.now();
  try {
    const client = await youtube();
    const rows: any[] = await client.search(query, "songs");
    const tracks: Track[] = [];
    for (const row of rows ?? []) {
      try {
        if (!["SONG", "VIDEO"].includes(String(row.type).toUpperCase())) continue;
        const videoId = row.videoId;
        const title = row.name ?? "";
        const artist = row.artist?.name || (row.artists ?? []).map((a: any) => a.name).filter(Boolean).join(", ") || "Unknown artist";
        if (!videoId || !title || !isRelevant(query, title, artist)) continue;
        const thumbs = row.thumbnails ?? [];
        const art = thumbs.length ? thumbs[thumbs.length - 1].url.replace(/w\d+-h\d+/, "w600-h600") : "";
        tracks.push({
          id: `yt:${videoId}`, title, artist, artists: (row.artists ?? [row.artist]).filter(Boolean).map((a: any) => a.name),
          album: "", duration_ms: (row.duration ?? 0) * 1000, artwork_url: art, artwork_source: "youtube_music",
          preview_url: "", explicit: false, year: null, genre: "", isrc: "",
          sources: [{ provider: "youtube_music", source_id: videoId, url: `https://music.youtube.com/watch?v=${videoId}`, capabilities: ["metadata", "artwork"], extra: { video_type: row.type } }],
          providers: ["youtube_music"], relevance: Number(relevance(query, title, artist).toFixed(4)),
          is_exact_match: [...tokens(title)].length > 0 && [...tokens(title)].every((t) => tokens(query).has(t)), popularity: 0,
        });
      } catch { /* skip malformed row */ }
    }
    tracks.sort((x, y) => y.relevance - x.relevance || y.duration_ms - x.duration_ms);
    return { tracks: tracks.slice(0, limit), status: { provider: "youtube_music", state: "ok", message: "ytmusic-api search OK", duration_ms: ms(started), result_count: tracks.length } };
  } catch (e: any) {
    return { tracks: [], status: { provider: "youtube_music", state: "failed", message: `YouTube Music unavailable: ${e?.message ?? "error"}`, duration_ms: ms(started), result_count: 0 } };
  }
}

function unify(query: string, a: Track[], y: Track[], limit: number): Track[] {
  const groups = new Map<string, Track[]>();
  for (const t of [...a, ...y]) {
    const key = dedupeKey(t.title, t.artist);
    groups.set(key, [...(groups.get(key) ?? []), t]);
  }
  const merged: Track[] = [];
  for (const group of groups.values()) {
    const canonical = [...group].sort((x, y2) =>
      Number(y2.is_exact_match) - Number(x.is_exact_match) || y2.relevance - x.relevance || Number(!!y2.album) - Number(!!x.album))[0];
    const copy: Track = { ...canonical, sources: [...canonical.sources], providers: [...canonical.providers] };
    const sources = new Map<string, Source>();
    for (const t of group) {
      for (const s of t.sources) sources.set(`${s.provider}:${s.source_id}`, s);
      for (const p of t.providers) if (!copy.providers.includes(p)) copy.providers.push(p);
    }
    copy.sources = [...sources.values()];
    copy.relevance = Number((Math.max(...group.map((t) => t.relevance)) + 0.2 * (copy.providers.length - 1)).toFixed(4));
    copy.is_exact_match = group.some((t) => t.is_exact_match);
    merged.push(copy);
  }
  return merged.sort((x, y) => y.relevance - x.relevance || y.popularity - x.popularity).slice(0, limit);
}

/* ---------------- Lyrics ---------------- */
function parseLrc(input: string): LyricsLine[] {
  const out: LyricsLine[] = [];
  for (const raw of input.split(/\r?\n/)) {
    const m = raw.match(/\[(\d{1,3}):(\d{2}(?:\.\d{1,3})?)\](.*)$/);
    if (!m) continue;
    const text = (m[3] ?? "").trim();
    if (!text) continue;
    out.push({ time_ms: Math.round((Number(m[1]) * 60 + Number(m[2])) * 1000), text });
  }
  return out.sort((a, b) => a.time_ms - b.time_ms);
}

function matchScore(query: { title: string; artist: string; album?: string; duration_ms?: number }, r: any): number {
  let s = 0;
  if (fold(r.trackName ?? "") === fold(query.title)) s += 0.5;
  else s += relevance(query.title, r.trackName ?? "", "") * 0.4;
  if (fold(r.artistName ?? "") === fold(query.artist)) s += 0.35;
  else s += relevance(query.artist, r.artistName ?? "", "") * 0.2;
  if (query.album && fold(r.albumName ?? "") === fold(query.album)) s += 0.1;
  const d = Number(query.duration_ms ?? 0) / 1000;
  const rd = Number(r.duration ?? 0);
  if (d > 0 && rd > 0 && Math.abs(d - rd) <= 3) s += 0.15;
  return s;
}

type LyricsResult = {
  track_title: string; artist_name: string; album_name: string; provider: string;
  lyrics_type: string; lyrics_content: string; lines: LyricsLine[]; synced: boolean;
  language: string; duration_ms: number; attribution: string; confidence: number; url: string;
};

async function lrclib(params: { title: string; artist: string; album?: string; duration_ms?: number }): Promise<LyricsResult | null> {
  const url = `https://lrclib.net/api/search?track_name=${encodeURIComponent(params.title)}&artist_name=${encodeURIComponent(params.artist)}${params.album ? `&album_name=${encodeURIComponent(params.album)}` : ""}`;
  const res = await fetch(url, { headers: { "User-Agent": "Luminous/2.0 (music metadata client)" }, signal: AbortSignal.timeout(10000) });
  if (!res.ok) throw new Error(`LRCLIB HTTP ${res.status}`);
  const rows: any[] = await res.json();
  const ranked = rows.map((r) => ({ r, score: matchScore(params, r) })).sort((a, b) => b.score - a.score);
  const best = ranked.find((x) => x.r.syncedLyrics || x.r.plainLyrics);
  if (!best || best.score < 0.5) return null;
  const synced = !!best.r.syncedLyrics;
  return {
    track_title: best.r.trackName, artist_name: best.r.artistName, album_name: best.r.albumName ?? "",
    provider: "lrclib", lyrics_type: synced ? "synced" : "plain",
    lyrics_content: synced ? best.r.syncedLyrics : best.r.plainLyrics ?? "",
    lines: synced ? parseLrc(best.r.syncedLyrics) : [], synced,
    language: "", duration_ms: (best.r.duration ?? 0) * 1000,
    attribution: "Lyrics from LRCLIB (community-maintained, CC BY-SA 4.0)",
    confidence: Number(best.score.toFixed(3)), url: `https://lrclib.net/api/get/${best.r.id}`,
  };
}

async function musixmatch(params: { title: string; artist: string; duration_ms?: number }, env: Env): Promise<LyricsResult | null> {
  if (!env.MUSIXMATCH_API_KEY) return null;
  const q = `https://api.musixmatch.com/ws/1.1/track.search?q_track=${encodeURIComponent(params.title)}&q_artist=${encodeURIComponent(params.artist)}&page_size=3&s_track_rating=desc&apikey=${encodeURIComponent(env.MUSIXMATCH_API_KEY)}`;
  const search = await fetch(q, { signal: AbortSignal.timeout(10000) });
  if (!search.ok) throw new Error(`Musixmatch HTTP ${search.status}`);
  const body: any = await search.json();
  const tracks = body?.message?.body?.track_list ?? [];
  if (!tracks.length) return null;
  const track = tracks[0].track;
  const lyr = await fetch(`https://api.musixmatch.com/ws/1.1/track.lyrics.get?track_id=${track.track_id}&apikey=${encodeURIComponent(env.MUSIXMATCH_API_KEY)}`, { signal: AbortSignal.timeout(10000) });
  if (!lyr.ok) return null;
  const lb: any = await lyr.json();
  const text = lb?.message?.body?.lyrics?.lyrics_body;
  if (!text) return null;
  return {
    track_title: track.track_name, artist_name: track.artist_name, album_name: track.album_name ?? "",
    provider: "musixmatch", lyrics_type: "plain", lyrics_content: text.split("*******")[0].trim(), lines: [], synced: false,
    language: track.lyrics_language ?? "", duration_ms: (track.track_duration ?? 0) * 1000,
    attribution: "Lyrics via Musixmatch (subject to provider licensing)",
    confidence: 0.85, url: track.track_share_url ?? "",
  };
}

async function geniusLink(params: { title: string; artist: string }, env: Env): Promise<LyricsResult | null> {
  if (!env.GENIUS_ACCESS_TOKEN) return null;
  const url = `https://api.genius.com/search?q=${encodeURIComponent(`${params.title} ${params.artist}`)}`;
  const res = await fetch(url, { headers: { Authorization: `Bearer ${env.GENIUS_ACCESS_TOKEN}` }, signal: AbortSignal.timeout(10000) });
  if (!res.ok) throw new Error(`Genius HTTP ${res.status}`);
  const body: any = await res.json();
  const hit = body?.response?.hits?.[0]?.result;
  if (!hit) return null;
  return {
    track_title: hit.title, artist_name: hit.primary_artist?.name ?? "", album_name: "", provider: "genius",
    lyrics_type: "link", lyrics_content: "", lines: [], synced: false, language: "", duration_ms: 0,
    attribution: "Genius provides a link, not full licensed lyrics", confidence: 0.6, url: hit.url,
  };
}

/* ---------------- Router ---------------- */
async function handle(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url);
  const p = url.pathname;
  const q = url.searchParams.get("q") ?? url.searchParams.get("query") ?? "";
  const limit = Math.min(50, Math.max(1, Number(url.searchParams.get("limit") ?? 20) || 20));

  if (p === "/api/health" || p === "/health") {
    return json({
      status: "ok", app: "Luminous Gateway (Cloudflare Worker)", version: "3.0.0", runtime: "cloudflare-worker",
      timestamp: new Date().toISOString(),
      providers: [
        { provider: "youtube_music", state: "ok", message: "ytmusic-api on Worker", duration_ms: 0, result_count: 0 },
        { provider: "apple_music", state: env.APPLE_DEV_TOKEN ? "ok" : "not_configured", message: env.APPLE_DEV_TOKEN ? "APPLE_DEV_TOKEN configured" : "APPLE_DEV_TOKEN secret missing", duration_ms: 0, result_count: 0 },
        { provider: "lrclib", state: "ok", message: "public API", duration_ms: 0, result_count: 0 },
        { provider: "musixmatch", state: env.MUSIXMATCH_API_KEY ? "ok" : "not_configured", message: env.MUSIXMATCH_API_KEY ? "configured" : "MUSIXMATCH_API_KEY secret missing", duration_ms: 0, result_count: 0 },
      ],
    });
  }

  if (p === "/api/search") {
    if (!q.trim()) return json({ error: "Missing query", tracks: [], providers: [], warnings: [] }, 400);
    const [apple, yt] = await Promise.all([appleSearch(q, limit, env), youtubeSearch(q, limit)]);
    const tracks = unify(q, apple.tracks, yt.tracks, limit);
    const providers = [yt.status, apple.status];
    const warnings = providers.filter((s) => s.state !== "ok").map((s) => `${s.provider}: ${s.message}`);
    return json({ query: q, tracks, providers, warnings, returned: tracks.length, took_ms: Math.max(yt.status.duration_ms, apple.status.duration_ms) });
  }

  if (p === "/api/explore") {
    try {
      const client = await youtube();
      const sections: any[] = await client.getHomeSections();
      const seen = new Set<string>();
      const items: any[] = [];
      for (const section of sections ?? []) {
        for (const c of section?.contents ?? []) {
          const id = c.videoId || c.playlistId || c.albumId || c.artistId;
          const name = c.name || c.title;
          if (!id || !name || seen.has(id)) continue;
          seen.add(id);
          const thumbs = c.thumbnails ?? [];
          items.push({
            title: name,
            artists: c.artist?.name || (c.artists ?? []).map((a: any) => a.name).filter(Boolean).join(", ") || "",
            video_id: id,
            artwork: thumbs.length ? thumbs[thumbs.length - 1].url : "",
          });
        }
      }
      return json({ source: "youtube_music", items: items.slice(0, 30) });
    } catch (e: any) {
      return json({ source: "youtube_music", items: [], error: `YouTube Music discovery unavailable: ${e?.message ?? "error"}` });
    }
  }

  if (p === "/api/providers/status" || p === "/api/diagnostics") {
    const probe = url.searchParams.get("probe") === "true";
    const result: Record<string, unknown> = {
      runtime: "cloudflare-worker", timestamp: new Date().toISOString(),
      apple_configured: !!env.APPLE_DEV_TOKEN, musixmatch_configured: !!env.MUSIXMATCH_API_KEY,
      genius_configured: !!env.GENIUS_ACCESS_TOKEN, youtube_enabled: true, cache_entries: memory.size,
    };
    if (probe) {
      const s = await youtubeSearch("diagnostic connectivity", 1);
      result.youtube_probe = s.status;
    }
    return json(result);
  }

  if (p === "/api/lyrics") {
    const title = url.searchParams.get("title") ?? "";
    const artist = url.searchParams.get("artist") ?? "";
    if (!title.trim() || !artist.trim()) return json({ error: "title and artist are required", results: [] }, 400);
    const album = url.searchParams.get("album") ?? undefined;
    const duration_ms = Number(url.searchParams.get("duration_ms") ?? 0) || 0;
    const key = `lyrics:${fold(title)}:${fold(artist)}:${fold(album ?? "")}:${duration_ms}`;
    const ttl = Number(env.LYRICS_CACHE_TTL ?? 3600) || 3600;
    const results = await cached(key, ttl, async () => {
      const out: LyricsResult[] = [];
      const calls = await Promise.allSettled([lrclib({ title, artist, album, duration_ms }), musixmatch({ title, artist, duration_ms }, env), geniusLink({ title, artist }, env)]);
      for (const c of calls) if (c.status === "fulfilled" && c.value) out.push(c.value);
      return out.sort((a, b) => {
        const weight = (l: LyricsResult) => (l.synced ? 0.4 : 0) + (l.lyrics_type === "link" ? -0.3 : 0) + l.confidence;
        return weight(b) - weight(a);
      });
    });
    return json({ track_title: title, artist_name: artist, album_name: album ?? "", results, count: results.length });
  }

  if (p.startsWith("/api/artist/") || p.startsWith("/api/album/")) {
    const isArtist = p.startsWith("/api/artist/");
    const raw = decodeURIComponent(p.split("/").pop() ?? "");
    const [source, id] = raw.includes(":") ? raw.split(":") : ["am", raw];
    if (!env.APPLE_DEV_TOKEN) return json({ error: "Apple Music is not configured (APPLE_DEV_TOKEN missing).", item: null }, 200);
    const type = isArtist ? "artists" : "albums";
    const url2 = `https://amp-api.music.apple.com/v1/catalog/${encodeURIComponent(env.APPLE_STOREFRONT || "us")}/${type}/${encodeURIComponent(id)}`;
    try {
      const res = await fetch(url2, { headers: { Authorization: `Bearer ${env.APPLE_DEV_TOKEN}`, origin: "https://music.apple.com" }, signal: AbortSignal.timeout(10000) });
      if (!res.ok) return json({ error: `Apple catalog HTTP ${res.status}`, item: null }, 200);
      const body: any = await res.json();
      const row = body?.data?.[0];
      return json({ source, item: row ? { id: row.id, ...row.attributes } : null });
    } catch (e: any) {
      return json({ error: `Apple catalog unavailable: ${e?.message ?? "error"}`, item: null }, 200);
    }
  }

  if (p === "/" || p === "") {
    return json({ app: "Luminous Gateway", version: "3.0.0", endpoints: ["/api/health", "/api/search?q=", "/api/lyrics?title=&artist=", "/api/providers/status", "/api/artist/:id", "/api/album/:id"] });
  }
  return json({ error: "Not found", path: p }, 404);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
    try {
      return await handle(request, env);
    } catch (e: any) {
      return json({ error: "Internal gateway error", detail: String(e?.message ?? e).slice(0, 200) }, 500);
    }
  },
};
