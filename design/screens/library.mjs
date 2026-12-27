// Library sections, History, Downloads and a playlist
export function library(H, penpot) {
  const P = H.P;
  const SEC = [
    [
      "Collection",
      [
        ["lib", "All works", "16"],
        ["play", "In progress", "7"],
        ["save", "Planned", "3"],
        ["check", "Completed", "4"],
        ["pause", "On hold", "1"],
        ["stop", "Dropped", "1"],
        ["ref", "Again", "1"],
      ],
    ],
    [
      "Tags",
      [
        ["tag", "Best adaptations", "1"],
        ["tag", "Cozy", "2"],
      ],
    ],
    [
      "Library",
      [
        ["clock", "History"],
        ["queue", "Queue"],
        ["flag", "Bookmarks"],
        ["list", "Playlists"],
        ["dl", "Downloads"],
      ],
    ],
  ];
  const nav = (p, w, on, rh) => {
    let y = 60;
    SEC.forEach(([t, a]) => {
      H.text(p, t, 24, y, 14, 600, "primary", { lh: 20 });
      y += 24;
      a.forEach((d) => {
        const s = d[1] === on;
        const r = H.box(p, "section/" + d[1], 8, y, w - 16, rh - 2, s ? "secondaryContainer" : null, (rh - 2) / 2);
        H.icon(r, d[0], 16, (rh - 26) / 2, 24, s ? "onSecondaryContainer" : "onSurfaceVariant");
        H.text(r, d[1], 52, (rh - 22) / 2, 14, s ? 600 : 500, s ? "onSecondaryContainer" : "onSurface", { lh: 20 });
        if (d[2]) H.text(r, d[2], w - 72, (rh - 22) / 2, 14, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
        y += rh;
      });
      y += 8;
    });
  };
  H.ld = (name, x, y, on) => {
    const [f, m] = H.sx(name, x, y, 1, 264);
    m.name = "sections pane";
    H.text(m, "Library", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.icon(m, "more", 224, 20, 24, "onSurface");
    nav(m, 264, on, 43);
    const d = H.box(f, "detail pane", 368, 8, 904, 784, "surface", 16);
    d.clipContent = true;
    return [f, d];
  };
  const lc = (name, x, y, label) => {
    const f = H.sc(name, x, y);
    H.icon(f, "back", 16, 24, 24, "onSurface");
    H.srch(f, 56, 8, 278, label);
    H.icon(f, "more", 350, 24, 24, "onSurface");
    return f;
  };
  const C = [
    ["Slow stories", "Episode 41", 1, 0.3, 1],
    ["Harbor Lights", "S1 E4", 0.6667, 0.6, 5],
    ["Lantern Street", "Chapter 12", 0.6667, 0.2, 2],
  ];
  const cont = (p, x, y, w, d) => {
    const c = H.box(p, "continue/" + d[0], x, y, w, 96, "surfaceContainer", 16);
    const cw = d[2] < 1 ? 56 : 80;
    H.rect(c, "cover", 8, 8, cw, 80, P[d[4]], 10);
    const tx = cw + 24;
    H.text(c, d[0], tx, 16, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], tx, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.prog(c, tx, 70, w - tx - 76, d[3]);
    H.ib(c, d[4] === 2 ? "book" : "play", w - 60, 24, "secondaryContainer", "onSecondaryContainer");
  };
  const WK = [
    ["Harbor Lights", "3 of 12", 0.25, 5],
    ["Lantern St.", "11 read", , 2],
    ["Field Guide", "Finished", 1, 4],
    ["Paper Moon", "24 of 24", 1, 8],
    ["Night Shift", "Planned", , 1],
    ["The Keeper", "2 of 9", 0.22, 9],
    ["Static Nine", "1 of 10", 0.1, 3],
    ["Tidewatch", "5 of 13", 0.38, 6],
    ["Lighthouse", "10 of 40", 0.25, 0],
    ["Almanac", "42%", 0.42, 7],
    ["Fixture", "Planned", , 2],
    ["The Bakery", "Finished", 1, 4],
  ];
  const grid = (p, x, y, cols, gap, W, n) => {
    const w = (W - gap * (cols - 1)) / cols;
    for (let i = 0; i < n; i++) {
      const d = WK[i];
      H.card(p, x + (i % cols) * (w + gap), y + Math.floor(i / cols) * (w * 1.5 + 64), w, 0.6667, P[d[3]], d[0], d[1], { p: d[2] });
    }
  };
  const K = ["All", "Series", "Comics", "Books", "Audiobooks"];
  {
    const [f, m] = H.ld("Library · expanded", 0, 0, "All works");
    H.srch(m, 24, 8, 520, "Search all works");
    H.tools(m, 896, 24, ["sort", "more"]);
    H.quick(m, 24, 72, 856, K, 0, 0);
    H.text(m, "Continue", 24, 128, 14, 600, "primary", { lh: 20 });
    C.forEach((d, i) => cont(m, 24 + i * 290.6, 154, 274.6, d));
    H.text(m, "All works", 24, 270, 14, 600, "primary", { lh: 20 });
    grid(m, 24, 298, 6, 16, 856, 12);
  }
  {
    const f = lc("Library · compact", 0, 900, "Search all works");
    H.quick(f, 16, 72, 358, K.slice(0, 4), 0, 0, true);
    H.text(f, "Continue", 16, 128, 14, 600, "primary", { lh: 20 });
    cont(f, 16, 154, 274, C[1]);
    cont(f, 302, 154, 274, C[2]);
    H.text(f, "All works", 16, 270, 14, 600, "primary", { lh: 20 });
    grid(f, 16, 298, 3, 12, 358, 9);
    H.nav(f, true, 1);
  }
  {
    const f = H.sc("Library sections · compact", 470, 900);
    H.text(f, "Library", 24, 16, 24, 600, "onSurface", { lh: 32 });
    H.icon(f, "more", 350, 20, 24, "onSurface");
    nav(f, 390, "", 48);
    H.nav(f, true, 1);
  }
  const D = [3, 8, 9, 0, 2, 11, 4, 7, 14, 13, 15, 6].map((i) => H.D[i].slice(0, 7));
  D[4][7] = 1;
  {
    const [f, m] = H.ld("History · expanded", 1360, 0, "History");
    H.srch(m, 24, 8, 520, "Search history");
    H.tools(m, 896, 24, ["grid", "more"]);
    H.quick(m, 24, 72, 856, ["All", "Videos", "Comics", "Music", "Podcasts"], 0, 0);
    H.flow(m, 24, 132, 856, 16, 200, 784, D);
  }
  {
    const f = lc("History · compact", 1360, 900, "Search history");
    H.quick(f, 16, 72, 358, ["All", "Videos", "Comics", "Music"], 0, 0, true);
    H.flow(
      f,
      16,
      130,
      358,
      12,
      190,
      764,
      D.map((d) => (d[0] === "Paper Moon Station" ? ["Paper Moon", ...d.slice(1)] : d)),
      2,
    );
    H.nav(f, true, 1);
  }
  const DL = [
    ["The Tidewatch Tapes", "Season 2 · 3 of 8 episodes", 0.38, "Downloading", 0.6667, 2],
    ["The Lighthouse Ledger", "Volume 3 · 5 chapters", 0.72, "Downloading", 0.6667, 8],
    ["Dockside Radio", "2 episodes · 88 MB", , "On this device", 1, 1],
    ["Rebuilding a computer", "1080p · 640 MB", , "On this device", 1, 9],
    ["The Harbor Almanac", "Book · 3 MB", , "On this device", 0.6667, 7],
    ["Trail report: the Alps", "Source did not answer", , "Failed", 1, 4],
  ];
  const row = (p, x, y, w, d) => {
    const big = w > 500,
      r = H.box(p, "download/" + d[0], x, y, w, 80, "surfaceContainer", 16);
    H.rect(r, "cover", 12, 8, d[4] < 1 ? 43 : 64, 64, P[d[5]], 8);
    const up = d[2] && !big;
    H.text(r, d[0], 88, up ? 10 : 18, 14, 600, "onSurface", { lh: 20 });
    H.text(r, d[1], 88, up ? 32 : 42, 12, 400, d[3] === "Failed" ? "error" : "onSurfaceVariant", { lh: 16 });
    if (d[2]) big ? H.prog(r, w - 360, 38, 140, d[2]) : H.prog(r, 88, 60, w - 200, d[2]);
    if (big) H.text(r, d[3], w - 200, 30, 12, 500, d[3] === "Failed" ? "error" : d[2] ? "primary" : "onSurfaceVariant", { lh: 20 });
    H.ib(r, d[2] ? "pause" : d[3] === "Failed" ? "ref" : "play", w - 100, 16);
    H.icon(r, "more", w - 40, 28, 24, "onSurfaceVariant");
  };
  const sto = (p, x, y, w) => {
    const big = w > 500,
      s = H.box(p, "storage", x, y, w, 72, "surfaceContainerHigh", 16);
    H.text(s, "8.4 GB used", 16, 12, 14, 600, "onSurface", { lh: 20 });
    H.text(s, "41 GB free", 16, 36, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.prog(s, 120, 32, big ? 420 : 110, 0.17, 8);
    H.btn(s, "Pause all", w - 116, 12, 108, 48, "secondaryContainer", "onSecondaryContainer");
    if (big) H.btn(s, "Storage", w - 228, 12, 104, 48, null, "primary");
  };
  {
    const [f, m] = H.ld("Downloads · expanded", 2720, 0, "Downloads");
    H.srch(m, 24, 8, 520, "Search downloads");
    H.tools(m, 896, 24, ["sort", "more"]);
    H.quick(m, 24, 72, 856, ["All", "Videos", "Comics", "Podcasts", "Books"], 0, 0);
    sto(m, 24, 132, 856);
    DL.forEach((d, i) => row(m, 24, 220 + i * 88, 856, d));
  }
  {
    const f = lc("Downloads · compact", 2720, 900, "Search downloads");
    H.quick(f, 16, 72, 358, ["All", "Videos", "Comics"], 0, 0, true);
    sto(f, 16, 132, 358);
    DL.forEach((d, i) => row(f, 16, 216 + i * 88, 358, d));
    H.nav(f, true, 1);
  }
  const o = {
    c: ["#199a78", "#2ecb84"],
    r: 1,
    t: "Retro computing",
    by: "Your playlist",
    meta: "7 items · 3 h 12 min · Local",
    metaShort: "3 h 12 min · Local",
    about: "Old machines brought back to life, in the order to watch them.",
    act: "Continue · 1 of 7, 20:41",
    icon: "play",
    saved: "Play all",
    savedIcon: "play",
    follow: "Shuffle",
    followIcon: "shuffle",
    x1: "plus",
    prog: "0 of 7 watched",
    v: 0.05,
    facts: [
      ["Items", "7"],
      ["Updated", "Today"],
      ["Kept", "On this device"],
    ],
  };
  const PL = [
    ["Rebuilding a computer from 1987", "Mountain Daily", "1:02:05", 0.33],
    ["The case, the keys and the smell", "Speedrun Arena", "18:20"],
    ["Finding the ROM", "Weekly Changelog", "10:12"],
    ["First boot in thirty years", "Mountain Daily", "41:07"],
    ["Sound, at last", "Speedrun Arena", "22:48"],
    ["What we would do again", "Mountain Daily", "12:30"],
    ["Questions from the comments", "Mountain Daily", "9:58"],
  ];
  const pr = (p, x, y, w, d, i) => {
    const r = H.box(p, "item/" + d[0], x, y, w, 80, i ? null : "secondaryContainer", 12);
    H.rect(r, "thumbnail", 8, 8, 114, 64, P[(i * 3 + 8) % 10], 8);
    H.badge(r, d[2], 116, 12, true);
    if (d[3]) H.prog(r, 14, 62, 102, d[3]);
    const b = w > 500;
    H.text(r, d[0], 136, b ? 18 : 10, b ? 16 : 14, 500, i ? "onSurface" : "primary", { w: w - 184, lh: b ? 24 : 20 });
    H.text(r, d[1], 136, b ? 44 : 54, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", w - 36, 28, 24, "onSurfaceVariant");
  };
  {
    const [f, m] = H.main("Playlist · expanded", 4080, 0, 1, o.c[0]);
    H.tools(m, 816, 20, ["search", "sort", "grid"]);
    PL.forEach((d, i) => pr(m, 24, 72 + i * 88, 776, d, i));
    H.side(f, o);
  }
  {
    const f = H.sc("Playlist · compact", 4080, 900);
    const y = H.head(f, o, "Items");
    PL.slice(0, 4).forEach((d, i) => pr(f, 8, y + i * 88, 374, d, i));
    H.nav(f, true, 1);
  }
}
