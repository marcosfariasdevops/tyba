// Proposals that wait for the owner's approval: once approved, a frame here replaces the one of its screen
export function proposals(H, penpot) {
  const P = H.P;
  Object.assign(H.I, {
    ext: "M10 5H5v14h14v-5M13 4h7v7M20 4l-9 9",
    img: "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 9v.1",
    pin: "M9 4h6l-1 6 3 3H7l3-3zM12 13v7",
    globe: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18",
    person: "M12 4a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM4 21a8 8 0 0 1 16 0",
    folder: "M4 6h6l2 2h8v11H4z",
    next: "M6 6l8 6-8 6zM18 6v12",
    like: "M7 11v9H4v-9zM7 11l4-8a2 2 0 0 1 2 2v4h6l-2 11H7",
    sync: "M19 8a8 8 0 0 0-14 1M5 5v4h4M5 16a8 8 0 0 0 14-1M19 19v-4h-4",
    devices: "M3 5h14v3M3 5v11h9M14 11h7v9h-7zM2 19h9",
    net: "M9 3h6v5H9zM3 16h6v5H3zM15 16h6v5h-6zM12 8v4M6 16v-4h12v4",
  });
  const stroke = (s, c, w, a = "inner") => {
    s.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: w, strokeAlignment: a, strokeStyle: "solid" }];
    s.token = { ...s.token, strokeColor: "color." + c };
    return s;
  };
  // M3 linear progress: a 4 dp gap between the active part and the track, and a stop at its end
  const bar = (p, x, y, w, v, track = "secondaryContainer") => {
    const a = Math.max(4, Math.round((w - 4) * v));
    H.rect(p, "active indicator", x, y, a, 4, "primary", 2);
    if (w - a - 4 > 4) H.rect(p, "track", x + a + 4, y, w - a - 4, 4, track, 2);
    H.rect(p, "stop", x + w - 4, y, 4, 4, "primary", 2);
  };
  const done = (c) => {
    H.rect(c, "done", 6, 6, 24, 24, { c: "#000000", o: 0.78 }, 12);
    H.icon(c, "check", 10, 10, 16, "primary");
  };
  // o: r ratio, dur, v progress, done, on (lit title), more
  const card = (p, x, y, w, art, title, meta, o = {}) => {
    const h = Math.round(w / (o.r || 1.7778)),
      c = H.box(p, "media card/" + title, x, y, w, h + 52, null);
    H.rect(c, "art", 0, 0, w, h, art, 12);
    if (o.dur) H.badge(c, o.dur, w - 6, 6, true);
    if (o.done) done(c);
    H.text(c, title, 0, h + 8, 14, 500, o.on ? "primary" : "onSurface", { w: w - 24, lh: 20 });
    if (o.more !== false) H.icon(c, "more", w - 20, h + 8, 20, "onSurfaceVariant");
    const b = o.v ? (w > 200 ? 64 : 40) : 0;
    if (b) bar(c, 0, h + 36, b, o.v);
    H.text(c, meta, b ? b + 8 : 0, h + 30, 12, 400, "onSurfaceVariant", { lh: 16 });
    return c;
  };
  const note = (p, x, y, t, s, w = 400) => {
    H.text(p, t, x, y, 14, 600, "primary", { lh: 20 });
    if (s) H.text(p, s, x, y + 22, 12, 400, "onSurfaceVariant", { w, lh: 16 });
  };

  // The shelf, the heading and the contents of every work start on one line, whatever the medium
  const shelf = (m, y, groups, sel, tile) => {
    const w = 88;
    groups.forEach((g, i) => {
      const c = H.box(m, "group/" + g[0], 24 + i * 104, y, w, 176, null),
        a = H.rect(c, "cover", 0, 0, w, 132, g[2], 12);
      if (i === sel) stroke(a, "primary", 3);
      if (g[3]) done(c);
      H.text(c, g[0], 0, 138, 14, 500, i === sel ? "primary" : "onSurface", { lh: 20 });
      H.text(c, g[1], 0, 158, 12, 400, "onSurfaceVariant", { lh: 16 });
    });
    if (tile) {
      const c = H.box(m, "group/" + tile, 24 + groups.length * 104, y, w, 176, null);
      stroke(H.box(c, "add", 0, 0, w, 132, null, 12), "outlineVariant", 1);
      H.icon(c, "plus", 32, 54, 24, "onSurfaceVariant");
      H.text(c, tile, 0, 138, 14, 500, "onSurfaceVariant", { lh: 20 });
    }
  };
  const heading = (m, y, t, s, dl) => {
    H.text(m, t, 24, y, 22, 600, "onSurface", { lh: 28 });
    H.text(m, s, 24, y + 30, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.btn(m, "Organize", 504, y + 4, 120, 40, null, "primary", "folder");
    H.btn(m, dl, 624, y + 4, 176, 40, null, "primary", "dl");
  };
  const EP = [
    ["1. The first reel is blank", "Aug 21", { done: 1 }],
    ["2. Low water", "11 min left", { v: 0.52, on: 1 }],
    ["3. Someone else’s voice", "New · Sep 4"],
    ["4. The harbor master", "New · Sep 11"],
    ["5. Under the pier", "Sep 18"],
    ["6. The last cassette", "Sep 25"],
  ];
  const episodes = (m, y) =>
    EP.forEach((d, i) =>
      card(m, 24 + (i % 3) * 264, y + Math.floor(i / 3) * 212, 248, P[(i * 3 + 2) % 10], d[0], d[1], { dur: "24:00", ...d[2] }),
    );
  const series = (x) => ({ c: P[x], r: 0.6667, by: "Pier Nine Pictures", icon: "play", saved: "Watching" });
  {
    const [f, m] = H.main("Series, seasons of the source", 0, 0, 1, P[2][0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    shelf(
      m,
      64,
      [
        ["Season 1", "Watched", P[0], 1],
        ["Season 2", "1 of 8", P[2]],
        ["Season 3", "8 episodes", P[5]],
        ["Season 4", "8 episodes", P[1]],
      ],
      1,
    );
    heading(m, 256, "Season 2", "Episodes 1–8 · 1 of 8 watched", "Download season");
    episodes(m, 328);
    H.side(f, {
      ...series(2),
      t: "The Tidewatch Tapes",
      meta: "Series · 2021 · Ongoing · Harbor Shows",
      about: "A box of tapes washes ashore, and every one of them was recorded next year.",
      act: "Continue · S2 E2, 12:30",
      prog: "9 of 32 episodes",
      v: 0.28,
      facts: [
        ["Studio", "Pier Nine Pictures", 1],
        ["Source", "Harbor Shows"],
        ["Genres", "Mystery, Drama", 1],
      ],
    });
  }
  {
    const [f, m] = H.main("Series, no seasons from the source", 1360, 0, 1, P[4][0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    shelf(m, 64, [["Season 1", "1 of 12", P[4]]], 0, "New season");
    heading(m, 256, "Season 1", "Episodes 1–12 · 1 of 12 watched", "Download season");
    episodes(m, 328);
    H.side(f, {
      ...series(4),
      t: "Paper Moon Station",
      meta: "Series · 2024 · Ongoing · Harbor Shows",
      about: "The last station on the line opens once a year, and nobody remembers buying a ticket.",
      act: "Continue · S1 E2, 12:30",
      prog: "1 of 12 episodes",
      v: 0.08,
      facts: [
        ["Studio", "Pier Nine Pictures", 1],
        ["Source", "Harbor Shows"],
        ["Genres", "Mystery, Drama", 1],
      ],
    });
  }
  {
    const [f, m] = H.main("Comic, volumes", 2720, 0, 1, P[8][0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    shelf(
      m,
      64,
      [
        ["Volume 1", "Read", P[0], 1],
        ["Volume 2", "Read", P[1], 1],
        ["Volume 3", "1 of 7", P[2]],
        ["Volume 4", "5 chapters", P[3]],
        ["Volume 5", "5 chapters", P[4]],
        ["Volume 6", "5 chapters", P[5]],
        ["Volume 7", "5 chapters", P[6]],
      ],
      2,
    );
    heading(m, 256, "Volume 3", "Chapters 11–17 · 1 of 7 read", "Download volume");
    const r = H.row(m, "chapter filters", 24, 320, 776, 32);
    ["Unread", "Downloaded"].forEach((c) => H.chip(r, c));
    H.chip(r, "Languages", undefined, "down");
    [
      ["11", "The keeper’s first night", "Oct 4", "done"],
      ["12", "Salt on the stairs", "Page 7 of 24", "on"],
      ["13", "A lamp for nobody", "Oct 6"],
      ["14", "What the fog left behind", "New · Oct 7"],
      ["15", "The long way to the pier", "New · Oct 8"],
      ["16", "Eleven ships", "New · Oct 9"],
    ].forEach((d, i) => {
      const on = d[3] === "on",
        fin = d[3] === "done",
        c = H.box(
          m,
          "entry/" + d[1],
          24,
          368 + i * 66,
          776,
          64,
          on ? "secondaryContainer" : "surfaceContainer",
          i === 0 ? [16, 16, 4, 4] : i === 5 ? [4, 4, 16, 16] : 4,
        );
      H.text(c, d[0], 0, 20, 16, 600, on ? "primary" : fin ? "onSurfaceVariant" : "onSurface", { w: 56, lh: 24, align: "center" });
      H.text(c, d[1], 60, 11, 14, 500, fin ? "onSurfaceVariant" : "onSurface", { lh: 20 });
      if (on) bar(c, 60, 41, 64, 0.29, "outline");
      H.text(c, d[2], on ? 132 : 60, 35, 12, 400, "onSurfaceVariant", { lh: 16 });
      if (fin) H.icon(c, "check", 648, 20, 24, "primary");
      H.icon(c, "dl", 692, 20, 24, "onSurfaceVariant");
      H.icon(c, "more", 736, 20, 24, "onSurfaceVariant");
    });
    H.side(f, {
      c: P[8],
      r: 0.6667,
      t: "The Lighthouse Ledger",
      by: "Mara Fielding",
      meta: "Comic · 2019 · Ongoing · Harbor Comics",
      about: "Two keepers and one lamp, on a pier that nobody visits, and a ledger that names every ship before it sinks.",
      act: "Continue · Vol. 3, Ch. 12",
      icon: "book",
      saved: "Reading",
      prog: "11 of 40 chapters",
      v: 0.28,
      facts: [
        ["Creator", "Mara Fielding", 1],
        ["Languages", "English, Português"],
        ["Source", "Harbor Comics"],
      ],
    });
  }

  const radio = (p, x, y, on) => {
    stroke(H.box(p, "radio", x, y, 20, 20, null, 10), on ? "primary" : "onSurfaceVariant", 2);
    if (on) H.rect(p, "dot", x + 5, y + 5, 10, 10, "primary", 5);
  };
  const dialog = (p, x, y, title, sub, opts, h) => {
    const d = H.box(p, "dialog/" + title, x, y, 400, h, "surfaceContainerHigh", 28);
    H.text(d, title, 24, 24, 24, 400, "onSurface", { lh: 32 });
    H.text(d, sub, 24, 64, 14, 400, "onSurfaceVariant", { w: 352, lh: 20 });
    let yy = 96;
    opts.forEach((o) => {
      radio(d, 26, yy + (o[1] ? 18 : 14), o[2]);
      H.text(d, o[0], 64, yy + (o[1] ? 8 : 12), 16, 400, "onSurface", { lh: 24 });
      if (o[1]) H.text(d, o[1], 64, yy + 32, 14, 400, "onSurfaceVariant", { lh: 20 });
      if (o[3]) {
        const r = H.row(d, "sizes", 64, yy + 62, 320, 32, true);
        o[3].forEach((c, i) => H.chip(r, c, i === o[4] ? "in" : undefined));
        yy += 40;
      }
      yy += o[1] ? 64 : 48;
    });
    H.btn(d, "Cancel", 212, h - 64, 84, 40, null, "primary");
    H.btn(d, "Save", 304, h - 64, 72, 40, null, "primary");
  };
  {
    const f = H.box(null, "Organize, dialogs", 0, 900, 1280, 560, "surface");
    note(f, 64, 24, "The source has seasons: they are the default", "");
    dialog(
      f,
      64,
      56,
      "Organize seasons",
      "Only for this series.",
      [
        ["Seasons of the source", "Default · 4 seasons, 8 episodes each", 1],
        ["Same size", "Ignores the source’s seasons", 0],
        ["My seasons", "Name them and choose their episodes", 0],
      ],
      372,
    );
    note(f, 528, 24, "The source has none: automatic is the default", "");
    dialog(
      f,
      528,
      56,
      "Organize seasons",
      "This source does not say its seasons.",
      [
        ["Automatic", "Default · 12 episodes for each season", 0],
        ["Same size", "Episodes for each season", 1, ["12", "13", "24", "26", "Other"], 2],
        ["My seasons", "Name them and choose their episodes", 0],
      ],
      412,
    );
  }

  const ROW = 44;
  // a menu is a column of groups, 2 dp apart; an item is [icon, label, trailing icon, trailing text]
  const menu = (p, x, y, w, head, groups) => {
    let yy = y;
    const all = head ? [null, ...groups] : groups;
    all.forEach((g, i) => {
      const h = g ? g.length * ROW + 8 : 72,
        c = H.box(p, g ? "menu group" : "menu header", x, yy, w, h, "surfaceContainerHigh", [
          i ? 4 : 16,
          i ? 4 : 16,
          i === all.length - 1 ? 16 : 4,
          i === all.length - 1 ? 16 : 4,
        ]);
      if (!g) {
        const aw = head[3];
        H.rect(c, "art", 12, 12, aw, 48, head[2], 8);
        H.text(c, head[0], aw + 24, 16, 14, 500, "onSurface", { lh: 20 });
        H.text(c, head[1], aw + 24, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
      } else
        g.forEach((d, k) => {
          const t = 4 + k * ROW;
          if (d[4]) H.rect(c, "state", 4, t, w - 8, ROW, "secondaryContainer", 12);
          if (d[0]) H.icon(c, d[0], 14, t + 12, 20, "onSurfaceVariant");
          H.text(c, d[1], d[0] ? 46 : 16, t + 12, 14, 500, "onSurface", { lh: 20 });
          if (d[3]) H.text(c, d[3], w - 160 - (d[2] ? 28 : 0), t + 14, 12, 400, "onSurfaceVariant", { w: 146, lh: 16, align: "right" });
          if (d[2]) H.icon(c, d[2], w - 34, t + 12, 20, "onSurfaceVariant");
        });
      yy += h + 2;
    });
    return yy;
  };
  {
    const f = H.box(null, "Item menus, by type of media", 1360, 900, 1840, 640, "surface");
    const M = [
      [
        "Chapter of a comic",
        ["Salt on the stairs", "Chapter 12", P[8], 32],
        [
          [
            ["globe", "Read in", "right", "3 versions", 1],
            ["dl", "Download"],
            ["check", "Mark as read"],
          ],
          [
            ["save", "Save to playlist"],
            ["ext", "Open in browser"],
          ],
        ],
      ],
      null,
      [
        "Episode or video",
        ["Low water", "S2 E2 · 24:00", P[2], 80],
        [
          [
            ["next", "Play next"],
            ["queue", "Add to queue"],
            ["clock", "Watch later"],
          ],
          [
            ["dl", "Download", "right"],
            ["check", "Mark as watched"],
            ["save", "Save to playlist"],
            ["like", "Rate", "right"],
          ],
          [
            ["img", "View thumbnail"],
            ["ext", "Open in browser"],
          ],
        ],
      ],
      [
        "Music",
        ["Slow Tide", "Neon Harbor · 3:34", P[6], 48],
        [
          [
            ["next", "Play next"],
            ["queue", "Add to queue"],
          ],
          [
            ["like", "Like"],
            ["save", "Save to playlist"],
            ["dl", "Download"],
          ],
          [
            ["person", "Go to artist"],
            ["ext", "Open in browser"],
          ],
        ],
      ],
      [
        "Podcast",
        ["A map from memory", "Dockside Radio · 48 min", P[1], 48],
        [
          [
            ["next", "Play next"],
            ["queue", "Add to queue"],
          ],
          [
            ["dl", "Download"],
            ["check", "Mark as played"],
            ["save", "Save to playlist"],
          ],
          [["ext", "Open in browser"]],
        ],
      ],
      [
        "Book",
        ["Fixture Press, vol. 2", "Mara Fielding", P[9], 32],
        [
          [
            ["dl", "Download"],
            ["check", "Mark as read"],
          ],
          [
            ["save", "Save to playlist"],
            ["person", "Go to author"],
            ["ext", "Open in browser"],
          ],
        ],
      ],
    ];
    M.forEach((d, i) => {
      const x = 40 + i * 296;
      if (!d) return;
      note(f, x, 24, d[0], "");
      menu(f, x, 56, 280, d[1], d[2]);
    });
    note(f, 336, 104, "Submenu “Read in”", "");
    menu(f, 324, 130, 272, null, [
      [
        ["", "English", "check", "KaguyaColor"],
        ["", "English", null, "KojoZero Scans"],
        ["", "Português (Brasil)", null, "Ginizuka Scans"],
      ].map((d) => [d[0], d[1], d[2], d[3]]),
    ]);
  }

  {
    const f = H.box(null, "Cards, progress", 3280, 900, 1280, 640, "surface");
    note(f, 40, 24, "Not started, begun, finished", "Nothing is drawn over the art but the finished mark and the length.", 600);
    card(f, 40, 80, 144, P[3], "The Harbor", "32 episodes", { r: 0.6667 });
    card(f, 200, 80, 144, P[4], "Lantern Street", "12 of 44", { r: 0.6667, v: 0.27 });
    card(f, 360, 80, 144, P[7], "Night Shift", "Finished", { r: 0.6667, done: 1 });
    card(f, 536, 80, 216, P[1], "Dockside Radio", "6 episodes", { r: 1 });
    card(f, 768, 80, 216, P[6], "Slow software stories", "25 min left", { r: 1, v: 0.45 });
    card(f, 1000, 80, 216, P[9], "Pilot: a harbor speaks", "Played", { r: 1, done: 1 });
    card(f, 40, 392, 280, P[0], "3. Someone else’s voice", "Sep 4", { dur: "24:00" });
    card(f, 336, 392, 280, P[5], "2. Low water", "11 min left · Aug 28", { dur: "24:00", v: 0.52, on: 1 });
    card(f, 632, 392, 280, P[8], "1. The first reel is blank", "Aug 21", { dur: "24:00", done: 1 });
  }

  const FEED = H.D.map((d) => [
    { "Paper Moon Station": "Paper Moon", "Fixture Press, vol. 2": "Fixture Press" }[d[0]] || d[0],
    ...d.slice(1),
  ]);
  const feed = (name, x, open) => {
    const [f, m] = H.sx(name, x, 1700, 0, 1176);
    H.srch(m, 24, 8, 720, "Search the feed");
    if (open) H.icon(m, "eye", 1048, 24, 24, "primary");
    H.tools(m, 1168, 24, ["subs", "more"]);
    H.tabs(m, 72, 1176, 0);
    const r = H.row(m, "quick filters", 24, 136, 800, 32, true);
    H.chip(r, open ? "Night shift" : "Default view", open ? "in" : undefined, "down");
    H.rect(r, "divider", 0, 0, 1, 24, "outlineVariant");
    ["All", "Videos", "Series", "Comics", "Music", "Podcasts"].forEach((l, i) => H.chip(r, l, i ? undefined : "in"));
    H.ib(m, "grid", 980, 128);
    H.btn(m, "Filters", 1036, 132, 116, 40, "secondaryContainer", "onSecondaryContainer", "tune");
    H.flow(m, 24, 192, 1128, 16, 170, 780, FEED);
    if (open) {
      menu(m, 872, 64, 280, null, [
        [
          ["ref", "Refresh all"],
          ["eye", "SFW mode", "check"],
        ],
        [["list", "Show Also new", "check"]],
      ]);
      menu(m, 24, 172, 240, null, [
        [
          ["", "Default view"],
          ["", "Night shift", "check", "", 1],
          ["", "Only comics"],
        ],
        [
          ["plus", "Save as new view"],
          ["tune", "Manage views"],
        ],
      ]);
    }
  };
  feed("Feed, bar and filters", 0, false);
  feed("Feed, menus open", 1360, true);

  const S = [
    "Harbor Comics",
    "Fake Tube",
    "Paper Press",
    "Lantern Scans",
    "Dockside Radio",
    "Night Owl",
    "Fixture Comics",
    "Quiet Pixel",
    "Mountain Daily",
    "Signal Press",
    "Retro Bytes",
    "Amber Scans",
    "Blue Pier",
    "Cedar Comics",
    "Deep Water",
    "Eleven Ships",
    "Fog House",
    "Glass Lamp",
    "Hollow Bay",
    "Iron Quay",
    "Juniper Ink",
    "Kite Press",
    "Low Tide",
    "Moth Studio",
    "North Dock",
    "Old Harbor",
    "Pier Nine",
    "Salt Stairs",
  ];
  const L = ["English, Português", "English", "English, Español", "Português", "12 languages"];
  const src = (p, x, y, w, i, pin) => {
    const c = H.box(p, "source/" + S[i], x, y, w, 56, "surfaceContainer", 16);
    H.rect(c, "icon", 10, 10, 36, 36, P[(i * 3 + 8) % 10], 10);
    H.text(c, S[i], 56, 9, 14, 500, "onSurface", { lh: 20 });
    H.text(c, L[i % 5], 56, 30, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (pin) H.icon(c, "pin", w - 22, 8, 14, "primary");
  };
  const all = (p, x, y, w, t) => {
    const c = stroke(H.box(p, "all sources", x, y, w, 56, null, 16), "outlineVariant", 1);
    H.icon(c, "grid", 16, 16, 24, "primary");
    H.text(c, t, 56, 18, 14, 600, "primary", { lh: 20 });
  };
  const T = ["Night Shift", "Eleven Ships", "Lantern St.", "Signal Fire", "The Bakery", "Deep Water", "Paper Moon", "Ledger"];
  const row = (p, x, y, t, s, n, w, right, o) => {
    H.text(p, t, x, y, 18, 600, "onSurface", { lh: 24 });
    if (s) H.text(p, s, x + t.length * 9.4 + 10, y + 5, 12, 500, "primary", { lh: 16 });
    H.text(p, "See all", right - 60, y + 2, 14, 600, "primary", { w: 60, lh: 20, align: "right" });
    for (let i = 0; i < n; i++)
      card(p, x + i * (w + 16), y + 36, w, P[(i * 3 + o) % 10], T[(i + o) % 8], i % 3 ? "Ongoing" : "Complete", { r: 0.6667, more: false });
  };
  const types = (p, x, y, w) => {
    const r = H.row(p, "types", x, y, w, 32, true);
    ["Videos", "Live", "Music", "Podcasts", "Comics", "Books"].forEach((c) => H.chip(r, c, c === "Comics" ? "in" : undefined));
  };
  const W = 178;
  {
    const [, m] = H.sx("Browse, sources in reach", 2720, 1700, 2);
    H.srch(m, 24, 8, 720, "Search comics in 28 sources");
    H.tools(m, 1168, 24, ["more"]);
    types(m, 24, 80, 1128);
    for (let i = 0; i < 11; i++) src(m, 24 + (i % 6) * 190, 128 + Math.floor(i / 6) * 64, W, i, i < 4);
    all(m, 24 + 5 * 190, 192, W, "All 28");
    row(m, 24, 272, "Popular this week", "Harbor Comics", 8, 127, 1152, 1);
    row(m, 24, 560, "Just updated", "Fixture Comics", 8, 127, 1152, 4);
  }
  {
    const [, m] = H.sx("Browse, all sources", 4080, 1700, 2);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.srch(m, 64, 8, 680, "Find a source by name or language");
    H.tools(m, 1168, 24, ["sort", "more"]);
    types(m, 24, 80, 1128);
    H.text(m, "Pinned", 24, 128, 14, 600, "primary", { lh: 20 });
    for (let i = 0; i < 4; i++) src(m, 24 + i * 190, 156, W, i, true);
    H.text(m, "All sources", 24, 232, 14, 600, "primary", { lh: 20 });
    for (let i = 4; i < 28; i++) src(m, 24 + ((i - 4) % 6) * 190, 260 + Math.floor((i - 4) / 6) * 64, W, i);
  }
  {
    const f = H.sc("Browse, sources in reach · compact", 2720, 2600);
    H.srch(f, 16, 8, 318, "Search comics");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    types(f, 16, 76, 700);
    for (let i = 0; i < 5; i++) src(f, 16 + (i % 2) * 183, 124 + Math.floor(i / 2) * 64, 175, i, i < 4);
    all(f, 199, 252, 175, "All 28");
    row(f, 16, 332, "Popular this week", "", 3, 108, 374, 1);
    row(f, 16, 588, "Just updated", "", 3, 108, 374, 4);
    H.nav(f, true, 2);
  }
  {
    const f = H.sc("Browse, all sources · compact", 3190, 2600);
    H.icon(f, "back", 16, 24, 24, "onSurface");
    H.srch(f, 56, 8, 318, "Find a source");
    types(f, 16, 76, 700);
    H.text(f, "Pinned", 16, 124, 14, 600, "primary", { lh: 20 });
    for (let i = 0; i < 4; i++) src(f, 16 + (i % 2) * 183, 152 + Math.floor(i / 2) * 64, 175, i, true);
    H.text(f, "All sources", 16, 292, 14, 600, "primary", { lh: 20 });
    for (let i = 4; i < 20; i++) src(f, 16 + ((i - 4) % 2) * 183, 320 + Math.floor((i - 4) / 2) * 64, 175, i);
    H.nav(f, true, 2);
  }

  const C = [
    [
      ["moon", "Appearance & accessibility", "Theme, layout, language"],
      ["play", "Playback", "Quality, captions, speed"],
      ["book", "Reading", "Comics and books"],
    ],
    [
      ["home", "Feed & library", "Recent, history, tracking"],
      ["eye", "Content & languages", "Age rating, SFW, hidden words"],
      ["bell", "Notifications & refresh", "Alerts and updates"],
      ["puzzle", "Sources & extensions", "28 installed"],
      ["sync", "Integrations & trackers", "Connected services"],
    ],
    [
      ["dl", "Downloads & storage", "Quality, archive, space"],
      ["devices", "Devices, sync & backup", "Paired devices, copies"],
      ["net", "Network", "Proxy, data saver"],
    ],
    [
      ["lock", "Privacy & security", "History, secrets"],
      ["info", "About & diagnostics", "Version, licences"],
    ],
  ];
  // M3 Expressive segmented list: items 2 dp apart, groups 12 dp apart, and the picked one a full pill
  const cats = (p, x, y, w, rh, sel) =>
    C.forEach((g) => {
      g.forEach((d, i) => {
        const on = d[1] === sel,
          a = i ? 4 : 16,
          b = i === g.length - 1 ? 16 : 4,
          c = H.box(p, "category/" + d[1], x, y, w, rh, on ? "secondaryContainer" : "surfaceContainer", on ? rh / 2 : [a, a, b, b]),
          two = rh > 60;
        H.icon(c, d[0], 16, rh / 2 - 12, 24, on ? "onSecondaryContainer" : "onSurfaceVariant");
        H.text(c, d[1], 56, two ? 12 : rh / 2 - 10, two ? 16 : 14, on ? 600 : 500, on ? "onSecondaryContainer" : "onSurface", {
          lh: two ? 24 : 20,
        });
        if (two) H.text(c, d[2], 56, 37, 14, 400, "onSurfaceVariant", { lh: 20 });
        y += rh + 2;
      });
      y += 10;
    });
  {
    const [f, l] = H.sx("Settings, categories", 0, 2600, 3, 336);
    H.srch(l, 16, 8, 304, "Search settings");
    cats(l, 16, 80, 304, 48, "Reading");
    const m = H.box(f, "detail pane", 440, 8, 832, 784, "surface", 16);
    H.text(m, "Reading", 56, 20, 28, 600, "onSurface", { lh: 36 });
    ["Comics", "Books"].forEach((t, k) => {
      const y = 80 + k * 268;
      H.text(m, t, 56, y, 14, 600, "primary", { lh: 20 });
      (k
        ? [
            ["Font", "Literata"],
            ["Text size", "18"],
            ["Page color", "Follows the theme"],
          ]
        : [
            ["Reading direction", "Right to left"],
            ["Page layout", "Automatic"],
            ["Page fit", "Fit width"],
          ]
      ).forEach((d, i) => {
        const c = H.box(
          m,
          "setting/" + d[0],
          56,
          y + 28 + i * 74,
          720,
          72,
          "surfaceContainer",
          i === 0 ? [16, 16, 4, 4] : i === 2 ? [4, 4, 16, 16] : 4,
        );
        H.text(c, d[0], 20, 12, 16, 500, "onSurface", { lh: 24 });
        H.text(c, d[1], 20, 38, 14, 400, "onSurfaceVariant", { lh: 20 });
        H.icon(c, "right", 676, 24, 24, "onSurfaceVariant");
      });
    });
  }
  {
    const f = H.sc("Settings, categories · compact", 1360, 2600);
    H.srch(f, 16, 8, 358, "Search settings");
    cats(f, 16, 80, 358, 72, "");
    H.nav(f, true, 3);
  }

  // Three ways to reach a source, drawn to choose one
  const LETTERS = [...S.keys()].slice(4).sort((a, b) => S[a].localeCompare(S[b]));
  const icon = (p, i, x, y, s) => H.rect(p, "source icon", x, y, s, s, P[(i * 3 + 8) % 10], s * 0.28);
  const line = (p, x, y, w, i, o = {}) => {
    const h = o.h || 48,
      c = H.box(p, "source/" + S[i], x, y, w, h, o.on ? "secondaryContainer" : null, h / 2);
    icon(c, i, 12, h / 2 - 14, 28);
    H.text(c, S[i], 52, h / 2 - 10, 14, o.on ? 600 : 500, o.on ? "onSecondaryContainer" : "onSurface", { lh: 20 });
    if (o.pin) H.icon(c, "pin", w - 36, h / 2 - 9, 18, o.on ? "onSecondaryContainer" : "onSurfaceVariant");
  };
  const covers = (p, x, y, rows, cols, w, gap, o = 0) => {
    for (let i = 0; i < rows * cols; i++)
      card(
        p,
        x + (i % cols) * (w + gap),
        y + Math.floor(i / cols) * (w * 1.5 + 64),
        w,
        P[(i * 3 + o) % 10],
        T[(i + o) % 8],
        i % 3 ? "Ongoing" : "Complete",
        {
          r: 0.6667,
          more: false,
        },
      );
  };
  const sections = (p, x, y, w, a = ["Popular", "Just updated", "New", "Complete"]) => {
    const r = H.row(p, "sections", x, y, w, 32, true);
    a.forEach((l, i) => H.chip(r, l, i ? undefined : "in"));
  };
  {
    const [f, l] = H.sx("Sources A, a list beside the content", 0, 3560, 2, 296);
    l.name = "sources pane";
    H.srch(l, 16, 8, 264, "Find a source");
    const home = H.box(l, "all sources", 8, 76, 280, 48, null, 24);
    H.icon(home, "grid", 14, 12, 24, "onSurfaceVariant");
    H.text(home, "All sources", 52, 14, 14, 500, "onSurface", { lh: 20 });
    H.text(home, "28", 220, 16, 12, 400, "onSurfaceVariant", { w: 40, lh: 16, align: "right" });
    H.text(l, "Pinned", 24, 136, 14, 600, "primary", { lh: 20 });
    [0, 2, 3, 6].forEach((i, k) => line(l, 8, 160 + k * 48, 280, i, { on: !k, pin: true }));
    H.text(l, "A to Z", 24, 364, 14, 600, "primary", { lh: 20 });
    LETTERS.filter((i) => i !== 6)
      .slice(0, 9)
      .forEach((i, k) => line(l, 8, 388 + k * 48, 280, i));
    const m = H.box(f, "content pane", 400, 8, 872, 784, "surface", 16);
    m.clipContent = true;
    H.srch(m, 24, 8, 640, "Search in Harbor Comics");
    H.tools(m, 864, 24, ["pin", "more"]);
    H.text(m, "Harbor Comics", 24, 80, 22, 600, "onSurface", { lh: 28 });
    H.text(m, "Comics · English, Português", 24, 110, 14, 400, "onSurfaceVariant", { lh: 20 });
    sections(m, 24, 146, 824);
    covers(m, 24, 194, 3, 6, 124, 16, 1);
  }
  {
    const [, m] = H.sx("Sources B, type where to go", 1360, 3560, 2);
    H.text(m, "Your sources", 24, 88, 18, 600, "onSurface", { lh: 24 });
    H.text(m, "See all", 1092, 90, 14, 600, "primary", { w: 60, lh: 20, align: "right" });
    for (let i = 0; i < 12; i++) {
      const x = 24 + i * 95.5;
      icon(m, i, x + 10, 124, 56);
      H.text(m, S[i], x - 8, 186, 12, 500, "onSurface", { w: 92, lh: 16, align: "center" });
    }
    row(m, 24, 232, "Popular this week", "Harbor Comics", 8, 127, 1152, 1);
    row(m, 24, 520, "Just updated", "Fixture Comics", 8, 127, 1152, 4);
    H.rect(m, "scrim", 0, 0, 1176, 784, { c: "#000000", o: 0.32 });
    const v = H.box(m, "search view", 24, 8, 720, 476, "surfaceContainerHigh", 28);
    H.icon(v, "search", 16, 16, 24, "onSurface");
    H.text(v, "har", 52, 16, 16, 400, "onSurface", { lh: 24 });
    H.rect(v, "cursor", 76, 18, 2, 20, "primary");
    H.icon(v, "x", 680, 16, 24, "onSurfaceVariant");
    H.rect(v, "divider", 0, 56, 720, 1, "outlineVariant");
    H.text(v, "Go to source", 24, 72, 14, 600, "primary", { lh: 20 });
    [0, 25].forEach((i, k) => {
      line(v, 8, 96 + k * 56, 704, i, { on: !k, h: 56 });
      H.text(v, k ? "" : "Enter", 610, 116, 12, 500, "onSecondaryContainer", { w: 86, lh: 16, align: "right" });
    });
    H.text(v, "Search “har” in", 24, 224, 14, 600, "primary", { lh: 20 });
    [
      ["search", "All 28 sources"],
      [0, "Harbor Comics"],
      [2, "Paper Press"],
      [3, "Lantern Scans"],
    ].forEach(([i, t], k) => {
      if (typeof i === "string") H.icon(v, i, 22, 264, 24, "onSurfaceVariant");
      else icon(v, i, 20, 262 + k * 52, 28);
      H.text(v, t, 60, 266 + k * 52, 14, 500, "onSurface", { lh: 20 });
    });
  }
  {
    const [, m] = H.sx("Sources C, a tab for each source", 2720, 3560, 2);
    H.srch(m, 24, 8, 720, "Search in Harbor Comics");
    H.tools(m, 1168, 24, ["more"]);
    const t = H.box(m, "source tabs", 0, 72, 1176, 48, null);
    let x = 24;
    [["Home"], ["Harbor Comics", 0], ["Paper Press", 2], ["Lantern Scans", 3], ["Fixture Comics", 6], ["Fog House", 16]].forEach(
      ([l, i], k) => {
        const w = l.length * 7.4 + (i === undefined ? 32 : 60);
        if (i !== undefined) icon(t, i, x + 14, 13, 22);
        H.text(t, l, x + (i === undefined ? 16 : 44), 14, 14, 600, k === 1 ? "primary" : "onSurfaceVariant", { lh: 20 });
        if (k === 1) H.rect(t, "indicator", x + 14, 45, w - 28, 3, "primary", [3, 3, 0, 0]);
        x += w;
      },
    );
    H.rect(t, "divider", 0, 47, 1176, 1, "outlineVariant");
    H.btn(m, "All 28", 1040, 76, 112, 40, "secondaryContainer", "onSecondaryContainer", "grid");
    sections(m, 24, 136, 700);
    covers(m, 24, 184, 3, 8, 127, 16, 1);
    const g = H.box(m, "all sources", 592, 124, 560, 496, "surfaceContainerHigh", 28);
    const q = H.box(g, "filter", 16, 16, 528, 48, "surfaceContainerHighest", 24);
    H.icon(q, "search", 14, 12, 24, "onSurfaceVariant");
    H.text(q, "Find a source", 48, 12, 16, 400, "onSurfaceVariant", { lh: 24 });
    for (let i = 0; i < 24; i++) {
      const cx = 16 + (i % 3) * 176,
        cy = 80 + Math.floor(i / 3) * 50;
      icon(g, i, cx + 8, cy + 10, 28);
      H.text(g, S[i], cx + 46, cy + 14, 14, 500, "onSurface", { lh: 20 });
    }
  }
  {
    const f = H.sc("Sources A · compact", 0, 4460);
    H.srch(f, 16, 8, 318, "Search in Harbor Comics");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    const r = H.row(f, "source and sections", 16, 76, 600, 32, true);
    H.chip(r, "Harbor Comics", "in", "down");
    ["Popular", "Just updated", "New"].forEach((l) => H.chip(r, l));
    covers(f, 16, 124, 2, 3, 108, 17, 1);
    H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.32 });
    const b = H.box(f, "sources sheet", 0, 220, 390, 624, "surfaceContainerLow", [28, 28, 0, 0]);
    H.rect(b, "drag handle", 179, 16, 32, 4, "onSurfaceVariant", 2);
    H.srch(b, 16, 36, 358, "Find a source");
    H.text(b, "Pinned", 24, 108, 14, 600, "primary", { lh: 20 });
    [0, 2, 3, 6].forEach((i, k) => line(b, 8, 132 + k * 48, 374, i, { on: !k, pin: true }));
    H.text(b, "A to Z", 24, 336, 14, 600, "primary", { lh: 20 });
    LETTERS.filter((i) => i !== 6)
      .slice(0, 5)
      .forEach((i, k) => line(b, 8, 360 + k * 48, 374, i));
  }
  {
    const f = H.sc("Sources B · compact", 1360, 4460);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "har", 56, 20, 16, 400, "onSurface", { lh: 24 });
    H.rect(f, "cursor", 80, 22, 2, 20, "primary");
    H.icon(f, "x", 350, 20, 24, "onSurfaceVariant");
    H.rect(f, "divider", 0, 64, 390, 1, "outlineVariant");
    H.text(f, "Go to source", 24, 80, 14, 600, "primary", { lh: 20 });
    [0, 25].forEach((i, k) => line(f, 8, 104 + k * 56, 374, i, { h: 56 }));
    H.text(f, "Search “har” in", 24, 232, 14, 600, "primary", { lh: 20 });
    [
      ["search", "All 28 sources"],
      [0, "Harbor Comics"],
      [2, "Paper Press"],
      [3, "Lantern Scans"],
    ].forEach(([i, t], k) => {
      if (typeof i === "string") H.icon(f, i, 22, 272, 24, "onSurfaceVariant");
      else icon(f, i, 20, 270 + k * 56, 28);
      H.text(f, t, 60, 274 + k * 56, 14, 500, "onSurface", { lh: 20 });
    });
  }
  {
    const f = H.sc("Sources C · compact", 2720, 4460);
    H.srch(f, 16, 8, 318, "Search in Harbor Comics");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    const t = H.box(f, "source tabs", 0, 72, 390, 48, null);
    H.text(t, "Home", 16, 14, 14, 600, "onSurfaceVariant", { lh: 20 });
    icon(t, 0, 76, 13, 22);
    H.text(t, "Harbor Comics", 106, 14, 14, 600, "primary", { lh: 20 });
    H.rect(t, "indicator", 76, 45, 126, 3, "primary", [3, 3, 0, 0]);
    icon(t, 2, 224, 13, 22);
    H.text(t, "Paper Pr", 254, 14, 14, 600, "onSurfaceVariant", { lh: 20 });
    H.rect(t, "all sources", 326, 0, 64, 47, "surface");
    H.icon(t, "grid", 346, 12, 24, "primary");
    H.rect(t, "divider", 0, 47, 390, 1, "outlineVariant");
    sections(f, 16, 132, 600);
    covers(f, 16, 180, 3, 3, 108, 17, 1);
    H.nav(f, true, 2);
  }
}
