// The kit the frames are drawn with: Material roles, icons and the app's shared pieces. Sizes are dp.
export function makeKit(penpot, colors, theme = "dark") {
  const H = { theme };
  H.hex = (n) => colors[n];
  H.fill = (s, n) => {
    if (typeof n === "object" || n[0] === "#") {
      s.fills = [{ fillColor: n.c || n, fillOpacity: n.o === undefined ? 1 : n.o }];
    } else {
      s.fills = [{ fillColor: H.hex(n), fillOpacity: 1 }];
      s.token = { fill: "color." + n };
    }
  };
  H.grad = (s, a, b) => {
    s.fills = [
      {
        fillOpacity: 1,
        fillColorGradient: {
          type: "linear",
          startX: 0,
          startY: 0,
          endX: 1,
          endY: 1,
          width: 1,
          stops: [
            { color: a.toUpperCase(), opacity: 1, offset: 0 },
            { color: b.toUpperCase(), opacity: 1, offset: 1 },
          ],
        },
      },
    ];
  };
  H.put = (p, s, x, y) => {
    p.appendChild(s);
    s.x = p.x + x;
    s.y = p.y + y;
    return s;
  };
  H.rad = (s, r) => {
    if (Array.isArray(r)) {
      s.borderRadiusTopLeft = r[0];
      s.borderRadiusTopRight = r[1];
      s.borderRadiusBottomRight = r[2];
      s.borderRadiusBottomLeft = r[3];
    } else s.borderRadius = r;
  };
  H.box = (p, name, x, y, w, h, fill, r) => {
    const b = penpot.createBoard();
    b.name = name;
    b.resize(w, h);
    if (p) H.put(p, b, x, y);
    else {
      b.x = x;
      b.y = y;
    }
    if (fill) H.fill(b, fill);
    else b.fills = [];
    if (r) H.rad(b, r);
    return b;
  };
  H.rect = (p, name, x, y, w, h, fill, r) => {
    const b = penpot.createRectangle();
    b.name = name;
    b.resize(w, h);
    H.put(p, b, x, y);
    if (Array.isArray(fill)) H.grad(b, fill[0], fill[1]);
    else H.fill(b, fill);
    if (r) H.rad(b, r);
    return b;
  };
  H.text = (p, str, x, y, size, weight, color, o = {}) => {
    const t = penpot.createText(str);
    t.name = str.slice(0, 30);
    t.fontFamily = o.font || "Roboto";
    t.fontWeight = weight;
    t.fontSize = String(size);
    t.lineHeight = String((o.lh || size * 1.4) / size);
    H.fill(t, color);
    if (o.strike) t.textDecoration = "line-through";
    if (o.w) {
      t.resize(o.w, o.lh || size * 1.4);
      t.growType = "auto-height";
      if (o.align) t.align = o.align;
    } else t.growType = "auto-width";
    if (p) H.put(p, t, x, y);
    return t;
  };
  H.I = {
    down: "M7 10l5 5 5-5",
    home: "M4 11l8-7 8 7v9h-5v-6H9v6H4z",
    lib: "M4 7v13h13M8 4h12v12H8zM12 8l4 2-4 2z",
    exp: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM15 9l-2 4-4 2 2-4z",
    set: "M12 9a3 3 0 1 0 0 6a3 3 0 0 0 0-6zM12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1",
    search: "M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14zM16 16l4 4",
    check: "M5 12l5 5 9-10",
    x: "M6 6l12 12M18 6L6 18",
    eye: "M3 12s3-6 9-6 9 6 9 6-3 6-9 6-9-6-9-6zM4 4l16 16",
    tune: "M4 7h16M7 12h10M10 17h4",
    more: "M12 5v.1M12 12v.1M12 19v.1",
    play: "M8 5l11 7-11 7z",
    ref: "M19 8a8 8 0 1 0 1 6M20 4v5h-5",
    save: "M6 4h12v16l-6-4-6 4z",
    book: "M12 6c-2-1.500-5-2-9-2v14c4 0 7 .5 9 2 2-1.500 5-2 9-2V4c-4 0-7 .5-9 2zM12 6v14",
    back: "M20 12H4M11 5l-7 7 7 7",
    dl: "M12 4v11M7 11l5 5 5-5M5 20h14",
    bell: "M6 17V11a6 6 0 0 1 12 0v6l2 1H4zM10 21h4",
    plus: "M12 5v14M5 12h14",
    pip: "M4 5h16v14H4zM12 12h6v5h-6z",
    queue: "M4 6h12M4 11h12M4 16h7M15 14v6l5-3z",
    shuffle: "M4 7h4l8 10h4M4 17h4l2-2.500M14 9.500L16 7h4M18 5l2 2-2 2M18 15l2 2-2 2",
    sort: "M4 6h16M4 12h11M4 18h6",
    info: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 11v6M12 7.500v.1",
    grid: "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z",
    clock: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 7v5l4 2",
    right: "M10 7l5 5-5 5",
    pause: "M8 5v14M16 5v14",
    moon: "M20 14A8 8 0 1 1 10 4a7 7 0 0 0 10 10z",
    puzzle: "M9 6V5a1.500 1.500 0 0 1 3 0v1h5a1 1 0 0 1 1 1v5h1a1.500 1.500 0 0 1 0 3h-1v5a1 1 0 0 1-1 1h-2.900a3.700 3.700 0 0 0-7.200 0H4a1 1 0 0 1-1-1v-2.900a3.700 3.700 0 0 0 0-7.200V7a1 1 0 0 1 1-1z",
    list: "M4 5h5v5H4zM4 14h5v5H4zM12 7h8M12 17h8",
    subs: "M4 8h16v12H4zM6 4h12M10 11.500l5 2.500-5 2.500z",
    tag: "M4 6h10l6 6-6 6H4z",
    stop: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM6 6l12 12",
    flag: "M6 20V4h12l-3 4 3 4H6",
    lock: "M6 11h12v9H6zM8 11V8a4 4 0 0 1 8 0v3",
    translate: "M3 6h10M8 4v2M11 6c-.5 4-3 6.500-7 8M5.500 9c1 2.500 3 4 5.500 5M12.500 20l4.250-10 4.250 10M14 17h5.500",
  };
  H.icon = (p, n, x, y, s, color) => {
    if (!H.I[n]) throw new Error(`no icon ${n}`);
    const g = penpot.createShapeFromSvg(
      '<svg xmlns="http://www.w3.org/2000/svg" width="' +
        s +
        '" height="' +
        s +
        '" viewBox="0 0 24 24"><rect width="24" height="24" fill="#000000" fill-opacity="0"/><path d="' +
        H.I[n] +
        '" fill="none" stroke="' +
        H.hex(color) +
        '" stroke-width="' +
        (n === "more" ? 3.5 : 2) +
        '" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    );
    g.name = "icon/" + n;
    g.token = { strokeColor: "color." + color };
    if (p) H.put(p, g, x, y);
    return g;
  };
  H.chip = (row, label, st, trail, lead) => {
    const c = penpot.createBoard();
    c.name = "chip/" + label;
    c.resize(80, 32);
    H.rad(c, 8);
    const col =
      st === "in"
        ? ["secondaryContainer", "onSecondaryContainer"]
        : st === "out"
          ? ["errorContainer", "onErrorContainer"]
          : [null, "onSurfaceVariant"];
    if (col[0]) H.fill(c, col[0]);
    else {
      c.fills = [];
      c.strokes = [{ strokeColor: H.hex("outline"), strokeOpacity: 1, strokeWidth: 1, strokeAlignment: "inner", strokeStyle: "solid" }];
      c.token = { strokeColor: "color.outline" };
    }
    const f = c.addFlexLayout();
    f.dir = "row";
    f.alignItems = "center";
    f.columnGap = 6;
    f.leftPadding = lead || (st && !trail) ? 8 : 12;
    f.rightPadding = trail ? 8 : 12;
    f.horizontalSizing = "auto";
    f.verticalSizing = "fix";
    if (lead) c.appendChild(H.icon(null, lead, 0, 0, 18, col[1]));
    else if (st && !trail) c.appendChild(H.icon(null, st === "in" ? "check" : "eye", 0, 0, 18, col[1]));
    c.appendChild(H.text(null, label, 0, 0, 14, 500, col[1], { lh: 20, strike: st === "out" && !trail }));
    if (trail) c.appendChild(H.icon(null, trail, 0, 0, 18, col[1]));
    row.appendChild(c);
    return c;
  };
  H.row = (p, name, x, y, w, h, nowrap) => {
    const b = H.box(p, name, x, y, w, h, null);
    const f = b.addFlexLayout();
    f.dir = "row";
    f.wrap = nowrap ? "nowrap" : "wrap";
    f.columnGap = 8;
    f.rowGap = 8;
    f.alignItems = "center";
    f.alignContent = "start";
    f.justifyContent = "start";
    f.horizontalSizing = "fix";
    f.verticalSizing = "fix";
    return b;
  };
  H.btn = (p, label, x, y, w, h, bg, fg, icon) => {
    const b = H.box(p, "button/" + label, x, y, w, h, bg, h / 2);
    const f = b.addFlexLayout();
    f.dir = "row";
    f.alignItems = "center";
    f.justifyContent = "center";
    f.columnGap = 8;
    f.horizontalSizing = "fix";
    f.verticalSizing = "fix";
    if (icon) b.appendChild(H.icon(null, icon, 0, 0, 20, fg));
    b.appendChild(H.text(null, label, 0, 0, 14, 600, fg, { lh: 20 }));
    return b;
  };
  H.nav = (p, phone, sel = 0) => {
    const it = [
      ["home", "Feed"],
      ["lib", "Library"],
      ["exp", "Browse"],
      ["set", "Settings"],
    ];
    const n = phone ? H.box(p, "navigation bar", 0, 764, 390, 80, "surfaceContainer") : H.box(p, "navigation rail", 0, 0, 96, 800, null);
    it.forEach(([i, l], k) => {
      const x = phone ? k * 97.5 : 0,
        y = phone ? 12 : 264 + k * 72,
        w = phone ? 97.5 : 96,
        on = k === sel;
      if (on) H.rect(n, "indicator", x + w / 2 - (phone ? 32 : 28), y, phone ? 64 : 56, 32, "secondaryContainer", 16);
      H.icon(n, i, x + w / 2 - 12, y + 4, 24, on ? "onSecondaryContainer" : "onSurfaceVariant");
      H.text(n, l, x, y + 36, 12, 500, on ? "onSurface" : "onSurfaceVariant", { w, lh: 16, align: "center" });
    });
    const x = phone ? 48.75 : 48,
      y = phone ? 12 : 264;
    H.rect(n, "badge", x + 4, y + 2, 16, 16, "error", 8);
    H.text(n, "6", x + 4, y + 2, 11, 600, "onError", { w: 16, lh: 16, align: "center" });
    return n;
  };
  H.sx = (name, x, y, sel, w = 1176) => {
    const f = H.box(null, name, x, y, 1280, 800, "surfaceContainerLow");
    f.clipContent = true;
    H.nav(f, false, sel);
    const m = H.box(f, "content pane", 96, 8, w, 784, "surface", 16);
    m.clipContent = true;
    return [f, m];
  };
  H.sc = (name, x, y) => {
    const f = H.box(null, name, x, y, 390, 844, "surface");
    f.clipContent = true;
    return f;
  };
  H.pane = (f, name, bg) => {
    const s = H.box(f, name, 928, 8, 344, 784, bg || "surface", 16);
    s.clipContent = true;
    return s;
  };
  H.ib = (p, i, x, y, bg, fg = "onSurface", s = 48) => {
    if (bg) H.rect(p, "icon button", x, y, s, s, bg, s / 2);
    H.icon(p, i, x + s / 2 - 12, y + s / 2 - 12, 24, fg);
  };
  H.prog = (p, x, y, w, v, h = 4) => {
    H.rect(p, "track", x, y, w, h, "surfaceContainerHighest", h / 2);
    H.rect(p, "progress", x, y, Math.max(h, w * v), h, "primary", h / 2);
  };
  H.fade = (p, W, h, c) => {
    const r = penpot.createRectangle();
    r.name = "backdrop";
    r.resize(W, h);
    H.put(p, r, 0, 0);
    r.fills = [
      {
        fillOpacity: 1,
        fillColorGradient: {
          type: "linear",
          startX: 0.5,
          startY: 0,
          endX: 0.5,
          endY: 1,
          width: 1,
          stops: [
            { color: c.toUpperCase(), opacity: 0.55, offset: 0 },
            { color: c.toUpperCase(), opacity: 0, offset: 1 },
          ],
        },
      },
    ];
  };
  H.badge = (p, s, x, y, right) => {
    const w = Math.round(s.length * 6.6 + 12);
    return [
      H.rect(p, "badge bg", right ? x - w : x, y, w, 20, { c: "#000000", o: 0.78 }, 4),
      H.text(p, s, right ? x - w : x, y + 2, 12, 600, "#FFFFFF", { w, lh: 16, align: "center" }),
    ];
  };
  H.card = (p, x, y, w, r, g, title, meta, o = {}) => {
    const h = w / r,
      c = H.box(p, "media card/" + title, x, y, w, h + 48, null);
    const t = H.rect(c, "thumbnail", 0, 0, w, h, g, 12);
    if (o.done) t.opacity = 0.5;
    if (o.dur) H.badge(c, o.dur, w - 6, 6, true);
    if (o.p !== undefined) H.prog(c, 8, h - 10, w - 16, o.p);
    if (o.done) {
      H.rect(c, "done", 6, 6, 24, 24, { c: "#000000", o: 0.78 }, 12);
      H.icon(c, "check", 6, 6, 24, "primary");
    }
    H.text(c, title, 0, h + 8, 14, 500, o.on ? "primary" : "onSurface", { w: w - (o.more === false ? 0 : 24), lh: 20 });
    if (o.ai) H.icon(c, "translate", 0, h + 31, 14, "onSurfaceVariant");
    H.text(c, meta, o.ai ? 18 : 0, h + 30, 12, 400, "onSurfaceVariant", { w: o.ai ? w - 18 : w, lh: 16 });
    if (o.more !== false) H.icon(c, "more", w - 20, h + 8, 20, "onSurfaceVariant");
    return c;
  };
  H.srch = (p, x, y, w, label) => {
    const s = H.box(p, "search bar", x, y, w, 56, "surfaceContainerHigh", 28);
    H.icon(s, "search", 16, 16, 24, "onSurface");
    H.text(s, label, 52, 16, 16, 400, "onSurfaceVariant", { lh: 24 });
  };
  H.quick = (p, x, y, w, labels, sel, n, phone, open) => {
    const r = H.row(p, "quick filters", x, y + 8, w - (phone ? 56 : 176), 32, true);
    labels.forEach((l, i) => H.chip(r, l, i === sel ? "in" : undefined));
    if (phone) {
      H.ib(p, "tune", x + w - 48, y, "secondaryContainer", "onSecondaryContainer");
      if (n) {
        H.rect(p, "filter count", x + w - 14, y, 16, 16, "primary", 8);
        H.text(p, String(n), x + w - 14, y, 11, 600, "onPrimary", { w: 16, lh: 16, align: "center" });
      }
    } else {
      H.ib(p, "save", x + w - 168, y);
      H.btn(
        p,
        n ? "Filters · " + n : "Filters",
        x + w - 116,
        y + 4,
        116,
        40,
        open ? "primary" : "secondaryContainer",
        open ? "onPrimary" : "onSecondaryContainer",
        "tune",
      );
    }
  };
  H.tools = (p, x, y, a) => a.forEach((n, i) => H.icon(p, n, x - (a.length - 1 - i) * 48 - 24, y, 24, "onSurface"));
  H.sw = (p, x, y, on) => {
    const s = H.box(p, "switch", x, y, 52, 32, on ? "primary" : "surfaceContainerHighest", 16);
    if (on) H.rect(s, "thumb", 24, 4, 24, 24, "onPrimary", 12);
    else {
      s.strokes = [{ strokeColor: H.hex("outline"), strokeOpacity: 1, strokeWidth: 2, strokeAlignment: "inner", strokeStyle: "solid" }];
      H.rect(s, "thumb", 8, 8, 16, 16, "outline", 8);
    }
  };
  H.P = [
    ["#23303b", "#3f5563"],
    ["#d98d3c", "#e6b84c"],
    ["#5a62cf", "#8a5cb8"],
    ["#2b2d33", "#4a4d55"],
    ["#e2463f", "#c42760"],
    ["#7b2ff0", "#d012a8"],
    ["#12262f", "#275466"],
    ["#e8483f", "#e0286e"],
    ["#199a78", "#2ecb84"],
    ["#3e63d6", "#a763b0"],
  ];
  Object.assign(H.I, {
    back: "M20 12H4M11 5l-7 7 7 7",
    dl: "M12 4v11M7 11l5 5 5-5M5 20h14",
    bell: "M6 17V11a6 6 0 0 1 12 0v6l2 1H4zM10 21h4",
    plus: "M12 5v14M5 12h14",
    next: "M6 6l8 6-8 6zM18 6v12",
    prev: "M18 6l-8 6 8 6zM6 6v12",
    vol: "M4 9v6h4l5 4V5L8 9zM16 9a4 4 0 0 1 0 6M18.500 6.500a8 8 0 0 1 0 11",
    cc: "M4 5h16v14H4zM10 10a2 2 0 1 0 0 4M17 10a2 2 0 1 0 0 4",
    full: "M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5",
    pip: "M4 5h16v14H4zM12 12h6v5h-6z",
    queue: "M4 6h12M4 11h12M4 16h7M15 14v6l5-3z",
    shuffle: "M4 7h4l8 10h4M4 17h4l2-2.500M14 9.500L16 7h4M18 5l2 2-2 2M18 15l2 2-2 2",
    sort: "M4 6h16M4 12h11M4 18h6",
    like: "M7 11v9H4v-9zM7 11l4-8a2 2 0 0 1 2 2v4h6l-2 11H7",
    chat: "M4 5h16v11H9l-5 4z",
    info: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 11v6M12 7.500v.1",
    grid: "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z",
    clock: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 7v5l4 2",
    toc: "M4 6h2M4 12h2M4 18h2M9 6h11M9 12h11M9 18h11",
    back10: "M5 8a8 8 0 1 1-1 6M4 3v5h5",
    fwd10: "M19 8a8 8 0 1 0 1 6M20 3v5h-5",
    person: "M12 4a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM4 21a8 8 0 0 1 16 0",
    right: "M10 7l5 5-5 5",
    up: "M7 14l5-5 5 5",
    pause: "M8 5v14M16 5v14",
    moon: "M20 14A8 8 0 1 1 10 4a7 7 0 0 0 10 10z",
    shield: "M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6z",
    puzzle: "M9 6V5a1.500 1.500 0 0 1 3 0v1h5a1 1 0 0 1 1 1v5h1a1.500 1.500 0 0 1 0 3h-1v5a1 1 0 0 1-1 1h-2.900a3.700 3.700 0 0 0-7.200 0H4a1 1 0 0 1-1-1v-2.900a3.700 3.700 0 0 0 0-7.200V7a1 1 0 0 1 1-1z",
    list: "M4 5h5v5H4zM4 14h5v5H4zM12 7h8M12 17h8",
    aa: "M3 18l5-12 5 12M5 14h6M15 18l3-8 3 8M16 15h4",
  });
  H.ptabs = (p, y, W, a, sel) => {
    const t = H.box(p, "tabs", 0, y, W, 48, null);
    a.forEach((l, i) => {
      const w = W / a.length;
      H.text(t, l, i * w, 14, 14, 600, i === sel ? "primary" : "onSurfaceVariant", { w, lh: 20, align: "center" });
      if (i === sel) H.rect(t, "indicator", i * w + w / 2 - 32, 45, 64, 3, "primary", [3, 3, 0, 0]);
    });
    H.rect(t, "divider", 0, 47, W, 1, "outlineVariant");
  };
  H.facts = (p, x, y, w, a) => {
    a.forEach((d, i) => {
      H.text(p, d[0], x, y + i * 28, 14, 400, "onSurfaceVariant", { lh: 20 });
      H.text(p, d[1], x + 104, y + i * 28, 14, 500, d[2] ? "primary" : "onSurface", { lh: 20 });
    });
  };
  H.side = (f, o) => {
    const s = H.pane(f, "supporting pane");
    H.fade(s, 344, 360, o.c[0]);
    const ch = o.r < 1 ? 216 : 176,
      cw = ch * o.r;
    H.rect(s, "cover", (344 - cw) / 2, 24, cw, ch, o.c, 16);
    let y = 24 + ch + 16;
    H.text(s, o.t, 16, y, 24, 600, "onSurface", { w: 312, lh: 32, align: "center" });
    y += 36;
    H.text(s, o.by, 16, y, 14, 600, "primary", { w: 312, lh: 20, align: "center" });
    H.text(s, o.meta, 16, y + 22, 12, 400, "onSurfaceVariant", { w: 312, lh: 16, align: "center" });
    y += 52;
    if (o.under) y += o.under(s, 16, y, 312);
    H.btn(s, o.act, 16, y, 312, 56, "primary", "onPrimary", o.icon);
    y += 64;
    H.btn(s, o.saved, 16, y, 152, 48, "secondaryContainer", "onSecondaryContainer", o.savedIcon || "save");
    H.btn(s, o.follow || "Following", 176, y, 152, 48, "secondaryContainer", "onSecondaryContainer", o.followIcon || "check");
    y += 56;
    H.ib(s, o.x1 || "bell", 16, y, "surfaceContainerHigh");
    H.ib(s, "dl", 72, y, "surfaceContainerHigh");
    H.ib(s, "more", 128, y, "surfaceContainerHigh");
    H.text(s, o.prog, 184, y + 8, 12, 400, "onSurfaceVariant", { w: 144, lh: 16, align: "right" });
    H.prog(s, 192, y + 32, 136, o.v);
    y += 64;
    H.text(s, "About", 16, y, 14, 600, "primary", { lh: 20 });
    H.text(s, o.about, 16, y + 26, 14, 400, "onSurface", { w: 312, lh: 20 });
    y += 26 + Math.ceil((o.about.length * 6.9) / 312) * 20 + 14;
    H.facts(s, 16, y, 312, o.facts);
    return s;
  };
  H.main = (name, x, y, sel, c) => {
    const [f, m] = H.sx(name, x, y, sel, 824);
    H.fade(m, 824, 220, c);
    H.icon(m, "back", 24, 20, 24, "onSurface");
    return [f, m];
  };
  H.head = (f, o, tab, sel = 0) => {
    H.fade(f, 390, 320, o.c[0]);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.icon(f, "dl", 302, 20, 24, "onSurface");
    H.icon(f, "more", 350, 20, 24, "onSurface");
    const cw = o.r < 1 ? 112 : 128,
      ch = o.r < 1 ? 160 : 128;
    H.rect(f, "cover", 16, 60, cw, ch, o.c, 12);
    const x = 32 + cw,
      w = 374 - x,
      two = o.t.length * 12.3 > w + 4;
    H.text(f, o.t, x, 60, 24, 600, "onSurface", { w: w + 6, lh: 30 });
    const b = 60 + (two ? 68 : 38);
    H.text(f, o.by, x, b, 14, 600, "primary", { lh: 20 });
    H.text(f, o.metaShort, x, b + 22, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.text(f, o.prog, x, 60 + ch - 26, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.prog(f, x, 60 + ch - 6, w, o.v);
    let y = 60 + ch + 16;
    if (o.under) y += o.under(f, 16, y, 358);
    H.btn(f, o.act, 16, y, 358, 56, "primary", "onPrimary", o.icon);
    y += 64;
    H.btn(f, o.saved, 16, y, 147, 48, "secondaryContainer", "onSecondaryContainer", o.savedIcon || "save");
    H.btn(f, o.follow || "Following", 171, y, 147, 48, "secondaryContainer", "onSecondaryContainer", o.followIcon || "check");
    H.ib(f, o.x1 || "bell", 326, y, "surfaceContainerHigh");
    y += 56;
    H.ptabs(f, y, 390, [tab, "About"], sel);
    return y + 60;
  };
  H.tabs = (p, y, w, sel) => {
    const t = H.box(p, "tabs", 0, y, w, 48, null);
    ["Recent", "Inbox"].forEach((l, i) => {
      const x = (i * w) / 2,
        on = i === sel;
      H.text(t, l, x, 14, 14, 600, on ? "primary" : "onSurfaceVariant", { w: w / 2, lh: 20, align: "center" });
      if (i) {
        H.rect(t, "badge", x + w / 4 + 24, 16, 16, 16, "error", 8);
        H.text(t, "6", x + w / 4 + 24, 16, 11, 600, "onError", { w: 16, lh: 16, align: "center" });
      }
      if (on) H.rect(t, "indicator", x + w / 4 - 24, 45, 48, 3, "primary", [3, 3, 0, 0]);
    });
    H.rect(t, "divider", 0, 47, w, 1, "outlineVariant");
  };
  H.D = [
    ["Why our build takes 40 minutes", "Linus Tech Notes · 1 h", 1.7778, "#4b2f8f", "#7a1f63", "", "1:35"],
    ["Harbor Lights", "3 episodes", 0.6667, "#23303b", "#3f5563", "Series", ""],
    ["Neon Harbor: Slow Tide", "Quiet Engineering · 4 h", 1, "#12262f", "#275466", "Music", "3:34"],
    ["Rebuilding a computer from 1987", "Mountain Daily · 10 h", 1.7778, "#128f7b", "#36d27c", "", "1:02:05"],
    ["Lantern Street", "Chapter 12", 0.6667, "#5a62cf", "#8a5cb8", "Comic", ""],
    ["The cost of abstractions", "Deep Dive Audio · 7 h", 1, "#8e4750", "#7d3659", "Podcast", "30:22"],
    ["Late night coding", "Chess After Dark", 1.7778, "#e8874a", "#f0c341", "", "LIVE"],
    ["Daily log: the workshop, part 3", "Daily Build Log", 1.7778, "#16323f", "#2f6373", "", "12:40", 1],
    ["Paper Moon Station", "S1 E1", 0.6667, "#e2463f", "#c42760", "Series", ""],
    ["Slow software stories", "2 episodes", 1, "#d98d3c", "#e6b84c", "Podcast", "41:10"],
    ["Fixture Press, vol. 2", "Book", 0.6667, "#199a78", "#2ecb84", "Book", ""],
    ["Shortcuts I use every day", "Hourly Shorts", 1.7778, "#3e63d6", "#a763b0", "", "0:45"],
    ["The reading room", "3 parts", 1, "#d5424a", "#ea6748", "Audiobook", "2:10:00"],
    ["Night Shift", "Chapter 40", 0.6667, "#7b4bd6", "#d63f9b", "Comic", ""],
    ["Trail report: the Alps", "Weekly Changelog", 1.7778, "#2f7d5b", "#a9c94a", "", "18:07"],
    ["Signals from the pier", "Night Owl Radio", 1, "#355c9a", "#59b3c7", "Podcast", "52:00"],
  ];
  H.flow = (p, x, y, W, gap, target, maxY, items, max = 9) => {
    let i = 0,
      rows = [],
      yd = items.findIndex((d) => d[7]);
    while (i < items.length && y < maxY) {
      let j = i,
        s = 0;
      while (j < items.length) {
        s += items[j][2];
        j++;
        if ((W - gap * (j - i - 1)) / s <= target || j - i >= max) break;
      }
      const h = Math.min(target * 1.2, (W - gap * (j - i - 1)) / s);
      const label = (yd >= i && yd < j) || i === 0;
      const top = y + (label ? 28 : 0);
      let cx = x;
      const geo = (d) => {
        const w = h * d[2],
          a = w >= 180 ? 36 : 0,
          tw = w - a - 24;
        return { w, a, tw, t2: d[0].length * 6.8 > tw };
      };
      const two = items.slice(i, j).some((d) => geo(d).t2);
      const foot = 8 + (two ? 40 : 20) + 20;
      for (let k = i; k < j; k++) {
        const d = items[k],
          { w, a, tw, t2 } = geo(d);
        const c = H.box(p, "media card/" + d[0], cx, top, w, h + foot, null);
        H.rect(c, "thumbnail", 0, 0, w, h, [d[3], d[4]], 12);
        if (d[5]) H.badge(c, d[5], 6, h - 26);
        if (d[6]) {
          const r = H.badge(c, d[6], w - 6, 6, true);
          if (d[6] === "LIVE") {
            H.fill(r[0], "errorContainer");
            H.fill(r[1], "onErrorContainer");
          }
        }
        if (a) {
          H.rect(c, "avatar", 0, h + 8, 28, 28, "primaryContainer", 14);
          H.text(c, d[1][0], 0, h + 8, 12, 500, "onPrimaryContainer", { w: 28, lh: 28, align: "center" });
        }
        const meta = d[1].length * 5.9 > tw ? d[1].split(" · ")[0] : d[1];
        H.text(c, d[0], a, h + 8, 14, 500, "onSurface", { w: tw, lh: 20 });
        // The ninth value marks a title that AI translated
        if (d[8]) H.icon(c, "translate", a, h + (t2 ? 51 : 31), 14, "onSurfaceVariant");
        H.text(c, meta, d[8] ? a + 18 : a, h + (t2 ? 50 : 30), 12, 400, "onSurfaceVariant", { w: tw + (t2 ? 20 : 0) - (d[8] ? 18 : 0), lh: 16 });
        H.icon(c, "more", w - 20, h + 8, 20, "onSurfaceVariant");
        if (k === 0 && i === 0) H.text(p, "Today", cx, y, 14, 600, "primary", { lh: 20 });
        if (k === yd) H.text(p, "Yesterday", cx, y, 14, 600, "primary", { lh: 20 });
        cx += w + gap;
      }
      rows.push([j - i, Math.round(h)]);
      y = top + h + foot + 16;
      i = j;
    }
    return rows;
  };
  H.panel = (p, w, h, phone) => {
    let y = phone ? 24 : 8;
    if (phone) H.rect(p, "drag handle", w / 2 - 16, 12, 32, 4, "onSurfaceVariant", 2);
    H.text(p, "Filters", 20, y + 12, 22, 600, "onSurface", { lh: 32 });
    H.icon(p, "x", w - 44, y + 16, 24, "onSurface");
    y += 60;
    const hw = (w - 42) / 2;
    const a = H.btn(p, "Show only", 20, y, hw, 48, "primary", "onPrimary", "check");
    H.rad(a, [24, 8, 8, 24]);
    const b = H.btn(p, "Hide", 22 + hw, y, hw, 48, "surfaceContainerHighest", "onSurfaceVariant", "eye");
    H.rad(b, [8, 24, 24, 8]);
    y += 64;
    const sec = (t, hh, chips) => {
      H.text(p, t, 20, y, 14, 600, "primary", { lh: 20 });
      const r = H.row(p, "facet/" + t, 20, y + 28, w - 40, hh);
      chips.forEach((c) => H.chip(r, c[0], c[1], c[2]));
      y += 28 + hh + 16;
    };
    sec("Type", phone ? 72 : 112, [
      ["Videos", "in"],
      ["Live"],
      ["Series", "in"],
      ["Comics"],
      ["Music"],
      ["Podcasts"],
      ["Books"],
      ["Audiobooks"],
    ]);
    sec("Group", 32, [["Retro"], ["Night shift"], ["Podcasts"]]);
    sec("Source", 72, [["Fake Tube"], ["Fake Channel", "out"], ["Fake Live"], ["Fake Sources"]]);
    sec("Frequency", 32, [["Daily"], ["Weekly"], ["Monthly"]]);
    H.text(p, "Hide finished", 20, y + 12, 16, 400, "onSurface", { lh: 24 });
    H.sw(p, w - 72, y + 8, false);
    const by = h - (phone ? 72 : 64);
    H.btn(p, "Cancel", 12, by, 84, 48, null, "primary");
    H.btn(p, "Reset", 96, by, 76, 48, null, "primary");
    H.btn(p, "Apply", 180, by, w - 200, 48, "primary", "onPrimary");
  };
  H.W = [
    ["Harbor Lights", "Series", "3 new", 0.6667, "#23303b", "#3f5563", "Watch", "play", ["Episode 1", "Episode 2"], 1],
    ["Lantern Street", "Comic", "4 new", 0.6667, "#5a62cf", "#8a5cb8", "Read", "book", ["Chapter 9", "Chapter 10"], 2],
    ["Paper Moon Station", "Series", "1 new", 0.6667, "#e2463f", "#c42760", "Watch", "play", ["Episode 1"], 0],
    ["Slow software stories", "Podcast", "2 new", 1, "#d98d3c", "#e6b84c", "Play", "play", ["Episode 41", "Episode 42"], 0],
    ["Fixture Press", "Book", "3 new", 0.6667, "#199a78", "#2ecb84", "Read", "book", ["Volume 2", "Volume 3"], 1],
    ["The reading room", "Audiobook", "3 new", 1, "#d5424a", "#ea6748", "Play", "play", ["Part 1", "Part 2"], 1],
  ];
  H.work = (p, d, x, y, w) => {
    const c = H.box(p, "work card/" + d[0], x, y, w, 280, "surfaceContainer", 16);
    const cw = d[3] < 1 ? 88 : 112,
      ch = d[3] < 1 ? 132 : 112;
    H.rect(c, "cover", 16, 16, cw, ch, [d[4], d[5]], 12);
    const tx = 16 + cw + 16,
      tw = w - tx - 44;
    H.text(c, d[0], tx, 16, 16, 600, "onSurface", { w: tw, lh: 24 });
    H.icon(c, "more", w - 36, 16, 24, "onSurfaceVariant");
    H.text(c, d[1] + " · " + d[2], tx, 42, 14, 400, "onSurfaceVariant", { w: tw + 28, lh: 20 });
    H.btn(c, d[6] + " " + d[8][0].toLowerCase(), tx, 16 + ch - 48, w - tx - 16, 48, "secondaryContainer", "onSecondaryContainer", d[7]);
    let ey = 156;
    d[8].forEach((e, i) => {
      H.text(c, e, 16, ey + 12, 14, 500, "onSurface", { lh: 20 });
      H.text(c, i ? "Yesterday" : "Today", w - 120, ey + 14, 12, 400, "onSurfaceVariant", { w: 64, lh: 16, align: "right" });
      H.icon(c, "check", w - 40, ey + 10, 24, "onSurfaceVariant");
      if (i) H.rect(c, "divider", 16, ey - 1, w - 32, 1, "outlineVariant");
      ey += 44;
    });
    if (d[9]) H.text(c, "+" + d[9] + " more", 16, ey + 4, 12, 600, "primary", { lh: 16 });
    return c;
  };
  return H;
}
