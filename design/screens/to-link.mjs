// Library > To link: imported works that have no source yet, confirmed many at once or linked by hand
import { sectionList } from "./sections.mjs";

const TOTAL = 148,
  FOUND = 96,
  NONE = 52;
// title, type, source, what the import brought, evidence, cover
const FOUNDS = [
  ["Lantern Street", "Comic", "Harbor Comics", "In progress · 12 read · ★8", "Same MyAnimeList entry", 2],
  ["The Tidewatch Tapes", "Series", "My server · 1 other source", "Completed · 24 of 24 · ★9", "Same MyAnimeList entry", 6],
  ["Paper Moon Station", "Series", "Harbor Shows", "Planned", "Same AniList entry · imported as Kami no Tsuki", 4],
  ["The Keeper", "Comic", "Harbor Comics", "On hold · 9 read · ★7", "Same MyAnimeList entry", 9],
  ["Night Shift", "Comic", "Pier Archive", "Dropped · 4 read", "Same MyAnimeList entry", 1],
  ["Slow Harbor", "Series", "My server", "Completed · 12 of 12 · ★8", "Same MyAnimeList entry", 5],
];
const NONES = [
  ["Static Nine", "Series", "In progress · 5 of 12 · ★8"],
  ["Salt Road", "Comic", "Planned"],
  ["The Bakery", "Series", "Completed · 13 of 13 · ★7"],
];
const RESULTS = [
  ["Harbor Shows", 6, [["Static Nine", "Series · 2024", 0], ["Static Nine II", "Series · 2019", 3], ["Nine Static Days", "Series · 2021", 7], ["Static", "Series · 2016", 8], ["Channel Nine", "Series · 2011", 5]]],
  ["My server", 2, [["Static Nine", "Series · 12 episodes", 6], ["Statics", "Series · 8 episodes", 9]]],
];

export function toLink(H) {
  const { TINTS, group, win } = sectionList(H);
  const P = H.P;
  Object.assign(H.I, {
    link: "M9 15l6-6M10 6l2-2a4 4 0 0 1 6 6l-2 2M14 18l-2 2a4 4 0 0 1-6-6l2-2",
    addlink: "M8 12h7M10 7H7a5 5 0 0 0 0 10h3M14 7h3a5 5 0 0 1 5 5M18 14v7M14.500 17.500h7",
    heart: "M12 20C5 15 3 12 3 8.500A4.500 4.500 0 0 1 12 7a4.500 4.500 0 0 1 9 1.500C21 12 19 15 12 20z",
    all: "M4 4h12v12H4zM8 20h12V8M7 10l2.500 2.500L13.500 8",
  });
  const corners = (i, n) => [i ? 4 : 20, i ? 4 : 20, i < n - 1 ? 4 : 20, i < n - 1 ? 4 : 20];
  const typeIcon = { Series: "series", Comic: "comic" };
  const head = (p, t, x, y) => H.text(p, t, x, y, 14, 600, "primary", { lh: 20 });
  const outlined = (b, c = "outline", w = 1) => {
    b.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "inner", strokeStyle: "solid" }];
    b.token = { ...b.token, strokeColor: "color." + c };
    return b;
  };
  const box = (p, x, y, on) => {
    const b = H.box(p, "checkbox", x, y, 18, 18, on ? "primary" : null, 2);
    if (on) H.icon(b, "check", 1, 1, 16, "onPrimary");
    else outlined(b, "onSurfaceVariant", 2);
  };
  const chips = (p, x, y, w, looking) => {
    const r = H.row(p, "filter", x, y, w, 32, true);
    [`All ${TOTAL}`, `Found ${looking ? 38 : FOUND}`, `No source ${looking ? 110 : NONE}`, "Series", "Comics"].forEach((c, i) => H.chip(r, c, i ? undefined : "in"));
  };

  // ---- the window around the page
  const MEDIA = [["lib", "All", "214"], ["video", "Videos", "61"], ["series", "Series", "9"], ["comic", "Comics", "14"], ["note", "Music", "96"], ["mic", "Podcasts", "6"], ["book", "Books", "11"], ["phones", "Audiobooks", "3"]];
  const LISTS = (n) => [["link", "Suggestions", "5"], ...(n ? [["addlink", "To link", n]] : []), ["heart", "My lists", "6"], ["clock", "History"], ["queue", "Queue"], ["flag", "Bookmarks"], ["list", "Playlists"]];
  const rows = (a) => a.map(([i, n, c]) => [i, n, null, c]);
  const desk = (name, k, count = String(TOTAL)) => {
    const [l, m] = win(name, 1360 * k, 0, 1, 320);
    H.text(l, "Library", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(l, 312, 20, ["more"]);
    H.text(l, "Media", 24, 64, 14, 500, "onSurfaceVariant", { lh: 20 });
    let y = group(l, 8, 92, 304, 56, rows(MEDIA), TINTS[0], "To link");
    H.text(l, "Lists", 24, y + 4, 14, 500, "onSurfaceVariant", { lh: 20 });
    group(l, 8, y + 32, 304, 56, rows(count ? LISTS(count) : [LISTS()[0], ["addlink", "To link"], ...LISTS().slice(1)]), TINTS[1], "To link");
    return m;
  };
  const phone = (name, k) => H.sc(name, 450 * k, 900);

  // ---- the list
  const bar = (p, wide, n) => {
    const w = p.width;
    if (n) {
      H.rect(p, "selection bar", 0, 0, w, 64, "secondaryContainer");
      H.icon(p, "x", wide ? 24 : 16, 20, 24, "onSecondaryContainer");
      H.text(p, `${n} selected`, wide ? 64 : 56, 18, 22, 600, "onSecondaryContainer", { lh: 28 });
      if (!wide) return H.icon(p, "all", w - 40, 20, 24, "onSecondaryContainer");
      H.icon(p, "all", w - 352, 20, 24, "onSecondaryContainer");
      H.btn(p, "Not these", w - 304, 12, 108, 40, null, "primary");
      return H.btn(p, `Link ${n}`, w - 144, 12, 120, 40, "primary", "onPrimary", "link");
    }
    if (!wide) H.icon(p, "back", 16, 20, 24, "onSurface");
    H.text(p, "To link", wide ? 24 : 56, 18, 22, 600, "onSurface", { lh: 28 });
    if (wide) {
      H.btn(p, "Select found", w - 208, 12, 140, 40, null, "primary", "check");
      H.icon(p, "more", w - 48, 20, 24, "onSurface");
    } else H.icon(p, "more", w - 40, 20, 24, "onSurface");
  };
  const found = (p, d, x, y, w, sel, on) => {
    const wide = w > 500,
      h = wide ? 96 : d[4].length > 34 ? 124 : 108,
      c = H.box(p, "found/" + d[0], x, y, w, h, on ? "secondaryContainer" : "surfaceContainer", 16),
      fg = on ? "onSecondaryContainer" : "onSurfaceVariant";
    let l = 12;
    if (wide) {
      box(c, 16, 39, on);
      l = 52;
    }
    H.rect(c, "cover", l, 12, 48, 72, P[d[5]], 8);
    l += 64;
    const tw = w - l - (wide ? 290 : 52);
    H.text(c, d[0], l, 10, 16, 500, on ? fg : "onSurface", { w: tw, lh: 24 });
    if (wide) {
      H.text(c, `${d[1]} · ${d[2]}`, l, 34, 14, 400, fg, { lh: 20 });
      H.text(c, d[3], l + 240, 34, 14, 400, fg, { lh: 20 });
      H.text(c, d[4], l, 62, 12, 400, "tertiary", { lh: 16 });
    } else {
      H.text(c, d[2], l, 34, 14, 400, fg, { w: tw + 40, lh: 20 });
      H.text(c, d[3], l, 54, 14, 400, fg, { w: tw + 40, lh: 20 });
      H.text(c, d[4], l, 78, 12, 400, "tertiary", { w: tw + 20, lh: 16 });
    }
    if (sel) {
      if (!wide) box(c, w - 34, 14, on);
    } else {
      if (wide) {
        H.btn(c, "Not this one", w - 252, 28, 116, 40, null, "primary");
        H.btn(c, "Link", w - 132, 28, 76, 40, "secondaryContainer", "onSecondaryContainer");
      }
      H.icon(c, "more", w - 40, wide ? 36 : 12, 24, "onSurfaceVariant");
    }
    return y + h + 8;
  };
  const none = (p, d, x, y, w, sel) => {
    const wide = w > 500,
      c = H.box(p, "no source/" + d[0], x, y, w, 72, "surfaceContainer", 16),
      l = wide ? 116 : 76;
    H.rect(c, "type", wide ? 52 : 12, 12, 48, 48, "surfaceContainerHighest", 8);
    H.icon(c, typeIcon[d[1]], wide ? 64 : 24, 24, 24, "onSurfaceVariant");
    H.text(c, d[0], l, 12, 16, 500, "onSurface", { lh: 24 });
    H.text(c, wide ? `${d[1]} · ${d[2]} · From MyAnimeList` : d[2], l, 38, 14, 400, "onSurfaceVariant", { lh: 20 });
    if (sel) return y + 80;
    if (wide) H.btn(c, "Search", w - 156, 16, 100, 40, "secondaryContainer", "onSecondaryContainer", "search");
    H.icon(c, "more", w - 40, 24, 24, "onSurfaceVariant");
    return y + 80;
  };
  const list = (p, { n = 0, looking, shown } = {}) => {
    const wide = p.width > 500,
      x = wide ? 24 : 16,
      w = p.width - 2 * x;
    bar(p, wide, n);
    chips(p, x, 72, p.width - x, looking);
    let y = 116;
    if (looking) {
      H.text(p, "Looking in 4 extensions · 61 of 148", x, y, 14, 400, "onSurfaceVariant", { lh: 20 });
      H.prog(p, x, y + 26, w, 0.41);
      y += 44;
    }
    head(p, looking ? "Found in your extensions (38)" : `Found in your extensions (${FOUND})`, x, y);
    if (!wide && !n) H.btn(p, "Select all", w - 76, y - 10, 92, 40, null, "primary");
    y += 28;
    FOUNDS.slice(0, shown || (wide ? 4 : 3)).forEach((d, i) => {
      y = found(p, d, x, y, w, n, n > 0 && i !== 2);
    });
    y += 8;
    head(p, looking ? "No source yet (110)" : `No source yet (${NONE})`, x, y);
    const note = "Tyba looks again when you install an extension.";
    H.text(p, wide ? note + " You can also search for one yourself." : note + " Tap a work to search for it yourself.", x, y + 22, 14, 400, "onSurfaceVariant", { w, lh: 20 });
    y += wide ? 52 : 72;
    NONES.forEach((d) => (y = none(p, d, x, y, w, n)));
  };

  // ---- linking one by hand
  const search = (p, empty) => {
    const wide = p.width > 500,
      x = wide ? 24 : 16,
      w = p.width - 2 * x;
    H.icon(p, "back", x, 20, 24, "onSurface");
    H.text(p, "Choose a source", x + 40, 18, 22, 600, "onSurface", { lh: 28 });
    const c = H.box(p, "imported work", x, 72, w, 72, "surfaceContainer", 16);
    H.rect(c, "type", 12, 12, 48, 48, "surfaceContainerHighest", 8);
    H.icon(c, "series", 24, 24, 24, "onSurfaceVariant");
    H.text(c, "Static Nine", 76, 12, 16, 500, "onSurface", { lh: 24 });
    H.text(c, wide ? "Series · In progress · 5 of 12 · ★8 · From MyAnimeList" : "In progress · 5 of 12 · ★8", 76, 38, 14, 400, "onSurfaceVariant", { lh: 20 });
    const s = H.box(p, "search bar", x, 160, w, 56, "surfaceContainerHigh", 28);
    H.icon(s, "search", 16, 16, 24, "onSurface");
    H.text(s, "Static Nine", 52, 16, 16, 400, "onSurface", { lh: 24 });
    H.icon(s, "x", w - 40, 16, 24, "onSurfaceVariant");
    const r = H.row(p, "type", x, 228, w, 32, true);
    ["Series", "All types"].forEach((t, i) => H.chip(r, t, i ? undefined : "in"));
    let y = 280;
    if (empty) {
      const m = p.width / 2;
      H.rect(p, "empty icon", m - 56, y + 40, 112, 112, "surfaceContainerHigh", 56);
      H.icon(p, "search", m - 24, y + 72, 48, "primary");
      H.text(p, "No extension has this work", x, y + 176, 22, 600, "onSurface", { w, lh: 28, align: "center" });
      H.text(p, "Try another title, such as the original one, or install an extension. The work stays in To link.", m - 171, y + 212, 16, 400, "onSurfaceVariant", { w: 342, lh: 24, align: "center" });
      H.btn(p, "Find extensions", m - 92, y + 300, 184, 48, "primary", "onPrimary", "puzzle");
      return;
    }
    const n = wide ? 5 : 3,
      cw = (w - 16 * (n - 1)) / n;
    const q = wide ? 128 : cw,
      gap = wide ? 16 : 16;
    RESULTS.forEach(([src, all, items]) => {
      H.text(p, src, x, y, 16, 600, "onSurface", { lh: 24 });
      if (all > n) H.btn(p, `See all ${all}`, x + w - 96, y - 8, 96, 40, null, "primary");
      y += 32;
      items.slice(0, n).forEach((d, i) => {
        H.card(p, x + i * (q + gap), y, q, 0.6667, P[d[2]], d[0], d[1], { more: false });
      });
      y += q * 1.5 + 76;
    });
  };
  const scrim = (f) => H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.6 });
  const confirm = (f) => {
    scrim(f);
    const w = f.width > 500 ? 400 : 342,
      h = 344,
      d = H.box(f, "dialog", (f.width - w) / 2, (f.height - h) / 2, w, h, "surfaceContainerHigh", 28);
    H.text(d, "Link to this work?", 24, 24, 24, 500, "onSurface", { lh: 32 });
    H.rect(d, "cover", 24, 72, 64, 96, P[0], 8);
    H.text(d, "Static Nine", 104, 80, 16, 500, "onSurface", { lh: 24 });
    H.text(d, "Series · 2024 · 12 episodes", 104, 106, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.text(d, "Harbor Shows", 104, 128, 14, 500, "primary", { lh: 20 });
    H.text(d, "It goes to your library as In progress, ★8, started on 3 May 2026. The first 5 episodes are marked as watched.", 24, 188, 14, 400, "onSurfaceVariant", { w: w - 48, lh: 20 });
    H.btn(d, "Cancel", w - 184, h - 64, 84, 40, null, "primary");
    H.btn(d, "Link", w - 96, h - 64, 72, 40, null, "primary");
  };
  const done = (p, f) => {
    const wide = p.width > 500,
      m = p.width / 2;
    if (!wide) H.icon(p, "back", 16, 20, 24, "onSurface");
    H.text(p, "To link", wide ? 24 : 56, 18, 22, 600, "onSurface", { lh: 28 });
    H.rect(p, "empty icon", m - 56, 230, 112, 112, "surfaceContainerHigh", 56);
    H.icon(p, "check", m - 24, 262, 48, "primary");
    H.text(p, "Everything has a source", 16, 366, 22, 600, "onSurface", { w: p.width - 32, lh: 28, align: "center" });
    H.text(p, "Works that an import cannot place wait here. This list leaves Library until then.", m - 171, 402, 16, 400, "onSurfaceVariant", { w: 342, lh: 24, align: "center" });
    const s = H.box(f, "snackbar", wide ? p.x - f.x + 24 : 16, wide ? 720 : 700, wide ? 344 : 358, 48, "onSurface", 4);
    H.text(s, "52 works linked", 16, 14, 14, 400, "surface", { lh: 20 });
    H.text(s, "Undo", s.width - 52, 14, 14, 600, "primaryContainer", { lh: 20 });
  };

  // ---- the import's report leads here
  const report = (f, ph) => {
    H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.5 });
    const w = ph ? 390 : 560,
      d = H.box(f, "import dialog", ph ? 0 : 360, ph ? 64 : 220, w, ph ? 780 : 370, ph ? "surfaceContainerLow" : "surfaceContainerHigh", ph ? [28, 28, 0, 0] : 28);
    let y = 0;
    if (ph) {
      H.rect(d, "drag handle", w / 2 - 16, 16, 32, 4, "onSurfaceVariant", 2);
      y = 32;
    }
    H.icon(d, "x", 20, y + 20, 24, "onSurface");
    H.text(d, "MyAnimeList import", 60, y + 18, 22, 500, "onSurface", { lh: 28 });
    H.btn(d, "Done", w - 104, y + 12, 88, 40, "primary", "onPrimary");
    H.rect(d, "divider", 0, y + 64, w, 1, "outlineVariant");
    y += 80;
    [["series", "Series", "6 already here · 102 to link"], ["comic", "Comics", "2 already here · 46 to link"]].forEach((k, i) => {
      const c = H.box(d, "kind/" + k[1], 16, y, w - 32, 68, "surfaceContainerHighest", corners(i, 2));
      H.icon(c, k[0], 16, 22, 24, "primary");
      H.text(c, k[1], 56, 10, 16, 500, "onSurface", { lh: 24 });
      H.text(c, k[2], 56, 36, 14, 400, "onSurfaceVariant", { lh: 20 });
      y += 70;
    });
    y += 14;
    head(d, "To link", 20, y);
    H.text(d, "148 works have no source yet. They wait in Library, with their status, score, progress and dates. 96 were found in your extensions.", 20, y + 24, 14, 400, "onSurfaceVariant", { w: w - 40, lh: 20 });
    y += ph ? 96 : 76;
    outlined(H.btn(d, "Find extensions", w - 312, y, 144, 40, null, "primary"));
    H.btn(d, "Open To link", w - 160, y, 144, 40, "secondaryContainer", "onSecondaryContainer");
  };
  const backup = (p, y, w, x) => {
    H.icon(p, "back", x, 28, 24, "onSurface");
    H.text(p, "Backup", x + 40, 24, 22, 600, "onSurface", { lh: 32 });
    ["Create backup", "Restore backup", "Import from another app"].forEach((t, i) => {
      const c = H.box(p, "setting/" + t, x, y + i * 90, w, 88, "surfaceContainer", corners(i, 3));
      H.text(c, t, 20, 16, 16, 500, "onSurface", { lh: 24 });
    });
  };

  // ---- the frames
  {
    const f = phone("To link, Library, compact", 0);
    H.text(f, "Library", 16, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(f, 374, 20, ["search", "more"]);
    MEDIA.forEach((d, i) => {
      const c = H.box(f, "type/" + d[1], 16 + (i % 2) * 183, 60 + Math.floor(i / 2) * 60, 175, 52, "surfaceContainer", 16);
      H.icon(c, d[0], 12, 14, 24, "onSurfaceVariant");
      H.text(c, d[1], 48, 16, 14, 500, "onSurface", { lh: 20 });
      H.text(c, d[2], 123, 16, 12, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
    });
    H.text(f, "Lists", 32, 312, 14, 500, "onSurfaceVariant", { lh: 20 });
    const a = LISTS(String(TOTAL));
    group(f, 16, 340, 358, 56, a.map(([i, n, c]) => [i, n, null, n === "My lists" ? c : ""]), TINTS[1], "");
    [["5", 24, 0], ["148", 34, 1]].forEach(([t, w, i]) => {
      H.rect(f, "badge", 358 - w, 358 + i * 58, w, 20, "primary", 10);
      H.text(f, t, 358 - w, 360 + i * 58, 11, 600, "onPrimary", { w, lh: 16, align: "center" });
    });
    H.nav(f, true, 1);
  }
  {
    const f = phone("To link, list, compact", 1);
    list(f);
    H.nav(f, true, 1);
  }
  {
    const f = phone("To link, looking, compact", 2);
    list(f, { looking: true });
    H.nav(f, true, 1);
  }
  {
    const f = phone("To link, menu of a work, compact", 3);
    list(f);
    H.nav(f, true, 1);
    const items = [["link", "Link"], ["puzzle", "Choose another source"], ["search", "Search by hand"], ["x", "Not this one"], ["check", "Select"], ["eye", "Remove from the list"]];
    const m = H.box(f, "menu", 126, 312, 240, 16 + items.length * 48, "surfaceContainerHigh", 16);
    H.I.trash = "M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13";
    items.forEach(([i, t], k) => {
      H.icon(m, k === 5 ? "trash" : i, 16, 20 + k * 48, 24, "onSurfaceVariant");
      H.text(m, t, 52, 20 + k * 48, 14, 500, "onSurface", { lh: 24 });
    });
  }
  {
    const f = phone("To link, many selected, compact", 4);
    list(f, { n: FOUND - 1, shown: 5 });
    const b = H.box(f, "selection actions", 0, 764, 390, 80, "surfaceContainer");
    H.btn(b, "Not these", 126, 16, 116, 48, null, "primary");
    H.btn(b, `Link ${FOUND - 1}`, 250, 16, 124, 48, "primary", "onPrimary", "link");
  }
  {
    const f = phone("To link, search, compact", 5);
    search(f);
    H.nav(f, true, 1);
  }
  {
    const f = phone("To link, confirm one, compact", 6);
    search(f);
    H.nav(f, true, 1);
    confirm(f);
  }
  {
    const f = phone("To link, nothing found, compact", 7);
    search(f, true);
    H.nav(f, true, 1);
  }
  {
    const f = phone("To link, all linked, compact", 8);
    done(f, f);
    H.nav(f, true, 1);
  }
  {
    const f = phone("To link, import report, compact", 9);
    backup(f, 80, 358, 16);
    H.nav(f, true, 3);
    report(f, true);
  }
  list(desk("To link, list, expanded", 0));
  list(desk("To link, looking, expanded", 1), { looking: true });
  list(desk("To link, many selected, expanded", 2), { n: FOUND - 1, shown: 6 });
  search(desk("To link, search, expanded", 3));
  {
    const m = desk("To link, confirm one, expanded", 4);
    search(m);
    confirm(m.parent);
  }
  search(desk("To link, nothing found, expanded", 5), true);
  {
    const m = desk("To link, all linked, expanded", 6, null);
    done(m, m.parent);
  }
  {
    const { CATS } = sectionList(H);
    const [l, m] = win("To link, import report, expanded", 1360 * 7, 0, 3, 360);
    H.srch(l, 8, 8, 344, "Search settings");
    let y = 80;
    CATS.forEach((g, k) => k && (y = group(l, 8, y, 344, 72, g, TINTS[k], "Devices, sync & backup")));
    backup(m, 80, 720, 44);
    report(m.parent, false);
  }
}
