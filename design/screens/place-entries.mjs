// Approved: an entry without a number gets its place from the list of what matches, by season and number or apart from the others
export function placeEntries(H) {
  const B = {};
  B.outline = (b, c = "outline", w = 1) => {
    b.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "inner", strokeStyle: "solid" }];
    b.token = { ...b.token, strokeColor: "color." + c };
    return b;
  };
  B.scrim = (f) => H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.6 });
  // text button; `end` is its right edge, so a row of them closes on the trailing side
  B.tb = (p, label, end, y, color = "primary", icon) => {
    const w = Math.round(label.length * 7.3 + (icon ? 54 : 24));
    H.btn(p, label, end - w, y, w, 40, null, color, icon);
    return end - w;
  };
  B.actions = (p, y, w, no, yes, o = {}) => {
    const x = B.tb(p, yes, w - 16, y, o.color, o.icon || "check");
    if (no) B.tb(p, no, x - 8, y);
  };
  B.radio = (p, x, y, on) => {
    B.outline(H.box(p, "radio", x, y, 20, 20, null, 10), on ? "primary" : "onSurfaceVariant", 2);
    if (on) H.rect(p, "radio dot", x + 5, y + 5, 10, 10, "primary", 5);
  };
  // outlined text field: the label sits on the border
  B.field = (p, x, y, w, label, value, o = {}) => {
    const bg = o.bg || "surfaceContainerHigh";
    const c = o.focus ? "primary" : "outline";
    B.outline(H.box(p, "field/" + label, x, y, w, 56, null, 4), c, o.focus ? 2 : 1);
    H.rect(p, "label gap", x + 12, y - 2, Math.round(label.length * 6 + 13), 6, bg);
    H.text(p, label, x + 16, y - 8, 12, 400, o.focus ? "primary" : "onSurfaceVariant", { lh: 16 });
    H.text(p, value, x + 16, y + 16, 16, 400, "onSurface", { lh: 24 });
    if (o.focus) H.rect(p, "cursor", x + 17 + value.length * 9, y + 18, 2, 20, "primary");
    if (o.menu) H.icon(p, "down", x + w - 36, y + 16, 24, "onSurfaceVariant");
  };
  B.sheet = (f, h, title) => {
    B.scrim(f);
    const s = H.box(f, "bottom sheet", 0, 844 - h, 390, h, "surfaceContainerLow", [28, 28, 0, 0]);
    s.clipContent = true;
    H.rect(s, "drag handle", 179, 22, 32, 4, "onSurfaceVariant", 2);
    H.text(s, title, 16, 48, 22, 600, "onSurface", { w: 358, lh: 28 });
    return s;
  };
  B.dialog = (f, w, h, title) => {
    B.scrim(f);
    const d = H.box(f, "dialog", Math.round((f.width - w) / 2), Math.round((f.height - h) / 2), w, h, "surfaceContainerHigh", 28);
    H.text(d, title, 24, 24, 24, 500, "onSurface", { w: w - 48, lh: 32 });
    return d;
  };
  const P = H.P,
    T = "The Tidewatch Tapes";
  const phonePage = (name, x, y) => {
    const f = H.sc(name, x, y);
    H.fade(f, 390, 320, P[2][0]);
    H.icon(f, "back", 16, 28, 24, "onSurface");
    H.icon(f, "dl", 302, 28, 24, "onSurface");
    H.icon(f, "more", 350, 28, 24, "onSurface");
    H.rect(f, "cover", 16, 72, 112, 168, P[2], 12);
    H.text(f, T, 144, 74, 24, 600, "onSurface", { w: 232, lh: 30 });
    H.text(f, "Pier Nine Pictures", 144, 108, 14, 500, "primary", { lh: 20 });
    H.text(f, "Video · Ongoing", 144, 130, 14, 400, "onSurfaceVariant", { lh: 20 });
    B.outline(H.btn(f, "2 sources", 144, 166, 112, 32, null, "onSurface"), "outlineVariant").children;
    H.text(f, "5 of 17 episodes", 144, 212, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.prog(f, 144, 234, 230, 0.3);
    H.btn(f, "Continue · S2 E2, 12:30", 16, 256, 358, 56, "primary", "onPrimary", "play");
    H.btn(f, "Watching", 16, 320, 147, 48, "secondaryContainer", "onSecondaryContainer", "save");
    H.btn(f, "Following", 171, 320, 147, 48, "secondaryContainer", "onSecondaryContainer", "check");
    H.ib(f, "bell", 326, 320, "surfaceContainerHigh");
    return f;
  };
  const widePage = (name, x, y) => {
    const [f, m] = H.main(name, x, y, 1, P[2][0]);
    H.tools(m, 816, 28, ["search", "sort", "more"]);
    [["Season 1", "Watched", P[0]], ["Season 2", "1 of 4", P[2]], ["Season 3", "5 episodes", P[5]], ["Season 4", "2 episodes", P[6]], ["Specials", "2 episodes", P[1]]].forEach((g, i) => {
      const a = H.rect(m, "cover", 24 + i * 104, 72, 88, 132, g[2], 12);
      if (i === 1) B.outline(a, "primary", 3);
      H.text(m, g[0], 24 + i * 104, 210, 14, 500, i === 1 ? "primary" : "onSurface", { lh: 20 });
      H.text(m, g[1], 24 + i * 104, 230, 12, 400, "onSurfaceVariant", { lh: 16 });
    });
    H.text(m, "Season 2", 24, 262, 22, 600, "onSurface", { lh: 28 });
    H.text(m, "E1–4 · 1 of 4 watched", 24, 292, 14, 400, "onSurfaceVariant", { lh: 20 });
    const r = H.row(m, "source filter", 24, 324, 776, 32, true);
    ["All sources", "Harbor Shows", "Pier Archive"].forEach((c, i) => H.chip(r, c, i ? undefined : "in"));
    ["1. The first reel is blank", "2. Low water", "3. Someone else’s voice", "4. What the harbor master kept"].forEach((t, i) => {
      const cx = 24 + (i % 3) * 264, cy = 372 + Math.floor(i / 3) * 212;
      H.rect(m, "art", cx, cy, 248, 140, P[(i * 3 + 2) % 10], 12);
      H.badge(m, "24:00", cx + 242, cy + 6, true);
      H.text(m, t, cx, cy + 148, 14, 500, "onSurface", { lh: 20 });
      H.text(m, "Harbor Shows +1", cx, cy + 170, 12, 400, "onSurfaceVariant", { lh: 16 });
    });
    const s = H.pane(f, "supporting pane");
    H.fade(s, 344, 320, P[2][0]);
    H.rect(s, "cover", 16, 16, 112, 168, P[2], 12);
    H.text(s, T, 144, 18, 22, 600, "onSurface", { w: 188, lh: 28 });
    H.text(s, "Video · 2021 · 2 sources", 144, 84, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.btn(s, "Continue · S2 E2, 12:30", 16, 200, 312, 56, "primary", "onPrimary", "play");
    H.btn(s, "Watching", 16, 264, 152, 48, "secondaryContainer", "onSecondaryContainer", "save");
    H.btn(s, "Following", 176, 264, 152, 48, "secondaryContainer", "onSecondaryContainer", "check");
    H.text(s, "Sources", 16, 336, 14, 600, "primary", { lh: 20 });
    [["Harbor Shows · preferred", "13 episodes"], ["Pier Archive", "16 episodes"]].forEach(([a, b], i) => {
      const r2 = H.box(s, "source/" + a, 16, 364 + i * 68, 312, 64, "surfaceContainer", 16);
      H.rect(r2, "source icon", 12, 12, 40, 40, "primaryContainer", 20);
      H.text(r2, a[0], 12, 22, 14, 600, "onPrimaryContainer", { w: 40, lh: 20, align: "center" });
      H.text(r2, a, 64, 12, 14, 500, "onSurface", { lh: 20 });
      H.text(r2, b, 64, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.icon(r2, "more", 276, 20, 24, "onSurfaceVariant");
    });
    return f;
  };

  // the entries of the row; `after` is what the list shows once both have an answer
  const LOOSE = ["Making of the Tapes", "Holiday special"];
  const list = (p, x, y, w, after) => {
    const row = (name, line, h, tone, icon) => {
      const r = H.box(p, "match/" + name, x, y, w, h, tone || "surfaceContainer", 12);
      const fg = tone ? "onErrorContainer" : "onSurface";
      H.text(r, name, 16, 8, 14, 500, fg, { lh: 20 });
      H.text(r, line, 16, 30, 12, 400, tone ? fg : "onSurfaceVariant", { lh: 16 });
      H.icon(r, icon, w - 40, 16, 24, tone ? fg : "primary");
      y += h + 4;
      return r;
    };
    row("Season 1", after ? "5 of 5 match" : "4 of 4 match", 56, null, "check");
    row("Season 2", "4 of 4 match", 56, null, "check");
    row("Season 3", "4 match · 1 only in Pier Archive", 56, null, "check");
    row("Season 4", "Only in Pier Archive", 56, null, "check");
    const entry = (r, i, line, fg, sub) => {
      const ey = 60 + i * 56;
      H.rect(r, "divider", 16, ey, w - 32, 1, sub === "onErrorContainer" ? { c: "#FFFFFF", o: 0.2 } : "outlineVariant");
      const two = !!line;
      H.text(r, LOOSE[i], 16, ey + (two ? 8 : 18), 14, 500, fg, { lh: 20 });
      if (two) H.text(r, line, 16, ey + 30, 12, 400, sub, { lh: 16 });
    };
    if (!after) {
      const r = row("Other episodes", "2 could not be placed", 172, "errorContainer", "up");
      LOOSE.forEach((_, i) => {
        entry(r, i, "Choose its place", "onErrorContainer", "onErrorContainer");
        H.icon(r, "right", w - 40, 60 + i * 56 + 16, 24, "onErrorContainer");
      });
    } else {
      const r = row("Placed by you", "2 episodes", 172, null, "up");
      ["Season 1, episode 5", "Apart from the others"].forEach((l, i) => {
        entry(r, i, l, "onSurface", "onSurfaceVariant");
        H.icon(r, "right", w - 40, 60 + i * 56 + 16, 24, "onSurfaceVariant");
      });
    }
    return y;
  };
  const HELP = "Episodes are matched by season and number.";
  const matchPhone = (f, after) => {
    const s = B.sheet(f, 624, "Match episodes");
    H.text(s, HELP, 16, 82, 14, 400, "onSurfaceVariant", { w: 358, lh: 20 });
    list(s, 16, 122, 358, after);
    B.tb(s, "Close", 374, 568);
  };
  const matchWide = (f, after) => {
    const d = B.dialog(f, 560, 592 - 24, "Match episodes");
    H.text(d, HELP, 24, 68, 14, 400, "onSurfaceVariant", { w: 512, lh: 20 });
    list(d, 24, 104, 512, after);
    B.tb(d, "Close", 536, 568 - 52);
  };

  // choice: place, apart or source; returns nothing, draws from y
  const place = (p, x, y, w, o, bg) => {
    H.text(p, o.name, x, y, 14, 500, "onSurface", { lh: 20 });
    H.text(p, "Pier Archive · 24:00", x, y + 22, 12, 400, "onSurfaceVariant", { lh: 16 });
    y += 54;
    const opt = (key, title, sub) => {
      B.radio(p, x + 4, y + (sub ? 18 : 14), o.pick === key);
      H.text(p, title, x + 40, y + (sub ? 8 : 12), 16, 400, "onSurface", { lh: 24 });
      if (sub) H.text(p, sub, x + 40, y + 34, 14, 400, "onSurfaceVariant", { w: w - 40, lh: 20 });
      y += sub ? 64 : 48;
    };
    opt("place", "Season and number");
    if (o.pick === "place") {
      const fw = w - 40, nw = 104;
      B.field(p, x + 40, y + 12, fw - nw - 8, "Season", o.season, { menu: true, bg });
      B.field(p, x + 40 + fw - nw, y + 12, nw, "Number", o.number, { focus: true, bg });
      H.icon(p, o.hit[0], x + 40, y + 80, 18, "onSurfaceVariant");
      H.text(p, o.hit[1], x + 66, y + 80, 12, 400, "onSurfaceVariant", { w: fw - 26, lh: 16 });
      y += 124;
    }
    opt("apart", "Keep apart", "It matches no other episode.");
    if (o.placed) opt("source", "Go back to what the source says", "It has no place again.");
  };
  const A = { name: "Making of the Tapes", pick: "place", season: "Season 1", number: "5", hit: ["link2", "Same episode as “5. How it was made”, from Harbor Shows"] };
  const C = { name: "Holiday special", pick: "apart" };
  const D = { ...A, placed: true };
  H.I.link2 = "M9 15l6-6M10 6l2-2a4 4 0 0 1 6 6l-2 2M14 18l-2 2a4 4 0 0 1-6-6l2-2";
  const placePhone = (f, o) => {
    const h = 48 + 40 + 54 + 48 + (o.pick === "place" ? 124 : 0) + 64 + (o.placed ? 64 : 0) + 72;
    const s = B.sheet(f, h, "Place episode");
    place(s, 16, 88, 358, o, "surfaceContainerLow");
    B.actions(s, h - 56, 390, "Cancel", "Save");
  };

  let f;
  const X = (i) => i * 450;
  f = phonePage("Place entries 1 Unplaced open · compact", X(0), 0); matchPhone(f);
  f = phonePage("Place entries 2 Season and number · compact", X(1), 0); placePhone(f, A);
  f = phonePage("Place entries 3 Keep apart · compact", X(2), 0); placePhone(f, C);
  f = phonePage("Place entries 4 After placing · compact", X(3), 0); matchPhone(f, true);
  f = phonePage("Place entries 5 Change the choice · compact", X(4), 0); placePhone(f, D);
  f = widePage("Place entries 1 Unplaced open · expanded", 0, 920); matchWide(f);
  f = widePage("Place entries 2 Season and number · expanded", 1340, 920);
  const d = B.dialog(f, 560, 420, "Place episode");
  place(d, 24, 68, 512, A, "surfaceContainerHigh");
  B.actions(d, 420 - 60, 560, "Cancel", "Save");
}

