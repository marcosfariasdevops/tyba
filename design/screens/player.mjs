// Proposal: the video's controls in one floating bar, and one panel for audio and subtitles, with flags and the user's languages first
import fs from "node:fs";

const MATERIAL = JSON.parse(fs.readFileSync(new URL("../material-icons.json", import.meta.url)));
const DRAWABLES = new URL("../../app/ui-core/src/commonMain/composeResources/drawable/", import.meta.url);

// The app's own flag, read from its Android vector
const flagLayers = (code) => {
  const xml = fs.readFileSync(new URL(`flag_${code}.xml`, DRAWABLES), "utf8");
  const size = (n) => Number(xml.match(new RegExp(`viewport${n}="([\\d.]+)"`))[1]);
  const layers = [...xml.matchAll(/<path\b[^>]*>/g)].map(([p]) => ({
    d: p.match(/pathData="([^"]+)"/)[1],
    fill: `#${p.match(/fillColor="#FF([0-9A-F]{6})"/)[1]}`,
  }));
  return [layers, size("Width"), size("Height")];
};

const BAR = { c: "#1B1A22", o: 0.92 };
const SUBTITLE = "Você ouviu isso? Vem de baixo do píer.";

export function player(H, penpot) {
  const P = H.P;
  const vector = (p, name, layers, vw, vh, x, y, w, h) => {
    const v = penpot.createVector(layers, vw, vh);
    v.name = name;
    v.resize(w, h);
    return H.put(p, v, x, y);
  };
  const mi = (p, name, x, y, color = "onSurface", s = 24) => {
    const v = vector(p, `icon/${name}`, [{ d: MATERIAL[name], fill: H.hex(color) }], 24, 24, x, y, s, s);
    v.token = { fill: `color.${color}` };
    return v;
  };
  const button = (p, icon, x, y, { bg, fg = "onSurface", s = 48, r } = {}) => {
    if (bg) H.rect(p, `button/${icon}`, x, y, s, s, bg, r ?? s / 2);
    mi(p, icon, x + s / 2 - 12, y + s / 2 - 12, fg);
  };
  const flag = (p, code, x, y, h = 16) => {
    const b = H.box(p, `flag/${code}`, x, y, h * 1.5, h, null, 3);
    b.clipContent = true;
    vector(b, code, ...flagLayers(code), 0, 0, h * 1.5, h);
  };

  // A night at the harbor, light enough at the horizon to test the controls over a bright picture
  const scene = (p, w, h) => {
    H.rect(p, "sky", 0, 0, w, h, "#16264d");
    const s = [
      { d: "M0 0H160V90H0z", fill: "#1D3263" },
      { d: "M0 22Q60 15 160 24V90H0z", fill: "#35508A" },
      { d: "M0 36Q80 28 160 38V90H0z", fill: "#6A78AE" },
      { d: "M0 46Q70 40 160 47V90H0z", fill: "#C98F93" },
      { d: "M0 52Q90 48 160 53V90H0z", fill: "#F0B98C" },
      { d: "M96 40L104 36L112 41L124 34L138 42L150 38L160 43V58H90z", fill: "#3B4470" },
      { d: "M0 47L14 42L26 47L40 44L62 58H0z", fill: "#2C3560" },
      { d: "M0 57H160V90H0z", fill: "#22345F" },
      { d: "M44 60H118V60.800H44zM52 63H104V63.700H52zM60 67H96V67.700H60z", fill: "#E7B58F", opacity: 0.7 },
      { d: "M118 22H124L126 58H116z", fill: "#E9E4EF" },
      { d: "M117.400 31H124.700L125.200 37H117zM116.700 44H125.500L125.900 50H116.300z", fill: "#B4485A" },
      { d: "M117 18H125V22H117zM118 14L121 11L124 14V18H118z", fill: "#1A2140" },
      { d: "M119 15H123V18H119z", fill: "#FFE9A8" },
      { d: "M119 15.500L0 -2V30L119 17.500z", fill: "#FFE9A8", opacity: 0.22 },
      { d: "M106 58L112 54H132L138 58V62H106z", fill: "#141B36" },
      { d: "M0 68H58V71H0zM8 71H10.500V90H8zM28 71H30.500V90H28zM48 71H50.500V90H48z", fill: "#0E142B" },
      { d: "M34 55.500a2.600 2.600 0 1 0 5.200 0a2.600 2.600 0 1 0 -5.200 0zM33 60Q36.600 57 40.200 60L41 68H32z", fill: "#0B1024" },
    ];
    vector(p, "picture", s, 160, 90, 0, 0, w, h);
  };
  const subtitle = (v, w, y, size, text = SUBTITLE) => {
    const tw = Math.round(text.length * size * 0.5 + 24);
    const b = H.box(v, "subtitle", (w - tw) / 2, y, tw, size * 1.6, { c: "#000000", o: 0.65 }, 6);
    H.text(b, text, 0, size * 0.1, size, 500, "#FFFFFF", { w: tw, lh: size * 1.4, align: "center" });
  };

  // One piece per chapter; the one playing is taller
  const seek = (p, x, y, w, at, { chapters = [0, 0.18, 0.42, 0.71, 1], tall = 12, low = 6 } = {}) => {
    for (let i = 0; i < chapters.length - 1; i++) {
      const a = x + w * chapters[i] + (i ? 2 : 0),
        b = x + w * chapters[i + 1] - (i < chapters.length - 2 ? 2 : 0),
        now = at >= chapters[i] && at < chapters[i + 1],
        h = now ? tall : low,
        head = x + w * at;
      if (!now) {
        H.rect(p, "chapter", a, y - h / 2, b - a, h, chapters[i + 1] <= at ? "primary" : { c: "#FFFFFF", o: 0.28 }, h / 2);
        continue;
      }
      H.rect(p, "chapter played", a, y - h / 2, head - a - 5, h, "primary", [h / 2, 2, 2, h / 2]);
      H.rect(p, "chapter left", head + 5, y - h / 2, b - head - 5, h, { c: "#FFFFFF", o: 0.28 }, [2, h / 2, h / 2, 2]);
      H.rect(p, "handle", head - 2, y - 14, 4, 28, "primary", 2);
    }
  };
  // Previous, the skips and Next around a wide Play, joined as one M3 button group
  const TRANSPORT = 304;
  const transport = (p, x, y, over) => {
    const bg = over || { c: "#FFFFFF", o: 0.1 };
    const at = [
      ["skip_previous", 0, 52, [26, 8, 8, 26]],
      ["replay_10", 55, 52, 8],
      ["pause", 110, 84, 20],
      ["forward_10", 197, 52, 8],
      ["skip_next", 252, 52, [8, 26, 26, 8]],
    ];
    at.forEach(([icon, dx, w, r]) => {
      const play = icon === "pause";
      H.rect(p, `button/${icon}`, x + dx, y, w, 52, play ? "primary" : bg, r);
      mi(p, icon, x + dx + w / 2 - (play ? 14 : 12), y + (play ? 12 : 14), play ? "onPrimary" : "onSurface", play ? 28 : 24);
    });
  };
  const tracks = (p, x, y, code, on, bg) => {
    const b = H.box(p, "audio and subtitles", x, y, 84, 48, on ? "secondaryContainer" : bg || null, 24);
    mi(b, "closed_caption", 14, 12, on ? "onSecondaryContainer" : "onSurface");
    flag(b, code, 46, 16, 16);
    return b;
  };
  const speed = (p, x, y, on, bg) => {
    const b = H.box(p, "speed", x, y, 48, 48, on ? "secondaryContainer" : bg || null, 24);
    H.text(b, "1×", 0, 14, 14, 600, on ? "onSecondaryContainer" : "onSurface", { w: 48, lh: 20, align: "center" });
  };

  const bar = (v, W, Hh, { fullscreen, open, inset = 16 } = {}) => {
    const w = Math.min(W - inset * 2, 1040),
      b = H.box(v, "player bar", (W - w) / 2, Hh - 112 - inset, w, 112, BAR, 28);
    H.text(b, "12:30", 24, 14, 12, 600, "onSurface", { lh: 16 });
    H.text(b, "-11:30", w - 72, 14, 12, 600, "onSurfaceVariant", { w: 48, lh: 16, align: "right" });
    seek(b, 72, 22, w - 156, 0.52);
    button(b, "volume_up", 12, 50);
    const c = H.box(b, "chapter playing", 64, 54, 148, 40, "secondaryContainer", 20);
    H.text(c, "The mud flats", 16, 10, 14, 500, "onSecondaryContainer", { lh: 20 });
    mi(c, "keyboard_arrow_right", 118, 8, "onSecondaryContainer");
    transport(b, (w - TRANSPORT) / 2, 48);
    tracks(b, w - 240, 50, "br", open === "tracks");
    speed(b, w - 156, 50, open === "speed");
    if (open === "options") H.rect(b, "selected", w - 108, 50, 48, 48, "secondaryContainer", 24);
    button(b, "settings", w - 108, 50, { fg: open === "options" ? "onSecondaryContainer" : "onSurface" });
    button(b, fullscreen ? "fullscreen_exit" : "fullscreen", w - 60, 50);
  };
  const top = (v, W, { fullscreen, inset = 16 } = {}) => {
    const t = H.box(v, "title bar", inset, inset, 272, 56, BAR, 28);
    if (fullscreen) H.icon(t, "down", 16, 16, 24, "onSurface");
    else button(t, "arrow_back", 4, 4);
    H.text(t, "2. Low water", 56, 8, 16, 600, "onSurface", { lh: 22 });
    H.text(t, "The Tidewatch Tapes · Season 2", 56, 31, 12, 400, "onSurfaceVariant", { lh: 16 });
    const icons = fullscreen ? ["lock", "aspect_ratio", "picture_in_picture_alt", "view_sidebar"] : ["picture_in_picture_alt", "view_sidebar"];
    const w = icons.length * 48 + 8,
      r = H.box(v, "window tools", W - inset - w, inset, w, 56, BAR, 28);
    icons.forEach((n, i) => button(r, n, 4 + i * 48, 4));
  };

  // A list in M3 Expressive's segments: the ends round, a small gap between the rows
  const LANG = {
    br: "Portuguese (Brazil)",
    us: "English",
    es: "Spanish",
    fr: "French",
    de: "German",
    it: "Italian",
    jp: "Japanese",
    kr: "Korean",
  };
  const trackRow = (p, x, y, w, i, n, { code, icon, title, note, on, end }) => {
    const h = note ? 60 : 48,
      a = i === 0 ? 16 : 4,
      b = i === n - 1 ? 16 : 4,
      r = H.box(p, `track/${title || LANG[code]}`, x, y, w, h, on ? "secondaryContainer" : "surfaceContainerHigh", on ? 16 : [a, a, b, b]);
    const fg = on ? "onSecondaryContainer" : "onSurface";
    if (code) flag(r, code, 16, h / 2 - 9, 18);
    if (icon) mi(r, icon, 17, h / 2 - 12, on ? fg : "onSurfaceVariant");
    H.text(r, title || LANG[code], 56, note ? 10 : 12, 15, on ? 600 : 500, fg, { lh: 24 });
    if (note) H.text(r, note, 56, 34, 12, 400, on ? fg : "onSurfaceVariant", { lh: 16 });
    if (on) mi(r, "check", w - 40, h / 2 - 12, fg);
    if (end) mi(r, end, w - 40, h / 2 - 12, "onSurfaceVariant");
    return h + 2;
  };
  const group = (p, x, y, w, label, rows) => {
    let cy = y;
    if (label) {
      H.text(p, label, x + 16, cy, 14, 600, "primary", { lh: 20 });
      cy += 28;
    }
    rows.forEach((row, i) => {
      cy += trackRow(p, x, cy, w, i, rows.length, row);
    });
    return cy + 12;
  };
  const SUBS = [
    { code: "br", on: true },
    { code: "us" },
    { code: "us", note: "Automatic" },
  ];
  const SUBS_OTHER = [{ code: "de" }, { code: "es" }, { code: "fr" }, { code: "it" }, { code: "jp" }];
  const AUDIO = [{ code: "br" }, { code: "us", note: "Original", on: true }];
  const AUDIO_OTHER = [{ code: "es" }, { code: "jp" }, { code: "kr" }];
  const subtitles = (p, x, y, w) => {
    let cy = group(p, x, y, w, null, [{ icon: "subtitles_off", title: "Off" }]);
    cy = group(p, x, cy, w, "Your languages", SUBS);
    return group(p, x, cy, w, "Other languages", SUBS_OTHER);
  };
  const audio = (p, x, y, w) => group(p, x, group(p, x, y, w, "Your languages", AUDIO), w, "Other languages", AUDIO_OTHER);
  const tail = (p, x, y, w) => {
    const f = H.box(p, "panel actions", x, y, w, 48, null);
    H.btn(f, "Translate", 0, 4, 128, 40, "secondaryContainer", "onSecondaryContainer");
    H.btn(f, "Edit languages", 136, 4, 144, 40, "surfaceContainerHighest", "onSurface");
  };

  // Both lists at once: a wide window needs no tabs
  const tracksPanel = (v, x, y, w, h) => {
    const s = H.box(v, "audio and subtitles panel", x, y, w, h, "surfaceContainer", 28);
    s.clipContent = true;
    const half = (w - 56) / 2;
    H.text(s, "Audio", 36, 20, 18, 600, "onSurface", { lh: 28 });
    H.text(s, "Subtitles", 52 + half, 20, 18, 600, "onSurface", { lh: 28 });
    button(s, "tune", w - 116, 10);
    button(s, "close", w - 64, 10);
    audio(s, 20, 68, half);
    subtitles(s, 36 + half, 68, half);
    const f = H.box(s, "panel actions", 0, h - 72, w, 72, "surfaceContainer");
    f.clipContent = true;
    H.btn(f, "Edit languages", 20, 12, 152, 48, "surfaceContainerHighest", "onSurface");
    H.btn(f, "Translate subtitles", 36 + half, 12, 184, 48, "secondaryContainer", "onSecondaryContainer");
  };

  const tile = (p, icon, label, x, y, w, on) => {
    const t = H.box(p, `tile/${label}`, x, y, w, 72, on ? "primary" : "surfaceContainerHigh", on ? 24 : 16);
    mi(t, icon, w / 2 - 12, 12, on ? "onPrimary" : "onSurface");
    H.text(t, label, 0, 44, 12, 500, on ? "onPrimary" : "onSurface", { w, lh: 16, align: "center" });
  };
  const optionRow = (p, x, y, w, i, n, [icon, label, value]) => {
    const a = i === 0 ? 16 : 4,
      b = i === n - 1 ? 16 : 4,
      r = H.box(p, `option/${label}`, x, y, w, 52, "surfaceContainerHigh", [a, a, b, b]);
    mi(r, icon, 16, 14, "onSurfaceVariant");
    H.text(r, label, 56, 14, 15, 500, "onSurface", { lh: 24 });
    if (typeof value === "boolean") H.sw(r, w - 68, 10, value);
    else {
      H.text(r, value, w - 200, 16, 14, 500, "onSurfaceVariant", { w: 156, lh: 20, align: "right" });
      mi(r, "keyboard_arrow_right", w - 40, 14, "onSurfaceVariant");
    }
  };
  const options = (p, x, y, w) => {
    const each = (w - 24) / 4;
    [
      ["bookmark_add", "Bookmark"],
      ["photo_camera", "Screenshot"],
      ["headphones", "Audio only"],
      ["repeat", "Repeat", true],
    ].forEach(([i, l, on], k) => tile(p, i, l, x + k * (each + 8), y, each, on));
    let cy = y + 88;
    [
      ["Picture", [["high_quality", "Quality", "1080p"], ["aspect_ratio", "Video scale", "Fit"], ["comment", "Comments", "Side panel"]]],
      ["Sound", [["volume_up", "Volume boost", "100%"], ["equalizer", "Normalize volume", true], ["graphic_eq", "Skip silence", false]]],
      ["Playback", [["bedtime", "Sleep timer", "Off"], ["repeat", "A-B loop", "Off"], ["query_stats", "Stats", ""]]],
    ].forEach(([title, rows]) => {
      H.text(p, title, x + 16, cy, 14, 600, "primary", { lh: 20 });
      cy += 26;
      rows.forEach((r, i) => {
        optionRow(p, x, cy, w, i, rows.length, r);
        cy += 54;
      });
      cy += 10;
    });
  };

  const full = (name, x, y, open) => {
    const f = H.box(null, name, x, y, 1280, 720, "#000000");
    f.clipContent = true;
    scene(f, 1280, 720);
    if (open !== "tracks") subtitle(f, open ? 856 : 1280, 530, 26);
    top(f, 1280, { fullscreen: true, inset: 24 });
    bar(f, 1280, 720, { fullscreen: true, open, inset: 24 });
    return f;
  };

  // the page, as today, with the new controls over the picture
  const Q = ["3. Someone else’s voice", "4. The harbor master", "5. Under the pier", "6. The last cassette", "7. Static", "8. Tidewatch"];
  const nextRow = (p, x, y, w, t, i) => {
    const r = H.box(p, `up next/${t}`, x, y, w, 72, null);
    H.rect(r, "thumbnail", 0, 0, 128, 72, P[(i * 3 + 5) % 10], 12);
    H.badge(r, "24:00", 122, 6, true);
    H.text(r, t, 140, 8, 14, 500, "onSurface", { w: w - 176, lh: 20 });
    H.text(r, "Season 2", 140, 50, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", w - 24, 24, 24, "onSurfaceVariant");
  };
  const actions = (p, x, y) => {
    const b = H.box(p, "like", x, y, 104, 48, "surfaceContainerHigh", [24, 8, 8, 24]);
    H.icon(b, "like", 20, 12, 24, "onSurface");
    H.text(b, "340", 52, 14, 14, 600, "onSurface", { lh: 20 });
    const d = H.box(p, "dislike", x + 106, y, 52, 48, "surfaceContainerHigh", [8, 24, 24, 8]);
    H.icon(d, "like", 14, 12, 24, "onSurface").flipY = true;
    ["save", "dl", "more"].forEach((n, i) => H.ib(p, n, x + 170 + i * 56, y, "surfaceContainerHigh"));
  };
  {
    const f = H.box(null, "Player · page · expanded", 0, 0, 1280, 800, "surfaceContainerLow");
    f.clipContent = true;
    const v = H.box(f, "video", 8, 8, 896, 504, "surface", 16);
    v.clipContent = true;
    scene(v, 896, 504);
    subtitle(v, 896, 332, 20);
    top(v, 896, { inset: 12 });
    bar(v, 896, 504, { inset: 12 });
    const d = H.box(f, "details", 8, 520, 896, 280, "surface", 16);
    d.clipContent = true;
    H.text(d, "2. Low water", 24, 16, 24, 600, "onSurface", { lh: 32 });
    H.text(d, "The Tidewatch Tapes · Season 2 · Aug 28", 24, 50, 14, 500, "primary", { lh: 20 });
    actions(d, 542, 20);
    H.rect(d, "about", 24, 88, 848, 64, "surfaceContainer", 12);
    H.text(d, "The tide goes out further than it should, and the second tape turns up in the mud.", 40, 98, 14, 400, "onSurface", { w: 760, lh: 20 });
    H.text(d, "Show details", 40, 122, 14, 600, "primary", { lh: 20 });
    H.text(d, "Comments", 24, 172, 18, 600, "onSurface", { lh: 24 });
    H.rect(d, "avatar", 24, 208, 36, 36, P[4], 18);
    H.text(d, "Bo Reader", 72, 206, 12, 600, "onSurfaceVariant", { lh: 16 });
    H.text(d, "That cut to black at 09:12 is still the best thing they have done.", 72, 224, 14, 400, "onSurface", { lh: 20 });
    const s = H.box(f, "side panel", 912, 8, 360, 784, "surface", 16);
    s.clipContent = true;
    const r = H.row(s, "panel tabs", 16, 16, 328, 40, true);
    H.chip(r, "Up next", "in");
    ["Chapters", "Transcript", "Bookmarks"].forEach((l) => H.chip(r, l));
    H.text(s, "Autoplay", 16, 72, 14, 500, "onSurface", { lh: 32 });
    H.sw(s, 292, 72, true);
    Q.forEach((q, i) => nextRow(s, 16, 120 + i * 84, 328, q, i));
  }
  full("Player · fullscreen · expanded", 1360, 0);
  tracksPanel(full("Player · audio and subtitles · expanded", 2720, 0, "tracks"), 536, 24, 720, 536);
  {
    const f = full("Player · options · expanded", 4080, 0, "options");
    const s = H.box(f, "options panel", 856, 24, 400, 536, "surfaceContainer", 28);
    s.clipContent = true;
    H.text(s, "Options", 36, 20, 18, 600, "onSurface", { lh: 28 });
    button(s, "close", 336, 10);
    options(s, 20, 68, 360);
  }

  // A phone
  const phoneVideo = (f) => {
    const v = H.box(f, "video", 0, 0, 390, 220, "surface");
    v.clipContent = true;
    scene(v, 390, 220);
    H.rect(v, "shade", 0, 0, 390, 220, { c: "#000000", o: 0.32 });
    button(v, "arrow_back", 8, 8, { bg: BAR });
    tracks(v, 238, 8, "br", false, BAR);
    button(v, "settings", 334, 8, { bg: BAR });
    const o = { bg: BAR };
    button(v, "skip_previous", 47, 86, o);
    button(v, "replay_10", 103, 86, o);
    H.rect(v, "play", 159, 80, 72, 60, "primary", 20);
    mi(v, "pause", 179, 94, "onPrimary", 32);
    button(v, "forward_10", 239, 86, o);
    button(v, "skip_next", 295, 86, o);
    const t = H.box(v, "time", 12, 162, 112, 32, BAR, 16);
    H.text(t, "12:30 / 24:00", 0, 8, 12, 600, "onSurface", { w: 112, lh: 16, align: "center" });
    button(v, "fullscreen", 334, 154, { bg: BAR });
    seek(v, 12, 208, 366, 0.52, { tall: 8, low: 4 });
    return v;
  };
  const phonePage = (name, x) => {
    const f = H.sc(name, x, 900);
    phoneVideo(f);
    H.text(f, "2. Low water", 16, 236, 22, 600, "onSurface", { lh: 28 });
    H.icon(f, "down", 350, 238, 24, "onSurface");
    H.text(f, "The Tidewatch Tapes · Season 2", 16, 266, 14, 500, "primary", { lh: 20 });
    actions(f, 16, 300);
    const c = H.box(f, "comments card", 16, 364, 358, 80, "surfaceContainer", 16);
    H.text(c, "Comments", 16, 10, 14, 600, "onSurface", { lh: 20 });
    H.text(c, "That cut to black at 09:12 is still the best…", 16, 42, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.icon(c, "right", 322, 28, 24, "onSurfaceVariant");
    H.text(f, "Up next", 16, 460, 18, 600, "onSurface", { lh: 24 });
    H.text(f, "See all", 324, 462, 14, 600, "primary", { lh: 20 });
    Q.slice(0, 5).forEach((q, i) => nextRow(f, 16, 496 + i * 84, 358, q, i));
    return f;
  };
  const sheet = (f, y) => {
    H.rect(f, "scrim", 0, 220, 390, 624, { c: "#000000", o: 0.4 });
    const s = H.box(f, "bottom sheet", 0, y, 390, 844 - y, "surfaceContainer", [28, 28, 0, 0]);
    s.clipContent = true;
    H.rect(s, "drag handle", 179, 10, 32, 4, "onSurfaceVariant", 2);
    return s;
  };
  const choice = (p, y, sel) => {
    ["Subtitles", "Audio"].forEach((l, i) => {
      const on = i === sel,
        b = H.btn(p, l, 16 + i * 151, y, 149, 48, on ? "primary" : "surfaceContainerHighest", on ? "onPrimary" : "onSurface");
      H.rad(b, on ? 24 : i ? [8, 24, 24, 8] : [24, 8, 8, 24]);
    });
    button(p, "tune", 326, y, { bg: "surfaceContainerHighest" });
  };
  phonePage("Player · page · compact", 0);
  {
    const s = sheet(phonePage("Player · subtitles · compact", 470), 196);
    choice(s, 28, 0);
    subtitles(s, 16, 92, 358);
    const f = H.box(s, "panel actions", 0, 576, 390, 72, "surfaceContainer");
    tail(f, 16, 8, 358);
  }
  {
    const s = sheet(phonePage("Player · audio · compact", 940), 324);
    choice(s, 28, 1);
    audio(s, 16, 92, 358);
    H.btn(s, "Edit languages", 16, 464, 144, 40, "surfaceContainerHighest", "onSurface");
  }
  {
    const f = phonePage("Player · subtitle style · compact", 1410);
    const s = sheet(f, 372);
    button(s, "arrow_back", 4, 24);
    H.text(s, "Subtitle style", 56, 34, 18, 600, "onSurface", { lh: 28 });
    const slider = (y, label, value, at) => {
      H.text(s, label, 20, y, 14, 500, "onSurface", { lh: 20 });
      H.text(s, value, 270, y, 14, 600, "onSurface", { w: 100, lh: 20, align: "right" });
      const w = 350;
      H.rect(s, "played", 20, y + 32, w * at - 6, 16, "primary", [8, 2, 2, 8]);
      H.rect(s, "handle", 20 + w * at - 2, y + 18, 4, 44, "primary", 2);
      H.rect(s, "left", 20 + w * at + 6, y + 32, w * (1 - at) - 6, 16, "secondaryContainer", [2, 8, 8, 2]);
    };
    const pre = H.box(s, "preview", 16, 76, 358, 88, ["#35508a", "#c98f93"][0], 16);
    pre.clipContent = true;
    subtitle(pre, 358, 28, 18, "Você ouviu isso?");
    slider(184, "Size", "100%", 0.4);
    slider(264, "Background", "65%", 0.65);
    H.text(s, "Delay", 20, 360, 14, 500, "onSurface", { lh: 20 });
    button(s, "remove", 186, 346, { bg: "secondaryContainer", fg: "onSecondaryContainer" });
    H.text(s, "0.00 s", 238, 360, 14, 600, "onSurface", { w: 84, lh: 20, align: "center" });
    button(s, "add", 326, 346, { bg: "secondaryContainer", fg: "onSecondaryContainer" });
  }
  {
    const s = sheet(phonePage("Player · options · compact", 1880), 120);
    options(s, 16, 32, 358);
  }

  // The phone on its side
  const side = (name, x, y, open) => {
    const f = H.box(null, name, x, y, 844, 390, "#000000");
    f.clipContent = true;
    scene(f, 844, 390);
    if (!open) subtitle(f, 844, 224, 20);
    const t = H.box(f, "title bar", 32, 12, 272, 56, BAR, 28);
    H.icon(t, "down", 16, 16, 24, "onSurface");
    H.text(t, "2. Low water", 56, 8, 16, 600, "onSurface", { lh: 22 });
    H.text(t, "The Tidewatch Tapes · Season 2", 56, 31, 12, 400, "onSurfaceVariant", { lh: 16 });
    const r = H.box(f, "window tools", 660, 12, 152, 56, BAR, 28);
    ["lock", "aspect_ratio", "view_sidebar"].forEach((n, i) => button(r, n, 4 + i * 48, 4));
    transport(f, (844 - TRANSPORT) / 2, 140, BAR);
    const b = H.box(f, "player bar", 32, 278, 780, 100, BAR, 28);
    H.text(b, "12:30", 24, 14, 12, 600, "onSurface", { lh: 16 });
    H.text(b, "-11:30", 708, 14, 12, 600, "onSurfaceVariant", { w: 48, lh: 16, align: "right" });
    seek(b, 72, 22, 624, 0.52);
    const c = H.box(b, "chapter playing", 16, 48, 148, 40, "secondaryContainer", 20);
    H.text(c, "The mud flats", 16, 10, 14, 500, "onSecondaryContainer", { lh: 20 });
    mi(c, "keyboard_arrow_right", 118, 8, "onSecondaryContainer");
    tracks(b, 536, 44, "br", open);
    speed(b, 624, 44);
    button(b, "settings", 676, 44);
    button(b, "fullscreen_exit", 724, 44);
    return f;
  };
  side("Player · on its side · compact", 0, 1800);
  tracksPanel(side("Player · audio and subtitles on its side · compact", 924, 1800, true), 172, 12, 640, 366);

  // Telegram's own ad over a fullscreen video of a channel: the video goes on beside it, and it can be closed once its shortest time is over
  const videoAd = (f, x, y, w, left) => {
    const small = w < 300,
      up = small ? 8 : 0,
      h = small ? 148 : 152,
      a = H.box(f, "sponsored message", x, y, w, h, BAR, 20);
    const l = H.box(a, "label", 16, 14 - up / 2, 32, 20, "tertiaryContainer", 4);
    H.text(l, "Ad", 0, 2, 12, 600, "onTertiaryContainer", { w: 32, lh: 16, align: "center" });
    if (!small) H.text(a, "Shown by Telegram", 56, 16, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(a, "more", w - 84, 12 - up / 2, 24, "onSurface");
    if (left) {
      const c = H.box(a, "seconds left", w - 40, 10 - up / 2, 28, 28, { c: "#FFFFFF", o: 0.14 }, 14);
      H.text(c, String(left), 0, 6, 12, 600, "onSurface", { w: 28, lh: 16, align: "center" });
    } else mi(a, "close", w - 38, 12 - up / 2);
    H.text(a, "Paper Press", 16, 46 - up, 14, 600, "onSurface", { lh: 20 });
    H.text(a, "Small books about the sea, posted weekly.", 16, 68 - up, 14, 400, "onSurface", { w: w - 32, lh: 20 });
    H.btn(a, "View channel", 16, h - (small ? 46 : 52), 148, 40, "secondaryContainer", "onSecondaryContainer");
  };
  const bare = (name, x, y, W, Hh, sub, size) => {
    const f = H.box(null, name, x, y, W, Hh, "#000000");
    f.clipContent = true;
    scene(f, W, Hh);
    subtitle(f, W, sub, size);
    return f;
  };
  videoAd(bare("Player · Telegram ad · expanded", 0, 2400, 1280, 720, 650, 26), 24, 544, 344, 5);
  videoAd(full("Player · Telegram ad with the controls · expanded", 1360, 2400), 24, 408, 344);
  videoAd(bare("Player · Telegram ad on its side · compact", 0, 3200, 844, 390, 346, 20), 32, 192, 226, 5);
  videoAd(side("Player · Telegram ad with the controls on its side · compact", 924, 3200), 32, 73, 226);
}
