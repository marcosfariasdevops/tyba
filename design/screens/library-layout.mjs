// Approved: a View button in the Library, with grid or list and the number of columns, and larger covers by default
import { mediaIcons } from "./access.mjs";
import { sectionList } from "./sections.mjs";

// The View panel, and a saved work as a card, as a row and in a grid of either, for every page of saved works
export function workLayout(H) {
  Object.assign(H.I, mediaIcons, { link: "M9 15l6-6M10 6l2-2a4 4 0 0 1 6 6l-2 2M14 18l-2 2a4 4 0 0 1-6-6l2-2" });
  const C = [
    ["#9b27e0", "#d513b9"],
    ["#152a33", "#264653"],
    ["#f8473f", "#e52f62"],
    ["#1aae87", "#2ed982"],
    ["#f2a14a", "#f4c04a"],
    ["#5e68d3", "#9a68bc"],
    ["#29292b", "#3b3b3e"],
    ["#3e63d6", "#a763b0"],
    ["#d5424a", "#ea6748"],
    ["#16323f", "#2f6373"],
    ["#7b4bd6", "#d63f9b"],
    ["#2f7d5b", "#a9c94a"],
    ["#8e4750", "#7d3659"],
    ["#355c9a", "#59b3c7"],
  ];
  // title, media, state, line of the card, fraction, score
  const WORKS = [
    ["Harbor Lights", "Series", "now", "3 of 12", 0.25, "8"],
    ["Lantern Street", "Comic", "now", "11 read"],
    ["A Field Guide to Fixtures", "Book", "now", "30%", 0.3],
    ["Paper Moon Station: the long way", "Series", "done", "24 episodes", , "10"],
    ["Night Shift", "Comic", "planned", "Planned"],
    ["The Keeper of Tests", "Series", "paused", "On hold · 2 of 9"],
    ["Static on Channel Nine", "Series", "dropped", "Dropped · 1 of 10", , "4"],
    ["Tidewatch", "Series", "now", "5 of 13", 0.38, "7"],
    ["The Harbor Almanac", "Book", "now", "42%", 0.42],
    ["Neon Harbor", "Series", "done", "12 episodes", , "9"],
    ["The Bakery", "Comic", "planned", "Planned"],
    ["Trail Report", "Series", "now", "2 of 6", 0.33],
    ["Lighthouse Ledger", "Comic", "now", "10 of 40", 0.25, "8"],
    ["Signals from the Pier", "Series", "done", "8 episodes", , "7"],
  ];
  const STATE = {
    now: ["play", "In progress", "primary", "primary", "onPrimary"],
    done: ["check", "Completed", "primary", "primary", "onPrimary"],
    planned: ["save", "Planned", "onSurfaceVariant", "secondaryContainer", "onSecondaryContainer"],
    paused: ["pause", "On hold", "onSurfaceVariant", "surfaceContainerHighest", "onSurfaceVariant"],
    dropped: ["stop", "Dropped", "error", "errorContainer", "onErrorContainer"],
  };
  const card = (p, d, art, x, y, w) => {
    const [title, , state, line, frac, score] = d,
      h = w * 1.5,
      b = H.box(p, "work card/" + title, x, y, w, h + 76, null);
    H.rect(b, "cover", 0, 0, w, h, art, 12);
    if (score) H.badge(b, "★" + score, w - 6, 6, true);
    if (frac) {
      H.rect(b, "track", 6, h - 10, w - 12, 4, { c: "#000000", o: 0.55 }, 2);
      H.rect(b, "progress", 6, h - 10, (w - 12) * frac, 4, "primary", 2);
    } else {
      const [icon, , , bg, fg] = STATE[state];
      H.rect(b, "state bg", 6, 6, 24, 24, bg, 12);
      H.icon(b, icon, 10, 10, 16, fg);
    }
    H.text(b, title, 0, h + 8, 14, 500, "onSurface", { w: w - 24, lh: 20 });
    H.icon(b, "more", w - 20, h + 8, 20, "onSurfaceVariant");
    H.text(b, line, 0, h + (title.length * 6.2 > w - 24 ? 50 : 30), 12, 400, "onSurfaceVariant", { lh: 16, w });
  };
  const row = (p, d, art, x, y, w) => {
    const [title, media, state, line, frac, score] = d,
      [icon, word, tint] = STATE[state],
      b = H.box(p, "work row/" + title, x, y, w, 100, "surfaceContainer", 16),
      room = w - 80 - 44 - (score ? 48 : 8);
    H.rect(b, "cover", 8, 8, 56, 84, art, 10);
    H.text(b, title.length * 8 > room ? title.slice(0, Math.floor(room / 8)).trimEnd() + "…" : title, 80, 12, 16, 500, "onSurface", { lh: 24 });
    H.icon(b, icon, 80, 42, 16, tint);
    H.text(b, [media, ...(line.startsWith(word) ? [line] : [word, line])].join(" · "), 102, 41, 13, 400, "onSurfaceVariant", { lh: 18 });
    if (frac) H.prog(b, 80, 76, w - 80 - 52, frac);
    if (score) H.text(b, "★" + score, w - 92, 14, 14, 600, "onSurface", { w: 44, lh: 20, align: "right" });
    H.icon(b, "more", w - 36, 38, 24, "onSurfaceVariant");
  };
  // [works] with [cols] columns over a width of w, until the pane's end; [arts] are their covers
  const grid = (p, x, y, w, cols, gap, end, works = WORKS, arts = C) => {
    const cw = (w - gap * (cols - 1)) / cols;
    for (let i = 0; y < end; i += cols, y += cw * 1.5 + 86)
      for (let k = 0; k < cols; k++) card(p, works[(i + k) % works.length], arts[(i + k) % arts.length], x + k * (cw + gap), y, cw);
  };
  const list = (p, x, y, w, cols, gap, end, works = WORKS, arts = C) => {
    const cw = (w - gap * (cols - 1)) / cols;
    for (let i = 0; y < end; i += cols, y += 108)
      for (let k = 0; k < cols; k++) row(p, works[(i + k) % works.length], arts[(i + k) % arts.length], x + k * (cw + gap), y, cw);
  };
  // What the View button opens: [cols] columns picked of [min] to [max]
  const viewPanel = (p, x, y, w, mode, cols, min, max) => {
    H.text(p, "View", x, y, 16, 600, "onSurface", { lh: 24 });
    const half = (w - 2) / 2;
    [
      ["grid", "Grid", [20, 8, 8, 20]],
      ["list", "List", [8, 20, 20, 8]],
    ].forEach(([icon, label, r], i) => {
      const on = icon === mode,
        b = H.btn(p, label, x + i * (half + 2), y + 36, half, 40, on ? "primary" : "surfaceContainerHighest", on ? "onPrimary" : "onSurfaceVariant", icon);
      H.rad(b, on ? 20 : r);
    });
    H.text(p, "Columns", x, y + 98, 14, 600, "onSurface", { lh: 20 });
    H.text(p, cols + " columns", x + w - 100, y + 98, 14, 400, "onSurfaceVariant", { w: 100, lh: 20, align: "right" });
    const at = x + 4 + ((w - 8) * (cols - min)) / (max - min),
      sy = y + 138;
    if (at - x > 8) H.rect(p, "slider/active", x, sy - 8, at - x - 6, 16, "primary", 8);
    H.rect(p, "slider/inactive", at + 6, sy - 8, x + w - at - 6, 16, "secondaryContainer", 8);
    for (let n = min; n <= max; n++)
      if (n !== cols) H.rect(p, "slider/stop", x + 6 + ((w - 16) * (n - min)) / (max - min), sy - 2, 4, 4, n < cols ? "onPrimary" : "onSecondaryContainer", 2);
    H.rect(p, "slider/thumb", at - 2, sy - 22, 4, 44, "primary", 2);
    H.text(p, "Auto", x, y + 174, 16, 400, "onSurface", { lh: 24 });
    H.text(p, "Fits the window", x, y + 198, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.sw(p, x + w - 52, y + 178, true);
  };
  return { WORKS, C, card, row, grid, list, viewPanel };
}

export function libraryLayout(H) {
  const { C, grid, list, viewPanel } = workLayout(H);
  const { TINTS, group } = sectionList(H);
  const LIB = [
    ["Media", [["lib", "All", "16"], ["video", "Videos", "15"], ["series", "Series", "9"], ["comic", "Comics", "4"], ["note", "Music", "1"], ["mic", "Podcasts"], ["book", "Books", "3"], ["phones", "Audiobooks", "1"]]],
    ["Lists", [["link", "Suggestions"], ["heart", "My lists", "6"], ["clock", "History"], ["queue", "Queue"]]],
  ];
  const chips = (p, x, y, w) => {
    const r = H.row(p, "status chips", x, y, w, 32, true);
    [["All  16", "lib"], ["In progress  7", "play"], ["Planned  3", "save"], ["Completed  4", "check"], ["On hold  1", "pause"]].forEach(([t, icon], i) => H.chip(r, t, i ? undefined : "in", undefined, icon));
  };
  const cont = (p, x, y, n) =>
    [
      ["Short #2", "13 min left", 1, 80, "play", 0.15],
      ["Harbor Lights", "S1 E4 · 13 min left", 0, 53, "play", 0.5],
      ["Lantern Street", "After Vol. 1 Ch. 11", 5, 53, "book"],
      ["Tidewatch", "S1 E6 · 20 min left", 7, 53, "play", 0.3],
    ]
      .slice(0, n)
      .forEach(([title, line, art, cw, icon, v], i) => {
        const c = H.box(p, "continue/" + title, x + i * 290, y, 274, 96, "surfaceContainer", 16),
          tx = cw + 24,
          up = v ? 0 : 9;
        H.rect(c, "cover", 8, 8, cw, 80, C[art], 10);
        H.text(c, title, tx, 20 + up, 14, 500, "onSurface", { lh: 20 });
        H.text(c, line, tx, 42 + up, 12, 400, "onSurfaceVariant", { lh: 16 });
        if (v) H.prog(c, tx, 72, 274 - tx - 72, v);
        H.ib(c, icon, 218, 28, "secondaryContainer", "onSecondaryContainer", 40);
      });
  // The bar, Continue and the works of a pane [w] wide, from its margin [x]
  const body = (m, x, w, end, mode, cols, title = x) => {
    H.text(m, "All works", title, 28, 22, 600, "onSurface", { lh: 32 });
    const tools = ["search", "sort", "tune", mode, "more"];
    chips(m, title + 114, 28, x + w - 228 - title - 114);
    H.tools(m, x + w, 32, tools);
    H.text(m, "Continue", x, 84, 14, 500, "primary", { lh: 20 });
    cont(m, x, 112, 4);
    H.text(m, "16 works", x, 228, 14, 500, "primary", { lh: 20 });
    (mode === "list" ? list : grid)(m, x, 256, w, cols, 16, end);
  };
  const window = (name, x, y, w, h) => {
    const f = H.box(null, name, x, y, w, h, "surfaceContainerLow");
    H.nav(f, false, 1).y += (h - 800) / 2;
    return f;
  };
  const desktop = (name, x, mode, cols, open) => {
    const f = window(name, x, 0, 1440, 900),
      l = H.box(f, "sections pane", 96, 8, 320, 884, null),
      m = H.box(f, "detail pane", 424, 8, 1008, 884, "surface", 16);
    H.text(l, "Library", 24, 28, 22, 600, "onSurface", { lh: 32 });
    H.tools(l, 296, 32, ["more"]);
    let at = 72;
    LIB.forEach(([t, rows], k) => {
      H.text(l, t, 24, at + 4, 14, 500, "onSurfaceVariant", { lh: 20 });
      at = group(l, 8, at + 32, 296, 56, rows.map(([i, n, c]) => [i, n, null, c]), TINTS[k], "All");
    });
    body(m, 24, 960, 884, mode, cols);
    if (open) viewPanel(H.box(f, "view menu", 1056, 80, 360, 252, "surfaceContainerHigh", 28), 20, 18, 320, mode, cols, 2, 8);
  };
  desktop("Library layout · grid · expanded", 0, "grid", 5);
  desktop("Library layout · View open · expanded", 1520, "grid", 5, true);
  desktop("Library layout · list · expanded", 3040, "list", 2);
  {
    const f = window("Library layout · grid · medium", 4560, 0, 800, 1100),
      m = H.box(f, "detail pane", 96, 8, 696, 1084, "surface", 16);
    H.icon(m, "back", 16, 32, 24, "onSurface");
    body(m, 24, 648, 1084, "grid", 3, 56);
  }
  const phone = (name, x, mode, cols, open) => {
    const f = H.box(null, name, x, 1200, 411, 891, "surface");
    H.rect(f, "bar", 0, 0, 411, 76, "surfaceContainer");
    H.icon(f, "back", 16, 32, 24, "onSurface");
    H.text(f, "All works", 56, 28, 22, 600, "onSurface", { lh: 32 });
    H.tools(f, 395, 32, ["search", "sort", "more"]);
    chips(f, 16, 84, 295);
    H.tools(f, 395, 88, ["tune", mode]);
    H.text(f, "Continue", 16, 132, 14, 500, "primary", { lh: 20 });
    cont(f, 16, 160, 2);
    H.text(f, "16 works", 16, 276, 14, 500, "primary", { lh: 20 });
    (mode === "list" ? list : grid)(f, 16, 304, 379, cols, 12, 827);
    const n = H.nav(f, true, 1);
    n.resize(411, 80);
    n.children.forEach((c) => (c.x += 10.5));
    n.y = f.y + 811;
    if (open) {
      H.rect(f, "scrim", 0, 0, 411, 891, { c: "#000000", o: 0.45 });
      const s = H.box(f, "view sheet", 0, 575, 411, 316, "surfaceContainerHigh", [28, 28, 0, 0]);
      H.rect(s, "drag handle", 189, 12, 32, 4, "onSurfaceVariant", 2);
      viewPanel(s, 24, 36, 363, mode, cols, 2, 3);
    }
  };
  phone("Library layout · grid · compact", 0, "grid", 2);
  phone("Library layout · View open · compact", 480, "grid", 2, true);
  phone("Library layout · list · compact", 960, "list", 1);
}
