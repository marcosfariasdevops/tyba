// Approved: the list of sections of Settings and Library as thick rows in groups that read as cards
import { mediaIcons } from "./access.mjs";

// The list of sections and the window around it, for every page of Settings and Library
export function sectionList(H) {
  Object.assign(H.I, mediaIcons, {
    sync: "M19 8a8 8 0 0 0-14-1M5 16a8 8 0 0 0 14 1M5 3v4h4M19 21v-4h-4",
    devices: "M3 5h16v3M3 5v11h9M2 19h10M15 10h7v10h-7z",
    network: "M9 3h6v5H9zM3 16h6v5H3zM15 16h6v5h-6zM12 8v4M6 16v-4h12v4",
  });
  // Each icon stands in a circle of its group's colour
  const L = { gap: 2, group: 16, card: "surfaceContainerHigh", round: 24, inner: 6 };
  const TINTS = [
    ["primaryContainer", "onPrimaryContainer"],
    ["tertiaryContainer", "onTertiaryContainer"],
    ["secondaryContainer", "onSecondaryContainer"],
    ["surfaceContainerHighest", "onSurfaceVariant"],
  ];
  // One group of sections; returns where the next one starts
  const group = (p, x, y, w, h, rows, tint, sel) => {
    rows.forEach(([icon, name, about, count], i) => {
      const on = name === sel,
        t = i === 0 ? L.round : L.inner,
        b = i === rows.length - 1 ? L.round : L.inner,
        c = H.box(p, "section/" + name, x, y, w, h, on ? "secondaryContainer" : L.card, on ? L.round : [t, t, b, b]),
        fg = on ? "onSecondaryContainer" : "onSurface",
        left = 72;
      H.rect(c, "icon circle", 16, h / 2 - 20, 40, 40, on ? "primary" : tint[0], 20);
      H.icon(c, icon, 24, h / 2 - 12, 24, on ? "onPrimary" : tint[1]);
      H.text(c, name, left, about ? h / 2 - 22 : h / 2 - 12, 16, on ? 600 : 500, fg, { lh: 24 });
      if (about) H.text(c, about, left, h / 2 + 3, 13, 400, on ? fg : "onSurfaceVariant", { lh: 18 });
      if (count) H.text(c, count, w - 72, h / 2 - 10, 14, 500, on ? fg : "onSurfaceVariant", { w: 56, lh: 20, align: "right" });
      y += h + L.gap;
    });
    return y - L.gap + L.group;
  };

  const CATS = [
    [
      ["moon", "Appearance & accessibility", "Theme, layout, app language"],
      ["play", "Playback", "Languages, gestures, links"],
      ["book", "Reading", "Comic and book readers"],
    ],
    [
      ["home", "Feed & library", "First screen, tracking, history"],
      ["eye", "Content & languages", "Content rating, what to hide"],
      ["bell", "Notifications & refresh", "New uploads, background refresh"],
      ["puzzle", "Sources & extensions", "Extensions, repositories, order"],
      ["sync", "Integrations & trackers", "AniList, MyAnimeList, SponsorBlock"],
    ],
    [
      ["dl", "Downloads & storage", "Location, archive, mobile data"],
      ["devices", "Devices, sync & backup", "Your other devices, backups"],
      ["network", "Network", "Proxy, tunnel, addresses"],
    ],
    [
      ["lock", "Privacy & security", "App lock, history, crash reports"],
      ["info", "About & diagnostics", "Version, changelog, logs"],
    ],
  ];
  // The window: the list stands on the window's own background beside the rail, and the open section is the only card
  const win = (name, x, y, sel, listWidth) => {
    const [f, l] = H.sx(name, x, y, sel, listWidth);
    l.name = "sections pane";
    l.fills = [];
    const left = 96 + listWidth + 8,
      d = H.box(f, "detail pane", left, 8, 1272 - left, 784, "surface", 16);
    d.clipContent = true;
    return [l, d];
  };
  return { TINTS, CATS, group, win };
}

export function sections(H) {
  const P = H.P;
  const { TINTS, CATS, group, win } = sectionList(H);
  const head = (p, t, x, y) => H.text(p, t, x, y, 14, 500, "onSurfaceVariant", { lh: 20 });
  const LIB = [
    [
      "Media",
      [
        ["lib", "All", "214"],
        ["video", "Videos", "61"],
        ["series", "Series", "9"],
        ["comic", "Comics", "14"],
        ["note", "Music", "96"],
        ["mic", "Podcasts", "6"],
        ["book", "Books", "11"],
        ["phones", "Audiobooks", "3"],
        ["magnet", "Torrents", "5"],
        ["plane", "Telegram", "6"],
      ],
    ],
    [
      "Lists",
      [
        ["clock", "History"],
        ["queue", "Queue"],
        ["flag", "Bookmarks"],
        ["list", "Playlists"],
        ["dl", "Downloads"],
      ],
    ],
    ["Tags", [["tag", "Cozy", "2"]]],
  ];
  const set = (p, x, y, w, t, s, on, corners) => {
    const c = H.box(p, "setting/" + t, x, y, w, 72, "surfaceContainer", corners);
    H.text(c, t, 20, 12, 16, 500, "onSurface", { lh: 24 });
    H.text(c, s, 20, 38, 14, 400, "onSurfaceVariant", { lh: 20 });
    on === null ? H.icon(c, "right", w - 44, 24, 24, "onSurfaceVariant") : H.sw(c, w - 72, 20, on);
  };
  const cont = (p, x, y, w, t, s, art, v) => {
    const c = H.box(p, "continue/" + t, x, y, w, 88, "surfaceContainer", 16);
    H.rect(c, "cover", 8, 8, 48, 72, art, 10);
    H.text(c, t, 68, 14, 14, 600, "onSurface", { lh: 20 });
    H.text(c, s, 68, 36, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.prog(c, 68, 66, w - 136, v);
    H.ib(c, "book", w - 56, 20, "secondaryContainer", "onSecondaryContainer");
  };
  {
    const [l, m] = win("Sections · Settings · expanded", 0, 0, 3, 360);
    H.srch(l, 8, 8, 344, "Search settings");
    let y = 80;
    CATS.forEach((g, k) => (y = group(l, 8, y, 344, 72, g, TINTS[k], "Appearance & accessibility")));
    const x = 44,
      w = 720,
      top = [16, 16, 4, 4],
      bot = [4, 4, 16, 16];
    H.text(m, "Appearance & accessibility", x, 20, 28, 600, "onSurface", { lh: 36 });
    H.text(m, "Theme", x, 80, 14, 600, "primary", { lh: 20 });
    [
      ["System", "surfaceContainerHighest"],
      ["Light", "#FDF9FF"],
      ["Dark", "#121118"],
      ["High contrast", "#000000"],
    ].forEach((t, i) => {
      const c = H.box(m, "theme/" + t[0], x + i * 184, 108, 168, 120, i === 2 ? "secondaryContainer" : "surfaceContainer", 16);
      H.rect(c, "preview", 12, 12, 144, 68, t[1], 10);
      H.rect(c, "accent", 24, 24, 56, 12, i === 3 ? "#FFE500" : "primary", 6);
      H.rect(c, "line", 24, 44, 96, 8, "outline", 4);
      H.text(c, t[0], 12, 90, 12, 600, "onSurface", { w: 144, lh: 16, align: "center" });
    });
    H.text(m, "Layout", x, 248, 14, 600, "primary", { lh: 20 });
    set(m, x, 276, w, "Interface", "Automatic", null, top);
    set(m, x, 350, w, "Screen layouts", "Grid or list, for each screen", null, 4);
    set(m, x, 424, w, "Minimize when closed", "Closing the window keeps Tyba in the tray", true, bot);
    H.text(m, "Language and accessibility", x, 516, 14, 600, "primary", { lh: 20 });
    set(m, x, 544, w, "App language", "System default", null, top);
    set(m, x, 618, w, "Animations", "Follow system", null, 4);
    set(m, x, 692, w, "Color correction", "Off", null, bot);
  }
  {
    const [l, m] = win("Sections · Library · expanded", 1360, 0, 1, 320);
    H.text(l, "Library", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(l, 312, 20, ["more"]);
    let y = 60;
    LIB.forEach(([t, list], k) => {
      head(l, t, 24, y + 4);
      y = group(l, 8, y + 32, 304, 56, list.map(([i, n, c]) => [i, n, null, c]), TINTS[k], "Comics");
    });
    const w = 848;
    H.text(m, "Comics", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(m, w - 12, 20, ["search", "sort", "tune", "more"]);
    const r = H.row(m, "statuses", 24, 68, 800, 32, true);
    ["All", "Reading", "Plan to read", "Read", "On hold", "Dropped"].forEach((s, i) => H.chip(r, s, i ? undefined : "in"));
    H.text(m, "Continue", 24, 120, 14, 600, "primary", { lh: 20 });
    [
      ["Lantern Street", "Chapter 12", 2, 0.2],
      ["The Keeper", "Chapter 3", 9, 0.5],
      ["Tidewatch", "Chapter 6", 6, 0.1],
    ].forEach((d, i) => cont(m, 24 + i * 272, 146, 256, d[0], d[1], P[d[2]], d[3]));
    H.text(m, "14 comics", 24, 252, 14, 600, "primary", { lh: 20 });
    [
      ["Lantern St.", "11 read", 2],
      ["Night Shift", "4 of 40", 1],
      ["The Keeper", "2 of 9", 9],
      ["Static Nine", "1 of 10", 3],
      ["Tidewatch", "5 of 13", 6],
      ["Lighthouse", "10 of 40", 0],
      ["Almanac", "Finished", 4],
      ["Fixture", "Plan to read", 8],
      ["The Bakery", "Finished", 7],
      ["Slow Harbor", "Plan to read", 5],
      ["Salt Road", "On hold", 1],
      ["Paper Moon", "24 of 24", 8],
    ].forEach((d, i) => H.card(m, 24 + (i % 6) * 136, 280 + Math.floor(i / 6) * 244, 120, 0.6667, P[d[2]], d[0], d[1]));
  }
  {
    const f = H.sc("Sections · Settings · compact", 2720, 0);
    H.srch(f, 16, 8, 358, "Search settings");
    let y = 80;
    CATS.forEach((g, k) => (y = group(f, 16, y, 358, 72, g, TINTS[k], "")));
    H.nav(f, true, 3);
  }
  {
    const f = H.sc("Sections · Library · compact", 3200, 0);
    H.text(f, "Library", 16, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(f, 374, 20, ["search", "more"]);
    LIB[0][1].forEach((d, i) => {
      const c = H.box(f, "type/" + d[1], 16 + (i % 2) * 183, 60 + Math.floor(i / 2) * 60, 175, 52, "surfaceContainer", 16);
      H.icon(c, d[0], 12, 14, 24, "onSurfaceVariant");
      H.text(c, d[1], 48, 16, 14, 500, "onSurface", { lh: 20 });
      H.text(c, d[2], 123, 16, 12, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
    });
    head(f, "Continue", 16, 364);
    cont(f, 16, 390, 274, "Lantern Street", "Chapter 12", P[2], 0.2);
    cont(f, 302, 390, 274, "The Keeper", "Chapter 3", P[9], 0.5);
    head(f, "Lists", 16, 490);
    group(f, 16, 518, 358, 56, LIB[1][1].map(([i, n]) => [i, n, null]), TINTS[1], "");
    H.nav(f, true, 1);
  }
}
