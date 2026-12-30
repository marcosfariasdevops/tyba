// Upcoming: a release calendar built from each follow's posting rhythm
export function upcoming(H) {
  const P = H.P;
  Object.assign(H.I, {
    cal: "M5 6h14v14H5zM5 10h14M9 4v4M15 4v4",
    agenda: "M4 6h2M4 12h2M4 18h2M9 6h11M9 12h11M9 18h11",
    left: "M14 7l-5 5 5 5",
  });
  // confidence: scheduled (the source says), regular (weekly slot), estimate (median gap), late
  const TONE = {
    sched: ["primary", "onPrimary", "check"],
    regular: ["secondaryContainer", "onSecondaryContainer", "ref"],
    estimate: [null, "onSurfaceVariant", "clock"],
    late: ["errorContainer", "onErrorContainer", "clock"],
    out: ["surfaceContainerHighest", "onSurfaceVariant", "check"],
  };
  // name: art, ratio
  const ART = { code: [1, "w"], slow: [1, "s"], lantern: [2, "p"], mountain: [8, "w"], harbor: [0, "p"], night: [5, "p"], paper: [4, "p"], almanac: [6, "p"] };
  // a cover in a day cell, as Stremio shows posters: solid = out or known, faded and outlined = estimate
  const thumb = (p, x, y, w, h, key, kind) => {
    const r = H.rect(p, "cover/" + key, x, y, w, h, P[ART[key][0]], 6);
    if (kind === "estimate") {
      r.opacity = 0.5;
      const o = H.box(p, "estimate", x, y, w, h, null, 6);
      outline(o);
    }
    if (kind === "seen") {
      r.opacity = 0.45;
      H.rect(p, "seen", x + w - 14, y + h - 14, 16, 16, "primary", 8);
      H.icon(p, "check", x + w - 12, y + h - 12, 12, "onPrimary");
    }
    if (kind === "new") H.rect(p, "new", x + w - 8, y - 4, 12, 12, "error", 6);
    if (kind === "sched") {
      const o = H.box(p, "scheduled", x - 2, y - 2, w + 4, h + 4, null, 8);
      outline(o, "primary");
    }
  };
  const outline = (b, c = "outline") => (b.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: 1, strokeAlignment: "inner", strokeStyle: "solid" }]);
  const pillW = (t) => Math.round(t.length * 6.5 + 40);
  const pill = (p, x, y, kind, label) => {
    const [bg, fg, icon] = TONE[kind], w = pillW(label);
    const b = H.box(p, "when/" + label, x, y, w, 24, bg, 12);
    if (!bg) outline(b);
    H.icon(b, icon, 8, 4, 16, fg);
    H.text(b, label, 28, 4, 12, 600, fg, { lh: 16 });
    return w;
  };
  const cover = (p, x, y, art, ratio, h = 56) => {
    const w = ratio === "p" ? Math.round(h * 0.667) : ratio === "s" ? h : Math.round(h * 1.5);
    H.rect(p, "cover", x, y, w, h, P[art], 8);
    return w;
  };
  // title, line, kind, when, art, ratio
  const DAYS = [
    ["Today · Tue, Dec 29", [
      ["Night Shift", "Comic · Pier Archive · every 10 days", "late", "Late · due Dec 27", 5, "p"],
      ["Late night coding", "Live · Chess After Dark · Fake Tube", "sched", "21:00", 1, "w"],
      ["Slow software stories", "Podcast · Podcast / RSS · Tuesdays", "regular", "About 18:00", 1, "s"],
    ], "6 daily channels usually post today"],
    ["Tomorrow · Wed, Dec 30", [["Lantern Street", "Comic · Harbor Comics · Wednesdays", "regular", "About 12:00", 2, "p"]]],
    ["Thu, Dec 31", [["Mountain Daily", "Videos · Fake Channel · Thursdays", "regular", "About 17:30", 8, "w"]]],
    ["Week of Jan 4", [
      ["Harbor Lights", "Series · Harbor Shows · every 2 weeks", "estimate", "Around Jan 6", 0, "p"],
    ]],
    ["Later in January", [["Paper Moon Station", "Series · Harbor Shows · every month", "estimate", "Jan 11 – 17", 4, "p"]]],
    ["February", [["Paper Moon Station", "Series · one after that", "estimate", "Around Feb 14", 4, "p"]]],
  ];
  const agenda = (p, x, y, w, phone, picked) => {
    for (const [day, rows, daily] of DAYS) {
      H.text(p, day, x, y, 14, 600, "primary", { lh: 20 });
      y += 28;
      const n = rows.length + (daily ? 1 : 0);
      rows.forEach((d, i) => {
        const [title, line, kind, when, art, ratio] = d;
        const on = picked && title === "Paper Moon Station" && day.startsWith("Later");
        const h = phone ? 100 : 72;
        const c = H.box(p, "release/" + title, x, y, w, h, on ? "secondaryContainer" : "surfaceContainer", [i ? 6 : 16, i ? 6 : 16, i < n - 1 ? 6 : 16, i < n - 1 ? 6 : 16]);
        cover(c, 12, (h - 56) / 2, art, ratio);
        const tx = 108;
        H.text(c, title, tx, phone ? 10 : 14, 16, 500, "onSurface", { lh: 24 });
        H.text(c, phone ? line.split(" · ").filter((_, k) => k !== 1).join(" · ") : line, tx, phone ? 36 : 40, 12, 400, "onSurfaceVariant", { lh: 16 });
        if (phone) pill(c, tx, 64, kind, when);
        else {
          pill(c, w - pillW(when) - 60, 24, kind, when);
          H.icon(c, "more", w - 40, 24, 24, "onSurfaceVariant");
        }
        y += h + 2;
      });
      if (daily) {
        const c = H.box(p, "daily channels", x, y, w, 48, "surfaceContainer", [6, 6, 16, 16]);
        H.text(c, daily, 16, 14, 14, 500, "onSurfaceVariant", { lh: 20 });
        H.text(c, "Show", w - 92, 14, 14, 600, "primary", { w: 48, lh: 20, align: "right" });
        H.icon(c, "down", w - 40, 12, 24, "primary");
        y += 50;
      }
      y += 14;
    }
  };
  const seg = (p, x, y, phone) => {
    const items = [["Recent", phone ? 88 : 108], ["Inbox", phone ? 80 : 108], ["Upcoming", phone ? 108 : 124]];
    let cx = x;
    items.forEach(([l, w], i) => {
      const on = i === 2;
      const b = H.btn(p, l, cx, y, w, 40, on ? "primary" : "surfaceContainerHigh", on ? "onPrimary" : "onSurface");
      H.rad(b, on ? 20 : i ? 8 : [20, 8, 8, 20]);
      cx += w + 2;
    });
    return cx;
  };
  const CHIPS = ["All", "Videos", "Series", "Comics", "Music", "Podcasts"];
  const viewToggle = (p, x, y, month) => {
    [["agenda", !month], ["cal", month]].forEach(([icon, on], i) => {
      const b = H.box(p, "view/" + icon, x + i * 50, y, 48, 40, on ? "secondaryContainer" : "surfaceContainerHigh", on ? 20 : i ? [8, 20, 20, 8] : [20, 8, 8, 20]);
      H.icon(b, icon, 12, 8, 24, on ? "onSecondaryContainer" : "onSurfaceVariant");
    });
  };
  const wide = (name, x, y, month, applied) => {
    const [f, m] = H.sx(name, x, y, 0, 824);
    const end = seg(m, 24, 16, false);
    H.icon(m, "search", 824 - 88, 24, 24, "onSurface");
    H.icon(m, "tune", 824 - 44, 24, 24, applied ? "primary" : "onSurface");
    const r = H.row(m, "media chips", 24, 72, 660, 32, true);
    (applied ? ["2 types", ...CHIPS.slice(0, 4)] : CHIPS).forEach((c, i) => H.chip(r, c, i ? undefined : "in"));
    viewToggle(m, 824 - 122, 68, month);
    return [f, m];
  };
  const legend = (p, x, y) => {
    let cx = x;
    for (const [k, l] of [["sched", "Scheduled"], ["regular", "Usual day"], ["estimate", "Estimate"], ["late", "Late"]]) cx += pill(p, cx, y, k, l) + 8;
  };
  const why = (p, x, y, w) => {
    const c = H.box(p, "why this date", x, y, w, 208, "surfaceContainer", 16);
    H.text(c, "Why Jan 11 – 17", 16, 16, 14, 600, "primary", { lh: 20 });
    H.text(c, "About one episode a month. Last releases:", 16, 44, 14, 400, "onSurface", { w: w - 32, lh: 20 });
    [["Ep. 8", "Dec 15", 30], ["Ep. 7", "Nov 15", 33], ["Ep. 6", "Oct 13", 29], ["Ep. 5", "Sep 14", 0]].forEach(([e, d, gap], i) => {
      H.text(c, e, 16, 76 + i * 24, 12, 500, "onSurface", { lh: 16 });
      H.text(c, d, 72, 76 + i * 24, 12, 400, "onSurfaceVariant", { lh: 16 });
      if (gap) H.text(c, gap + " days after", w - 116, 76 + i * 24, 12, 400, "onSurfaceVariant", { w: 100, lh: 16, align: "right" });
    });
    H.text(c, "The source says the series is ongoing.", 16, 180, 12, 400, "onSurfaceVariant", { lh: 16 });
  };
  const detail = (p, x, y, w) => {
    H.rect(p, "cover", x + (w - 112) / 2, y, 112, 168, P[4], 16);
    H.text(p, "Paper Moon Station", x, y + 184, 22, 600, "onSurface", { w, lh: 28, align: "center" });
    H.text(p, "Next episode · Harbor Shows", x, y + 216, 14, 500, "onSurfaceVariant", { w, lh: 20, align: "center" });
    pill(p, x + (w - pillW("Jan 11 – 17")) / 2, y + 244, "estimate", "Jan 11 – 17");
    why(p, x, y + 284, w);
    H.btn(p, "Open series", x, y + 508, w, 48, "primary", "onPrimary");
    H.btn(p, "Notify me when it is out", x, y + 564, w, 48, "secondaryContainer", "onSecondaryContainer", "bell");
    H.btn(p, "Hide from Upcoming", x, y + 620, w, 40, null, "primary", "eye");
  };

  // 1. agenda
  {
    const [f, m] = wide("Upcoming agenda · expanded", 0, 0, false);
    agenda(m, 24, 124, 776, false, true);
    detail(H.pane(f, "details pane"), 16, 24, 312);
  }
  // 2. month
  const JAN = {
    "d29": [["code", "sched"], ["slow", "regular"], ["night", "late"]], "d30": [["lantern", "regular"]], "d31": [["mountain", "regular"]],
    5: [["slow", "regular"]], 6: [["harbor", "estimate"], ["lantern", "regular"]], 7: [["mountain", "regular"]], 8: [["night", "estimate"]],
    12: [["slow", "regular"]], 13: [["lantern", "regular"]], 14: [["paper", "estimate"], ["mountain", "regular"], ["almanac", "estimate"]],
    19: [["slow", "regular"]], 20: [["harbor", "estimate"], ["lantern", "regular"]], 21: [["mountain", "regular"]],
    26: [["slow", "regular"]], 27: [["lantern", "regular"]], 28: [["mountain", "regular"]],
  };
  const DEC = {
    "d30": [["paper", "seen"]],
    1: [["slow", "seen"]], 2: [["lantern", "seen"]], 3: [["mountain", "seen"]], 7: [["night", "seen"]], 8: [["slow", "seen"]], 9: [["lantern", "seen"], ["harbor", "seen"]], 10: [["mountain", "seen"]],
    15: [["paper", "seen"], ["slow", "seen"]], 16: [["lantern", "seen"]], 17: [["mountain", "seen"], ["night", "seen"]], 22: [["slow", "new"]], 23: [["lantern", "new"], ["harbor", "seen"]], 24: [["mountain", "seen"]],
    28: [["code", "new"]], 29: [["code", "sched"], ["slow", "regular"], ["night", "late"]], 30: [["lantern", "regular"]], 31: [["mountain", "regular"]],
  };
  // [label, day, muted, events]; the grid starts on a Monday
  const cells = (dec) =>
    Array.from({ length: 35 }, (_, k) => {
      if (dec) {
        const day = k === 0 ? 30 : k <= 31 ? k : k - 31;
        const muted = k === 0 || k > 31;
        return [day, muted, muted ? (k === 0 ? DEC.d30 : []) : DEC[day] || []];
      }
      const prev = k < 4, day = prev ? 28 + k : k - 3;
      return [day, prev, (prev ? JAN["d" + day] : JAN[day]) || []];
    });
  const monthFrame = (name, x, y, dec) => {
    const [f, m] = wide(name, x, y, true);
    H.text(m, dec ? "December 2026" : "January 2027", 24, 126, 22, 600, "onSurface", { lh: 32 });
    H.icon(m, "left", 212, 130, 24, "onSurface");
    H.icon(m, "right", 244, 130, 24, "onSurface");
    H.btn(m, "Today", 276, 122, 72, 40, null, "primary");
    const cw = 110, ch = 112;
    ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].forEach((d, i) => H.text(m, d, 24 + i * (cw + 1), 172, 12, 600, "onSurfaceVariant", { w: cw, lh: 16, align: "center" }));
    cells(dec).forEach(([day, muted, ev], k) => {
      const today = day === 29 && (dec ? !muted : muted);
      const sel = dec ? day === 15 && !muted : day === 14 && !muted;
      const c = H.box(m, "day/" + k, 24 + (k % 7) * (cw + 1), 192 + Math.floor(k / 7) * (ch + 1), cw, ch, sel ? "surfaceContainerHighest" : "surfaceContainer", 8);
      if (today) H.rect(c, "today", 6, 6, 24, 24, "primary", 12);
      H.text(c, String(day), 6, 10, 12, 600, today ? "onPrimary" : muted ? "outline" : "onSurface", { w: 24, lh: 16, align: "center" });
      ev.slice(0, 3).forEach(([key, kind], i) => thumb(c, 6 + i * 34, 44, 30, 46, key, kind));
      if (ev.some((e) => e[1] === "late")) H.text(c, "Late", 40, 94, 11, 600, "error", { w: 64, lh: 14, align: "right" });
    });
    const s = H.pane(f, "day pane");
    H.text(s, dec ? "Tue, Dec 15" : "Thu, Jan 14", 16, 20, 22, 600, "onSurface", { lh: 28 });
    H.text(s, dec ? "2 came out" : "3 expected", 16, 50, 12, 400, "onSurfaceVariant", { lh: 16 });
    const rows = dec
      ? [["Paper Moon Station", "Episode 8 · The long tide", "out", "Watched", 4, "p"], ["Slow software stories", "Podcast · Tuesdays", "out", "Watched", 1, "s"]]
      : [["Paper Moon Station", "Series · next episode", "estimate", "Jan 11 – 17", 4, "p"], ["Mountain Daily", "Videos · Thursdays", "regular", "About 17:30", 8, "w"], ["The Harbor Almanac", "Book · every 2 months", "estimate", "Around Jan 14", 6, "p"]];
    rows.forEach((d, i) => {
      const c = H.box(s, "release/" + d[0], 16, 84 + i * 106, 312, 98, "surfaceContainer", 16);
      const w = cover(c, 12, 21, d[4], d[5]);
      H.text(c, d[0], w + 24, 12, 14, 600, "onSurface", { lh: 20 });
      H.text(c, d[1], w + 24, 36, 12, 400, "onSurfaceVariant", { lh: 16 });
      pill(c, w + 24, 62, d[2], d[3]);
    });
    H.text(s, "In the grid", 16, 420, 14, 600, "primary", { lh: 20 });
    const key = dec
      ? [["paper", "seen", "Watched or read"], ["slow", "new", "Out, not opened yet"], ["mountain", "regular", "Expected on its usual day"], ["code", "sched", "The source gave the date"]]
      : [["mountain", "regular", "Expected on its usual day"], ["paper", "estimate", "Estimate from the usual gap"], ["code", "sched", "The source gave the date"]];
    key.forEach(([a, k, t], i) => {
      thumb(s, 18, 450 + i * 56, 26, 38, a, k);
      H.text(s, t, 60, 460 + i * 56, 14, 400, "onSurface", { lh: 20 });
    });
  };
  monthFrame("Upcoming month · expanded", 1360, 0, false);
  monthFrame("Upcoming month, past releases · expanded", 5440, 0, true);
  // 3. filters
  const filters = (p, w, h, phone) => {
    if (phone) H.rect(p, "drag handle", w / 2 - 16, 12, 32, 4, "onSurfaceVariant", 2);
    let y = phone ? 32 : 20;
    H.text(p, "Filters", 20, y, 22, 600, "onSurface", { lh: 32 });
    H.icon(p, "x", w - 44, y + 4, 24, "onSurface");
    y += 52;
    const sec = (t, hh, chips) => {
      H.text(p, t, 20, y, 14, 600, "primary", { lh: 20 });
      const r = H.row(p, "facet/" + t, 20, y + 28, w - 40, hh);
      chips.forEach((c) => H.chip(r, c[0], c[1]));
      y += 28 + hh + 20;
    };
    sec("Type", 112, [["Videos"], ["Series", "in"], ["Comics", "in"], ["Music"], ["Podcasts"], ["Books"], ["Audiobooks"]]);
    sec("Source", 112, [["Harbor Shows", "in"], ["Harbor Comics"], ["Pier Archive"], ["Fake Channel"], ["Podcast / RSS"]]);
    sec("How sure", 72, [["Scheduled"], ["Usual day"], ["Estimate"]]);
    [["Only what I'm watching or reading", false], ["Show daily channels one by one", false]].forEach(([t, on]) => {
      H.text(p, t, 20, y + 6, 14, 400, "onSurface", { lh: 20 });
      H.sw(p, w - 72, y, on);
      y += 48;
    });
    const by = h - 64;
    H.btn(p, "Cancel", 12, by, 84, 48, null, "primary");
    H.btn(p, "Reset", 96, by, 76, 48, null, "primary");
    H.btn(p, "Apply", 180, by, w - 200, 48, "primary", "onPrimary");
  };
  {
    const [f, m] = wide("Upcoming filters · expanded", 2720, 0, false, true);
    const a = H.row(m, "applied filters", 24, 120, 776, 32);
    ["Series", "Comics", "Harbor Shows"].forEach((t) => H.chip(a, t, "in", "x"));
    agenda(m, 24, 168, 776, false);
    filters(H.pane(f, "filters pane", "surfaceContainerHigh"), 344, 784, false);
  }
  // 4. series page
  {
    const [f, m] = H.sx("Series page with next episode · expanded", 4080, 0, 1, 824);
    H.fade(m, 824, 220, P[4][0]);
    H.icon(m, "back", 24, 20, 24, "onSurface");
    H.text(m, "Season 1", 24, 70, 22, 600, "onSurface", { lh: 28 });
    const next = H.box(m, "next episode", 24, 112, 776, 72, null, 16);
    outline(next, "outlineVariant");
    H.icon(next, "cal", 16, 24, 24, "primary");
    H.text(next, "Episode 9 expected Jan 11 – 17", 56, 14, 16, 500, "onSurface", { lh: 24 });
    H.text(next, "About one episode a month", 56, 40, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.btn(next, "See in Upcoming", 616, 16, 144, 40, null, "primary");
    ["Episode 8 · The long tide", "Episode 7 · Paper boats", "Episode 6 · Night ferry", "Episode 5 · The keeper", "Episode 4 · Low water"].forEach((t, i) => {
      const c = H.box(m, "episode/" + t, 24, 192 + i * 90, 776, 88, "surfaceContainer", 12);
      cover(c, 12, 12, 4, "w", 64);
      H.text(c, t, 124, 20, 16, 500, "onSurface", { lh: 24 });
      H.text(c, ["Dec 15", "Nov 15", "Oct 13", "Sep 14", "Aug 15"][i] + " · 24 min", 124, 48, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.icon(c, "play", 732, 32, 24, "onSurface");
    });
    const s = H.pane(f, "supporting pane");
    H.rect(s, "cover", 113, 24, 118, 176, P[4], 16);
    H.text(s, "Paper Moon Station", 16, 216, 24, 600, "onSurface", { w: 312, lh: 32, align: "center" });
    H.text(s, "Series · Harbor Shows · Ongoing", 16, 252, 12, 400, "onSurfaceVariant", { w: 312, lh: 16, align: "center" });
    H.btn(s, "Watch episode 8", 16, 288, 312, 56, "primary", "onPrimary", "play");
    H.btn(s, "Saved", 16, 352, 152, 48, "secondaryContainer", "onSecondaryContainer", "save");
    H.btn(s, "Following", 176, 352, 152, 48, "secondaryContainer", "onSecondaryContainer", "check");
  }
  // phone
  const phone = (name, x, month) => {
    const f = H.sc(name, x, 900);
    seg(f, 12, 12, true);
    H.icon(f, "search", 310, 20, 24, "onSurface");
    H.icon(f, "more", 354, 20, 24, "onSurface");
    const r = H.row(f, "media chips", 16, 68, 250, 32, true);
    ["All", "Videos", "Series"].forEach((c, i) => H.chip(r, c, i ? undefined : "in"));
    H.icon(f, "tune", 350, 72, 24, "onSurface");
    viewToggle(f, 240, 64, month);
    return f;
  };
  {
    const f = phone("Upcoming agenda · compact", 0, false);
    agenda(f, 16, 120, 358, true);
    H.nav(f, true);
  }
  {
    const f = phone("Upcoming month · compact", 450, true);
    H.text(f, "January 2027", 16, 116, 18, 600, "onSurface", { lh: 28 });
    H.icon(f, "left", 310, 118, 24, "onSurface");
    H.icon(f, "right", 350, 118, 24, "onSurface");
    ["M", "T", "W", "T", "F", "S", "S"].forEach((d, i) => H.text(f, d, 16 + i * 51, 150, 12, 600, "onSurfaceVariant", { w: 51, lh: 16, align: "center" }));
    cells(false).forEach(([day, muted, ev], k) => {
      const x = 16 + (k % 7) * 51, y = 172 + Math.floor(k / 7) * 72;
      const sel = !muted && day === 14, today = muted && day === 29;
      if (sel) H.rect(f, "selected", x + 2, y, 47, 70, "surfaceContainerHighest", 10);
      if (today) H.rect(f, "today", x + 15, y + 2, 20, 20, "primary", 10);
      H.text(f, String(day), x, y + 4, 12, 600, today ? "onPrimary" : muted ? "outline" : "onSurface", { w: 51, lh: 16, align: "center" });
      if (ev.length) thumb(f, x + 13, y + 26, 26, 38, ev[0][0], ev[0][1]);
      if (ev.length > 1) {
        H.rect(f, "more bg", x + 30, y + 54, 20, 14, "secondaryContainer", 7);
        H.text(f, "+" + (ev.length - 1), x + 30, y + 54, 10, 600, "onSecondaryContainer", { w: 20, lh: 14, align: "center" });
      }
    });
    H.text(f, "Thu, Jan 14", 16, 542, 14, 600, "primary", { lh: 20 });
    [["Paper Moon Station", "Series · every month", "estimate", "Jan 11 – 17", 4, "p"], ["Mountain Daily", "Videos · Thursdays", "regular", "About 17:30", 8, "w"], ["The Harbor Almanac", "Book · every 2 months", "estimate", "Around Jan 14", 6, "p"]].forEach((d, i) => {
      const c = H.box(f, "release/" + d[0], 16, 568 + i * 102, 358, 100, "surfaceContainer", [i ? 6 : 16, i ? 6 : 16, i < 2 ? 6 : 16, i < 2 ? 6 : 16]);
      cover(c, 12, 22, d[4], d[5]);
      H.text(c, d[0], 108, 10, 16, 500, "onSurface", { lh: 24 });
      H.text(c, d[1], 108, 36, 12, 400, "onSurfaceVariant", { lh: 16 });
      pill(c, 108, 64, d[2], d[3]);
    });
    H.nav(f, true);
  }
  {
    const f = phone("Upcoming details · compact", 900, false);
    agenda(f, 16, 120, 358, true);
    H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
    const s = H.box(f, "details sheet", 0, 104, 390, 740, "surfaceContainerLow", [28, 28, 0, 0]);
    H.rect(s, "drag handle", 179, 12, 32, 4, "onSurfaceVariant", 2);
    detail(s, 24, 40, 342);
  }
  {
    const f = phone("Upcoming filters · compact", 1350, false);
    H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
    filters(H.box(f, "filters sheet", 0, 120, 390, 724, "surfaceContainerLow", [28, 28, 0, 0]), 390, 724, true);
  }
}
