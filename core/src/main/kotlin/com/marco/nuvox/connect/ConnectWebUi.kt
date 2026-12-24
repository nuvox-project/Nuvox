package com.marco.nuvox.connect

/**
 * Interfaz web móvil embebida (HTML/CSS/JS liviano, sin dependencias externas)
 * servida directamente por [ConnectWebServer] para controlar Nuvox Desktop desde
 * cualquier celular en la red local.
 */
object ConnectWebUi {
    fun renderHtml(): String = HTML_DOCUMENT

    private val HTML_DOCUMENT = """
<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover,maximum-scale=1">
<meta name="theme-color" content="#0b0d10">
<title>Nuvox Connect</title>
<style>
:root {
  color-scheme: only dark;
  --accent: #1db954;
  --accent-soft: rgba(29, 185, 84, 0.2);
  --bg: #0b0d10;
  --surface: rgba(18, 22, 28, 0.72);
  --surface-strong: rgba(24, 29, 37, 0.88);
  --border: rgba(255, 255, 255, 0.1);
  --text: #f3f6fa;
  --muted: #9aa5b4;
  --danger: #ff6b6b;
  --party: #f59e0b;
  accent-color: var(--accent);
}
* { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
html, body {
  margin: 0; padding: 0; height: 100%;
  background: var(--bg); color: var(--text);
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
  overflow: hidden;
}
.ambient {
  position: fixed; inset: -40px; z-index: 0; pointer-events: none;
  background: radial-gradient(circle at 50% 20%, rgba(29,185,84,0.22), transparent 60%), #0b0d10;
  overflow: hidden;
}
.ambient img {
  width: 100%; height: 100%; object-fit: cover;
  filter: blur(56px) saturate(1.45) brightness(0.45);
  transform: scale(1.18);
  opacity: 0; transition: opacity 0.7s ease;
}
.ambient img.ready { opacity: 1; }
.ambient::after {
  content: ""; position: absolute; inset: 0;
  background: linear-gradient(180deg, rgba(11,13,16,0.52) 0%, rgba(11,13,16,0.78) 55%, rgba(11,13,16,0.96) 100%);
}
.app {
  position: relative; z-index: 1;
  display: flex; flex-direction: column;
  height: 100dvh; max-width: 520px; margin: 0 auto;
  padding-top: env(safe-area-inset-top);
}
header {
  display: flex; align-items: center; justify-content: space-between;
  gap: 8px; padding: 12px 16px 8px;
}
.brand { display: flex; align-items: center; gap: 8px; min-width: 0; }
.dot {
  width: 9px; height: 9px; border-radius: 50%;
  background: var(--muted); flex-shrink: 0;
  box-shadow: 0 0 0 3px rgba(255,255,255,0.06);
  transition: background 0.25s ease;
}
.dot.live { background: var(--accent); box-shadow: 0 0 10px rgba(29,185,84,0.7); }
.dot.warn { background: var(--party); }
.brand-title { font-weight: 700; font-size: 15px; letter-spacing: -0.01em; }
.brand-sub { font-size: 11px; color: var(--muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.pill {
  font-size: 11px; font-weight: 600; padding: 5px 10px; border-radius: 999px;
  background: var(--surface); border: 1px solid var(--border);
  backdrop-filter: blur(14px); -webkit-backdrop-filter: blur(14px);
  color: var(--text); white-space: nowrap; flex-shrink: 0;
}
.pill.guest { color: #fde68a; border-color: rgba(245,158,11,0.38); background: rgba(245,158,11,0.14); }
main {
  flex: 1; overflow-y: auto; padding: 8px 16px 16px;
  overscroll-behavior: contain;
}
.tab-panel { display: none; animation: fadeIn 0.18s ease; }
.tab-panel.active { display: block; }
@keyframes fadeIn { from { opacity: 0; transform: translateY(4px); } to { opacity: 1; transform: none; } }

/* Player tab */
.player-wrap { display: flex; flex-direction: column; align-items: center; gap: 14px; padding-bottom: 8px; }
.cover-box {
  width: min(68vw, 268px); aspect-ratio: 1; border-radius: 22px; overflow: hidden;
  background: rgba(255,255,255,0.06); border: 1px solid var(--border);
  box-shadow: 0 18px 46px rgba(0,0,0,0.55);
  display: flex; align-items: center; justify-content: center;
}
.cover-box img { width: 100%; height: 100%; object-fit: cover; display: block; }
.cover-placeholder { font-size: 46px; opacity: 0.45; }
.track-meta { width: 100%; text-align: center; padding: 0 6px; }
.track-title {
  font-size: 20px; font-weight: 700; line-height: 1.25; margin: 0 0 4px;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
.track-artist { font-size: 14px; color: var(--muted); margin: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }

.lyrics-card {
  width: 100%; padding: 12px 14px; border-radius: 16px;
  background: var(--surface); border: 1px solid var(--border);
  backdrop-filter: blur(18px); -webkit-backdrop-filter: blur(18px);
  text-align: center; min-height: 76px;
  display: flex; flex-direction: column; justify-content: center; gap: 4px;
}
.lyric-prev, .lyric-next {
  font-size: 12px; color: var(--muted); opacity: 0.65;
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.lyric-now {
  font-size: 15px; font-weight: 700; color: #fff; line-height: 1.3;
  text-shadow: 0 0 18px rgba(29, 185, 84, 0.35);
}

.progress-wrap { width: 100%; }
.time-row { display: flex; justify-content: space-between; font-size: 11px; color: var(--muted); margin-top: 4px; font-variant-numeric: tabular-nums; }

input[type="range"] {
  width: 100%; height: 22px; margin: 0; cursor: pointer;
  accent-color: var(--accent); background: transparent;
}
@supports not (accent-color: #1db954) {
  input[type="range"] { -webkit-appearance: none; appearance: none; }
  input[type="range"]::-webkit-slider-runnable-track {
    height: 6px; border-radius: 999px;
    background: linear-gradient(to right, var(--accent) var(--progress, 0%), rgba(255,255,255,0.2) var(--progress, 0%));
  }
  input[type="range"]::-webkit-slider-thumb {
    -webkit-appearance: none; appearance: none; width: 16px; height: 16px;
    border-radius: 50%; background: var(--accent); margin-top: -5px;
  }
}

.controls {
  display: flex; align-items: center; justify-content: center; gap: 14px; width: 100%;
}
.icon-btn {
  border: 0; background: transparent; color: var(--text);
  width: 44px; height: 44px; border-radius: 50%;
  display: inline-flex; align-items: center; justify-content: center;
  cursor: pointer; transition: transform 0.12s ease, background 0.15s ease, color 0.15s ease;
}
.icon-btn:active { transform: scale(0.92); background: rgba(255,255,255,0.1); }
.icon-btn.active { color: var(--accent); }
.icon-btn.muted { color: var(--muted); }
.play-btn {
  width: 62px; height: 62px; border-radius: 50%; border: 0;
  background: var(--accent); color: #05130a;
  display: inline-flex; align-items: center; justify-content: center;
  box-shadow: 0 8px 26px rgba(29, 185, 84, 0.42);
  cursor: pointer; transition: transform 0.12s ease;
}
.play-btn:active { transform: scale(0.94); }

.vol-row {
  width: 100%; display: flex; align-items: center; gap: 10px;
  padding: 8px 12px; border-radius: 14px;
  background: var(--surface); border: 1px solid var(--border);
}
.vol-pct { font-size: 12px; color: var(--muted); width: 34px; text-align: right; font-variant-numeric: tabular-nums; }

.guest-banner {
  width: 100%; padding: 14px; border-radius: 16px;
  background: rgba(245,158,11,0.12); border: 1px solid rgba(245,158,11,0.34);
  text-align: center; display: flex; flex-direction: column; gap: 10px;
}
.guest-banner p { margin: 0; font-size: 13px; color: #fef3c7; line-height: 1.4; }
.cta-btn {
  border: 0; border-radius: 12px; padding: 11px 16px; font-weight: 700; font-size: 14px;
  background: var(--accent); color: #05130a; cursor: pointer;
}

/* Queue & Search lists */
.section-head {
  display: flex; align-items: center; justify-content: space-between;
  margin-bottom: 10px;
}
.section-title { font-size: 14px; font-weight: 700; color: var(--text); }
.ghost-btn {
  border: 1px solid var(--border); background: var(--surface); color: var(--muted);
  border-radius: 10px; padding: 6px 10px; font-size: 12px; font-weight: 600; cursor: pointer;
}
.list { display: flex; flex-direction: column; gap: 8px; }
.row-card {
  display: flex; align-items: center; gap: 10px; padding: 9px 10px;
  border-radius: 14px; background: var(--surface); border: 1px solid var(--border);
  backdrop-filter: blur(14px); -webkit-backdrop-filter: blur(14px);
}
.row-card.current { border-color: rgba(29,185,84,0.55); background: rgba(29,185,84,0.14); }
.thumb {
  width: 46px; height: 46px; border-radius: 10px; object-fit: cover;
  background: rgba(255,255,255,0.08); flex-shrink: 0;
}
.row-info { flex: 1; min-width: 0; }
.row-title { font-size: 14px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.row-sub { font-size: 12px; color: var(--muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; margin-top: 2px; }
.row-actions { display: flex; align-items: center; gap: 4px; flex-shrink: 0; }
.chip-btn {
  border: 1px solid var(--border); background: rgba(255,255,255,0.08); color: var(--text);
  border-radius: 10px; padding: 6px 9px; font-size: 12px; font-weight: 600; cursor: pointer;
}
.chip-btn.primary { background: var(--accent); border-color: var(--accent); color: #05130a; }
.chip-btn.danger { color: var(--danger); }

.search-box {
  display: flex; gap: 8px; margin-bottom: 12px;
}
.search-input {
  flex: 1; border: 1px solid var(--border); border-radius: 14px;
  background: var(--surface-strong); color: var(--text);
  padding: 12px 14px; font-size: 14px; outline: none;
}
.search-input:focus { border-color: var(--accent); }
.link-card {
  padding: 14px; border-radius: 16px; margin-bottom: 12px;
  background: rgba(29,185,84,0.12); border: 1px solid rgba(29,185,84,0.38);
  display: flex; flex-direction: column; gap: 10px;
}
.link-card-title { font-size: 13px; font-weight: 700; color: #bbf7d0; }
.link-card-url { font-size: 12px; color: var(--muted); word-break: break-all; }
.link-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.empty { text-align: center; padding: 36px 16px; color: var(--muted); font-size: 13px; line-height: 1.5; }

/* Bottom navigation */
nav {
  display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px;
  padding: 8px 12px calc(10px + env(safe-area-inset-bottom));
  background: rgba(12, 15, 20, 0.88);
  border-top: 1px solid var(--border);
  backdrop-filter: blur(20px); -webkit-backdrop-filter: blur(20px);
}
.nav-btn {
  border: 0; background: transparent; color: var(--muted);
  display: flex; flex-direction: column; align-items: center; gap: 4px;
  padding: 7px 4px; border-radius: 12px; font-size: 11px; font-weight: 600; cursor: pointer;
}
.nav-btn.active { color: var(--accent); background: var(--accent-soft); }

.toast {
  position: fixed; left: 50%; bottom: 86px; transform: translateX(-50%) translateY(16px);
  z-index: 20; padding: 10px 16px; border-radius: 999px;
  background: rgba(20, 25, 32, 0.95); border: 1px solid var(--border);
  color: var(--text); font-size: 13px; font-weight: 600;
  opacity: 0; pointer-events: none; transition: opacity 0.2s ease, transform 0.2s ease;
  max-width: 90vw; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.toast.show { opacity: 1; transform: translateX(-50%) translateY(0); }

.overlay {
  position: fixed; inset: 0; z-index: 30;
  background: rgba(8, 10, 14, 0.92);
  backdrop-filter: blur(18px); -webkit-backdrop-filter: blur(18px);
  display: none; align-items: center; justify-content: center; padding: 24px;
}
.overlay.show { display: flex; }
.overlay-card {
  max-width: 340px; width: 100%; padding: 24px 20px; border-radius: 22px;
  background: var(--surface-strong); border: 1px solid var(--border);
  text-align: center;
}
.overlay-card h2 { margin: 0 0 8px; font-size: 18px; }
.overlay-card p { margin: 0; font-size: 13px; color: var(--muted); line-height: 1.5; }
.hidden { display: none !important; }
svg { width: 22px; height: 22px; fill: currentColor; }
.play-btn svg { width: 28px; height: 28px; }
</style>
</head>
<body>
<div class="ambient"><img id="ambient-img" alt=""></div>
<div class="app">
  <header>
    <div class="brand">
      <span id="conn-dot" class="dot"></span>
      <div style="min-width:0">
        <div class="brand-title">Nuvox Connect</div>
        <div id="host-sub" class="brand-sub">Conectando…</div>
      </div>
    </div>
    <span id="mode-pill" class="pill">Control total</span>
  </header>

  <main>
    <!-- TAB 1: REPRODUCTOR -->
    <section id="tab-player" class="tab-panel active">
      <div class="player-wrap">
        <div class="cover-box">
          <img id="cover-img" alt="" class="hidden">
          <span id="cover-empty" class="cover-placeholder">♪</span>
        </div>
        <div class="track-meta">
          <h1 id="track-title" class="track-title">Nada reproduciéndose</h1>
          <p id="track-artist" class="track-artist">Elegí una canción en Desktop o buscá abajo</p>
        </div>

        <div id="lyrics-card" class="lyrics-card hidden">
          <div id="lyric-prev" class="lyric-prev"></div>
          <div id="lyric-now" class="lyric-now"></div>
          <div id="lyric-next" class="lyric-next"></div>
        </div>

        <div class="progress-wrap">
          <input id="seek-slider" type="range" min="0" max="1000" value="0" aria-label="Progreso">
          <div class="time-row">
            <span id="time-elapsed">0:00</span>
            <span id="time-total">0:00</span>
          </div>
        </div>

        <div id="host-controls" style="width:100%;display:flex;flex-direction:column;gap:12px">
          <div class="controls">
            <button id="btn-shuffle" class="icon-btn muted" title="Aleatorio" aria-label="Aleatorio">
              <svg viewBox="0 0 24 24"><path d="M10.59 9.17 5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z"/></svg>
            </button>
            <button id="btn-prev" class="icon-btn" title="Anterior" aria-label="Anterior">
              <svg viewBox="0 0 24 24"><path d="M6 6h2v12H6zm3.5 6 8.5 6V6z"/></svg>
            </button>
            <button id="btn-play" class="play-btn" title="Reproducir o pausar" aria-label="Reproducir o pausar">
              <svg id="icon-play" viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>
              <svg id="icon-pause" class="hidden" viewBox="0 0 24 24"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>
            </button>
            <button id="btn-next" class="icon-btn" title="Siguiente" aria-label="Siguiente">
              <svg viewBox="0 0 24 24"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg>
            </button>
            <button id="btn-repeat" class="icon-btn muted" title="Repetir" aria-label="Repetir">
              <svg id="icon-repeat-all" viewBox="0 0 24 24"><path d="M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z"/></svg>
              <svg id="icon-repeat-one" class="hidden" viewBox="0 0 24 24"><path d="M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4zm-4-2V9h-1l-2 1v1h1.5v4H13z"/></svg>
            </button>
          </div>

          <div class="vol-row">
            <button id="btn-mute" class="icon-btn" style="width:34px;height:34px" aria-label="Silenciar">
              <svg id="icon-vol" viewBox="0 0 24 24"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/></svg>
              <svg id="icon-muted" class="hidden" viewBox="0 0 24 24"><path d="M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3 3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4 9.91 6.09 12 8.18V4z"/></svg>
            </button>
            <input id="vol-slider" type="range" min="0" max="100" value="80" aria-label="Volumen">
            <span id="vol-pct" class="vol-pct">80%</span>
          </div>
        </div>

        <div id="guest-banner" class="guest-banner hidden">
          <p><strong>Modo Invitado / Fiesta</strong><br>Solo podés buscar canciones o pegar links de YouTube, YT Music o Spotify para sumarlos a la cola.</p>
          <button id="btn-go-search" class="cta-btn">Buscar o pegar link</button>
        </div>
      </div>
    </section>

    <!-- TAB 2: COLA -->
    <section id="tab-queue" class="tab-panel">
      <div class="section-head">
        <span id="queue-count" class="section-title">Cola (0)</span>
        <button id="btn-clear-queue" class="ghost-btn">Limpiar siguientes</button>
      </div>
      <div id="queue-list" class="list"></div>
    </section>

    <!-- TAB 3: BUSCAR / LINK -->
    <section id="tab-search" class="tab-panel">
      <form id="search-form" class="search-box">
        <input id="search-input" class="search-input" type="search" placeholder="Buscar canción o pegar link (YT / Spotify)…" autocomplete="off">
        <button id="btn-search" class="cta-btn" type="submit">Ir</button>
      </form>
      <div id="link-card" class="link-card hidden">
        <div class="link-card-title">Enlace detectado</div>
        <div id="link-url-preview" class="link-card-url"></div>
        <div class="link-actions">
          <button id="btn-link-enqueue" class="chip-btn primary" type="button">+ Agregar a la cola</button>
          <button id="btn-link-next" class="chip-btn" type="button">Siguiente</button>
          <button id="btn-link-now" class="chip-btn" type="button">Reproducir ahora</button>
        </div>
      </div>
      <div id="search-results" class="list">
        <div class="empty">Buscá una canción por título o artista, o pegá un enlace de YouTube, YT Music, Spotify, Deezer o Apple Music.</div>
      </div>
    </section>
  </main>

  <nav role="tablist" aria-label="Secciones">
    <button class="nav-btn active" data-tab="player" role="tab" aria-selected="true">
      <svg viewBox="0 0 24 24"><path d="M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z"/></svg>
      Reproductor
    </button>
    <button class="nav-btn" data-tab="queue" role="tab" aria-selected="false">
      <svg viewBox="0 0 24 24"><path d="M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z"/></svg>
      Cola
    </button>
    <button class="nav-btn" data-tab="search" role="tab" aria-selected="false">
      <svg viewBox="0 0 24 24"><path d="M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg>
      Buscar / Link
    </button>
  </nav>
</div>

<div id="toast" class="toast" role="status" aria-live="polite"></div>

<div id="revoked-overlay" class="overlay">
  <div class="overlay-card">
    <h2>Sesión desconectada</h2>
    <p id="revoked-msg">El código QR cambió o Nuvox Connect se apagó en la PC. Escaneá el nuevo código QR para volver a conectarte.</p>
  </div>
</div>

<script>
(() => {
  const params = new URLSearchParams(location.search);
  const token = params.get('t') || '';
  if (token) {
    try { history.replaceState(null, '', '/'); } catch (_) {}
  }

  let state = null;
  let lastStateAt = 0;
  let draggingSeek = false;
  let draggingVol = false;
  let lastArtwork = '';
  let sse = null;
  let revoked = false;
  let toastTimer = null;

  const $ = id => document.getElementById(id);
  const dot = $('conn-dot');
  const hostSub = $('host-sub');
  const modePill = $('mode-pill');
  const ambientImg = $('ambient-img');
  const coverImg = $('cover-img');
  const coverEmpty = $('cover-empty');
  const seekSlider = $('seek-slider');
  const volSlider = $('vol-slider');
  const searchInput = $('search-input');
  const linkCard = $('link-card');

  const isGuest = () => state && state.mode === 'GUEST_PARTY';
  const looksLikeUrl = v => /https?:\/\/[^\s]+/i.test(v || '');

  function fmt(ms) {
    const s = Math.max(0, Math.floor((ms || 0) / 1000));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return m + ':' + (r < 10 ? '0' : '') + r;
  }

  function showToast(msg) {
    const el = $('toast');
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2600);
  }

  function showRevoked(msg) {
    revoked = true;
    if (sse) { try { sse.close(); } catch (_) {} sse = null; }
    if (msg) $('revoked-msg').textContent = msg;
    $('revoked-overlay').classList.add('show');
    dot.className = 'dot';
    hostSub.textContent = 'Desconectado';
  }

  function switchTab(name) {
    document.querySelectorAll('.tab-panel').forEach(p => p.classList.toggle('active', p.id === 'tab-' + name));
    document.querySelectorAll('.nav-btn').forEach(b => {
      const on = b.dataset.tab === name;
      b.classList.toggle('active', on);
      b.setAttribute('aria-selected', on ? 'true' : 'false');
    });
  }

  document.querySelectorAll('.nav-btn').forEach(b => b.addEventListener('click', () => switchTab(b.dataset.tab)));
  $('btn-go-search').addEventListener('click', () => { switchTab('search'); searchInput.focus(); });

  async function api(path, options = {}) {
    const headers = Object.assign({ 'X-Connect-Token': token }, options.headers || {});
    if (options.body && !headers['Content-Type']) headers['Content-Type'] = 'application/json';
    const res = await fetch(path, Object.assign({}, options, { headers }));
    let data = {};
    try { data = await res.json(); } catch (_) {}
    if (res.status === 401) {
      showRevoked(data.message);
      throw new Error('unauthorized');
    }
    if (res.status === 403) {
      showToast(data.message || 'Acción bloqueada en Modo Invitado');
      throw new Error('forbidden');
    }
    if (!res.ok) {
      showToast(data.message || 'Error al ejecutar la acción');
      throw new Error(data.error || 'error');
    }
    return data;
  }

  async function sendControl(payload) {
    try {
      await api('/api/control', { method: 'POST', body: JSON.stringify(payload) });
    } catch (_) {}
  }

  function updateSliderVar(el) {
    const min = Number(el.min || 0), max = Number(el.max || 100), val = Number(el.value || 0);
    const pct = max > min ? ((val - min) * 100) / (max - min) : 0;
    el.style.setProperty('--progress', pct + '%');
  }

  function renderState(s) {
    state = s;
    lastStateAt = performance.now();
    const guest = isGuest();

    hostSub.textContent = (s.hostName || 'Nuvox Desktop') + ' · En vivo';
    modePill.textContent = guest ? 'Modo Invitado' : 'Control total';
    modePill.classList.toggle('guest', guest);
    $('host-controls').classList.toggle('hidden', guest);
    $('guest-banner').classList.toggle('hidden', !guest);
    $('btn-clear-queue').classList.toggle('hidden', guest);
    $('btn-link-next').classList.toggle('hidden', guest);
    $('btn-link-now').classList.toggle('hidden', guest);
    seekSlider.disabled = guest || !s.current || !s.durationMs;

    const cur = s.current;
    $('track-title').textContent = cur ? cur.title : 'Nada reproduciéndose';
    $('track-artist').textContent = cur ? (cur.artist || 'Artista desconocido') : 'Elegí una canción en Desktop o buscá abajo';

    const art = cur && cur.artwork ? cur.artwork : '';
    if (art !== lastArtwork) {
      lastArtwork = art;
      if (art) {
        coverImg.src = art;
        coverImg.classList.remove('hidden');
        coverEmpty.classList.add('hidden');
        ambientImg.onload = () => ambientImg.classList.add('ready');
        ambientImg.src = art;
      } else {
        coverImg.classList.add('hidden');
        coverEmpty.classList.remove('hidden');
        ambientImg.classList.remove('ready');
      }
    }

    // Lyrics
    const lyr = s.lyrics || {};
    const hasLine = !!(lyr.currentLine || lyr.nextLine || lyr.prevLine);
    $('lyrics-card').classList.toggle('hidden', !hasLine);
    $('lyric-prev').textContent = lyr.prevLine || '';
    $('lyric-now').textContent = lyr.currentLine || (lyr.hasSyncedLyrics ? '♪' : '');
    $('lyric-next').textContent = lyr.nextLine || '';

    // Progress
    if (!draggingSeek) {
      const dur = s.durationMs || 0;
      const pos = Math.min(s.positionMs || 0, dur || s.positionMs || 0);
      seekSlider.max = Math.max(1000, dur);
      seekSlider.value = pos;
      updateSliderVar(seekSlider);
      $('time-elapsed').textContent = fmt(pos);
      $('time-total').textContent = dur > 0 ? fmt(dur) : '--:--';
    }

    // Transport icons
    $('icon-play').classList.toggle('hidden', !!s.playing);
    $('icon-pause').classList.toggle('hidden', !s.playing);
    $('btn-shuffle').classList.toggle('active', !!s.shuffle);
    $('btn-shuffle').classList.toggle('muted', !s.shuffle);
    const rep = s.repeatMode || 'OFF';
    $('btn-repeat').classList.toggle('active', rep !== 'OFF');
    $('btn-repeat').classList.toggle('muted', rep === 'OFF');
    $('icon-repeat-one').classList.toggle('hidden', rep !== 'ONE');
    $('icon-repeat-all').classList.toggle('hidden', rep === 'ONE');

    // Volume
    $('icon-vol').classList.toggle('hidden', !!s.muted);
    $('icon-muted').classList.toggle('hidden', !s.muted);
    if (!draggingVol) {
      volSlider.value = s.volume ?? 80;
      updateSliderVar(volSlider);
      $('vol-pct').textContent = (s.volume ?? 80) + '%';
    }

    renderQueue(s);
  }

  function renderQueue(s) {
    const list = $('queue-list');
    const items = s.queue || [];
    const guest = isGuest();
    $('queue-count').textContent = 'Cola (' + items.length + ')';
    list.innerHTML = '';
    if (!items.length) {
      list.innerHTML = '<div class="empty">La cola está vacía. Buscá canciones o pegá un link para empezar.</div>';
      return;
    }
    items.forEach((item, idx) => {
      const card = document.createElement('div');
      card.className = 'row-card' + (idx === s.queueIndex ? ' current' : '');

      const img = document.createElement('img');
      img.className = 'thumb';
      img.src = item.artwork || '';
      img.alt = '';
      card.appendChild(img);

      const info = document.createElement('div');
      info.className = 'row-info';
      const t = document.createElement('div');
      t.className = 'row-title';
      t.textContent = item.title;
      const sub = document.createElement('div');
      sub.className = 'row-sub';
      sub.textContent = (idx === s.queueIndex ? '▶ Sonando · ' : '') + (item.artist || '');
      info.appendChild(t);
      info.appendChild(sub);
      if (!guest) {
        info.style.cursor = 'pointer';
        info.addEventListener('click', () => sendControl({ action: 'queue_play', index: idx }));
      }
      card.appendChild(info);

      if (!guest) {
        const actions = document.createElement('div');
        actions.className = 'row-actions';
        if (idx > 0) {
          const up = document.createElement('button');
          up.className = 'chip-btn';
          up.textContent = '↑';
          up.title = 'Subir';
          up.addEventListener('click', () => sendControl({ action: 'queue_move', from: idx, to: idx - 1 }));
          actions.appendChild(up);
        }
        if (idx < items.length - 1) {
          const dn = document.createElement('button');
          dn.className = 'chip-btn';
          dn.textContent = '↓';
          dn.title = 'Bajar';
          dn.addEventListener('click', () => sendControl({ action: 'queue_move', from: idx, to: idx + 1 }));
          actions.appendChild(dn);
        }
        const rm = document.createElement('button');
        rm.className = 'chip-btn danger';
        rm.textContent = '✕';
        rm.title = 'Quitar';
        rm.addEventListener('click', () => sendControl({ action: 'queue_remove', index: idx }));
        actions.appendChild(rm);
        card.appendChild(actions);
      }
      list.appendChild(card);
    });
  }

  // Smooth local progress interpolation between SSE updates
  setInterval(() => {
    if (!state || !state.playing || draggingSeek || !state.durationMs) return;
    const elapsed = performance.now() - lastStateAt;
    const est = Math.min(state.durationMs, (state.positionMs || 0) + elapsed);
    seekSlider.value = est;
    updateSliderVar(seekSlider);
    $('time-elapsed').textContent = fmt(est);
  }, 500);

  // Control bindings
  $('btn-play').addEventListener('click', () => sendControl({ action: 'toggle' }));
  $('btn-prev').addEventListener('click', () => sendControl({ action: 'prev' }));
  $('btn-next').addEventListener('click', () => sendControl({ action: 'next' }));
  $('btn-shuffle').addEventListener('click', () => sendControl({ action: 'shuffle' }));
  $('btn-repeat').addEventListener('click', () => sendControl({ action: 'repeat' }));
  $('btn-mute').addEventListener('click', () => sendControl({ action: 'mute' }));
  $('btn-clear-queue').addEventListener('click', () => sendControl({ action: 'queue_clear', keepCurrent: true }));

  seekSlider.addEventListener('input', () => {
    draggingSeek = true;
    updateSliderVar(seekSlider);
    $('time-elapsed').textContent = fmt(Number(seekSlider.value));
  });
  seekSlider.addEventListener('change', () => {
    const pos = Number(seekSlider.value);
    draggingSeek = false;
    sendControl({ action: 'seek', positionMs: pos });
  });

  let volDebounce = null;
  volSlider.addEventListener('input', () => {
    draggingVol = true;
    const v = Number(volSlider.value);
    updateSliderVar(volSlider);
    $('vol-pct').textContent = v + '%';
    clearTimeout(volDebounce);
    volDebounce = setTimeout(() => sendControl({ action: 'volume', volume: v }), 90);
  });
  volSlider.addEventListener('change', () => {
    draggingVol = false;
    sendControl({ action: 'volume', volume: Number(volSlider.value) });
  });

  // Search & Link import
  function updateLinkCard() {
    const val = searchInput.value.trim();
    const isUrl = looksLikeUrl(val);
    linkCard.classList.toggle('hidden', !isUrl);
    if (isUrl) $('link-url-preview').textContent = val;
  }
  searchInput.addEventListener('input', updateLinkCard);

  async function importCurrentLink(mode) {
    const url = searchInput.value.trim();
    if (!url) return;
    showToast('Importando enlace…');
    try {
      const res = await api('/api/link', { method: 'POST', body: JSON.stringify({ url, mode }) });
      showToast(res.message || 'Enlace agregado');
      searchInput.value = '';
      updateLinkCard();
    } catch (_) {}
  }
  $('btn-link-enqueue').addEventListener('click', () => importCurrentLink('enqueue'));
  $('btn-link-next').addEventListener('click', () => importCurrentLink('play_next'));
  $('btn-link-now').addEventListener('click', () => importCurrentLink('play_now'));

  $('search-form').addEventListener('submit', async e => {
    e.preventDefault();
    const q = searchInput.value.trim();
    if (!q) return;
    if (looksLikeUrl(q)) {
      await importCurrentLink('enqueue');
      return;
    }
    const container = $('search-results');
    container.innerHTML = '<div class="empty">Buscando…</div>';
    try {
      const data = await api('/api/search?q=' + encodeURIComponent(q));
      const items = data.results || [];
      container.innerHTML = '';
      if (!items.length) {
        container.innerHTML = '<div class="empty">No se encontraron canciones para "' + q.replace(/</g, '&lt;') + '".</div>';
        return;
      }
      const guest = isGuest();
      items.forEach(item => {
        const card = document.createElement('div');
        card.className = 'row-card';
        const img = document.createElement('img');
        img.className = 'thumb';
        img.src = item.artwork || '';
        img.alt = '';
        card.appendChild(img);

        const info = document.createElement('div');
        info.className = 'row-info';
        const t = document.createElement('div');
        t.className = 'row-title';
        t.textContent = item.title;
        const sub = document.createElement('div');
        sub.className = 'row-sub';
        sub.textContent = item.artist + (item.durationSec ? ' · ' + fmt(item.durationSec * 1000) : '');
        info.appendChild(t);
        info.appendChild(sub);
        card.appendChild(info);

        const actions = document.createElement('div');
        actions.className = 'row-actions';
        const addBtn = document.createElement('button');
        addBtn.className = 'chip-btn primary';
        addBtn.textContent = '+ Cola';
        addBtn.addEventListener('click', () => addTrack(item, 'enqueue'));
        actions.appendChild(addBtn);

        if (!guest) {
          const nextBtn = document.createElement('button');
          nextBtn.className = 'chip-btn';
          nextBtn.textContent = 'Sig.';
          nextBtn.title = 'Reproducir a continuación';
          nextBtn.addEventListener('click', () => addTrack(item, 'play_next'));
          actions.appendChild(nextBtn);

          const playBtn = document.createElement('button');
          playBtn.className = 'chip-btn';
          playBtn.textContent = '▶';
          playBtn.title = 'Reproducir ahora';
          playBtn.addEventListener('click', () => addTrack(item, 'play_now'));
          actions.appendChild(playBtn);
        }
        card.appendChild(actions);
        container.appendChild(card);
      });
    } catch (_) {}
  });

  async function addTrack(item, mode) {
    try {
      const res = await api('/api/queue/add', {
        method: 'POST',
        body: JSON.stringify({
          id: item.id,
          title: item.title,
          artist: item.artist,
          artwork: item.artwork,
          durationSec: item.durationSec,
          mode
        })
      });
      showToast(res.message || 'Agregada');
    } catch (_) {}
  }

  // SSE realtime connection
  function connectSse() {
    if (revoked) return;
    if (!token) {
      showRevoked('Falta el token de sesión. Escaneá el código QR desde Nuvox Desktop.');
      return;
    }
    dot.className = 'dot warn';
    hostSub.textContent = 'Conectando…';
    sse = new EventSource('/api/events?t=' + encodeURIComponent(token));
    sse.addEventListener('state', ev => {
      dot.className = 'dot live';
      try { renderState(JSON.parse(ev.data)); } catch (_) {}
    });
    sse.addEventListener('revoked', () => {
      showRevoked('El código QR fue regenerado o Nuvox Connect se apagó en la PC.');
    });
    sse.onerror = () => {
      if (revoked) return;
      dot.className = 'dot warn';
      hostSub.textContent = 'Reconectando…';
      // Verify whether token was revoked vs temporary network drop
      fetch('/api/state', { headers: { 'X-Connect-Token': token } })
        .then(r => { if (r.status === 401) showRevoked(); })
        .catch(() => {});
    };
  }

  connectSse();
})();
</script>
</body>
</html>
""".trimIndent()
}
