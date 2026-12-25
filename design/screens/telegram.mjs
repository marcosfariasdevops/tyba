// Telegram: connect, pick channels, the Browse entry, a channel's media view, and the viewer (milestone 36)
export function telegram(H) {
  const P = H.P;
  Object.assign(H.I, {
    stack: "M8 4h12v12H8zM4 8v12h12",
    file: "M6 3h8l4 4v14H6zM14 3v4h4",
    note: "M9 18V6l10-2v12M9 18a2.500 2.500 0 1 1-5 0a2.500 2.500 0 0 1 5 0zM19 16a2.500 2.500 0 1 1-5 0a2.500 2.500 0 0 1 5 0z",
    slides: "M4 5h16v14H4zM10 9l5 3-5 3z",
    left: "M14 7l-5 5 5 5",
    open: "M13 5h6v6M19 5l-9 9M10 5H5v14h14v-5",
    phone: "M7 3h10v18H7zM11 18h2",
  });
  const WHITE = "#FFFFFF",
    dim = (o) => ({ c: "#000000", o });
  const line = (s, c = "outlineVariant") => {
    s.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: 1, strokeAlignment: "inner", strokeStyle: "solid" }];
  };
  const tabs = (p, y, W, a, x0, sel = 0) => {
    const t = H.box(p, "tabs", 0, y, W, 48, null);
    let x = x0;
    a.forEach((l, i) => {
      const w = Math.round(l.length * 7.6) + 28;
      H.text(t, l, x, 14, 14, 600, i === sel ? "primary" : "onSurfaceVariant", { w, lh: 20, align: "center" });
      if (i === sel) H.rect(t, "indicator", x + 14, 45, w - 28, 3, "primary", [3, 3, 0, 0]);
      x += w;
    });
    H.rect(t, "divider", 0, 47, W, 1, "outlineVariant");
  };
  const chips = (p, x, y, w, a, sel) => {
    const r = H.row(p, "chips", x, y, w, 32, true);
    a.forEach((c, i) => H.chip(r, c, i === sel ? "in" : undefined));
    return r;
  };
  const KINDS = ["All", "Pictures", "Videos", "Audio", "Files"];

  // A tile: a gradient number is a picture, "m:ss" makes it a video, "+n" an album, and [icon, name] another file
  const tile = (p, x, y, s, [g, what]) => {
    const kind = Array.isArray(what) ? "file" : !what ? "picture" : what[0] === "+" ? "album" : "video";
    const t = H.box(p, "tile/" + kind, x, y, s, s, kind === "file" ? "surfaceContainerHigh" : null, 12);
    t.clipContent = true;
    if (kind === "file") {
      H.icon(t, what[0], 12, 12, 24, "primary");
      H.text(t, what[1], 12, s - 56, 12, 500, "onSurface", { w: s - 20, lh: 16 });
      H.text(t, what[2], 12, s - 22, 11, 400, "onSurfaceVariant", { lh: 14 });
      return;
    }
    H.rect(t, "thumbnail", 0, 0, s, s, P[g]);
    if (kind === "video") H.badge(t, what, s - 6, 6, true);
    if (kind === "album") {
      H.rect(t, "album badge", s - 50, 6, 44, 20, dim(0.78), 4);
      H.icon(t, "stack", s - 46, 8, 16, "onSurface");
      H.text(t, what.slice(1), s - 28, 8, 12, 600, WHITE, { w: 20, lh: 16, align: "center" });
    }
  };
  const TODAY = [
    [4, "+8"],
    [1],
    [6, "0:24"],
    [8],
    [5, "3:12"],
    [9],
    [0, ["note", "Harbor bells, take 2", "4:05"]],
  ];
  const WEEK = [
    [2, "+3"],
    [7, "0:41"],
    [3],
    [0, "12:30"],
    [0, ["file", "Tide tables 2026.epub", "2.1 MB"]],
    [8, "1:07"],
    [4],
    [6],
    [1, "+12"],
    [9, "0:18"],
    [5],
    [2],
  ];
  const mosaic = (p, x, y, cols, s, gap, items) =>
    items.forEach((d, i) => tile(p, x + (i % cols) * (s + gap), y + Math.floor(i / cols) * (s + gap), s, d));
  const day = (p, x, y, t) => H.text(p, t, x, y, 14, 600, "onSurface", { lh: 20 });

  const NAME = "Harbor Clips",
    META = "48K subscribers · Telegram";
  const ring = (a, w) => {
    a.strokes = [{ strokeColor: H.hex("surface"), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "outer", strokeStyle: "solid" }];
  };
  const channel = (name, x, sel) => {
    const [f, m] = H.main(name, x, 0, 2, "#199a78");
    tabs(m, 56, 824, ["Media", "Videos", "Series", "Books"], 10, sel);
    const s = H.pane(f, "supporting pane");
    H.fade(s, 344, 220, "#199a78");
    ring(H.rect(s, "avatar", 116, 40, 112, 112, P[8], 56), 6);
    H.text(s, NAME, 16, 168, 24, 600, "onSurface", { w: 312, lh: 32, align: "center" });
    H.text(s, META, 16, 204, 14, 400, "onSurfaceVariant", { w: 312, lh: 20, align: "center" });
    H.btn(s, "Following", 16, 244, 200, 56, "secondaryContainer", "onSecondaryContainer", "check");
    H.ib(s, "bell", 224, 248, "surfaceContainerHigh");
    H.ib(s, "more", 280, 248, "surfaceContainerHigh");
    H.text(s, "About", 16, 328, 14, 600, "primary", { lh: 20 });
    H.text(s, "What the harbor looks like, a clip or a picture at a time. Whole albums on Fridays.", 16, 354, 14, 400, "onSurface", {
      w: 312,
      lh: 20,
    });
    H.facts(s, 16, 420, 312, [
      ["Source", "Telegram"],
      ["Opens on", "Media", 1],
      ["Audience", "Mixed", 1],
      ["Your groups", "Sea", 1],
    ]);
    return m;
  };
  const phoneChannel = (name, x, sel) => {
    const f = H.sc(name, x, 900);
    H.fade(f, 390, 240, "#199a78");
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.tools(f, 374, 20, ["search", "more"]);
    H.rect(f, "avatar", 16, 60, 64, 64, P[8], 32);
    H.text(f, NAME, 96, 66, 22, 600, "onSurface", { lh: 28 });
    H.text(f, META, 96, 96, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.btn(f, "Following", 16, 140, 302, 48, "secondaryContainer", "onSecondaryContainer", "check");
    H.ib(f, "bell", 326, 140, "surfaceContainerHigh");
    tabs(f, 196, 390, ["Media", "Videos", "Series", "Books", "About"], 2, sel);
    return f;
  };
  // Grid or timeline, and the order
  const views = (p, right, y, sel) => {
    const b = H.box(p, "layout", right - 140, y, 88, 40, null, 20);
    line(b, "outline");
    H.rect(b, "selected", sel * 44, 0, 44, 40, "secondaryContainer", sel ? [4, 20, 20, 4] : [20, 4, 4, 20]);
    H.icon(b, "grid", 10, 8, 24, sel ? "onSurfaceVariant" : "onSecondaryContainer");
    H.icon(b, "list", 54, 8, 24, sel ? "onSecondaryContainer" : "onSurfaceVariant");
    H.icon(p, "sort", right - 32, y + 8, 24, "onSurface");
  };

  // 1. The media grid
  {
    const m = channel("Telegram media · expanded", 0);
    H.tools(m, 816, 20, ["search"]);
    chips(m, 24, 120, 420, KINDS, 0);
    views(m, 800, 116, 0);
    day(m, 24, 172, "Today");
    mosaic(m, 24, 200, 5, 148.8, 8, TODAY);
    day(m, 24, 526, "Last week");
    mosaic(m, 24, 554, 5, 148.8, 8, WEEK);
  }
  {
    const f = phoneChannel("Telegram media · compact", 0);
    chips(f, 16, 256, 500, KINDS, 0);
    H.rect(f, "layout bar", 0, 296, 390, 48, "surface");
    day(f, 16, 310, "Today");
    views(f, 374, 300, 0);
    mosaic(f, 16, 348, 3, 116.6, 4, TODAY.slice(0, 6));
    day(f, 16, 602, "Last week");
    mosaic(f, 16, 630, 3, 116.6, 4, WEEK.slice(0, 6));
    H.nav(f, true, 2);
  }

  // 2. The timeline: each message whole
  const msgHead = (c, w, t) => {
    H.rect(c, "avatar", 16, 14, 32, 32, P[8], 16);
    H.text(c, NAME, 60, 20, 14, 600, "onSurface", { lh: 20 });
    H.text(c, t, w - 156, 22, 12, 400, "onSurfaceVariant", { w: 100, lh: 16, align: "right" });
    H.icon(c, "more", w - 44, 18, 24, "onSurfaceVariant");
  };
  const album = (p, x, y, w, t) => {
    const c = H.box(p, "message/album", x, y, w, 360, "surfaceContainer", 16);
    msgHead(c, w, t);
    const i = w - 32,
      a = (i - 4) / 2,
      b = (i - 8) / 3;
    H.rect(c, "picture 1", 16, 60, a, 148, P[4], [12, 4, 4, 4]);
    const v = H.box(c, "video 2", 20 + a, 60, a, 148, null, [4, 12, 4, 4]);
    H.rect(v, "thumbnail", 0, 0, a, 148, P[9]);
    H.badge(v, "0:33", a - 6, 6, true);
    [2, 7, 1].forEach((g, k) => H.rect(c, "picture " + (k + 3), 16 + k * (b + 4), 212, b, 96, P[g], [4, 4, k === 2 ? 12 : 4, k ? 4 : 12]));
    H.rect(c, "rest", 16 + 2 * (b + 4), 212, b, 96, dim(0.55), [4, 4, 12, 4]);
    H.text(c, "+3", 16 + 2 * (b + 4), 248, 18, 600, WHITE, { w: b, lh: 24, align: "center" });
    H.text(c, "Friday album: the boats that came in with the fog.", 16, 324, 14, 400, "onSurface", { w: i, lh: 20 });
  };
  const clip = (p, x, y, w, h, t) => {
    const c = H.box(p, "message/video", x, y, w, h + 116, "surfaceContainer", 16);
    msgHead(c, w, t);
    H.rect(c, "thumbnail", 16, 60, w - 32, h, P[6], 12);
    H.badge(c, "0:24", w - 22, 66, true);
    H.rect(c, "play", w / 2 - 28, 60 + h / 2 - 28, 56, 56, dim(0.55), 28);
    H.icon(c, "play", w / 2 - 12, 60 + h / 2 - 12, 24, "onSurface");
    H.text(c, "First light, no wind.", 16, h + 76, 14, 400, "onSurface", { lh: 20 });
  };
  {
    const m = channel("Telegram timeline · expanded", 1360);
    H.tools(m, 816, 20, ["search"]);
    chips(m, 24, 120, 420, KINDS, 0);
    views(m, 800, 116, 1);
    day(m, 132, 172, "Today");
    album(m, 132, 200, 560, "10:42");
    clip(m, 132, 572, 560, 315, "06:03");
  }
  {
    const f = phoneChannel("Telegram timeline · compact", 1360);
    chips(f, 16, 256, 500, KINDS, 0);
    day(f, 16, 310, "Today");
    views(f, 374, 300, 1);
    album(f, 16, 348, 358, "10:42");
    clip(f, 16, 720, 358, 201, "06:03");
    H.nav(f, true, 2);
  }

  // 3. The end of the channel, with Telegram's sponsored message
  const sponsored = (p, x, y, w) => {
    const c = H.box(p, "sponsored message", x, y, w, 148, null, 16);
    line(c);
    const l = H.box(c, "label", 16, 16, 32, 20, "tertiaryContainer", 4);
    H.text(l, "Ad", 0, 2, 12, 600, "onTertiaryContainer", { w: 32, lh: 16, align: "center" });
    H.text(c, "Shown by Telegram", 56, 18, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(c, "info", w - 80, 14, 24, "onSurfaceVariant");
    H.icon(c, "more", w - 40, 14, 24, "onSurfaceVariant");
    H.text(c, "Paper Press", 16, 48, 14, 600, "onSurface", { lh: 20 });
    H.text(c, "Small books about the sea, posted weekly.", 16, 70, 14, 400, "onSurfaceVariant", { w: w - 32, lh: 20 });
    H.btn(c, "View channel", 16, 98, 148, 40, "surfaceContainerHigh", "onSurface", "open");
  };
  const FIRST = WEEK.slice(5).concat(WEEK.slice(0, 5));
  {
    const m = channel("Telegram media, end · expanded", 2720);
    H.tools(m, 816, 20, ["search"]);
    chips(m, 24, 120, 420, KINDS, 0);
    views(m, 800, 116, 0);
    day(m, 24, 172, "March 2024");
    mosaic(m, 24, 200, 5, 148.8, 8, FIRST.slice(0, 10));
    H.text(m, "This is the first message of the channel", 24, 546, 14, 400, "onSurfaceVariant", { w: 776, lh: 20, align: "center" });
    sponsored(m, 132, 590, 560);
  }
  {
    const f = phoneChannel("Telegram media, end · compact", 2720);
    chips(f, 16, 256, 500, KINDS, 0);
    day(f, 16, 310, "March 2024");
    views(f, 374, 300, 0);
    mosaic(f, 16, 348, 3, 116.6, 4, FIRST.slice(0, 3));
    H.text(f, "This is the first message of the channel", 16, 496, 12, 400, "onSurfaceVariant", { w: 358, lh: 16, align: "center" });
    sponsored(f, 16, 536, 358);
    H.nav(f, true, 2);
  }

  // 4. The viewer: pictures and videos one after the other
  // The album of eight, then the rest of the day in the grid's order
  const strip = (p, W, y, s, n, from, on) => {
    const g = [4, 9, 2, 7, 1, 3, 8, 0, 1, 6, 8, 5, 9, 2, 7, 3, 0].slice(from),
      x0 = (W - (n * (s + 6) - 6)) / 2;
    for (let i = 0; i < n; i++) {
      const r = H.rect(p, "thumbnail " + i, x0 + i * (s + 6), y, s, s, P[g[i]], 8);
      if (i === on) r.strokes = [{ strokeColor: H.hex("primary"), strokeOpacity: 1, strokeWidth: 3, strokeAlignment: "inner", strokeStyle: "solid" }];
      else r.opacity = 0.6;
    }
  };
  const viewer = (name, x, phone, video) => {
    const W = phone ? 390 : 1280,
      T = phone ? 844 : 800,
      f = H.box(null, name, x, phone ? 900 : 0, W, T, "#000000");
    f.clipContent = true;
    const h = phone ? (video ? 219 : 478) : 576,
      w = phone ? 390 : video ? 1024 : 768,
      y = phone ? (T - h) / 2 - 40 : 72;
    H.rect(f, video ? "video" : "picture", (W - w) / 2, y, w, h, video ? P[6] : P[2], phone ? 0 : 8);
    H.ib(f, "back", 8, 8, null);
    H.text(f, NAME, 64, 12, 16, 600, "onSurface", { lh: 24 });
    H.text(f, video ? "Today, 06:03" : "Today, 10:42 · 3 of 8", 64, 36, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.tools(f, W - 16, 20, ["slides", "dl", "more"]);
    const low = phone ? 700 : 664;
    if (!phone) {
      H.ib(f, "left", 24, y + h / 2 - 28, "surfaceContainerHigh", "onSurface", 56);
      H.ib(f, "right", W - 80, y + h / 2 - 28, "surfaceContainerHigh", "onSurface", 56);
    }
    if (video) {
      const c = y + h / 2;
      H.rect(f, "play", W / 2 - 32, c - 32, 64, 64, "primary", 20);
      H.icon(f, "pause", W / 2 - 12, c - 12, 24, "onPrimary");
      const bx = phone ? 16 : (W - w) / 2 + 24,
        bw = phone ? 358 : w - 48,
        by = phone ? low - 44 : y + h - 32;
      H.text(f, "0:09 / 0:24", bx, by - 28, 12, 600, "onSurface", { lh: 16 });
      H.icon(f, "vol", bx + bw - 24, by - 34, 24, "onSurface");
      H.rect(f, "track", bx, by, bw, 6, { c: "#FFFFFF", o: 0.3 }, 3);
      H.rect(f, "progress", bx, by, bw * 0.38, 6, "primary", 3);
      H.rect(f, "thumb", bx + bw * 0.38 - 2, by - 6, 4, 18, "primary", 2);
    }
    const text = video ? "First light, no wind." : "Friday album: the boats that came in with the fog.";
    const cw = phone ? 358 : 1024;
    if (video && phone) {
      H.text(f, text, 16, low - 14, 14, 400, "onSurface", { w: 358, lh: 20 });
      H.btn(f, "Open in player", 16, low + 18, 358, 40, "secondaryContainer", "onSecondaryContainer", "open");
    } else if (video) {
      H.text(f, text, 128, low + 8, 14, 400, "onSurface", { lh: 20 });
      H.btn(f, "Open in player", 128 + cw - 172, low - 2, 172, 40, "secondaryContainer", "onSecondaryContainer", "open");
    } else H.text(f, text, phone ? 16 : 128, low + 8, 14, 400, "onSurface", { w: cw, lh: 20, align: "center" });
    strip(f, W, phone ? 774 : 720, phone ? 54 : 64, phone ? 7 : 11, video ? 6 : 0, video ? 3 : 2);
  };
  viewer("Telegram viewer, picture · expanded", 4080, false, false);
  viewer("Telegram viewer, picture · compact", 4080, true, false);
  viewer("Telegram viewer, video · expanded", 5440, false, true);
  viewer("Telegram viewer, video · compact", 5440, true, true);

  // 5. Browse, with Telegram beside the content types
  const CH = [
    [NAME, "12 new", 8],
    ["Night Buses", "3 new", 9],
    ["Paper Boats", "Up to date", 1],
    ["The Bakery", "Season 2 · 1 new", 4],
    ["Fog Signals", "Up to date", 0],
    ["Dockside Radio", "5 new", 2],
  ];
  const TYPES = ["Videos", "Live", "Music", "Podcasts", "Comics", "Books", "Telegram"];
  const chan = (p, x, y, w, d) => {
    const c = H.box(p, "channel/" + d[0], x, y, w, 72, "surfaceContainer", 16);
    H.rect(c, "avatar", 12, 12, 48, 48, P[d[2]], 24);
    H.text(c, d[0], 72, 14, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], 72, 38, 12, 500, d[1] === "Up to date" ? "onSurfaceVariant" : "primary", { lh: 16 });
  };
  const head = (p, x, y, right, t, a) => {
    H.text(p, t, x, y, 18, 600, "onSurface", { lh: 24 });
    H.text(p, a, right - 140, y + 2, 14, 600, "primary", { w: 140, lh: 20, align: "right" });
  };
  const V = [
    ["First light", NAME, "0:24"],
    ["Last bus, both ways", "Night Buses", "8:40"],
    ["Folding the big one", "Paper Boats", "14:02"],
    ["S2 E5, Rye", "The Bakery", "42:10"],
  ];
  {
    const [f, m] = H.sx("Browse, Telegram · expanded", 6800, 0, 2);
    f.clipContent = true;
    H.srch(m, 24, 8, 720, "Search your 6 channels");
    H.tools(m, 1168, 24, ["tune", "more"]);
    chips(m, 24, 80, 1128, TYPES, 6);
    head(m, 24, 132, 1152, "Your channels", "Choose channels");
    CH.forEach((d, i) => chan(m, 24 + (i % 3) * 381.33, 172 + Math.floor(i / 3) * 84, 365.33, d));
    head(m, 24, 356, 1152, "New videos", "See all");
    V.forEach((d, i) => H.card(m, 24 + i * 286, 392, 270, 1.7778, P[(i * 3 + 6) % 10], d[0], d[1], { dur: d[2] }));
    head(m, 24, 612, 1152, "New pictures", "See all");
    mosaic(m, 24, 648, 8, 134, 8, [[4, "+8"], [8], [1], [9], [2, "+3"], [3], [5], [7]]);
  }
  {
    const f = H.sc("Browse, Telegram · compact", 6800, 900);
    H.srch(f, 16, 8, 318, "Search your 6 channels");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    chips(f, 16, 76, 700, ["Telegram", "Videos", "Live", "Music", "Podcasts"], 0);
    head(f, 16, 124, 374, "Your channels", "Choose channels");
    CH.slice(0, 4).forEach((d, i) => chan(f, 16, 160 + i * 80, 358, d));
    head(f, 16, 492, 374, "New videos", "See all");
    V.slice(0, 2).forEach((d, i) => H.card(f, 16 + i * 252, 528, 240, 1.7778, P[(i * 3 + 6) % 10], d[0], d[1], { dur: d[2] }));
    head(f, 16, 724, 374, "New pictures", "See all");
    H.nav(f, true, 2);
  }

  // 6. Connect an account
  const code = (p, x, y, s) => {
    const n = 25,
      u = (s - 24) / n,
      c = H.box(p, "QR code (sample)", x, y, s, s, "#FFFFFF", 16);
    const eye = (i, j) => {
      H.rect(c, "finder", 12 + i * u, 12 + j * u, 7 * u, 7 * u, "#121118", 4);
      H.rect(c, "finder", 12 + (i + 1) * u, 12 + (j + 1) * u, 5 * u, 5 * u, "#FFFFFF", 2);
      H.rect(c, "finder", 12 + (i + 2) * u, 12 + (j + 2) * u, 3 * u, 3 * u, "#121118", 2);
    };
    let v = 7;
    for (let j = 0; j < n; j++)
      for (let i = 0; i < n; i++) {
        v = (v * 73 + 41) % 1009;
        if ((i < 8 && j < 8) || (i > 16 && j < 8) || (i < 8 && j > 16)) continue;
        if (v % 5 < 2) H.rect(c, "module", 12 + i * u, 12 + j * u, u, u, "#121118");
      }
    eye(0, 0);
    eye(18, 0);
    eye(0, 18);
  };
  const FACTS = [
    ["check", "Only the channels you choose are read", "Tyba never sends messages, joins channels or marks anything as read."],
    ["lock", "The sign-in stays on this device", "It is not synced and not in backups. Sign out ends it."],
    ["shield", "Tyba is an unofficial app", "Telegram watches accounts that sign in with one more closely."],
    ["info", "Channels show Telegram's ads", "Telegram requires them, and is told when you see, open or report one. They depend on the channel."],
  ];
  const facts = (p, x, y, w, rh) =>
    FACTS.forEach((d, i) => {
      H.icon(p, d[0], x, y + i * rh + 2, 24, "primary");
      H.text(p, d[1], x + 40, y + i * rh, 14, 600, "onSurface", { w: w - 40, lh: 20 });
      H.text(p, d[2], x + 40, y + i * rh + 22, 12, 400, "onSurfaceVariant", { w: w - 40, lh: 16 });
    });
  {
    const [, m] = H.sx("Telegram connect · expanded", 8160, 0, 3);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.text(m, "Connect Telegram", 64, 18, 28, 600, "onSurface", { lh: 36 });
    facts(m, 88, 208, 420, 84);
    const c = H.box(m, "sign in", 640, 112, 448, 528, "surfaceContainer", 28);
    code(c, 104, 40, 240);
    H.text(c, "Scan with the Telegram app", 24, 304, 18, 600, "onSurface", { w: 400, lh: 24, align: "center" });
    H.text(c, "On your phone: Settings, Devices, Link Desktop Device. The code renews by itself.", 48, 336, 14, 400, "onSurfaceVariant", {
      w: 352,
      lh: 20,
      align: "center",
    });
    H.rect(c, "divider", 48, 408, 352, 1, "outlineVariant");
    H.btn(c, "Use a phone number", 48, 432, 352, 56, "secondaryContainer", "onSecondaryContainer", "phone");
  }
  {
    const f = H.sc("Telegram connect · compact", 8160, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "Connect Telegram", 56, 18, 22, 600, "onSurface", { lh: 28 });
    facts(f, 16, 80, 358, 88);
    H.text(f, "Your phone number", 16, 452, 14, 600, "primary", { lh: 20 });
    const a = H.box(f, "country", 16, 480, 104, 56, null, 8);
    line(a, "outline");
    H.text(a, "+55", 16, 16, 16, 400, "onSurface", { lh: 24 });
    H.icon(a, "down", 68, 16, 24, "onSurfaceVariant");
    const b = H.box(f, "number", 128, 480, 246, 56, null, 8);
    b.strokes = [{ strokeColor: H.hex("primary"), strokeOpacity: 1, strokeWidth: 2, strokeAlignment: "inner", strokeStyle: "solid" }];
    H.text(b, "Phone number", 16, 16, 16, 400, "onSurfaceVariant", { lh: 24 });
    H.text(f, "Telegram sends a code to your other devices.", 16, 544, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.btn(f, "Send code", 16, 688, 358, 56, "primary", "onPrimary");
    H.btn(f, "Show a QR code instead", 16, 756, 358, 48, "surfaceContainerHigh", "onSurface");
  }

  // 7. Choose the channels
  const PICK = [
    [NAME, "48K subscribers", 8, "Automatic", "Mixed", "in"],
    ["The Bakery", "210K subscribers", 4, "Video", "General", "in"],
    ["Paper Press", "9K subscribers", 7, "Comics", "Mixed"],
    ["Dockside Radio", "31K subscribers", 2],
    ["Fog Signals", "1.2K subscribers", 0],
    ["Night Buses", "18K subscribers", 9],
    ["Paper Boats", "5K subscribers", 1],
  ];
  const picks = (p, x, y, w, phone) => {
    PICK.forEach((d) => {
      const on = Boolean(d[3]),
        h = on && phone ? 116 : 72,
        c = H.box(p, "channel/" + d[0], x, y, w, h, "surfaceContainer", 16);
      H.rect(c, "avatar", 12, 12, 48, 48, P[d[2]], 24);
      H.text(c, d[0], 72, 14, 14, 600, "onSurface", { lh: 20 });
      H.text(c, d[1], 72, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.sw(c, w - 68, 20, on);
      if (on) {
        const r = H.row(c, "options", phone ? 12 : w - 424, phone ? 72 : 20, 334, 32, true);
        if (!phone) r.flex.justifyContent = "end";
        H.chip(r, "Series", d[5]);
        H.chip(r, d[3], undefined, "down");
        H.chip(r, d[4], undefined, "down");
      }
      y += h + 8;
    });
  };
  {
    const [, m] = H.sx("Telegram channels · expanded", 9520, 0, 3);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.text(m, "Choose channels", 64, 18, 28, 600, "onSurface", { lh: 36 });
    H.srch(m, 228, 72, 720, "Search your 24 channels");
    H.text(m, "3 chosen. Only these appear in Tyba.", 228, 144, 14, 500, "onSurfaceVariant", { lh: 20 });
    picks(m, 228, 176, 720, false);
  }
  {
    const f = H.sc("Telegram channels · compact", 9520, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "Choose channels", 56, 18, 22, 600, "onSurface", { lh: 28 });
    H.srch(f, 16, 64, 358, "Search your 24 channels");
    H.text(f, "3 chosen. Only these appear in Tyba.", 16, 132, 14, 500, "onSurfaceVariant", { lh: 20 });
    picks(f, 16, 164, 358, true);
  }

  // 8. The rest of the sign-in: the code, a wrong code, the two-step password
  const field = (p, x, y, w, label, value, o = {}) => {
    const b = H.box(p, "field/" + label, x, y, w, 56, null, 8);
    b.strokes = [
      { strokeColor: H.hex(o.error ? "error" : "primary"), strokeOpacity: 1, strokeWidth: 2, strokeAlignment: "inner", strokeStyle: "solid" },
    ];
    H.text(b, value || label, 16, 16, 16, 400, value ? "onSurface" : "onSurfaceVariant", { lh: 24 });
    if (o.icon) H.icon(b, o.icon, w - 40, 16, 24, "onSurfaceVariant");
    if (value) H.text(p, label, x, y - 24, 12, 600, o.error ? "error" : "primary", { lh: 16 });
    H.text(p, o.note, x, y + 62, 12, 400, o.error ? "error" : "onSurfaceVariant", { w, lh: 16 });
  };
  const STEPS = [
    [
      "Telegram code",
      "Enter the code",
      "Telegram sent it to the app on your other devices, +55 11 90000-0000.",
      ["Code", "48 2", { note: "5 digits" }],
      "Continue",
      "Send it by SMS",
    ],
    [
      "Telegram code, wrong",
      "Enter the code",
      "Telegram sent it to the app on your other devices, +55 11 90000-0000.",
      ["Code", "48 213", { error: true, note: "That code is not right. Check it and try again." }],
      "Continue",
      "Send it by SMS",
    ],
    [
      "Telegram password",
      "Two-step password",
      "Your account asks for the password you made in Telegram. It is not your phone's PIN.",
      ["Password", "••••••••", { icon: "eye", note: "Hint: first boat" }],
      "Sign in",
      "I forgot it",
    ],
  ];
  STEPS.forEach(([name, title, text, fd, go, other], k) => {
    const X = 10880 + k * 1360;
    {
      const [, m] = H.sx(name + " · expanded", X, 0, 3);
      H.icon(m, "back", 24, 24, 24, "onSurface");
      H.text(m, "Connect Telegram", 64, 18, 28, 600, "onSurface", { lh: 36 });
      const c = H.box(m, "sign in", 364, 176, 448, 392, "surfaceContainer", 28);
      H.text(c, title, 40, 40, 22, 600, "onSurface", { lh: 28 });
      H.text(c, text, 40, 76, 14, 400, "onSurfaceVariant", { w: 368, lh: 20 });
      field(c, 40, 156, 368, ...fd);
      H.btn(c, go, 40, 256, 368, 56, "primary", "onPrimary");
      H.btn(c, other, 40, 320, 368, 48, null, "primary");
    }
    {
      const f = H.sc(name + " · compact", X, 900);
      H.icon(f, "back", 16, 20, 24, "onSurface");
      H.text(f, title, 56, 18, 22, 600, "onSurface", { lh: 28 });
      H.text(f, text, 16, 72, 14, 400, "onSurfaceVariant", { w: 358, lh: 20 });
      field(f, 16, 156, 358, ...fd);
      H.btn(f, go, 16, 688, 358, 56, "primary", "onPrimary");
      H.btn(f, other, 16, 756, 358, 48, null, "primary");
    }
  });

  // 9. The account in Settings, once connected
  const group = (p, x, y, w, rows) =>
    rows.forEach(([t, d, end], i) => {
      const first = i === 0,
        last = i === rows.length - 1;
      const c = H.box(p, "setting/" + t, x, y + i * 74, w, 72, "surfaceContainer", [first ? 20 : 4, first ? 20 : 4, last ? 20 : 4, last ? 20 : 4]);
      H.text(c, t, 20, 14, 16, 500, end === "out" ? "error" : "onSurface", { lh: 24 });
      H.text(c, d, 20, 40, 12, 400, "onSurfaceVariant", { lh: 16 });
      if (end === "go") H.icon(c, "right", w - 44, 24, 24, "onSurfaceVariant");
    });
  const account = (p, x, y, w) => {
    const c = H.box(p, "account", x, y, w, 88, "surfaceContainer", 20);
    H.rect(c, "avatar", 16, 16, 56, 56, P[5], 28);
    H.text(c, "Robin Pier", 88, 20, 16, 600, "onSurface", { lh: 24 });
    H.text(c, "Connected on this device only", 88, 46, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.text(p, "Channels", x, y + 112, 14, 600, "primary", { lh: 20 });
    group(p, x, y + 140, w, [
      ["Choose channels", "3 of 24", "go"],
      ["Temporary files", "412 MB of 2 GB", "go"],
    ]);
    H.text(p, "Account", x, y + 312, 14, 600, "primary", { lh: 20 });
    group(p, x, y + 340, w, [
      ["What Tyba reads and keeps", "Privacy, ads and the unofficial app", "go"],
      ["Sign out", "Ends the session. Downloads and follows stay", "out"],
    ]);
  };
  {
    const [, m] = H.sx("Telegram account · expanded", 14960, 0, 3);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.text(m, "Telegram", 64, 18, 28, 600, "onSurface", { lh: 36 });
    account(m, 228, 88, 720);
  }
  {
    const f = H.sc("Telegram account · compact", 14960, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "Telegram", 56, 18, 22, 600, "onSurface", { lh: 28 });
    account(f, 16, 72, 358);
  }

  // 10. Nothing to show, and no access
  const nothing = (p, x, y, w, icon, t, d, act, actIcon) => {
    H.rect(p, "icon bg", x + w / 2 - 40, y, 80, 80, "surfaceContainerHigh", 28);
    H.icon(p, icon, x + w / 2 - 16, y + 24, 32, "primary");
    H.text(p, t, x, y + 100, 18, 600, "onSurface", { w, lh: 24, align: "center" });
    H.text(p, d, x + w / 2 - 160, y + 132, 14, 400, "onSurfaceVariant", { w: 320, lh: 20, align: "center" });
    if (act) H.btn(p, act, x + w / 2 - 100, y + 196, 200, 48, "secondaryContainer", "onSecondaryContainer", actIcon);
  };
  const NONE = ["subs", "No channels in this account", "Follow a channel in Telegram, then come back and choose it here.", "Check again", "ref"];
  {
    const [, m] = H.sx("Telegram channels, empty · expanded", 16320, 0, 3);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.text(m, "Choose channels", 64, 18, 28, 600, "onSurface", { lh: 36 });
    nothing(m, 228, 244, 720, ...NONE);
  }
  {
    const f = H.sc("Telegram channels, empty · compact", 16320, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "Choose channels", 56, 18, 22, 600, "onSurface", { lh: 28 });
    nothing(f, 16, 264, 358, ...NONE);
  }
  const BARE = ["stack", "Nothing to see yet", "This channel has only text so far. New pictures and videos appear here."];
  {
    const m = channel("Telegram media, empty · expanded", 17680);
    H.tools(m, 816, 20, ["search"]);
    nothing(m, 24, 264, 776, ...BARE);
  }
  {
    const f = phoneChannel("Telegram media, empty · compact", 17680);
    nothing(f, 16, 372, 358, ...BARE);
    H.nav(f, true, 2);
  }
  const LOST = ["lock", "This channel is closed to you", "You left it, or it became private. What you downloaded is still in Library.", "Open Downloads", "dl"];
  {
    const m = channel("Telegram media, no access · expanded", 19040);
    H.tools(m, 816, 20, ["search"]);
    nothing(m, 24, 264, 776, ...LOST);
  }
  {
    const f = phoneChannel("Telegram media, no access · compact", 19040);
    nothing(f, 16, 372, 358, ...LOST);
    H.nav(f, true, 2);
  }

  // 11. The viewer past the last item
  const ended = (name, x, phone) => {
    const W = phone ? 390 : 1280,
      f = H.box(null, name, x, phone ? 900 : 0, W, phone ? 844 : 800, "#000000");
    f.clipContent = true;
    H.ib(f, "back", 8, 8, null);
    H.text(f, NAME, 64, 20, 16, 600, "onSurface", { lh: 24 });
    if (!phone) H.ib(f, "left", 24, 332, "surfaceContainerHigh", "onSurface", 56);
    const y = phone ? 220 : 180;
    nothing(f, 0, y, W, "check", "You have seen it all", "This was the first message of the channel.", "Back to the channel", "grid");
    sponsored(f, phone ? 16 : 360, y + 284, phone ? 358 : 560);
  };
  ended("Telegram viewer, end · expanded", 20400, false);
  ended("Telegram viewer, end · compact", 20400, true);

  // 12. The person's own API key, asked for once, before the sign-in
  const GUIDE = [
    ["Open my.telegram.org", "Sign in with your phone number. The code arrives in your Telegram app."],
    ["Choose API development tools", "Already made a key there? Use the same one. Each number has only one."],
    ["Fill in the short form", "Any title without the word Telegram, a short name of letters and digits, and Desktop."],
    ["Copy the two values here", "They are called api_id and api_hash."],
  ];
  const guide = (p, x, y, w, rh) =>
    GUIDE.forEach(([t, d], i) => {
      H.rect(p, "step", x, y + i * rh, 32, 32, "secondaryContainer", 16);
      H.text(p, String(i + 1), x, y + i * rh + 6, 14, 600, "onSecondaryContainer", { w: 32, lh: 20, align: "center" });
      H.text(p, t, x + 48, y + i * rh, 14, 600, "onSurface", { w: w - 48, lh: 20 });
      H.text(p, d, x + 48, y + i * rh + 22, 12, 400, "onSurfaceVariant", { w: w - 48, lh: 16 });
    });
  const keyField = (p, x, y, w, label, value, note, icon, error) => {
    const b = H.box(p, "field/" + label, x, y + 24, w, 56, null, 8);
    line(b, error ? "error" : "outline");
    H.text(p, label, x, y, 12, 600, error ? "error" : "primary", { lh: 16 });
    H.text(b, value || "Paste it here", 16, 16, 16, 400, value ? "onSurface" : "onSurfaceVariant", { lh: 24 });
    H.icon(b, icon, w - 40, 16, 24, "onSurfaceVariant");
    H.text(p, note, x, y + 86, 12, 400, error ? "error" : "onSurfaceVariant", { w, lh: 16 });
  };
  H.I.paste = "M8 5H5v16h14V5h-3M9 3h6v4H9z";
  H.I.key = "M9 11a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 12l8-8M16 8l3 3";
  const keyForm = (p, x, y, w, state) => {
    const bad = state === "rejected";
    keyField(p, x, y, w, "api_id", bad ? "20481234" : "", "Only digits", "paste");
    const hash = bad ? "Telegram did not accept this pair. Copy both values again." : "32 letters and digits. Treat it like a password.";
    keyField(p, x, y + 116, w, "api_hash", bad ? "••••••••••••••••" : "", hash, bad ? "eye" : "paste", bad);
  };
  const ABOUT = "Tyba uses the Telegram API but is not an official app. The key is yours: it stays on this device, locked, and never syncs.";
  const TROUBLE = [
    ["Turn off the VPN and the ad blocker", "The site often refuses a connection from another country than your number."],
    ["Change the title and the short name", "No spaces or symbols in the short name, 5 to 32 characters."],
    ["Try another browser, or later", "New accounts may have to wait a few days."],
  ];
  const trouble = (p, x, y, w) => {
    const c = H.box(p, "help", x, y, w, 296, "surfaceContainerHigh", 20);
    H.text(c, "If the site only says ERROR", 20, 20, 16, 600, "onSurface", { lh: 24 });
    H.icon(c, "x", w - 44, 20, 24, "onSurfaceVariant");
    TROUBLE.forEach(([t, d], i) => {
      H.text(c, t, 20, 60 + i * 76, 14, 600, "onSurface", { w: w - 40, lh: 20 });
      H.text(c, d, 20, 82 + i * 76, 12, 400, "onSurfaceVariant", { w: w - 40, lh: 16 });
    });
  };
  [
    ["Telegram key", ""],
    ["Telegram key, rejected", "rejected"],
    ["Telegram key, help", "help"],
  ].forEach(([name, state], k) => {
    const X = 21760 + k * 1360;
    {
      const [, m] = H.sx(name + " · expanded", X, 0, 3);
      H.icon(m, "back", 24, 24, 24, "onSurface");
      H.text(m, "Connect Telegram", 64, 18, 28, 600, "onSurface", { lh: 36 });
      H.text(m, "First, your own Telegram key", 88, 112, 22, 600, "onSurface", { lh: 28 });
      H.text(m, "You do this once. It is free.", 88, 146, 14, 400, "onSurfaceVariant", { lh: 20 });
      if (state === "help") trouble(m, 88, 200, 440);
      else guide(m, 88, 200, 440, 76);
      H.btn(m, "Open my.telegram.org", 88, 520, 232, 48, "secondaryContainer", "onSecondaryContainer", "open");
      if (state !== "help") H.btn(m, "The site says ERROR", 328, 520, 184, 48, null, "primary");
      const c = H.box(m, "key", 640, 112, 448, 456, "surfaceContainer", 28);
      keyForm(c, 40, 40, 368, state);
      H.text(c, ABOUT, 40, 284, 12, 400, "onSurfaceVariant", { w: 368, lh: 16 });
      H.btn(c, "Continue", 40, 360, 368, 56, state === "rejected" ? "primary" : "surfaceContainerHighest", state === "rejected" ? "onPrimary" : "onSurfaceVariant");
    }
    {
      const f = H.sc(name + " · compact", X, 900);
      H.icon(f, "back", 16, 20, 24, "onSurface");
      H.text(f, "Your Telegram key", 56, 18, 22, 600, "onSurface", { lh: 28 });
      if (state === "help") trouble(f, 16, 72, 358);
      else guide(f, 16, 72, 358, 72);
      H.btn(f, "Open my.telegram.org", 16, state === "help" ? 380 : 364, 358, 48, "secondaryContainer", "onSecondaryContainer", "open");
      if (state !== "help") H.btn(f, "The site says ERROR", 16, 412, 358, 40, null, "primary");
      keyForm(f, 16, 464, 358, state);
      H.text(f, ABOUT, 16, 700, 12, 400, "onSurfaceVariant", { w: 358, lh: 16 });
      H.btn(f, "Continue", 16, 772, 358, 56, state === "rejected" ? "primary" : "surfaceContainerHighest", state === "rejected" ? "onPrimary" : "onSurfaceVariant");
    }
  });
  // The connected account, with the key in it
  const withKey = (p, x, y, w) => {
    account(p, x, y, w);
    H.text(p, "API key", x, y + 512, 14, 600, "primary", { lh: 20 });
    group(p, x, y + 540, w, [["Your Telegram key", "api_id 20481234 · Change or remove", "go"]]);
  };
  {
    const [, m] = H.sx("Telegram account, key · expanded", 25840, 0, 3);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.text(m, "Telegram", 64, 18, 28, 600, "onSurface", { lh: 36 });
    withKey(m, 228, 88, 720);
  }
  {
    const f = H.sc("Telegram account, key · compact", 25840, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "Telegram", 56, 18, 22, 600, "onSurface", { lh: 28 });
    withKey(f, 16, 72, 358);
  }

  // 13. The series that a channel's episodes are put into, and how far back it was read
  const SHOWS = [
    ["The Tidewatch Tapes", "4 seasons · 32 episodes", 2],
    ["Paper Moon Station", "12 episodes", 4],
    ["Harbor Kitchen", "2 seasons · 19 episodes", 1],
    ["Salt on the Stairs", "41 chapters", 8],
    ["The Lamp Keeper", "6 episodes", 9],
    ["Low Water", "1 season · 8 episodes", 6],
    ["Rye and Rain", "3 seasons · 24 episodes", 7],
  ];
  const show = (p, x, y, w, d) => {
    const c = H.box(p, "series card/" + d[0], x, y, w, w * 1.5 + 48, null);
    H.rect(c, "cover", 0, 0, w, w * 1.5, P[d[2]], 12);
    H.text(c, d[0], 0, w * 1.5 + 8, 14, 600, "onSurface", { w, lh: 20 });
    H.text(c, d[1], 0, w * 1.5 + 28, 12, 400, "onSurfaceVariant", { w, lh: 16 });
  };
  const reach = (p, x, y, w, phone) => {
    const c = H.box(p, "how far it was read", x, y, w, phone ? 104 : 56, "surfaceContainer", 16);
    H.icon(c, "clock", 16, 16, 24, "onSurfaceVariant");
    H.text(c, "Read back to March 12, 2024. Older episodes may be missing.", 56, phone ? 12 : 18, 14, 400, "onSurface", { w: phone ? w - 72 : 440, lh: 20 });
    H.btn(c, "Read older messages", phone ? 40 : w - 188, phone ? 56 : 8, 180, 40, null, "primary");
  };
  {
    const m = channel("Telegram series · expanded", 27200, 2);
    H.tools(m, 816, 20, ["search"]);
    reach(m, 24, 124, 776);
    SHOWS.forEach((d, i) => show(m, 24 + (i % 5) * 158.4, 200 + Math.floor(i / 5) * 288, 142.4, d));
  }
  {
    const f = phoneChannel("Telegram series · compact", 27200, 2);
    reach(f, 16, 260, 358, true);
    SHOWS.slice(0, 4).forEach((d, i) => show(f, 16 + (i % 2) * 187, 380 + Math.floor(i / 2) * 320, 171, d));
    H.nav(f, true, 2);
  }
  {
    const f = H.box(null, "Telegram series, one of them · expanded", 28560, 0, 1176, 400, "surface");
    H.tools(f, 1160, 20, ["search", "sort", "more"]);
    H.icon(f, "back", 24, 20, 24, "onSurface");
    reach(f, 24, 72, 1128);
    H.text(f, "Season 2", 24, 156, 22, 600, "onSurface", { lh: 28 });
    H.text(f, "Episodes 3–8 · 1 of 6 watched", 24, 188, 14, 400, "onSurfaceVariant", { lh: 20 });
    ["3. Someone else's voice", "4. The harbor master", "5. Under the pier", "6. The last cassette"].forEach((t, i) =>
      H.card(f, 24 + i * 286, 220, 270, 1.7778, P[(i * 3 + 2) % 10], t, i ? "1080p" : "1080p · 2 versions", { dur: "24:00" }),
    );
  }
}
