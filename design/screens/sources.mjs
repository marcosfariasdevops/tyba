// One work, several sources: the work page, its sources, adding one, joining two works and related works
export function sources(H, penpot) {
  const P = H.P;
  Object.assign(H.I, {
    folder: "M4 6h6l2 2h8v11H4z",
    drag: "M5 9h14M5 15h14",
    link: "M9 15l6-6M10 6l2-2a4 4 0 0 1 6 6l-2 2M14 18l-2 2a4 4 0 0 1-6-6l2-2",
  });
  const stroke = (s, c, w) => {
    s.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "inner", strokeStyle: "solid" }];
    s.token = { ...s.token, strokeColor: "color." + c };
    return s;
  };
  const T = "The Tidewatch Tapes";
  const SRC = [
    ["My server", "Seasons 1 and 2 · 7 episodes", P[2]],
    ["Harbor Shows", "Seasons 1 to 3 and specials · 13 episodes", P[8]],
  ];
  const mark = (p, x, y, name, art, s = 40) => {
    H.rect(p, "source icon", x, y, s, s, art, s / 2);
    H.text(p, name[0], x, y + s / 2 - 10, 14, 600, "#FFFFFF", { w: s, lh: 20, align: "center" });
  };
  const done = (c) => {
    H.rect(c, "done", 6, 6, 24, 24, { c: "#000000", o: 0.78 }, 12);
    H.icon(c, "check", 10, 10, 16, "primary");
  };
  const shelf = (p, x, y, w, sel) =>
    [
      ["Season 1", "Watched", P[0]],
      ["Season 2", "1 of 4", P[2]],
      ["Season 3", "4 episodes", P[5]],
      ["Specials", "1 episode", P[1]],
    ].forEach((g, i) => {
      const c = H.box(p, "group/" + g[0], x + i * (w + 16), y, w, w * 1.5 + 44, null);
      const a = H.rect(c, "cover", 0, 0, w, w * 1.5, g[2], 12);
      if (i === sel) stroke(a, "primary", 3);
      if (!i) done(c);
      H.text(c, g[0], 0, w * 1.5 + 6, 14, 500, i === sel ? "primary" : "onSurface", { lh: 20 });
      H.text(c, g[1], 0, w * 1.5 + 26, 12, 400, "onSurfaceVariant", { lh: 16 });
    });
  const chips = (p, x, y, w, sel = 0) => {
    const r = H.row(p, "source filter", x, y, w, 32, true);
    ["All sources", "My server", "Harbor Shows"].forEach((c, i) => H.chip(r, c, i === sel ? "in" : undefined));
  };
  // title, where it is, state
  const EP = [
    ["1. The first reel is blank", "My server +1", { done: 1 }],
    ["2. Low water", "11 min left · My server +1", { v: 0.52, on: 1 }],
    ["3. Someone else’s voice", "My server +1"],
    ["4. The harbor master", "New · Harbor Shows"],
  ];
  const card = (p, x, y, w, i) => {
    const [title, meta, o = {}] = EP[i],
      h = Math.round(w / 1.7778),
      c = H.box(p, "episode/" + title, x, y, w, h + 52, null);
    H.rect(c, "art", 0, 0, w, h, P[(i * 3 + 2) % 10], 12);
    H.badge(c, "24:00", w - 6, 6, true);
    if (o.done) done(c);
    if (o.v) H.prog(c, 8, h - 10, w - 16, o.v);
    H.text(c, title, 0, h + 8, 14, 500, o.on ? "primary" : "onSurface", { w: w - 24, lh: 20 });
    H.text(c, meta, 0, h + 30, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(c, "more", w - 20, h + 8, 20, "onSurfaceVariant");
  };
  const row = (p, y, i) => {
    const [title, meta, o = {}] = EP[i],
      r = H.box(p, "episode/" + title, 16, y, 358, 80, null);
    H.rect(r, "thumbnail", 0, 0, 142, 80, P[(i * 3 + 2) % 10], 12);
    H.badge(r, "24:00", 136, 6, true);
    if (o.done) done(r);
    if (o.v) H.prog(r, 8, 70, 126, o.v);
    H.text(r, title, 154, 12, 14, 500, o.on ? "primary" : "onSurface", { w: 172, lh: 20 });
    H.text(r, meta, 154, 54, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", 334, 28, 24, "onSurfaceVariant");
  };
  const sourceRow = (p, x, y, w, i, o = {}) => {
    const d = SRC[i],
      r = H.box(p, "source/" + d[0], x, y, w, 64, o.fill || "surfaceContainer", 16);
    let tx = 12;
    if (o.drag) {
      H.icon(r, "drag", 12, 20, 24, "onSurfaceVariant");
      tx = 48;
    }
    mark(r, tx, 12, d[0], d[2]);
    H.text(r, d[0] + (i ? "" : " · preferred"), tx + 52, 12, 14, 500, "onSurface", { lh: 20 });
    H.text(r, o.short ? (i ? "13 episodes" : "7 episodes") : d[1], tx + 52, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (o.more !== false) H.icon(r, "more", w - 36, 20, 24, "onSurfaceVariant");
  };
  const related = (p, x, y, w) =>
    [
      ["Comic", "24 chapters", P[4]],
      ["Book", "Saved · 42%", P[6]],
    ].forEach((d, i) => {
      const half = (w - 8) / 2,
        c = H.box(p, "related/" + d[0], x + i * (half + 8), y, half, 80, "surfaceContainer", 16);
      H.rect(c, "cover", 8, 8, 42, 64, d[2], 8);
      H.text(c, d[0], 60, 20, 14, 500, "onSurface", { lh: 20 });
      H.text(c, d[1], 60, 42, 12, 400, "onSurfaceVariant", { lh: 16 });
    });
  const side = (f) => {
    const s = H.pane(f, "supporting pane");
    H.fade(s, 344, 320, P[2][0]);
    H.rect(s, "cover", 108, 20, 128, 192, P[2], 16);
    H.text(s, T, 16, 224, 24, 600, "onSurface", { w: 312, lh: 32, align: "center" });
    H.text(s, "Series · 2021 · Ongoing · 2 sources", 16, 260, 12, 400, "onSurfaceVariant", { w: 312, lh: 16, align: "center" });
    H.btn(s, "Continue · S2 E2, 12:30", 16, 288, 312, 56, "primary", "onPrimary", "play");
    H.btn(s, "Watching", 16, 352, 152, 48, "secondaryContainer", "onSecondaryContainer", "save");
    H.btn(s, "Following", 176, 352, 152, 48, "secondaryContainer", "onSecondaryContainer", "check");
    H.text(s, "Sources", 16, 418, 14, 600, "primary", { lh: 20 });
    sourceRow(s, 16, 444, 312, 0, { short: true });
    sourceRow(s, 16, 512, 312, 1, { short: true });
    H.btn(s, "Add source", 16, 584, 312, 40, null, "primary", "plus");
    H.text(s, "Related", 16, 640, 14, 600, "primary", { lh: 20 });
    related(s, 16, 668, 312);
  };
  const work = (name, x, y) => {
    const [f, m] = H.main(name, x, y, 1, P[2][0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    shelf(m, 24, 64, 88, 1);
    H.text(m, "Season 2", 24, 256, 22, 600, "onSurface", { lh: 28 });
    H.text(m, "Episodes 1–4 · 1 of 4 watched", 24, 286, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.btn(m, "Organize", 504, 260, 120, 40, null, "primary", "folder");
    H.btn(m, "Download season", 624, 260, 176, 40, null, "primary", "dl");
    chips(m, 24, 320, 776);
    EP.forEach((d, i) => card(m, 24 + (i % 3) * 264, 368 + Math.floor(i / 3) * 212, 248, i));
    side(f);
    return f;
  };
  const head = (f, tab) => {
    H.fade(f, 390, 320, P[2][0]);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.icon(f, "dl", 302, 20, 24, "onSurface");
    H.icon(f, "more", 350, 20, 24, "onSurface");
    H.rect(f, "cover", 16, 60, 112, 160, P[2], 12);
    H.text(f, T, 144, 60, 24, 600, "onSurface", { w: 232, lh: 30 });
    H.text(f, "Series · Ongoing", 144, 128, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.btn(f, "2 sources", 144, 154, 128, 32, "surfaceContainerHigh", "onSurface", "link");
    H.text(f, "5 of 13 episodes", 144, 196, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.prog(f, 144, 216, 230, 0.38);
    H.btn(f, "Continue · S2 E2, 12:30", 16, 236, 358, 56, "primary", "onPrimary", "play");
    H.btn(f, "Watching", 16, 300, 147, 48, "secondaryContainer", "onSecondaryContainer", "save");
    H.btn(f, "Following", 171, 300, 147, 48, "secondaryContainer", "onSecondaryContainer", "check");
    H.ib(f, "bell", 326, 300, "surfaceContainerHigh");
    H.ptabs(f, 356, 390, ["Episodes", "About"], tab);
  };
  const phone = (name, x, y) => {
    const f = H.sc(name, x, y);
    head(f, 0);
    shelf(f, 16, 420, 72, 1);
    H.text(f, "Season 2", 16, 586, 20, 600, "onSurface", { lh: 28 });
    H.tools(f, 374, 588, ["search", "sort", "more"]);
    chips(f, 16, 622, 374);
    row(f, 668, 0);
    H.nav(f, true, 1);
    return f;
  };
  const scrim = (f, w, h) => H.rect(f, "scrim", 0, 0, w, h, { c: "#000000", o: 0.6 });
  const sheet = (f, h, title, sub) => {
    scrim(f, 390, 844);
    const s = H.box(f, "bottom sheet", 0, 844 - h, 390, h, "surfaceContainerLow", [28, 28, 0, 0]);
    H.rect(s, "drag handle", 179, 12, 32, 4, "onSurfaceVariant", 2);
    H.text(s, title, 24, 32, 22, 600, "onSurface", { w: 342, lh: 28 });
    if (sub) H.text(s, sub, 24, 64, 14, 400, "onSurfaceVariant", { w: 342, lh: 20 });
    return s;
  };
  const dialog = (f, w, h, title, sub) => {
    const fw = f.width,
      fh = f.height;
    scrim(f, fw, fh);
    const d = H.box(f, "dialog", (fw - w) / 2, (fh - h) / 2, w, h, "surfaceContainerHigh", 28);
    H.text(d, title, 24, 24, 24, 600, "onSurface", { w: w - 48, lh: 32 });
    if (sub) H.text(d, sub, 24, 64, 14, 400, "onSurfaceVariant", { w: w - 48, lh: 20 });
    return d;
  };
  const actions = (d, w, h, no, yes) => {
    H.btn(d, no, w - 24 - 120 - 8 - 130, h - 64, 130, 40, null, "primary");
    H.btn(d, yes, w - 24 - 120, h - 64, 120, 40, "primary", "onPrimary");
  };

  // 1. The work page
  work("Sources 1 Work · expanded", 0, 0);
  phone("Sources 1 Work · compact", 1360, 0);

  // 2. Which source an episode plays from
  {
    const f = phone("Sources 2 Watch in · compact", 1830, 0);
    const s = sheet(f, 356, "Watch in", "4. The harbor master · Season 2");
    const opt = (y, name, art, meta, state) => {
      const r = H.box(s, "option/" + name, 16, y, 358, 72, state === "on" ? "secondaryContainer" : "surfaceContainer", 16);
      mark(r, 12, 16, name, art);
      H.text(r, name, 64, 16, 14, 500, state === "off" ? "outline" : "onSurface", { lh: 20 });
      H.text(r, meta, 64, 40, 12, 400, state === "off" ? "outline" : "onSurfaceVariant", { lh: 16 });
      if (state === "on") H.icon(r, "check", 322, 24, 24, "primary");
    };
    opt(100, "Harbor Shows", P[8], "English · 1080p", "on");
    opt(180, "My server", P[2], "Not there yet", "off");
    H.text(s, "Your preferred source plays when it has the episode.", 24, 276, 12, 400, "onSurfaceVariant", { w: 342, lh: 16 });
  }

  // 3. The sources of a work
  {
    const f = phone("Sources 3 Sources · compact", 2300, 0);
    const s = sheet(f, 372, "Sources", "Drag to choose which one plays first.");
    sourceRow(s, 16, 100, 358, 0, { drag: true, short: true });
    sourceRow(s, 16, 172, 358, 1, { drag: true, short: true });
    H.btn(s, "Add source", 16, 252, 358, 48, "secondaryContainer", "onSecondaryContainer", "plus");
  }
  {
    const f = work("Sources 3 Source menu · expanded", 2770, 0);
    const menu = H.box(f, "menu", 1004, 556, 248, 168, "surfaceContainerHighest", 12);
    [
      ["check", "Play from here first"],
      ["right", "Open in Harbor Shows"],
      ["sort", "Match episodes"],
      ["x", "Remove from this work"],
    ].forEach(([i, t], k) => {
      H.icon(menu, i, 12, 16 + k * 40, 20, k === 3 ? "error" : "onSurfaceVariant");
      H.text(menu, t, 44, 16 + k * 40, 14, 500, k === 3 ? "error" : "onSurface", { lh: 20 });
    });
  }

  // 4. Add a source: search the installed ones for the title
  const RES = [
    ["The Tidewatch Tapes", "Harbor Shows · 2021 · 13 episodes", P[2], "Harbor Shows"],
    ["Tidewatch Tapes", "Pier Archive · 2021 · 8 episodes", P[3], "Pier Archive"],
    ["The Tidewatch Tapes: Extras", "Fake Tube · 12 videos", P[9], "Fake Tube"],
  ];
  const results = (p, y, w) =>
    RES.forEach((d, i) => {
      const r = H.box(p, "result/" + d[3], 16, y + i * 104, w, 96, "surfaceContainer", 16);
      H.rect(r, "cover", 12, 8, 54, 80, d[2], 8);
      H.text(r, d[0], 78, 20, 14, 500, "onSurface", { w: w - 180, lh: 20 });
      H.text(r, d[1], 78, 64, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.btn(r, "Add", w - 84, 16, 72, 40, i ? "secondaryContainer" : "primary", i ? "onSecondaryContainer" : "onPrimary");
    });
  {
    const f = H.sc("Sources 4 Add source · compact", 0, 900);
    H.icon(f, "back", 16, 24, 24, "onSurface");
    H.srch(f, 56, 8, 318, "The Tidewatch Tapes");
    const r = H.row(f, "where", 16, 76, 374, 32, true);
    ["All sources", "Video only"].forEach((c, i) => H.chip(r, c, i ? undefined : "in"));
    results(f, 124, 358);
  }
  {
    const f = work("Sources 4 Add source · expanded", 470, 900);
    const d = dialog(f, 560, 512, "Add a source", "Pick the result that is this same work.");
    H.srch(d, 24, 100, 512, "The Tidewatch Tapes");
    const l = H.box(d, "results", 8, 172, 544, 304, null);
    results(l, 0, 512);
  }

  // 5. Check how the episodes match before joining
  const match = (p, y, w) =>
    [
      ["Season 1", "4 of 4 match", 0],
      ["Season 2", "3 match · 1 only in Harbor Shows", 0],
      ["Season 3", "Only in Harbor Shows", 0],
      ["Specials", "1 could not be placed", 1],
    ].forEach((d, i) => {
      const r = H.box(p, "match/" + d[0], 24, y + i * 60, w, 56, d[2] ? "errorContainer" : "surfaceContainer", 12);
      H.text(r, d[0], 16, 8, 14, 500, d[2] ? "onErrorContainer" : "onSurface", { lh: 20 });
      H.text(r, d[1], 16, 30, 12, 400, d[2] ? "onErrorContainer" : "onSurfaceVariant", { lh: 16 });
      H.icon(r, d[2] ? "right" : "check", w - 36, 16, 24, d[2] ? "onErrorContainer" : "primary");
    });
  {
    const f = work("Sources 5 Match episodes · expanded", 1830, 900);
    const d = dialog(f, 480, 424, "Add Harbor Shows", "Episodes are matched by season and number.");
    match(d, 100, 432);
    actions(d, 480, 424, "Cancel", "Add source");
  }
  {
    const f = phone("Sources 5 Match episodes · compact", 1360, 900);
    const s = sheet(f, 436, "Add Harbor Shows", "Episodes are matched by season and number.");
    match(s, 100, 342);
    H.btn(s, "Cancel", 24, 364, 120, 48, null, "primary");
    H.btn(s, "Add source", 152, 364, 214, 48, "primary", "onPrimary");
  }

  // 6. Asked when saving something that looks like a saved work
  const same = (d, w) => {
    [
      ["In your library", "My server · 7 episodes", P[2]],
      ["Adding now", "Harbor Shows · 13 episodes", P[8]],
    ].forEach((x, i) => {
      const half = (w - 56) / 2,
        c = H.box(d, "side/" + x[0], 24 + i * (half + 8), 100, half, 220, "surfaceContainer", 16);
      H.rect(c, "cover", (half - 88) / 2, 12, 88, 132, x[2], 8);
      H.text(c, x[0], 8, 154, 12, 600, "primary", { w: half - 16, lh: 16, align: "center" });
      H.text(c, T, 8, 172, 12, 500, "onSurface", { w: half - 16, lh: 16, align: "center" });
      H.text(c, x[1].split(" · ")[0], 8, 192, 12, 400, "onSurfaceVariant", { w: half - 16, lh: 16, align: "center" });
    });
  };
  {
    const f = work("Sources 6 Same work · expanded", 0, 1800);
    const d = dialog(f, 440, 408, "Is it the same work?", "Joined, they share progress and rating.");
    same(d, 440);
    actions(d, 440, 408, "Keep separate", "Join");
  }
  {
    const f = phone("Sources 6 Same work · compact", 1360, 1800);
    const d = dialog(f, 342, 408, "Is it the same work?", "Joined, they share progress and rating.");
    same(d, 342);
    actions(d, 342, 408, "Keep separate", "Join");
  }

  // 7. The library keeps one card per work, and other formats are linked to it
  {
    const f = H.sc("Sources 7 Library · compact", 1830, 1800);
    H.icon(f, "back", 16, 24, 24, "onSurface");
    H.srch(f, 56, 8, 278, "Search series");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    [
      [T, "5 of 13 · 2 sources", P[2], 0.38],
      ["Harbor Lights", "3 of 12", P[5], 0.25],
      ["Paper Moon Station", "1 of 12", P[4], 0.08],
      ["Static Nine", "1 of 10 · 3 sources", P[3], 0.1],
    ].forEach((d, i) => {
      const x = 16 + (i % 2) * 185,
        y = 80 + Math.floor(i / 2) * 318;
      H.card(f, x, y, 173, 0.6667, d[2], d[0], d[1], { p: d[3] });
    });
    H.nav(f, true, 1);
  }
  {
    const f = H.sc("Sources 7 About and related · compact", 2300, 1800);
    head(f, 1);
    H.text(f, "A box of tapes washes ashore, and every one of them was recorded next year.", 16, 420, 16, 400, "onSurface", { w: 358, lh: 24 });
    H.text(f, "Related", 16, 488, 14, 600, "primary", { lh: 20 });
    related(f, 16, 516, 358);
    H.text(f, "Details", 16, 616, 14, 600, "primary", { lh: 20 });
    H.facts(f, 16, 644, 358, [
      ["Studio", "Pier Nine Pictures", 1],
      ["Year", "2021"],
      ["Genres", "Mystery, Drama", 1],
    ]);
    H.nav(f, true, 1);
  }
}
