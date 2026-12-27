// Torrents: a section of Library, adding one, its page of files, and playing while it downloads (milestone 37)
export function torrents(H) {
  const P = H.P;
  Object.assign(H.I, {
    magnet: "M5 4v8a7 7 0 0 0 14 0V4h-4v8a3 3 0 0 1-6 0V4zM5 8h4M15 8h4",
    folder: "M4 6h6l2 2h8v11H4z",
    paste: "M8 5H5v15h14V5h-3M9 3h6v4H9z",
    people:
      "M9 5a3.500 3.500 0 1 0 0 7a3.500 3.500 0 0 0 0-7zM2.500 20a6.500 6.500 0 0 1 13 0M16 5.500a3.500 3.500 0 0 1 0 6M18 14.500a6.500 6.500 0 0 1 3.500 5.500",
    upload: "M12 20V8M7 12l5-5 5 5M5 4h14",
  });
  const stroke = (s, c, w = 1) => {
    s.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "inner", strokeStyle: "solid" }];
    s.token = { ...s.token, strokeColor: "color." + c };
    return s;
  };
  // M3 linear progress: a 4 dp gap between the active part and the track, and a stop at its end
  const bar = (p, x, y, w, v) => {
    const a = Math.max(4, Math.round((w - 4) * v));
    H.rect(p, "active indicator", x, y, a, 4, "primary", 2);
    if (w - a - 4 > 4) H.rect(p, "track", x + a + 4, y, w - a - 4, 4, "secondaryContainer", 2);
    H.rect(p, "stop", x + w - 4, y, 4, 4, "primary", 2);
  };
  // M3 loading indicator, at rest
  const loading = (p, cx, cy) => {
    H.rect(p, "loading indicator", cx - 24, cy - 24, 48, 48, "primaryContainer", 24);
    H.rect(p, "active shape", cx - 13, cy - 13, 26, 26, "onPrimaryContainer", 9);
  };

  // Library's list of sections as the app draws it, with Torrents above Downloads
  const SECTIONS = [
    [
      "Collection",
      [
        ["lib", "All works", "17"],
        ["play", "In progress", "8"],
        ["save", "Planned", "3"],
        ["check", "Completed", "4"],
        ["pause", "On hold", "1"],
        ["stop", "Dropped", "1"],
        ["ref", "Again", "1"],
      ],
    ],
    ["Tags", [["tag", "Cozy", "2"]]],
    [
      "Library",
      [
        ["clock", "History"],
        ["queue", "Queue"],
        ["flag", "Bookmarks"],
        ["list", "Playlists"],
        ["magnet", "Torrents"],
        ["dl", "Downloads"],
      ],
    ],
  ];
  const sections = (p, w) => {
    let y = 56;
    SECTIONS.forEach(([title, items]) => {
      H.text(p, title, 24, y, 14, 500, "primary", { lh: 20 });
      y += 24;
      items.forEach(([icon, label, count], i) => {
        const on = label === "Torrents",
          a = i ? 4 : 16,
          b = i === items.length - 1 ? 16 : 4,
          c = H.box(p, "section/" + label, 8, y, w - 16, 42, on ? "secondaryContainer" : "surfaceContainer", on ? 21 : [a, a, b, b]),
          fg = on ? "onSecondaryContainer" : "onSurface";
        H.icon(c, icon, 16, 9, 24, on ? fg : "onSurfaceVariant");
        H.text(c, label, 56, 11, 14, 500, fg, { lh: 20 });
        if (count) H.text(c, count, w - 72, 11, 14, 500, "onSurfaceVariant", { w: 40, lh: 20, align: "right" });
        y += 44;
      });
      y += 6;
    });
  };
  const wide = (name, x) => {
    const [f, l] = H.sx(name, x, 0, 1, 264);
    l.name = "sections pane";
    H.text(l, "Library", 24, 14, 22, 600, "onSurface", { lh: 32 });
    H.icon(l, "more", 224, 18, 24, "onSurface");
    sections(l, 264);
    const d = H.box(f, "detail pane", 368, 8, 904, 784, "surface", 16);
    d.clipContent = true;
    return [f, d];
  };
  const fab = (p, right, bottom) => {
    const b = H.btn(p, "Add torrent", right - 152, bottom - 56, 152, 56, "primaryContainer", "onPrimaryContainer", "plus");
    H.rad(b, 16);
  };

  // [name, what it holds, state, watched share, gradient, trailing action, tone of the state]
  const LIST = [
    ["Harbor Lights", "Season 1 · 8 episodes · 6.2 GB", "2 of 8 watched", 0.25, 5, "play"],
    ["The Long Tide", "Film · 1080p · 2.4 GB", "48 min left", 0.55, 6, "play"],
    ["Night Buses Live", "12 tracks · 340 MB", "On this device · sharing 0.6 of 1.0", 0, 9, "play"],
    ["Field Recordings, vol. 4", "Looking for the file list", "Added just now", 0, -1, null, "primary"],
    ["Paper Boats", "Film · 720p · 1.1 GB", "Watched", 0, 8, "play"],
    ["Signal Archive", "Nobody is sharing it right now", "Last seen Dec 12", 0, -1, "ref", "error"],
  ];
  const row = (p, x, y, w, d) => {
    const big = w > 500,
      c = H.box(p, "torrent/" + d[0], x, y, w, big ? 80 : 88, "surfaceContainer", 16),
      h = big ? 80 : 88,
      tw = big ? 112 : 80,
      th = big ? 64 : 56;
    if (d[4] < 0) {
      H.rect(c, "placeholder", 8, (h - th) / 2, tw, th, "surfaceContainerHighest", 10);
      H.icon(c, "magnet", 8 + tw / 2 - 12, h / 2 - 12, 24, "onSurfaceVariant");
    } else H.rect(c, "frame of the video", 8, (h - th) / 2, tw, th, P[d[4]], 10);
    const tx = tw + 24;
    const mw = w - tx - 100;
    H.text(c, d[0], tx, big ? 18 : 14, 14, 600, "onSurface", { w: big ? 340 : mw, lh: 20 });
    H.text(
      c,
      big ? d[1] : d[1].replace("Season 1 · ", "").replace("Nobody is sharing it right now", "Nobody sharing it now"),
      tx,
      big ? 42 : 36,
      12,
      400,
      d[6] || "onSurfaceVariant",
      { w: big ? 340 : mw, lh: 16 },
    );
    const sx = big ? 500 : tx,
      sy = big ? 32 : 56,
      b = d[3] ? (big ? 64 : 40) : 0,
      state = big ? d[2] : d[2].replace("On this device · sharing", "Sharing");
    if (b) bar(c, sx, sy + 6, b, d[3]);
    H.text(c, state, sx + (b ? b + 8 : 0), sy, 12, 500, "onSurfaceVariant", { lh: 16 });
    if (d[5])
      H.ib(
        c,
        d[5],
        w - 100,
        h / 2 - 24,
        d[5] === "play" ? "secondaryContainer" : null,
        d[5] === "play" ? "onSecondaryContainer" : "onSurface",
      );
    H.icon(c, "more", w - 40, h / 2 - 12, 24, "onSurfaceVariant");
  };
  const listWide = (m) => {
    H.srch(m, 24, 8, 520, "Search torrents");
    H.tools(m, 896, 24, ["sort", "more"]);
    H.quick(m, 24, 72, 856, ["All", "Series", "Videos", "Music"], 0, 0);
    LIST.forEach((d, i) => row(m, 24, 132 + i * 88, 856, d));
    fab(m, 880, 760);
  };
  const listPhone = (f) => {
    H.icon(f, "back", 16, 24, 24, "onSurface");
    H.srch(f, 56, 8, 278, "Search torrents");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    H.quick(f, 16, 72, 358, ["All", "Series", "Videos"], 0, 0, true);
    LIST.filter((d) => d[0] !== "Paper Boats").forEach((d, i) => row(f, 16, 132 + i * 96, 358, d));
    fab(f, 374, 748);
    H.nav(f, true, 1);
  };

  // 1. The first time: torrents are off
  const setting = (p, x, y, w, t, s, r, on) => {
    const c = H.box(p, "setting/" + t, x, y, w, 72, "surfaceContainer", r);
    H.text(c, t, 16, 13, 16, 500, "onSurface", { lh: 24 });
    H.text(c, s, 16, 38, 14, 400, "onSurfaceVariant", { w: w - 100, lh: 20 });
    H.sw(c, w - 68, 20, on);
  };
  const intro = (p, x, y, w) => {
    H.rect(p, "icon container", x + w / 2 - 40, y, 80, 80, "primaryContainer", 28);
    H.icon(p, "magnet", x + w / 2 - 16, y + 24, 32, "onPrimaryContainer");
    H.text(p, "Watch from torrents", x, y + 100, 24, 600, "onSurface", { w, lh: 32, align: "center" });
    H.text(
      p,
      "Add a magnet link or a .torrent file, pick what to watch and start before it has all arrived.",
      x,
      y + 140,
      14,
      400,
      "onSurfaceVariant",
      { w, lh: 20, align: "center" },
    );
    [
      ["people", "Others can see your IP address", "Everyone who shares the same torrent can."],
      ["upload", "Watching also uploads", "It ends when you stop watching. A download ends after sending as much as you got."],
    ].forEach((d, i) => {
      const yy = y + 204 + i * 60;
      H.icon(p, d[0], x + 8, yy + 8, 24, "primary");
      H.text(p, d[1], x + 52, yy, 14, 600, "onSurface", { lh: 20 });
      H.text(p, d[2], x + 52, yy + 20, 14, 400, "onSurfaceVariant", { w: w - 52, lh: 20 });
    });
    setting(p, x, y + 352, w, "Only with proxy or tunnel", "Torrents wait while neither is on", 16, false);
    H.btn(p, "Turn on torrents", x, y + 448, w, 56, "primary", "onPrimary");
  };
  const phoneBar = (f, title) => {
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, title, 56, 16, 22, 600, "onSurface", { lh: 32 });
    H.icon(f, "more", 350, 20, 24, "onSurface");
  };
  {
    const [, m] = wide("Torrents 1, off · expanded", 0);
    H.text(m, "Torrents", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.icon(m, "more", 856, 20, 24, "onSurface");
    intro(m, 242, 124, 420);
    const f = H.sc("Torrents 1, off · compact", 0, 900);
    phoneBar(f, "Torrents");
    intro(f, 24, 116, 342);
    H.nav(f, true, 1);
  }

  // 2. On, with nothing in it
  const empty = (p, x, y, w) => {
    H.icon(p, "magnet", x + w / 2 - 24, y, 48, "onSurfaceVariant");
    H.text(p, "No torrents yet", x, y + 64, 18, 600, "onSurface", { w, lh: 24, align: "center" });
    H.text(
      p,
      "Paste a magnet link or choose a .torrent file. It stays here so you can come back to it.",
      x,
      y + 94,
      14,
      400,
      "onSurfaceVariant",
      { w, lh: 20, align: "center" },
    );
  };
  const emptyWide = (m) => {
    H.text(m, "Torrents", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.icon(m, "more", 856, 20, 24, "onSurface");
    empty(m, 282, 300, 340);
    fab(m, 880, 760);
  };
  const emptyPhone = (f) => {
    phoneBar(f, "Torrents");
    empty(f, 40, 290, 310);
    fab(f, 374, 748);
    H.nav(f, true, 1);
  };
  {
    const [, m] = wide("Torrents 2, empty · expanded", 1360);
    emptyWide(m);
    emptyPhone(H.sc("Torrents 2, empty · compact", 1360, 900));
  }

  // 3. Add torrent: the dialog that Add a feed by address uses, with a second way in for a file
  const dialog = (f, W, T, w) => {
    H.rect(f, "scrim", 0, 0, W, T, { c: "#000000", o: 0.5 });
    const h = 324,
      d = H.box(f, "dialog/Add torrent", (W - w) / 2, (T - h) / 2, w, h, "surfaceContainerHigh", 28);
    H.text(d, "Add torrent", 24, 24, 24, 400, "onSurface", { lh: 32 });
    const t = stroke(H.box(d, "text field/Magnet link", 24, 80, w - 48, 56, null, 4), "primary", 2);
    H.text(t, w > 400 ? "magnet:?xt=urn:btih:5c1f0e…&dn=Harbor.Lights" : "magnet:?xt=urn:btih:5c1f…", 16, 16, 16, 400, "onSurface", {
      lh: 24,
    });
    H.icon(t, "x", w - 48 - 36, 16, 24, "onSurfaceVariant");
    H.rect(d, "label gap", 36, 74, 82, 14, "surfaceContainerHigh");
    H.text(d, "Magnet link", 40, 72, 12, 400, "primary", { lh: 16 });
    H.btn(d, "Choose a .torrent file", 24, 152, w - 48, 48, "secondaryContainer", "onSecondaryContainer", "folder");
    H.text(d, "Nothing downloads until you pick a file to watch or keep.", 24, 212, 14, 400, "onSurfaceVariant", { w: w - 48, lh: 20 });
    H.btn(d, "Cancel", w - 188, h - 64, 84, 40, null, "primary");
    H.btn(d, "Add", w - 96, h - 64, 72, 40, null, "primary");
  };
  {
    const [f, m] = wide("Torrents 3, add · expanded", 2720);
    emptyWide(m);
    dialog(f, 1280, 800, 480);
    const c = H.sc("Torrents 3, add · compact", 2720, 900);
    emptyPhone(c);
    dialog(c, 390, 844, 342);
  }

  // The torrent's page is the page of any work: contents in one card, the work in the other
  const FACTS = [
    ["Source", "Torrent"],
    ["Shared by", "24 people"],
    ["Size", "6.2 GB"],
    ["Added", "Today"],
    ["File name", "Harbor.Lights.S01.1080p"],
  ];
  // o: state "wait", "ready" or "alone"
  const side = (f, o) => {
    const s = H.pane(f, "supporting pane"),
      ready = o === "ready";
    if (ready) H.fade(s, 344, 320, H.hex("primaryContainer"));
    H.rect(s, "cover", 60, 24, 224, 126, "surfaceContainerHighest", 16);
    H.icon(s, "magnet", 156, 71, 32, "onSurfaceVariant");
    H.text(s, "Harbor Lights", 16, 166, 24, 600, "onSurface", { w: 312, lh: 32, align: "center" });
    H.text(s, ready ? "Season 1 · 8 episodes · 6.2 GB" : "Torrent", 16, 202, 14, 400, "onSurfaceVariant", {
      w: 312,
      lh: 20,
      align: "center",
    });
    let y = 240;
    if (ready) {
      H.btn(s, "Watch · S1 E1", 16, y, 312, 56, "primary", "onPrimary", "play");
      H.btn(s, "Save", 16, y + 64, 152, 48, "secondaryContainer", "onSecondaryContainer", "save");
      H.btn(s, "Download", 176, y + 64, 152, 48, "secondaryContainer", "onSecondaryContainer", "dl");
      y += 136;
    }
    H.text(s, "About", 16, y, 14, 600, "primary", { lh: 20 });
    H.facts(
      s,
      16,
      y + 28,
      312,
      ready ? FACTS : [FACTS[0], ["Shared by", o === "wait" ? "Looking…" : "Nobody right now"], FACTS[3], FACTS[4]],
    );
    if (ready) H.text(s, "Change name or cover", 16, y + 180, 14, 600, "primary", { lh: 20 });
  };
  const head = (f, o) => {
    const ready = o === "ready";
    if (ready) H.fade(f, 390, 300, H.hex("primaryContainer"));
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.icon(f, "more", 350, 20, 24, "onSurface");
    H.rect(f, "cover", 16, 60, 160, 90, "surfaceContainerHighest", 12);
    H.icon(f, "magnet", 84, 93, 24, "onSurfaceVariant");
    H.text(f, "Harbor Lights", 192, 60, 22, 600, "onSurface", { w: 186, lh: 28 });
    H.text(f, ready ? "Season 1 · 8 episodes" : "Torrent", 192, 92, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.text(f, ready ? "6.2 GB · 24 people" : "Added today", 192, 114, 14, 400, "onSurfaceVariant", { lh: 20 });
    let y = 166;
    if (ready) {
      H.btn(f, "Watch · S1 E1", 16, y, 358, 56, "primary", "onPrimary", "play");
      H.btn(f, "Save", 16, y + 64, 175, 48, "secondaryContainer", "onSecondaryContainer", "save");
      H.btn(f, "Download", 199, y + 64, 175, 48, "secondaryContainer", "onSecondaryContainer", "dl");
      y += 120;
    }
    H.ptabs(f, y, 390, [ready ? "Episodes" : "Files", "About"], 0);
    return y + 64;
  };
  const main = (name, x, c) => {
    const [f, m] = H.sx(name, x, 0, 1, 824);
    if (c) H.fade(m, 824, 220, c);
    H.icon(m, "back", 24, 20, 24, "onSurface");
    return [f, m];
  };

  // 4. Looking for the file list
  const wait = (p, x, y, w) => {
    loading(p, x + w / 2, y + 24);
    H.text(p, "Looking for the file list", x, y + 68, 18, 600, "onSurface", { w, lh: 24, align: "center" });
    H.text(
      p,
      "It comes from the people who share this torrent and can take a minute. You can leave: it goes on in Torrents.",
      x,
      y + 98,
      14,
      400,
      "onSurfaceVariant",
      { w, lh: 20, align: "center" },
    );
  };
  {
    const [f, m] = main("Torrents 4, looking for files · expanded", 4080);
    wait(m, 222, 280, 380);
    side(f, "wait");
    const c = H.sc("Torrents 4, looking for files · compact", 4080, 900);
    const y = head(c, "wait");
    wait(c, 32, y + 110, 326);
    H.nav(c, true, 1);
  }

  // 5. The files, as the episodes of a work
  const EP = [
    ["1. The first boat", "812 MB"],
    ["2. Salt and rope", "790 MB"],
    ["3. The keeper's son", "804 MB"],
    ["4. Low season", "776 MB"],
    ["5. A light left on", "821 MB"],
    ["6. The wrong pier", "798 MB"],
    ["7. Fog signal", "745 MB"],
    ["8. Every ship home", "802 MB"],
  ];
  // why: a torrent brings no pictures, so an episode shows its number until it has played once
  const still = (p, x, y, w, h, n) => {
    H.rect(p, "placeholder", x, y, w, h, "surfaceContainerHigh", 12);
    H.text(p, String(n), x, y + h / 2 - 16, 24, 600, "onSurfaceVariant", { w, lh: 32, align: "center" });
  };
  const others = (p, x, y, w) => {
    const c = H.box(p, "other files", x, y, w, 56, "surfaceContainer", 16);
    H.text(c, "Other files", 16, 18, 14, 500, "onSurface", { lh: 20 });
    H.text(c, "3 · 4 MB", 100, 20, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(c, "down", w - 40, 16, 24, "onSurfaceVariant");
  };
  {
    const [f, m] = main("Torrents 5, files · expanded", 5440, H.hex("primaryContainer"));
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    H.text(m, "Season 1", 24, 72, 22, 600, "onSurface", { lh: 28 });
    H.text(m, "Episodes 1–8 · subtitles in English and Português", 24, 102, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.btn(m, "Organize", 504, 76, 120, 40, null, "primary", "folder");
    H.btn(m, "Download season", 624, 76, 176, 40, null, "primary", "dl");
    EP.forEach((d, i) => {
      const c = H.box(m, "episode/" + d[0], 24 + (i % 3) * 264, 144 + Math.floor(i / 3) * 204, 248, 192, null);
      still(c, 0, 0, 248, 140, i + 1);
      H.text(c, d[0], 0, 148, 14, 500, "onSurface", { w: 220, lh: 20 });
      H.text(c, d[1], 0, 170, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.icon(c, "more", 228, 148, 20, "onSurfaceVariant");
    });
    others(m, 552, 552, 248);
    side(f, "ready");
    const c = H.sc("Torrents 5, files · compact", 5440, 900);
    const y = head(c, "ready");
    H.text(c, "Season 1", 16, y, 22, 600, "onSurface", { lh: 28 });
    H.text(c, "Subtitles in English and Português", 16, y + 30, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.tools(c, 374, y + 8, ["sort", "more"]);
    EP.slice(0, 5).forEach((d, i) => {
      const r = H.box(c, "episode/" + d[0], 16, y + 64 + i * 84, 358, 72, null);
      still(r, 0, 0, 128, 72, i + 1);
      H.text(r, d[0], 144, 14, 14, 500, "onSurface", { w: 136, lh: 20 });
      H.text(r, d[1], 144, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.icon(r, "dl", 286, 24, 24, "onSurfaceVariant");
      H.icon(r, "more", 334, 24, 24, "onSurfaceVariant");
    });
    H.nav(c, true, 1);
  }

  // 6. Playing before enough has arrived
  const chip = (v, x, y, t) => {
    const w = Math.round(t.length * 6.8 + 48);
    const c = H.box(v, "status", x - w / 2, y, w, 32, { c: "#000000", o: 0.6 }, 16);
    H.icon(c, "people", 12, 6, 20, "onSurface");
    H.text(c, t, 38, 6, 14, 500, "onSurface", { lh: 20 });
  };
  const buffering = (v, W, h, phone) => {
    H.rect(v, "frame", 0, 0, W, h, "#000000");
    H.ib(v, "back", phone ? 4 : 12, phone ? 4 : 12);
    if (!phone) H.text(v, "1. The first boat", 68, 24, 16, 600, "onSurface", { lh: 24 });
    const y = h / 2 - (phone ? 28 : 48);
    loading(v, W / 2, y);
    H.text(v, "Starting in about 20 seconds", 0, y + 36, phone ? 14 : 18, 600, "onSurface", { w: W, lh: 24, align: "center" });
    chip(v, W / 2, y + 68, "24 people · 3.1 MB/s");
    const ty = h - (phone ? 20 : 40);
    H.rect(v, "track", 16, ty, W - 32, 6, { c: "#FFFFFF", o: 0.3 }, 3);
    H.rect(v, "arrived", 16, ty, (W - 32) * 0.04, 6, { c: "#FFFFFF", o: 0.6 }, 3);
  };
  const next = (p, x, y, w, i) => {
    const r = H.box(p, "up next/" + EP[i][0], x, y, w, 72, null);
    still(r, 0, 0, 128, 72, i + 1);
    H.text(r, EP[i][0], 140, 14, 14, 500, "onSurface", { w: w - 176, lh: 20 });
    H.text(r, EP[i][1], 140, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", w - 24, 24, 24, "onSurfaceVariant");
  };
  {
    const f = H.box(null, "Torrents 6, starting to play · expanded", 6800, 0, 1280, 800, "surfaceContainerLow");
    f.clipContent = true;
    const v = H.box(f, "video", 8, 8, 896, 504, "surface", 16);
    v.clipContent = true;
    buffering(v, 896, 504, false);
    const d = H.box(f, "details", 8, 520, 896, 272, "surface", 16);
    H.text(d, "1. The first boat", 24, 16, 24, 600, "onSurface", { lh: 32 });
    H.text(d, "Harbor Lights · Season 1", 24, 50, 14, 500, "primary", { lh: 20 });
    ["save", "dl", "more"].forEach((n, i) => H.ib(d, n, 712 + i * 56, 20, "surfaceContainerHigh"));
    const s = H.box(f, "side panel", 912, 8, 360, 784, "surface", 16);
    const r = H.row(s, "panel tabs", 16, 16, 328, 40, true);
    H.chip(r, "Up next", "in");
    H.chip(r, "Bookmarks");
    [1, 2, 3, 4, 5, 6, 7].forEach((i, k) => next(s, 16, 76 + k * 84, 328, i));
    const c = H.sc("Torrents 6, starting to play · compact", 6800, 900);
    const w = H.box(c, "video", 0, 0, 390, 220, "surface");
    buffering(w, 390, 220, true);
    H.text(c, "1. The first boat", 16, 236, 22, 600, "onSurface", { lh: 28 });
    H.text(c, "Harbor Lights · Season 1", 16, 266, 14, 500, "primary", { lh: 20 });
    ["save", "dl", "more"].forEach((n, i) => H.ib(c, n, 16 + i * 56, 300, "surfaceContainerHigh"));
    H.text(c, "Up next", 16, 372, 18, 600, "onSurface", { lh: 24 });
    [1, 2, 3, 4, 5].forEach((i, k) => next(c, 16, 408 + k * 84, 358, i));
  }

  // 7. The section once there are torrents in it
  {
    const [, m] = wide("Torrents 7, list · expanded", 8160);
    listWide(m);
    listPhone(H.sc("Torrents 7, list · compact", 8160, 900));
  }

  // 8. Nobody shares it
  const alone = (p, x, y, w) => {
    H.icon(p, "people", x + w / 2 - 24, y, 48, "onSurfaceVariant");
    H.text(p, "Nobody is sharing it right now", x, y + 64, 18, 600, "onSurface", { w, lh: 24, align: "center" });
    H.text(
      p,
      "The link stays in Torrents. Try again later, when someone who has the files may be online.",
      x,
      y + 94,
      14,
      400,
      "onSurfaceVariant",
      { w, lh: 20, align: "center" },
    );
    H.btn(p, "Try again", x + w / 2 - 72, y + 152, 144, 48, "secondaryContainer", "onSecondaryContainer", "ref");
  };
  {
    const [f, m] = main("Torrents 8, nobody sharing · expanded", 9520);
    alone(m, 232, 260, 360);
    side(f, "alone");
    const c = H.sc("Torrents 8, nobody sharing · compact", 9520, 900);
    const y = head(c, "alone");
    alone(c, 32, y + 90, 326);
    H.nav(c, true, 1);
  }

  // 9 and 10. The settings: a page of Downloads & storage, as WireGuard is one of Network
  const CATS = [
    [
      ["moon", "Appearance & accessibility"],
      ["play", "Playback"],
      ["book", "Reading"],
    ],
    [
      ["home", "Feed & library"],
      ["eye", "Content & languages"],
      ["bell", "Notifications & refresh"],
      ["puzzle", "Sources & extensions"],
      ["ref", "Integrations & trackers"],
    ],
    [
      ["dl", "Downloads & storage"],
      ["pip", "Devices, sync & backup"],
      ["exp", "Network"],
    ],
    [
      ["lock", "Privacy & security"],
      ["info", "About & diagnostics"],
    ],
  ];
  const tile = (p, x, y, w, h, i, n) => H.box(p, "tile", x, y, w, h, "surfaceContainer", [i ? 4 : 20, i ? 4 : 20, i === n - 1 ? 20 : 4, i === n - 1 ? 20 : 4]);
  const group = (p, x, y, w, rows, dim) => {
    rows.forEach((d, i) => {
      const [title, text, end] = d,
        lines = d[3] || 1,
        h = title ? 52 + lines * 20 : 24 + lines * 20;
      const c = tile(p, x, y, w, h, i, rows.length),
        fg = dim ? "outline" : "onSurface",
        sub = fg === "outline" ? "outline" : "onSurfaceVariant";
      if (title) H.text(c, title, 20, 14, 16, 500, fg, { lh: 24 });
      H.text(c, text, 20, title ? 40 : 12, 14, 400, sub, { w: w - (title ? 112 : 40), lh: 20 });
      if (end === "right") H.icon(c, "right", w - 44, h / 2 - 12, 24, sub);
      else if (end) {
        const s = H.box(c, "switch", w - 72, h / 2 - 16, 52, 32, null);
        H.sw(s, 0, 0, end === "on");
        if (dim) s.opacity = 0.38;
      }
      y += h + 2;
    });
    return y;
  };
  const settings = (p, x, y, w, on) => {
    const phone = w < 400;
    H.text(p, "Only this device", x, y, 12, 500, "onSurfaceVariant", { lh: 16 });
    y = group(p, x, y + 24, w, [
      ["Watch from torrents", "Others can see your IP address, and watching also uploads", on ? "on" : "off", phone ? 2 : 1],
      [
        null,
        on
          ? "WireGuard is on: it hides your address and leaves fewer people to connect to."
          : "While this is off, no torrent runs and nothing connects.",
        null,
        phone ? 2 : 1,
      ],
    ]);
    H.text(p, "Connection", x, y + 16, 14, 600, "primary", { lh: 20 });
    y = group(
      p,
      x,
      y + 44,
      w,
      [
        ["Only with proxy or tunnel", "Torrents wait while neither is on", "off"],
        ["Only on Wi-Fi", "Torrents wait on mobile data", "on"],
      ],
      !on,
    );
    H.text(p, "Space and sharing", x, y + 16, 14, 600, "primary", { lh: 20 });
    group(
      p,
      x,
      y + 44,
      w,
      [
        ["Space while watching", "10 GB. A larger file does not start", "right"],
        ["Stop sharing a download", "After sending as much as you got", "right"],
      ],
      !on,
    );
  };
  [true, false].forEach((on, k) => {
    const name = on ? "Torrents 9, settings" : "Torrents 10, settings off";
    const x = 10880 + k * 1360;
    const [f, l] = H.sx(name + " · expanded", x, 0, 3, 336);
    H.srch(l, 16, 8, 304, "Search settings");
    let y = 80;
    CATS.forEach((g) => {
      g.forEach((d, i) => {
        const sel = d[0] === "dl",
          c = sel ? H.box(l, "tile", 16, y, 304, 44, "secondaryContainer", 22) : tile(l, 16, y, 304, 44, i, g.length);
        H.icon(c, d[0], 16, 10, 24, sel ? "onSecondaryContainer" : "onSurfaceVariant");
        H.text(c, d[1], 56, 12, 14, sel ? 600 : 500, sel ? "onSecondaryContainer" : "onSurface", { lh: 20 });
        y += 46;
      });
      y += 10;
    });
    const m = H.box(f, "detail pane", 440, 8, 832, 784, "surface", 16);
    H.icon(m, "back", 16, 26, 24, "onSurface");
    H.text(m, "Torrents", 56, 20, 28, 600, "onSurface", { lh: 36 });
    settings(m, 56, 72, 720, on);
    const c = H.sc(name + " · compact", x, 900);
    H.icon(c, "back", 16, 20, 24, "onSurface");
    H.text(c, "Torrents", 56, 16, 22, 600, "onSurface", { lh: 32 });
    settings(c, 16, 72, 358, on);
    H.nav(c, true, 3);
  });
}
