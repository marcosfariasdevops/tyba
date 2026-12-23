// Feed: Recent, its filter editor and the Inbox
export function feed(H, penpot) {
  const P = H.P;
  const M = ["All", "Videos", "Series", "Comics", "Music", "Podcasts", "Books"];
  const hx = (name, x, W, sel, n, open) => {
    const [f, m] = H.sx(name, x, 0, 0, W);
    H.srch(m, 24, 8, 520, "Search the feed");
    H.tools(m, W - 16, 24, ["subs", "ref", "more"]);
    H.tabs(m, 72, W, sel);
    H.quick(m, 24, 124, W - 48, n ? ["2 types", ...M.slice(0, 5)] : W < 900 ? M.slice(0, 6) : M, 0, n, false, open);
    return [f, m];
  };
  const hc = (name, x, sel, n) => {
    const f = H.sc(name, x, 900);
    H.srch(f, 16, 8, 262, "Search the feed");
    H.icon(f, "subs", 302, 24, 24, "onSurface");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    H.tabs(f, 64, 390, sel);
    H.quick(f, 16, 116, 358, n ? ["2 types", "All", "Videos"] : ["All", "Videos", "Series", "Comics"], 0, n, true);
    return f;
  };
  const N = [
    ["Lantern Street", "4 new chapters", 0.6667, 2],
    ["Dockside Radio", "2 new episodes", 1, 1],
    ["The Harbor Almanac", "New volume", 0.6667, 8],
    ["The Quiet Pixel", "1 new album", 1, 5],
    ["Paper Moon Station", "1 new episode", 0.6667, 4],
  ];
  const hi = (p, x, y, w, d) => {
    const c = H.box(p, "highlight/" + d[0], x, y, w, 96, "surfaceContainer", 16);
    const cw = d[2] < 1 ? 56 : 80;
    H.rect(c, "cover", 8, 8, cw, 80, P[d[3]], 10);
    H.text(c, d[0], cw + 24, 26, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], cw + 24, 50, 12, 500, "primary", { lh: 16 });
    H.icon(c, "right", w - 36, 36, 24, "onSurfaceVariant");
  };
  const sel = [0, 1, 3, 6, 8, 11, 14].map((i) => H.D[i].slice());
  sel[4][7] = 1;
  {
    const [f, m] = hx("Recent · expanded", 0, 824, 0, 0);
    H.flow(m, 24, 184, 776, 16, 200, 784, H.D);
    const s = H.pane(f, "highlights pane");
    H.text(s, "Also new", 16, 20, 22, 600, "onSurface", { lh: 28 });
    H.text(s, "New from what you follow", 16, 50, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(s, "x", 300, 22, 24, "onSurfaceVariant");
    N.forEach((d, i) => hi(s, 16, 84 + i * 104, 312, d));
    H.btn(s, "Open the Inbox", 16, 612, 312, 48, "secondaryContainer", "onSecondaryContainer");
  }
  {
    const [f, m] = hx("Recent, filters open · expanded", 1360, 824, 0, 3, true);
    const a = H.row(m, "applied filters", 24, 180, 776, 32);
    H.chip(a, "Videos", "in", "x");
    H.chip(a, "Series", "in", "x");
    H.chip(a, "No Fake Channel", "out", "x");
    H.flow(m, 24, 224, 776, 16, 200, 784, sel);
    H.panel(H.pane(f, "filters pane", "surfaceContainerHigh"), 344, 784, false);
  }
  {
    const f = hc("Recent · compact", 0, 0, 0);
    H.text(f, "Also new", 16, 172, 14, 600, "primary", { lh: 20 });
    hi(f, 16, 200, 250, N[0]);
    hi(f, 278, 200, 250, N[1]);
    H.flow(f, 16, 312, 358, 12, 190, 764, H.D, 2);
    H.nav(f, true);
  }
  {
    const f = hc("Filters · compact", 1360, 0, 3);
    H.nav(f, true);
    H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
    H.panel(H.box(f, "filters sheet", 0, 180, 390, 664, "surfaceContainerLow", [28, 28, 0, 0]), 390, 664, true);
  }
  const bar = (p, x, y, w) => {
    H.text(p, w < 500 ? "6 works" : "6 works with something new", x, y + 14, 14, 600, "onSurface", { lh: 20 });
    H.text(p, "Mark all seen", x + w - 100, y + 14, 14, 600, "primary", { w: 100, lh: 20, align: "right" });
    H.text(p, w < 500 ? "Older than…" : "Mark seen older than…", x + w - (w < 500 ? 210 : 276), y + 14, 14, 600, "primary", { lh: 20 });
  };
  {
    const [f, m] = hx("Inbox · expanded", 2720, 1176, 1, 0);
    bar(m, 24, 172, 1128);
    H.W.forEach((d, i) => H.work(m, d, 24 + (i % 3) * 381.33, 224 + Math.floor(i / 3) * 296, 365.33));
  }
  {
    const f = hc("Inbox · compact", 2720, 1, 0);
    bar(f, 16, 164, 358);
    H.W.slice(0, 2).forEach((d, i) => H.work(f, d, 16, 212 + i * 292, 358));
    H.nav(f, true);
  }
}
