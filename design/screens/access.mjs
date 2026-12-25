// Approved: one line of controls on top of the Feed, and a Library that opens by type of media, with a page for music
export const mediaIcons = {
  magnet: "M5 4v8a7 7 0 0 0 14 0V4h-4v8a3 3 0 0 1-6 0V4zM5 8h4M15 8h4",
  plane: "M21 4L3 11l6 2.500L18 7l-7 8 7 5zM9 13.500V20l3-4",
  note: "M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0a3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0a3 3 0 0 1 6 0z",
  video: "M3 6h12v12H3zM15 10.500l6-3.500v10l-6-3.500z",
  series: "M3 8h18v12H3zM8 3l4 5 4-5",
  comic: "M4 4h16v16H4zM4 11h16M13 4v7M9 11v9",
  mic: "M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0zM5 11a7 7 0 0 0 14 0M12 18v3",
  phones: "M4 14v-2a8 8 0 0 1 16 0v2M4 14h3v6H4zM17 14h3v6h-3z",
  heart: "M12 20C5 15 3 12 3 8.500A4.500 4.500 0 0 1 12 7a4.500 4.500 0 0 1 9 1.500C21 12 19 15 12 20z",
};

export function access(H) {
  const P = H.P;
  Object.assign(H.I, mediaIcons);
  const TYPES = [
    ["lib", "All", "214"],
    ["video", "Videos", "61"],
    ["series", "Series", "9"],
    ["comic", "Comics", "14"],
    ["note", "Music", "96"],
    ["mic", "Podcasts", "6"],
    ["book", "Books", "11"],
    ["phones", "Audiobooks", "3"],
  ];
  // Library lists these two beside the types; the Feed's chips stay with the types
  const MEDIA = [...TYPES, ["magnet", "Torrents", "5"], ["plane", "Telegram", "6"]];
  const LISTS = [
    ["clock", "History"],
    ["queue", "Queue"],
    ["flag", "Bookmarks"],
    ["list", "Playlists"],
    ["dl", "Downloads"],
  ];
  const M = TYPES.map((t) => t[1]);

  // M3 connected button group, one choice; a third value of an option is its badge
  const group = (p, x, y, w, options, sel, rest = "surfaceContainerHigh") => {
    const each = (w - 2 * (options.length - 1)) / options.length;
    options.forEach(([label, badge], i) => {
      const on = i === sel,
        a = i === 0 || on ? 20 : 8,
        b = i === options.length - 1 || on ? 20 : 8,
        c = H.btn(p, label, x + i * (each + 2), y, each, 40, on ? "primary" : rest, on ? "onPrimary" : "onSurfaceVariant");
      H.rad(c, [a, b, b, a]);
      if (badge) {
        const n = H.box(null, "badge", 0, 0, 22, 16, "error", 8);
        H.text(n, badge, 0, 0, 11, 600, "onError", { w: 22, lh: 16, align: "center" });
        c.appendChild(n);
      }
    });
  };
  const chips = (p, x, y, w, labels, sel, more) => {
    const r = H.row(p, "types of media", x, y, w, 32, true);
    labels.forEach((l, i) => H.chip(r, l, i === sel ? "in" : undefined));
    if (more) H.chip(r, "More", undefined, "down");
  };
  const title = (p, t, x, tools, right) => {
    H.text(p, t, x, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(p, right, 20, tools);
  };

  // The Feed's bar. From 1000 dp everything is on one line; narrower, the types have the second one
  const feedBar = (p, W, sel, o = {}) => {
    const one = W >= 1000,
      phone = W < 600,
      x = phone ? 16 : 24;
    group(p, x, 12, phone ? 194 : 220, [["Recent"], ["Inbox", "74"]], sel);
    H.tools(p, W - (phone ? 16 : 12), 20, phone ? ["search", "subs", "more"] : one ? ["search", "tune", "subs", "more"] : ["search", "subs", "more"]);
    if (one) chips(p, 260, 16, W - 480, M.slice(0, 7), o.type || 0, true);
    else {
      const right = W - (phone ? 52 : 48);
      // On a phone the types that do not fit wait in the menu of More, as they do today
      chips(p, x, 68, right - x, phone ? M.slice(0, 3) : M, o.type || 0, phone);
      H.ib(p, "tune", right, 60, o.open ? "primary" : null, o.open ? "onPrimary" : "onSurface");
    }
    return one ? 72 : 120;
  };
  // The one place for a saved view, the layout and the filters
  const panel = (p, w, h, phone) => {
    let y = phone ? 24 : 8;
    if (phone) H.rect(p, "drag handle", w / 2 - 16, 12, 32, 4, "onSurfaceVariant", 2);
    H.text(p, "View and filters", 20, y + 12, 22, 600, "onSurface", { lh: 32 });
    H.icon(p, "x", w - 44, y + 16, 24, "onSurface");
    y += 60;
    const head = (t) => {
      H.text(p, t, 20, y, 14, 600, "primary", { lh: 20 });
      y += 28;
    };
    head("Saved view");
    H.chip(H.row(p, "saved view", 20, y, w - 40, 32), "Default", undefined, "down");
    y += 48;
    head("Layout");
    group(p, 20, y, w - 40, [["Auto"], ["Grid"], ["List"]], 0, "surfaceContainerHighest");
    y += 56;
    head("Filters");
    group(p, 20, y, w - 40, [["Show only"], ["Hide"]], 0, "surfaceContainerHighest");
    y += 56;
    const facet = (t, hh, list) => {
      H.text(p, t, 20, y, 14, 500, "onSurfaceVariant", { lh: 20 });
      const r = H.row(p, "facet/" + t, 20, y + 28, w - 40, hh);
      list.forEach((c) => H.chip(r, c));
      y += 28 + hh + 16;
    };
    facet("Type", phone ? 72 : 112, ["Videos", "Live", "Series", "Comics", "Music", "Podcasts", "Books", "Audiobooks"]);
    facet("Source", 72, ["Fake Tube", "Fake Channel", "Fake Live", "Fake Sources"]);
    facet("Group", 32, ["Retro", "Night shift", "Podcasts"]);
    facet("Frequency", 32, ["Daily", "Weekly", "Monthly"]);
    const f = H.box(p, "actions", 0, h - 72, w, 72, phone ? "surfaceContainerLow" : "surfaceContainerHigh");
    H.btn(f, "Cancel", 12, 12, 84, 48, null, "primary");
    H.btn(f, "Reset", 96, 12, 76, 48, null, "primary");
    H.btn(f, "Apply", 180, 12, w - 200, 48, "primary", "onPrimary");
  };

  {
    const [f, m] = H.sx("Access · Feed Recent · expanded", 0, 0, 0, 1176);
    H.flow(m, 24, feedBar(m, 1176, 0), 1128, 16, 200, 784, H.D);
  }
  {
    const [f, m] = H.sx("Access · Feed view and filters · expanded", 1360, 0, 0, 824);
    H.flow(m, 24, feedBar(m, 824, 0, { open: true }), 776, 16, 200, 784, H.D);
    panel(H.pane(f, "filters pane", "surfaceContainerHigh"), 344, 784, false);
  }
  {
    const [f, m] = H.sx("Access · Feed search open · expanded", 2720, 0, 0, 1176);
    const s = H.box(m, "search bar", 24, 8, 720, 56, "surfaceContainerHigh", 28);
    H.icon(s, "back", 16, 16, 24, "onSurface");
    H.text(s, "harbor", 52, 16, 16, 400, "onSurface", { lh: 24 });
    H.icon(s, "x", 680, 16, 24, "onSurfaceVariant");
    H.tools(m, 1164, 20, ["tune", "subs", "more"]);
    chips(m, 24, 76, 1128, M, 0);
    H.flow(m, 24, 124, 1128, 16, 200, 500, [H.D[1], H.D[2], H.D[15], H.D[14]]);
  }
  const inbox = (p, x, y, w) => {
    H.text(p, w < 500 ? "6 works" : "6 works with something new", x, y + 14, 14, 600, "onSurface", { lh: 20 });
    H.text(p, "Mark all seen", x + w - 100, y + 14, 14, 600, "primary", { w: 100, lh: 20, align: "right" });
  };
  {
    const [f, m] = H.sx("Access · Feed Inbox · expanded", 4080, 0, 0, 1176);
    const y = feedBar(m, 1176, 1);
    inbox(m, 24, y - 8, 1128);
    H.W.forEach((d, i) => H.work(m, d, 24 + (i % 3) * 381.33, y + 40 + Math.floor(i / 3) * 296, 365.33));
  }
  {
    const f = H.sc("Access · Feed Recent · compact", 0, 900);
    H.flow(f, 16, feedBar(f, 390, 0), 358, 12, 190, 764, H.D, 2);
    H.nav(f, true);
  }
  {
    const f = H.sc("Access · Feed view and filters · compact", 1360, 900);
    feedBar(f, 390, 0, { open: true });
    H.nav(f, true);
    H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
    panel(H.box(f, "filters sheet", 0, 120, 390, 724, "surfaceContainerLow", [28, 28, 0, 0]), 390, 724, true);
  }
  {
    const f = H.sc("Access · Feed Inbox · compact", 4080, 900);
    const y = feedBar(f, 390, 1);
    inbox(f, 16, y - 8, 358);
    H.W.slice(0, 2).forEach((d, i) => H.work(f, d, 16, y + 40 + i * 292, 358));
    H.nav(f, true);
  }

  // Library: the types of media first, then the lists that mix them, then the tags
  const tile = (p, d, x, y, w, h, on, corners) => {
    const c = H.box(p, "section/" + d[1], x, y, w, h, on ? "secondaryContainer" : "surfaceContainer", on ? h / 2 : corners),
      fg = on ? "onSecondaryContainer" : "onSurface";
    H.icon(c, d[0], 16, h / 2 - 12, 24, on ? fg : "onSurfaceVariant");
    H.text(c, d[1], 56, h / 2 - 10, 14, on ? 600 : 500, fg, { lh: 20 });
    if (d[2]) H.text(c, d[2], w - 56, h / 2 - 10, 14, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
  };
  const rows = (p, y, w, list, on, h) => {
    list.forEach((d, i) => {
      const a = i ? 4 : 16,
        b = i === list.length - 1 ? 16 : 4;
      tile(p, d, 8, y + i * (h + 2), w - 16, h, d[1] === on, [a, a, b, b]);
    });
    return y + list.length * (h + 2);
  };
  // The sections pane has since become the cards of sections.mjs, which replace the rows drawn here
  const wide = (name, x, on, none) => {
    const [f, l] = H.sx("Access · Library " + name + " · expanded", x, 0, 1, 264);
    l.name = "sections pane";
    title(l, "Library", 24, ["more"], 260);
    let y = 56;
    [
      ["Media", none ? MEDIA.map((d) => (d[1] === on ? d.slice(0, 2) : d)) : MEDIA],
      ["Lists", LISTS],
      ["Tags", [["tag", "Cozy", "2"]]],
    ].forEach(([t, list]) => {
      H.text(l, t, 24, y, 14, 600, "primary", { lh: 20 });
      y = rows(l, y + 24, 264, list, on, 41) + 6;
    });
    const d = H.box(f, "detail pane", 368, 8, 904, 784, "surface", 16);
    d.clipContent = true;
    return d;
  };
  const phone = (name, x, t) => {
    const f = H.sc("Access · Library " + name + " · compact", x, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    title(f, t, 56, ["search", "sort", "more"], 374);
    H.nav(f, true, 1);
    return f;
  };
  const cont = (p, x, y, w, t, s, art, r, v, icon) => {
    const c = H.box(p, "continue/" + t, x, y, w, 88, "surfaceContainer", 16),
      cw = r < 1 ? 48 : 72;
    H.rect(c, "cover", 8, 8, cw, 72, art, 10);
    H.text(c, t, cw + 20, 14, 14, 600, "onSurface", { lh: 20 });
    H.text(c, s, cw + 20, 36, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (v) H.prog(c, cw + 20, 66, w - cw - 88, v);
    H.ib(c, icon, w - 56, 20, "secondaryContainer", "onSecondaryContainer");
  };
  {
    const f = H.sc("Access · Library · compact", 5440, 900);
    title(f, "Library", 16, ["search", "more"], 374);
    MEDIA.forEach((d, i) => tile(f, d, 16 + (i % 2) * 183, 60 + Math.floor(i / 2) * 60, 175, 52, false, 16));
    H.text(f, "Continue", 16, 364, 14, 600, "primary", { lh: 20 });
    cont(f, 16, 390, 274, "Harbor Lights", "S1 E4", P[5], 0.6667, 0.6, "play");
    cont(f, 302, 390, 274, "Lantern Street", "Chapter 12", P[2], 0.6667, 0.2, "book");
    H.text(f, "Lists", 16, 488, 14, 600, "primary", { lh: 20 });
    rows(f, 512, 390, LISTS, "", 48);
    H.nav(f, true, 1);
  }

  // A page of a type is what the user keeps of it: quick lists, then a shelf per kind of thing. The chips open one alone
  const quick = (p, x, y, w, d) => {
    const c = H.box(p, "list/" + d[1], x, y, w, 72, "surfaceContainer", 16);
    H.rect(c, "tile", 8, 8, 56, 56, d[3], 12);
    H.icon(c, d[0], 24, 24, 24, "onSurface");
    H.text(c, d[1], 76, 16, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[2], 76, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (w > 200) H.ib(c, "play", w - 56, 12, "secondaryContainer", "onSecondaryContainer");
  };
  const shelf = (p, x, y, W, t, items, o) => {
    H.text(p, t, x, y, 14, 600, "primary", { lh: 20 });
    H.text(p, "See all", x + (o.phone ? 358 : W) - 60, y, 14, 600, "primary", { w: 60, lh: 20, align: "right" });
    const w = (W - o.gap * (o.cols - 1)) / o.cols,
      h = Math.round(w / (o.r || 1));
    items.forEach((d, i) => {
      const cx = x + i * (w + o.gap);
      if (!o.round) return H.card(p, cx, y + 28, w, o.r || 1, P[d[2]], d[0], d[1], { more: false, dur: d[3] });
      const c = H.box(p, "artist/" + d[0], cx, y + 28, w, h + 28, null);
      H.rect(c, "picture", 0, 0, w, w, P[d[2]], w / 2);
      H.text(c, d[0], 0, w + 6, 14, 500, "onSurface", { w, lh: 20, align: "center" });
    });
    return y + 28 + h + (o.round ? 40 : 60);
  };
  const MUSIC = ["All", "Songs", "Albums", "Artists", "Playlists", "Downloaded"];
  const QUICK = [
    ["heart", "Liked songs", "128 songs", P[4]],
    ["dl", "Downloaded", "46 songs · 380 MB", P[6]],
    ["clock", "Recently played", "Slow Tide, 3AM Drive", P[9]],
  ];
  const ALBUMS = [
    ["Slow Tide", "Neon Harbor", 6],
    ["3AM Drive", "Velvet Static", 5],
    ["Night Buses Live", "Torrent · 12 tracks", 9],
    ["Paper Boats", "The Quiet Pixel", 8],
    ["Low Lights", "Neon Harbor", 1],
    ["Field Notes", "Ada Marsh", 2],
  ];
  const ARTISTS = [
    ["Neon Harbor", "", 6],
    ["Velvet Static", "", 7],
    ["Ada Marsh", "", 2],
    ["Quiet Pixel", "", 8],
    ["Retro Bytes", "", 5],
    ["Tidewatch", "", 1],
  ];
  const LISTS_OF_MUSIC = [
    ["Night drive", "42 songs", 5],
    ["Focus", "18 songs", 3],
    ["Sunday", "64 songs", 1],
    ["Live sets", "9 songs", 4],
    ["Found this year", "Smart", 8],
    ["Rain", "23 songs", 0],
  ];
  const shuffle = (p, x, y) => H.btn(p, "Shuffle", x, y, 116, 40, "primary", "onPrimary", "shuffle");
  {
    const m = wide("Music", 5440, "Music");
    title(m, "Music", 24, ["search", "sort", "more"], 892);
    chips(m, 24, 68, 720, MUSIC, 0);
    shuffle(m, 764, 64);
    QUICK.forEach((d, i) => quick(m, 24 + i * 290.6, 120, 274.6, d));
    let y = shelf(m, 24, 212, 856, "Albums", ALBUMS, { cols: 6, gap: 16 });
    y = shelf(m, 24, y, 856, "Artists", ARTISTS, { cols: 6, gap: 32, round: true });
    shelf(m, 24, y, 856, "Playlists", LISTS_OF_MUSIC, { cols: 6, gap: 16 });
  }
  {
    const f = phone("Music", 6800, "Music");
    chips(f, 16, 68, 302, MUSIC, 0);
    H.ib(f, "shuffle", 326, 60, "primary", "onPrimary");
    quick(f, 16, 120, 175, ["heart", "Liked", "128 songs", P[4]]);
    quick(f, 199, 120, 175, ["dl", "Downloaded", "46 songs", P[6]]);
    let y = shelf(f, 16, 212, 418, "Albums", ALBUMS.slice(0, 3), { cols: 3, gap: 12, phone: true });
    y = shelf(f, 16, y, 418, "Artists", ARTISTS.slice(0, 4), { cols: 4, gap: 16, round: true, phone: true });
    shelf(f, 16, y, 418, "Playlists", LISTS_OF_MUSIC.slice(0, 3), { cols: 3, gap: 12, phone: true });
    f.children.push(f.children.splice(f.children.findIndex((c) => c.name === "navigation bar"), 1)[0]);
  }
  const SONGS = [
    ["Slow Tide", "Neon Harbor", "Slow Tide", "3:34", 6, 1],
    ["3AM Drive", "Velvet Static", "3AM Drive", "4:02", 5, 1, 1],
    ["Undertow", "Neon Harbor", "Slow Tide", "2:58", 6],
    ["Last Bus Home", "Night Buses", "Night Buses Live", "5:21", 9, 0, 1],
    ["Folded Twice", "The Quiet Pixel", "Paper Boats", "3:11", 8, 1],
    ["Marsh Light", "Ada Marsh", "Field Notes", "4:40", 2, 1, 1],
    ["Static, Again", "Velvet Static", "3AM Drive", "3:27", 5],
    ["Low Lights", "Neon Harbor", "Low Lights", "3:49", 1, 1],
    ["Harbor Bells", "Tidewatch", "Single", "2:36", 0, 1],
    ["Glass Elevator", "Retro Bytes", "Single", "3:05", 3],
    ["Rain on Tin", "Ada Marsh", "Field Notes", "6:12", 2, 1],
  ];
  const song = (p, x, y, w, d, i) => {
    const big = w > 500,
      on = i === 1,
      r = H.box(p, "song/" + d[0], x, y, w, 56, on ? "secondaryContainer" : null, 12);
    H.rect(r, "cover", 8, 4, 48, 48, P[d[4]], 8);
    H.text(r, d[0], 72, 8, 14, 600, on ? "primary" : "onSurface", { lh: 20 });
    H.text(r, big ? d[1] : d[1] + " · " + d[3], 72, 30, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (big) {
      H.text(r, d[2], 400, 18, 14, 400, "onSurfaceVariant", { lh: 20 });
      if (d[6]) H.icon(r, "dl", w - 212, 18, 20, "onSurfaceVariant");
      if (d[5]) H.icon(r, "heart", w - 164, 16, 24, "primary");
      H.text(r, d[3], w - 116, 18, 14, 400, "onSurfaceVariant", { w: 48, lh: 20, align: "right" });
    } else if (d[5]) H.icon(r, "heart", w - 76, 16, 24, "primary");
    H.icon(r, "more", w - 36, 16, 24, "onSurfaceVariant");
  };
  {
    const m = wide("Music, songs", 6800, "Music");
    title(m, "Music", 24, ["search", "sort", "more"], 892);
    chips(m, 24, 68, 720, MUSIC, 1);
    shuffle(m, 764, 64);
    H.text(m, "212 songs · 13 h", 24, 120, 14, 600, "primary", { lh: 20 });
    SONGS.forEach((d, i) => song(m, 16, 148 + i * 58, 872, d, i));
  }
  {
    const f = phone("Music, songs", 8160, "Music");
    chips(f, 16, 68, 302, MUSIC, 1);
    H.ib(f, "shuffle", 326, 60, "primary", "onPrimary");
    H.text(f, "212 songs · 13 h", 16, 120, 14, 600, "primary", { lh: 20 });
    SONGS.slice(0, 10).forEach((d, i) => song(f, 8, 148 + i * 60, 374, d, i));
  }

  const READ = [
    ["Lantern Street", "11 read", 2, , "Lantern St."],
    ["Night Shift", "4 of 40", 1, 0.1],
    ["The Keeper", "2 of 9", 9, 0.22],
    ["Static Nine", "1 of 10", 3, 0.1],
    ["Tidewatch", "5 of 13", 6, 0.38],
    ["Lighthouse", "10 of 40", 0, 0.25],
    ["Almanac", "Finished", 7, 1],
    ["Fixture", "Plan to read", 8],
    ["The Bakery", "Finished", 4, 1],
    ["Slow Harbor", "Plan to read", 5],
    ["Salt Road", "On hold", 1],
    ["Paper Moon", "24 of 24", 8, 1],
  ];
  const grid = (p, x, y, cols, gap, W, n) => {
    const w = (W - gap * (cols - 1)) / cols;
    READ.slice(0, n).forEach((d, i) =>
      H.card(p, x + (i % cols) * (w + gap), y + Math.floor(i / cols) * (w * 1.5 + 60), w, 0.6667, P[d[2]], d[4] || d[0], d[1], { p: d[3] }),
    );
  };
  const STATES = ["All", "Reading", "Plan to read", "Read", "On hold", "Dropped"];
  {
    const m = wide("Comics", 8160, "Comics");
    title(m, "Comics", 24, ["search", "sort", "tune", "more"], 892);
    chips(m, 24, 68, 856, STATES, 0);
    H.text(m, "Continue", 24, 120, 14, 600, "primary", { lh: 20 });
    [
      ["Lantern Street", "Chapter 12", 2, 0.2],
      ["The Keeper", "Chapter 3", 9, 0.5],
      ["Tidewatch", "Chapter 6", 6, 0.1],
    ].forEach((d, i) => cont(m, 24 + i * 290.6, 146, 274.6, d[0], d[1], P[d[2]], 0.6667, d[3], "book"));
    H.text(m, "14 comics", 24, 252, 14, 600, "primary", { lh: 20 });
    grid(m, 24, 280, 6, 16, 856, 12);
  }
  {
    const f = phone("Comics", 9520, "Comics");
    chips(f, 16, 68, 302, STATES, 0);
    H.icon(f, "tune", 350, 72, 24, "onSurface");
    H.text(f, "Continue", 16, 120, 14, 600, "primary", { lh: 20 });
    cont(f, 16, 146, 274, "Lantern Street", "Chapter 12", P[2], 0.6667, 0.2, "book");
    cont(f, 302, 146, 274, "The Keeper", "Chapter 3", P[9], 0.6667, 0.5, "book");
    H.text(f, "14 comics", 16, 250, 14, 600, "primary", { lh: 20 });
    grid(f, 16, 278, 3, 12, 358, 9);
    f.children.push(f.children.splice(f.children.findIndex((c) => c.name === "navigation bar"), 1)[0]);
  }
  // Drawn after the others were approved, from the parts of the phone's Music page
  {
    const f = phone("Videos", 14960, "Videos");
    chips(f, 16, 68, 358, ["All", "Watch later", "Liked", "Channels"], 0);
    quick(f, 16, 120, 175, ["clock", "Watch later", "17 videos", P[9]]);
    quick(f, 199, 120, 175, ["heart", "Liked", "38 videos", P[4]]);
    const WATCH = [
      ["Rebuilding a computer", "Mountain Daily", 8, "1:02:05"],
      ["Trail report: the Alps", "Weekly Changelog", 6, "18:07"],
    ];
    let y = shelf(f, 16, 212, 508, "Watch later", WATCH, { cols: 2, gap: 12, r: 1.7778, phone: true });
    y = shelf(f, 16, y, 418, "Channels", [["Mountain Daily", "", 8], ["Linus Tech", "", 5], ["Speedrun Arena", "", 1], ["Daily Build", "", 6]], { cols: 4, gap: 16, round: true, phone: true });
    shelf(f, 16, y, 418, "Playlists", LISTS_OF_MUSIC.slice(1, 4), { cols: 3, gap: 12, phone: true });
    f.children.push(f.children.splice(f.children.findIndex((c) => c.name === "navigation bar"), 1)[0]);
  }
  {
    const m = wide("Videos", 9520, "Videos");
    title(m, "Videos", 24, ["search", "sort", "more"], 892);
    chips(m, 24, 68, 856, ["All", "Watch later", "Liked", "Channels", "Playlists", "Downloaded"], 0);
    [
      ["clock", "Watch later", "17 videos", P[9]],
      ["heart", "Liked videos", "38 videos", P[4]],
      ["dl", "Downloaded", "6 videos · 3.1 GB", P[6]],
    ].forEach((d, i) => quick(m, 24 + i * 290.6, 120, 274.6, d));
    let y = shelf(
      m,
      24,
      212,
      856,
      "Watch later",
      [
        ["Rebuilding a computer", "Mountain Daily", 8, "1:02:05"],
        ["Trail report: the Alps", "Weekly Changelog", 6, "18:07"],
        ["First boot in years", "Mountain Daily", 9, "41:07"],
      ],
      { cols: 3, gap: 16, r: 1.7778 },
    );
    y = shelf(
      m,
      24,
      y,
      856,
      "Channels",
      [
        ["Mountain Daily", "", 8],
        ["Linus Tech Notes", "", 5],
        ["Speedrun Arena", "", 1],
        ["Daily Build", "", 6],
        ["Pixel Kitchen", "", 4],
        ["Changelog", "", 9],
      ],
      { cols: 6, gap: 32, round: true },
    );
    shelf(
      m,
      24,
      y,
      856,
      "Playlists",
      [
        ["Retro computing", "7 videos", 3],
        ["To show at home", "12 videos", 7],
        ["Workshop", "21 videos", 8],
      ],
      { cols: 3, gap: 16, r: 1.7778 },
    );
  }
  // Torrents: the approved section, under the bar every page of Library has
  const TORRENTS = [
    ["Harbor Lights", "8 episodes · 6.2 GB", "2 of 8 watched", 5],
    ["The Long Tide", "Film · 2.4 GB", "48 min left", 6],
    ["Night Buses Live", "12 tracks · 340 MB", "On this device · sharing 0.6 of 1.0", 9],
    ["Field Recordings, vol. 4", "Looking for the file list", "Added just now", -1],
    ["Paper Boats", "Film · 1.1 GB", "Watched", 8],
  ];
  const torrent = (p, x, y, w, d) => {
    const big = w > 500,
      c = H.box(p, "torrent/" + d[0], x, y, w, 80, "surfaceContainer", 16),
      tw = big ? 112 : 80;
    if (d[3] < 0) {
      H.rect(c, "placeholder", 8, 8, tw, 64, "surfaceContainerHighest", 10);
      H.icon(c, "magnet", tw / 2 - 4, 28, 24, "onSurfaceVariant");
    } else H.rect(c, "frame of the video", 8, 8, tw, 64, P[d[3]], 10);
    H.text(c, d[0], tw + 24, 18, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], tw + 24, 42, 12, 400, d[3] < 0 ? "primary" : "onSurfaceVariant", { lh: 16 });
    if (big) H.text(c, d[2], 500, 32, 12, 500, "onSurfaceVariant", { lh: 16 });
    if (d[3] >= 0) H.ib(c, "play", w - 100, 16, "secondaryContainer", "onSecondaryContainer");
    H.icon(c, "more", w - 40, 28, 24, "onSurfaceVariant");
  };
  const add = (p, right, bottom) => H.rad(H.btn(p, "Add torrent", right - 152, bottom - 56, 152, 56, "primaryContainer", "onPrimaryContainer", "plus"), 16);
  {
    const m = wide("Torrents", 12240, "Torrents");
    title(m, "Torrents", 24, ["search", "sort", "tune", "more"], 892);
    chips(m, 24, 68, 856, ["All", "Series", "Videos", "Music"], 0);
    TORRENTS.forEach((d, i) => torrent(m, 24, 120 + i * 88, 856, d));
    add(m, 880, 760);
  }
  {
    const f = phone("Torrents", 12240, "Torrents");
    chips(f, 16, 68, 302, ["All", "Series", "Videos", "Music"], 0);
    H.icon(f, "tune", 350, 72, 24, "onSurface");
    TORRENTS.forEach((d, i) => torrent(f, 16, 120 + i * 88, 358, d));
    add(f, 374, 748);
  }

  // Telegram: the channels the user chose, then what they keep from them. A channel opens its approved page
  const CHANNELS = [
    ["Harbor Clips", "12 new", 8],
    ["Night Buses", "3 new", 9],
    ["Paper Boats", "Up to date", 1],
    ["The Bakery", "1 new", 4],
    ["Fog Signals", "Up to date", 0],
    ["Dockside Radio", "5 new", 2],
  ];
  const channel = (p, x, y, w, d) => {
    const c = H.box(p, "channel/" + d[0], x, y, w, 72, "surfaceContainer", 16);
    H.rect(c, "picture", 12, 12, 48, 48, P[d[2]], 24);
    H.text(c, d[0], 72, 16, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], 72, 38, 12, 500, d[1] === "Up to date" ? "onSurfaceVariant" : "primary", { lh: 16 });
  };
  const channelsHead = (p, x, y, w) => {
    H.text(p, "Your channels", x, y, 14, 600, "primary", { lh: 20 });
    H.text(p, "Choose channels", x + w - 130, y, 14, 600, "primary", { w: 130, lh: 20, align: "right" });
  };
  const KEPT = [
    ["Last bus, both ways", "Night Buses", 9, "8:40"],
    ["Folding the big one", "Paper Boats", 2, "14:02"],
    ["S2 E5, Rye", "The Bakery", 5, "42:10"],
  ];
  const SOUNDS = [
    ["Harbor bells", "Harbor Clips", 6, "4:05"],
    ["Fog, 5 am", "Fog Signals", 0, "12:30"],
    ["Late shift", "Dockside Radio", 2, "52:00"],
    ["Rye, live", "The Bakery", 4, "3:18"],
    ["Low water", "Harbor Clips", 8, "6:41"],
    ["Night line", "Night Buses", 9, "2:57"],
  ];
  const KINDS = ["All", "Channels", "Videos", "Music", "Comics", "Books", "Downloaded"];
  {
    const m = wide("Telegram", 13600, "Telegram");
    title(m, "Telegram", 24, ["search", "sort", "more"], 892);
    chips(m, 24, 68, 856, KINDS, 0);
    channelsHead(m, 24, 120, 856);
    CHANNELS.forEach((d, i) => channel(m, 24 + (i % 3) * 290.6, 148 + Math.floor(i / 3) * 80, 274.6, d));
    const y = shelf(m, 24, 324, 856, "Saved videos", KEPT, { cols: 3, gap: 16, r: 1.7778 });
    shelf(m, 24, y, 856, "Saved music", SOUNDS, { cols: 6, gap: 16 });
  }
  {
    const f = phone("Telegram", 13600, "Telegram");
    chips(f, 16, 68, 374, KINDS, 0);
    channelsHead(f, 16, 120, 358);
    CHANNELS.slice(0, 4).forEach((d, i) => channel(f, 16 + (i % 2) * 183, 148 + Math.floor(i / 2) * 80, 175, d));
    const y = shelf(f, 16, 324, 540, "Saved videos", KEPT, { cols: 2, gap: 12, r: 1.7778, phone: true });
    shelf(f, 16, y, 418, "Saved music", SOUNDS.slice(0, 3), { cols: 3, gap: 12, phone: true });
    f.children.push(f.children.splice(f.children.findIndex((c) => c.name === "navigation bar"), 1)[0]);
  }
  const empty = (p, x, y, w) => {
    H.rect(p, "tile", x + w / 2 - 40, y, 80, 80, "primaryContainer", 24);
    H.icon(p, "note", x + w / 2 - 20, y + 20, 40, "onPrimaryContainer");
    H.text(p, "No music yet", x, y + 104, 22, 600, "onSurface", { w, lh: 28, align: "center" });
    H.text(p, "Songs you like, albums you save and artists you follow stay here.", x, y + 140, 14, 400, "onSurfaceVariant", {
      w,
      lh: 20,
      align: "center",
    });
    H.btn(p, "Find music", x + w / 2 - 76, y + 204, 152, 48, "primary", "onPrimary", "search");
  };
  {
    const m = wide("Music, empty", 10880, "Music", true);
    title(m, "Music", 24, ["more"], 892);
    empty(m, 292, 240, 320);
  }
  {
    const f = H.sc("Access · Library Music, empty · compact", 10880, 900);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    title(f, "Music", 56, ["more"], 374);
    empty(f, 35, 230, 320);
    H.nav(f, true, 1);
  }
}
