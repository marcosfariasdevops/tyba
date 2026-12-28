// Every "is it the same work?" suggestion on one page, handled many at once
export function suggestions(H, penpot) {
  const P = H.P;
  Object.assign(H.I, {
    link: "M9 15l6-6M10 6l2-2a4 4 0 0 1 6 6l-2 2M14 18l-2 2a4 4 0 0 1-6-6l2-2",
    box: "M5 5h14v14H5z",
  });
  const S = [
    ["The Tidewatch Tapes", "Series · My server + Harbor Shows", "Same title · 8 episodes match", 2, 8],
    ["Lantern Street", "Comic · Harbor Comics + Pier Archive", "Same title · 12 chapters match", 4, 2],
    ["Paper Moon Station", "Series · My server + Pier Archive", "Same title and year", 5, 3],
    ["Static Nine", "Series · From your media link", "You linked them before", 3, 6],
    ["The Keeper", "Comic · From your media link", "You linked them before", 9, 1],
  ];
  const box = (p, x, y, on) => {
    const b = H.box(p, "checkbox", x, y, 20, 20, on ? "primary" : null, 4);
    if (on) H.icon(b, "check", 2, 2, 16, "onPrimary");
    else {
      b.strokes = [{ strokeColor: H.hex("onSurfaceVariant"), strokeOpacity: 1, strokeWidth: 2, strokeAlignment: "inner", strokeStyle: "solid" }];
    }
  };
  const covers = (r, x, y, d) => {
    H.rect(r, "cover a", x, y, 40, 60, P[d[3]], 8);
    H.rect(r, "cover b", x + 28, y + 12, 40, 60, P[d[4]], 8);
  };
  const chips = (p, x, y, w, labels) => {
    const r = H.row(p, "filter", x, y, w, 32, true);
    labels.forEach((c, i) => H.chip(r, c, i ? undefined : "in"));
  };
  const wide = (name, x, y, sel) => {
    const [f, m] = H.sx(name, x, y, 1, 264);
    H.text(m, "Library", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.icon(m, "more", 224, 20, 24, "onSurface");
    let ny = 60;
    const sec = (t) => {
      H.text(m, t, 24, ny, 14, 600, "primary", { lh: 20 });
      ny += 24;
    };
    const item = (i, t, n, on) => {
      const r = H.box(m, "section/" + t, 8, ny, 248, 41, on ? "secondaryContainer" : "surfaceContainer", on ? 20 : 4);
      H.icon(r, i, 16, 8, 24, on ? "onSecondaryContainer" : "onSurfaceVariant");
      H.text(r, t, 56, 10, 14, on ? 600 : 500, on ? "onSecondaryContainer" : "onSurface", { lh: 20 });
      if (n) H.text(r, n, 192, 10, 14, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
      ny += 43;
    };
    sec("Media");
    item("lib", "All", "214");
    item("play", "Videos", "61");
    item("subs", "Series", "9");
    item("grid", "Comics", "14");
    ny += 10;
    sec("Lists");
    item("link", "Suggestions", "5", true);
    item("clock", "History");
    item("queue", "Queue");
    item("flag", "Bookmarks");
    item("list", "Playlists");
    item("dl", "Downloads");
    const d = H.box(f, "detail pane", 368, 8, 904, 784, "surface", 16);
    H.text(d, sel ? sel + " selected" : "Suggestions", 24, 18, 22, 600, "onSurface", { lh: 28 });
    if (sel) {
      H.btn(d, "Keep separate", 608, 12, 152, 40, null, "primary");
      H.btn(d, "Join " + sel, 768, 12, 112, 40, "primary", "onPrimary", "link");
    } else H.btn(d, "Select all", 760, 12, 120, 40, null, "primary", "check");
    chips(d, 24, 72, 700, ["All", "Series", "Comics", "From media links", "Kept separate"]);
    S.forEach((s, i) => {
      const on = sel && i < sel;
      const r = H.box(d, "suggestion/" + s[0], 24, 120 + i * 104, 856, 96, on ? "secondaryContainer" : "surfaceContainer", 16);
      box(r, 16, 38, on);
      covers(r, 56, 12, s);
      H.text(r, s[0], 144, 14, 16, 600, "onSurface", { lh: 24 });
      H.text(r, s[1], 144, 42, 14, 400, "onSurfaceVariant", { lh: 20 });
      H.text(r, s[2], 144, 66, 12, 400, "tertiary", { lh: 16 });
      if (!sel) {
        H.btn(r, "Keep separate", 600, 28, 140, 40, null, "primary");
        H.btn(r, "Join", 748, 28, 92, 40, "secondaryContainer", "onSecondaryContainer");
      }
    });
  };
  const phone = (name, x, y, sel) => {
    const f = H.sc(name, x, y);
    H.icon(f, sel ? "x" : "back", 16, 24, 24, "onSurface");
    H.text(f, sel ? sel + " selected" : "Suggestions", 56, 22, 22, 600, "onSurface", { lh: 28 });
    H.icon(f, sel ? "check" : "more", 350, 24, 24, "onSurface");
    chips(f, 16, 72, 374, ["All", "Series", "Comics", "From media links"]);
    S.forEach((s, i) => {
      const on = sel && i < sel;
      const r = H.box(f, "suggestion/" + s[0], 16, 120 + i * 112, 358, 104, on ? "secondaryContainer" : "surfaceContainer", 16);
      covers(r, 12, 14, s);
      H.text(r, s[0], 96, 14, 14, 600, "onSurface", { w: 220, lh: 20 });
      H.text(r, s[1].split(" · ")[1], 96, 40, 12, 400, "onSurfaceVariant", { w: 250, lh: 16 });
      H.text(r, s[2], 96, 62, 12, 400, "tertiary", { lh: 16 });
      if (sel) box(r, 322, 14, on);
      else H.icon(r, "more", 322, 14, 24, "onSurfaceVariant");
    });
    if (sel) {
      const b = H.box(f, "selection bar", 0, 764, 390, 80, "surfaceContainer");
      H.btn(b, "Keep separate", 16, 16, 170, 48, null, "primary");
      H.btn(b, "Join " + sel, 198, 16, 176, 48, "primary", "onPrimary", "link");
    } else H.nav(f, true, 1);
  };
  wide("Sources 8 suggestions · expanded", 0, 0, 0);
  wide("Sources 8 suggestions selected · expanded", 1360, 0, 3);
  {
    const f = H.sc("Sources 8 library entry · compact", 0, 900);
    H.text(f, "Library", 16, 18, 22, 600, "onSurface", { lh: 28 });
    H.icon(f, "search", 302, 20, 24, "onSurface");
    H.icon(f, "more", 350, 20, 24, "onSurface");
    [["lib", "All", "214"], ["play", "Videos", "61"], ["subs", "Series", "9"], ["grid", "Comics", "14"]].forEach((d, i) => {
      const r = H.box(f, "media/" + d[1], 16 + (i % 2) * 183, 60 + Math.floor(i / 2) * 60, 175, 52, "surfaceContainer", 16);
      H.icon(r, d[0], 16, 14, 24, "onSurfaceVariant");
      H.text(r, d[1], 52, 16, 14, 500, "onSurface", { lh: 20 });
      H.text(r, d[2], 119, 16, 14, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
    });
    H.text(f, "Lists", 16, 188, 14, 600, "primary", { lh: 20 });
    [["link", "Suggestions", "5"], ["clock", "History"], ["queue", "Queue"], ["flag", "Bookmarks"], ["list", "Playlists"], ["dl", "Downloads"]].forEach((d, i) => {
      const r = H.box(f, "section/" + d[1], 8, 216 + i * 50, 374, 48, "surfaceContainer", 4);
      H.icon(r, d[0], 16, 12, 24, i ? "onSurfaceVariant" : "primary");
      H.text(r, d[1], 56, 14, 14, 500, "onSurface", { lh: 20 });
      if (d[2]) {
        H.rect(r, "badge", 328, 14, 24, 20, "primary", 10);
        H.text(r, d[2], 328, 16, 11, 600, "onPrimary", { w: 24, lh: 16, align: "center" });
      }
    });
    H.nav(f, true, 1);
  }
  phone("Sources 8 suggestions · compact", 470, 900, 0);
  phone("Sources 8 suggestions selected · compact", 940, 900, 3);
}
