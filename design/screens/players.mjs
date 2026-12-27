// Video and audio players, comic and book readers
export function players(H, penpot) {
  const P = H.P;
  const Q = [
    ["3. Someone else’s voice", "24:00"],
    ["4. The harbor master", "24:00"],
    ["5. Under the pier", "24:00"],
    ["6. The last cassette", "24:00"],
    ["7. Static", "24:00"],
    ["8. Tidewatch", "48:00"],
  ];
  const qrow = (p, x, y, w, d, i) => {
    const r = H.box(p, "up next/" + d[0], x, y, w, 72, null);
    H.rect(r, "thumbnail", 0, 0, 128, 72, P[(i * 3 + 5) % 10], 10);
    H.badge(r, d[1], 122, 6, true);
    H.text(r, d[0], 140, 8, 14, 500, "onSurface", { w: w - 176, lh: 20 });
    H.text(r, "Season 2", 140, 50, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", w - 24, 24, 24, "onSurfaceVariant");
  };
  const ctl = (v, W, Hh, phone) => {
    const mid = Hh / 2 - 32;
    if (phone) {
      H.ib(v, "back10", W / 2 - 100, mid + 8, { c: "#000000", o: 0.4 }, "onSurface");
      H.rect(v, "play", W / 2 - 32, mid, 64, 64, "primary", 20);
      H.icon(v, "pause", W / 2 - 12, mid + 20, 24, "onPrimary");
      H.ib(v, "fwd10", W / 2 + 52, mid + 8, { c: "#000000", o: 0.4 }, "onSurface");
      H.ib(v, "back", 4, 4);
      H.ib(v, "cc", W - 100, 4);
      H.ib(v, "set", W - 52, 4);
      H.text(v, "12:30 / 24:00", 16, Hh - 44, 12, 600, "onSurface", { lh: 16 });
      H.ib(v, "full", W - 52, Hh - 60);
    } else {
      H.ib(v, "back", 12, 12);
      H.text(v, "2. Low water", 68, 24, 16, 600, "onSurface", { lh: 24 });
      const y = Hh - 64;
      [
        ["prev", W / 2 - 140],
        ["back10", W / 2 - 84],
        ["fwd10", W / 2 + 36],
        ["next", W / 2 + 92],
      ].forEach((a) => H.ib(v, a[0], a[1], y));
      H.rect(v, "play", W / 2 - 28, y - 4, 56, 56, "primary", 18);
      H.icon(v, "pause", W / 2 - 12, y + 12, 24, "onPrimary");
      H.ib(v, "vol", 12, y);
      H.text(v, "12:30 / 24:00", 68, y + 14, 14, 500, "onSurface", { lh: 20 });
      [
        ["cc", W - 204],
        ["set", W - 156],
        ["pip", W - 108],
        ["full", W - 60],
      ].forEach((a) => H.ib(v, a[0], a[1], y));
    }
    H.rect(v, "track", 16, Hh - (phone ? 20 : 80), W - 32, 6, { c: "#FFFFFF", o: 0.3 }, 3);
    H.rect(v, "progress", 16, Hh - (phone ? 20 : 80), (W - 32) * 0.52, 6, "primary", 3);
    H.rect(v, "thumb", 16 + (W - 32) * 0.52 - 2, Hh - (phone ? 26 : 86), 4, 18, "primary", 2);
  };
  const acts = (p, x, y, phone) => {
    const b = H.box(p, "like", x, y, 104, 48, "surfaceContainerHigh", [24, 8, 8, 24]);
    H.icon(b, "like", 20, 12, 24, "onSurface");
    H.text(b, "340", 52, 14, 14, 600, "onSurface", { lh: 20 });
    const d = H.box(p, "dislike", x + 106, y, 52, 48, "surfaceContainerHigh", [8, 24, 24, 8]);
    const k = H.icon(d, "like", 14, 12, 24, "onSurface");
    k.flipY = true;
    H.ib(p, "save", x + 170, y, "surfaceContainerHigh");
    H.ib(p, "dl", x + 226, y, "surfaceContainerHigh");
    H.ib(p, "more", x + 282, y, "surfaceContainerHigh");
  };
  {
    const f = H.box(null, "Video player · expanded", 0, 0, 1280, 800, "surfaceContainerLow");
    f.clipContent = true;
    const v = H.box(f, "video", 8, 8, 896, 504, "surface", 16);
    v.clipContent = true;
    H.rect(v, "frame", 0, 0, v.width, v.height, ["#2c4a8f", "#5b2a63"]);
    ctl(v, 896, 504, false);
    const d = H.box(f, "details", 8, 520, 896, 280, "surface", 16);
    d.clipContent = true;
    H.text(d, "2. Low water", 24, 16, 24, 600, "onSurface", { lh: 32 });
    H.text(d, "The Tidewatch Tapes · Season 2 · Aug 28", 24, 50, 14, 500, "primary", { lh: 20 });
    acts(d, 542, 20);
    H.rect(d, "about", 24, 88, 848, 64, "surfaceContainer", 12);
    H.text(d, "The tide goes out further than it should, and the second tape turns up in the mud.", 40, 98, 14, 400, "onSurface", {
      w: 760,
      lh: 20,
    });
    H.text(d, "Show details", 40, 122, 14, 600, "primary", { lh: 20 });
    H.icon(d, "down", 832, 108, 24, "onSurfaceVariant");
    H.text(d, "Comments", 24, 172, 18, 600, "onSurface", { lh: 24 });
    [
      ["Bo Reader", "That cut to black at 09:12 is still the best thing they have done."],
      ["Night Owl", "Watching this one with the lights on."],
    ].forEach((c, i) => {
      H.rect(d, "avatar", 24, 208 + i * 56, 36, 36, P[i * 4 + 4], 18);
      H.text(d, c[0], 72, 206 + i * 56, 12, 600, "onSurfaceVariant", { lh: 16 });
      H.text(d, c[1], 72, 224 + i * 56, 14, 400, "onSurface", { lh: 20 });
    });
    const s = H.box(f, "side panel", 912, 8, 360, 784, "surface", 16);
    s.clipContent = true;
    const r = H.row(s, "panel tabs", 16, 16, 328, 40);
    r.flex.wrap = "nowrap";
    H.chip(r, "Up next", "in");
    H.chip(r, "Chapters");
    H.chip(r, "Transcript");
    H.chip(r, "Bookmarks");
    H.text(s, "Autoplay", 16, 72, 14, 500, "onSurface", { lh: 32 });
    const w = H.box(s, "switch", 292, 72, 52, 32, "primary", 16);
    H.rect(w, "thumb", 24, 4, 24, 24, "onPrimary", 12);
    Q.forEach((q, i) => qrow(s, 16, 120 + i * 84, 328, q, i));
  }
  {
    const f = H.sc("Video player · compact", 0, 900);
    const v = H.box(f, "video", 0, 0, 390, 220, "surface");
    v.clipContent = true;
    H.rect(v, "frame", 0, 0, v.width, v.height, ["#2c4a8f", "#5b2a63"]);
    ctl(v, 390, 220, true);
    H.text(f, "2. Low water", 16, 236, 22, 600, "onSurface", { lh: 28 });
    H.text(f, "The Tidewatch Tapes · Season 2", 16, 266, 14, 500, "primary", { lh: 20 });
    acts(f, 16, 300);
    const c = H.box(f, "comments card", 16, 364, 358, 80, "surfaceContainer", 16);
    H.text(c, "Comments", 16, 10, 14, 600, "onSurface", { lh: 20 });
    H.text(c, "That cut to black at 09:12 is still the best…", 16, 42, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.icon(c, "right", 322, 28, 24, "onSurfaceVariant");
    H.text(f, "Up next", 16, 460, 18, 600, "onSurface", { lh: 24 });
    Q.slice(0, 5).forEach((q, i) => qrow(f, 16, 496 + i * 84, 358, q, i));
  }
  const TR = [
    ["The last ferry keeper", "Dockside Radio", "25 min left"],
    ["A ferry with no passengers", "Dockside Radio", "52 min"],
    ["Neon Harbor: Slow Tide", "Quiet Engineering", "3:34"],
    ["Paper Lantern", "The Quiet Pixel", "4:47"],
    ["The reading room, part 1", "Audiobook", "44 min"],
    ["What the tide left", "Dockside Radio", "41 min"],
  ];
  const tr = (p, x, y, w, d, i) => {
    const r = H.box(p, "queue/" + d[0], x, y, w, 64, i ? null : "secondaryContainer", 12);
    H.rect(r, "cover", 8, 8, 48, 48, P[(i * 3 + 1) % 10], 8);
    H.text(r, d[0], 68, 12, 14, 500, i ? "onSurface" : "primary", { lh: 20 });
    H.text(r, d[1] + " · " + d[2], 68, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", w - 36, 20, 24, "onSurfaceVariant");
  };
  const tp = (p, cx, y) => {
    H.ib(p, "shuffle", cx - 172, y + 16);
    H.ib(p, "back10", cx - 112, y + 12, "surfaceContainerHigh", "onSurface", 56);
    H.rect(p, "play", cx - 44, y, 88, 80, "primary", 28);
    H.icon(p, "pause", cx - 12, y + 28, 24, "onPrimary");
    H.ib(p, "fwd10", cx + 56, y + 12, "surfaceContainerHigh", "onSurface", 56);
    H.ib(p, "moon", cx + 124, y + 16);
  };
  const seek = (p, x, y, w) => {
    H.prog(p, x, y, w, 0.47, 8);
    H.rect(p, "thumb", x + w * 0.47 - 2, y - 8, 4, 24, "primary", 2);
    H.text(p, "22:40", x, y + 18, 12, 500, "onSurfaceVariant", { lh: 16 });
    H.text(p, "-25:20", x + w - 60, y + 18, 12, 500, "onSurfaceVariant", { w: 60, lh: 16, align: "right" });
  };
  {
    const f = H.box(null, "Audio player · expanded", 1360, 0, 1280, 800, "surfaceContainerLow");
    f.clipContent = true;
    const m = H.box(f, "player", 8, 8, 832, 784, "surface", 16);
    m.clipContent = true;
    H.fade(m, 832, 560, "#d98d3c");
    H.icon(m, "down", 24, 20, 24, "onSurface");
    H.text(m, "Playing from Dockside Radio", 216, 22, 14, 500, "onSurfaceVariant", { w: 400, lh: 20, align: "center" });
    H.icon(m, "more", 784, 20, 24, "onSurface");
    H.rect(m, "cover", 236, 72, 360, 360, ["#d98d3c", "#e6b84c"], 28);
    H.text(m, "The last ferry keeper", 116, 460, 32, 600, "onSurface", { w: 600, lh: 40, align: "center" });
    H.text(m, "Dockside Radio", 116, 504, 16, 500, "primary", { w: 600, lh: 24, align: "center" });
    seek(m, 116, 556, 600);
    tp(m, 416, 612);
    const r = H.row(m, "tools", 236, 724, 400, 40);
    r.flex.wrap = "nowrap";
    r.flex.justifyContent = "center";
    H.chip(r, "1.2x");
    H.chip(r, "Skip silence", "in");
    H.chip(r, "Bookmark");
    H.chip(r, "Volume");
    const s = H.box(f, "side panel", 848, 8, 424, 784, "surface", 16);
    const q = H.row(s, "panel tabs", 16, 16, 392, 40);
    H.chip(q, "Queue", "in");
    H.chip(q, "Lyrics");
    H.chip(q, "Chapters");
    H.chip(q, "About");
    TR.forEach((d, i) => tr(s, 16, 72 + i * 72, 392, d, i));
  }
  {
    const f = H.sc("Audio player · compact", 1360, 900);
    H.fade(f, 390, 560, "#d98d3c");
    H.icon(f, "down", 16, 20, 24, "onSurface");
    H.text(f, "Dockside Radio", 95, 22, 14, 500, "onSurfaceVariant", { w: 200, lh: 20, align: "center" });
    H.icon(f, "more", 350, 20, 24, "onSurface");
    H.rect(f, "cover", 36, 72, 318, 318, ["#d98d3c", "#e6b84c"], 28);
    H.text(f, "The last ferry keeper", 24, 416, 24, 600, "onSurface", { w: 342, lh: 32, align: "center" });
    H.text(f, "Dockside Radio", 24, 450, 16, 500, "primary", { w: 342, lh: 24, align: "center" });
    seek(f, 24, 500, 342);
    tp(f, 195, 556);
    const r = H.row(f, "tools", 16, 664, 358, 40);
    r.flex.wrap = "nowrap";
    r.flex.justifyContent = "center";
    H.chip(r, "1.2x");
    H.chip(r, "Skip silence", "in");
    H.chip(r, "Bookmark");
    const q = H.box(f, "queue sheet", 0, 732, 390, 112, "surfaceContainerHigh", [28, 28, 0, 0]);
    H.rect(q, "drag handle", 179, 10, 32, 4, "onSurfaceVariant", 2);
    H.text(q, "Next in queue", 24, 26, 12, 600, "primary", { lh: 16 });
    H.text(q, "A ferry with no passengers", 24, 48, 16, 500, "onSurface", { lh: 24 });
    H.icon(q, "queue", 342, 44, 24, "onSurface");
  }
  const T1 = [
      "The almanac was right about the rain and wrong about everything else. By noon the harbor had the colour of slate, and the boats sat on it like letters nobody had posted.",
      "Ada closed the book on her thumb and listened. Somewhere under the pier a bell was ringing, slowly, the way a bell rings when it is the water that is doing it.",
      "“You hear that,” she said, and did not make it a question.",
    ],
    T2 = [
      "Bo had been mending the same net since breakfast. He put it down, which was as good as an answer, and went to the edge to look.",
      "The lamp in the tower was lit. It had no business being lit at that hour, and less business still being green.",
      "Neither of them spoke on the way up the stairs. There were ninety-one, and Ada had counted them every day for eleven years; that afternoon there were ninety-two.",
    ];
  const para = (p, x, y, w, ts, size, lh) => {
    let cy = y;
    ts.forEach((s) => {
      H.text(p, s, x, cy, size, 400, "onSurface", { w, lh, font: "Literata" });
      cy += Math.ceil((s.length * size * 0.5) / w) * lh + 18;
    });
  };
  {
    const f = H.box(null, "Book reader · expanded", 4080, 0, 1280, 800, "surface");
    f.clipContent = true;
    H.text(f, "Reading the water", 150, 124, 28, 600, "onSurface", { lh: 36 });
    para(f, 150, 184, 440, T1, 19, 32);
    H.rect(f, "gutter", 639, 124, 1, 540, "outlineVariant");
    para(f, 690, 124, 440, T2, 19, 32);
    const t = H.box(f, "top bar", 16, 16, 1248, 64, "surfaceContainer", 32);
    H.ib(t, "back", 8, 8);
    H.text(t, "The Harbor Almanac", 64, 10, 16, 600, "onSurface", { lh: 24 });
    H.text(t, "Chapter 4 · Reading the water", 64, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
    [
      ["search", 1000],
      ["save", 1048],
      ["full", 1096],
      ["info", 1144],
      ["more", 1192],
    ].forEach((a) => H.ib(t, a[0], a[1], 8));
    const b = H.box(f, "bottom bar", 240, 704, 800, 80, "surfaceContainer", 40);
    H.ib(b, "toc", 16, 16);
    H.ib(b, "prev", 64, 16);
    H.prog(b, 128, 36, 440, 0.42, 8);
    H.rect(b, "thumb", 128 + 440 * 0.42, 24, 4, 32, "primary", 2);
    H.text(b, "42%", 584, 30, 14, 600, "onSurface", { lh: 20 });
    H.ib(b, "next", 632, 16);
    H.ib(b, "aa", 728, 16, "secondaryContainer", "onSecondaryContainer");
    H.text(f, "About 12 min left in the chapter", 440, 672, 12, 400, "onSurfaceVariant", { w: 400, lh: 16, align: "center" });
  }
  {
    const f = H.sc("Book reader · compact", 4080, 900);
    H.text(f, "Reading the water", 24, 96, 24, 600, "onSurface", { lh: 32 });
    para(f, 24, 144, 342, T1.concat(T2.slice(0, 1)), 18, 30);
    const t = H.box(f, "top bar", 0, 0, 390, 72, "surfaceContainer");
    H.ib(t, "back", 4, 12);
    H.text(t, "The Harbor Almanac", 56, 14, 16, 600, "onSurface", { lh: 24 });
    H.text(t, "Chapter 4", 56, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.ib(t, "search", 242, 12);
    H.ib(t, "save", 290, 12);
    H.ib(t, "more", 338, 12);
    const b = H.box(f, "bottom bar", 0, 724, 390, 120, "surfaceContainer", [28, 28, 0, 0]);
    H.prog(b, 24, 28, 290, 0.42, 8);
    H.rect(b, "thumb", 24 + 290 * 0.42, 16, 4, 32, "primary", 2);
    H.text(b, "42%", 330, 22, 14, 600, "onSurface", { lh: 20 });
    [
      ["prev", 16],
      ["toc", 118],
      ["aa", 224],
      ["next", 326],
    ].forEach((a) => H.ib(b, a[0], a[1], 60));
  }
  const INK = "#16151B",
    PAPER = "#F4F1EA";
  const page = (p, x, y, w, h, v) => {
    const b = H.box(p, "comic page", x, y, w, h, { c: PAPER });
    const g = w * 0.03;
    const R = (a, b2, c, d, t) => H.rect(b, "panel", a * w + g / 2, b2 * h + g / 2, c * w - g, d * h - g, t);
    const L = v
      ? [
          [0.02, 0.015, 0.96, 0.3, ["#3f4048", "#7b7d88"]],
          [0.02, 0.315, 0.46, 0.33, ["#8d8f99", "#c4c5cc"]],
          [0.48, 0.315, 0.5, 0.33, ["#24252b", "#565863"]],
          [0.02, 0.645, 0.96, 0.34, ["#a9abb4", "#5c5e69"]],
        ]
      : [
          [0.02, 0.015, 0.5, 0.42, ["#24252b", "#6a6c77"]],
          [0.52, 0.015, 0.46, 0.2, ["#b8bac2", "#888a95"]],
          [0.52, 0.215, 0.46, 0.22, ["#5c5e69", "#8d8f99"]],
          [0.02, 0.435, 0.96, 0.26, ["#7b7d88", "#2f3037"]],
          [0.02, 0.695, 0.4, 0.29, ["#c4c5cc", "#8d8f99"]],
          [0.42, 0.695, 0.56, 0.29, ["#3f4048", "#a9abb4"]],
        ];
    L.forEach((a) => R(...a));
    const e = penpot.createEllipse();
    e.name = "balloon";
    e.resize(w * 0.3, h * 0.08);
    H.put(b, e, w * (v ? 0.62 : 0.12), h * (v ? 0.17 : 0.15));
    e.fills = [{ fillColor: "#FFFFFF", fillOpacity: 1 }];
    H.text(b, v ? "Who lit it?" : "It is early.", w * (v ? 0.62 : 0.12), h * (v ? 0.195 : 0.175), Math.max(11, w * 0.03), 600, INK, {
      w: w * 0.3,
      lh: Math.max(14, w * 0.04),
      align: "center",
    });
    return b;
  };
  {
    const f = H.box(null, "Comic reader · expanded", 2720, 0, 1280, 800, { c: "#000000" });
    f.clipContent = true;
    page(f, 107, 0, 533, 800, false);
    page(f, 640, 0, 533, 800, true);
    const t = H.box(f, "top bar", 16, 16, 1248, 64, "surfaceContainer", 32);
    H.ib(t, "back", 8, 8);
    H.text(t, "The Lighthouse Ledger", 64, 10, 16, 600, "onSurface", { lh: 24 });
    H.text(t, "Vol. 3, Ch. 11 · The keeper’s first night", 64, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
    [
      ["save", 1048],
      ["full", 1096],
      ["info", 1144],
      ["more", 1192],
    ].forEach((a) => H.ib(t, a[0], a[1], 8));
    const b = H.box(f, "bottom bar", 240, 704, 800, 80, "surfaceContainer", 40);
    H.ib(b, "prev", 16, 16);
    H.text(b, "7-8", 76, 30, 14, 600, "onSurface", { lh: 20 });
    H.prog(b, 120, 36, 488, 0.31, 8);
    H.rect(b, "thumb", 120 + 488 * 0.31, 24, 4, 32, "primary", 2);
    H.text(b, "24", 624, 30, 14, 500, "onSurfaceVariant", { lh: 20 });
    H.ib(b, "next", 656, 16);
    H.ib(b, "tune", 728, 16, "secondaryContainer", "onSecondaryContainer");
  }
  {
    const f = H.box(null, "Comic reader · compact", 2720, 900, 390, 844, { c: "#000000" });
    f.clipContent = true;
    page(f, 0, 105, 390, 586, true);
    const t = H.box(f, "top bar", 0, 0, 390, 72, "surfaceContainer");
    H.ib(t, "back", 4, 12);
    H.text(t, "The Lighthouse Ledger", 56, 14, 16, 600, "onSurface", { lh: 24 });
    H.text(t, "Vol. 3, Ch. 11", 56, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.ib(t, "save", 290, 12);
    H.ib(t, "more", 338, 12);
    const b = H.box(f, "bottom bar", 0, 724, 390, 120, "surfaceContainer", [28, 28, 0, 0]);
    H.text(b, "7", 24, 22, 14, 600, "onSurface", { lh: 20 });
    H.prog(b, 48, 28, 284, 0.28, 8);
    H.rect(b, "thumb", 48 + 284 * 0.28, 16, 4, 32, "primary", 2);
    H.text(b, "24", 346, 22, 14, 500, "onSurfaceVariant", { lh: 20 });
    [
      ["prev", 16],
      ["toc", 118],
      ["tune", 224],
      ["next", 326],
    ].forEach((a) => H.ib(b, a[0], a[1], 60));
  }
}
