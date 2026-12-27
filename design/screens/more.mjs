// A channel, Browse, Subscriptions and Settings
export function more(H, penpot) {
  const P = H.P;
  const V = [
    ["Restoring lamp 1", "Oct 8", "11:01"],
    ["Restoring lamp 2", "Oct 7", "12:02"],
    ["The brass that fought", "Oct 6", "13:03"],
    ["A lamp from the sea bed", "Oct 5", "14:04"],
    ["Restoring lamp 5", "Oct 4", "15:05"],
    ["Why we never polish", "Oct 3", "16:06"],
    ["Restoring lamp 7", "Oct 2", "17:07"],
    ["Lighting them all", "Oct 1", "18:08"],
    ["The glass we broke", "Sep 30", "9:12"],
  ];
  const st = (p, y, W, a, x0) => {
    const t = H.box(p, "tabs", 0, y, W, 48, null);
    let x = x0;
    a.forEach((l, i) => {
      const w = Math.round(l.length * 7.6) + 28;
      H.text(t, l, x, 14, 14, 600, i ? "onSurfaceVariant" : "primary", { w, lh: 20, align: "center" });
      if (!i) H.rect(t, "indicator", x + 14, 45, w - 28, 3, "primary", [3, 3, 0, 0]);
      x += w;
    });
    H.rect(t, "divider", 0, 47, W, 1, "outlineVariant");
  };
  const ring = (a, w) => {
    a.strokes = [{ strokeColor: H.hex("surface"), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "outer", strokeStyle: "solid" }];
  };
  {
    const [f, m] = H.main("Channel · expanded", 0, 0, 0, "#e8483f");
    H.tools(m, 816, 20, ["search", "grid"]);
    st(m, 56, 824, ["Videos", "Live", "Playlists", "Community"], 10);
    V.forEach((d, i) =>
      H.card(m, 24 + (i % 3) * 264, 120 + Math.floor(i / 3) * 212, 248, 1.7778, P[(i * 3 + 6) % 10], d[0], d[1], { dur: d[2] }),
    );
    const s = H.pane(f, "supporting pane");
    H.rect(s, "banner", 0, 0, 344, 128, ["#e8483f", "#e0286e"]);
    ring(H.rect(s, "avatar", 116, 72, 112, 112, ["#12262f", "#275466"], 56), 6);
    H.text(s, "Lantern Films", 16, 200, 24, 600, "onSurface", { w: 312, lh: 32, align: "center" });
    H.text(s, "128K subscribers · Fake Tube", 16, 236, 14, 400, "onSurfaceVariant", { w: 312, lh: 20, align: "center" });
    H.btn(s, "Following", 16, 276, 200, 56, "secondaryContainer", "onSecondaryContainer", "check");
    H.ib(s, "bell", 224, 280, "surfaceContainerHigh");
    H.ib(s, "more", 280, 280, "surfaceContainerHigh");
    H.text(s, "About", 16, 360, 14, 600, "primary", { lh: 20 });
    H.text(
      s,
      "Two people restore lamps from a pier that nobody visits, and film the work. New films on Sundays.",
      16,
      386,
      14,
      400,
      "onSurface",
      { w: 312, lh: 20 },
    );
    H.facts(s, 16, 466, 312, [
      ["Source", "Fake Tube"],
      ["Your groups", "Retro", 1],
      ["Tags", "Restoration", 1],
    ]);
  }
  {
    const f = H.sc("Channel · compact", 0, 900);
    H.rect(f, "banner", 0, 0, 390, 120, ["#e8483f", "#e0286e"]);
    H.ib(f, "back", 8, 12, { c: "#000000", o: 0.45 });
    H.ib(f, "more", 334, 12, { c: "#000000", o: 0.45 });
    ring(H.rect(f, "avatar", 16, 80, 88, 88, ["#12262f", "#275466"], 44), 4);
    H.text(f, "Lantern Films", 120, 128, 22, 600, "onSurface", { lh: 28 });
    H.text(f, "128K subscribers · Fake Tube", 120, 156, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.btn(f, "Following", 16, 188, 246, 48, "secondaryContainer", "onSecondaryContainer", "check");
    H.ib(f, "bell", 270, 188, "surfaceContainerHigh");
    H.ib(f, "search", 326, 188, "surfaceContainerHigh");
    st(f, 244, 390, ["Videos", "Live", "Playlists", "Community", "About"], 2);
    V.slice(0, 2).forEach((d, i) => H.card(f, 16, 308 + i * 262, 358, 1.7778, P[(i * 3 + 6) % 10], d[0], d[1], { dur: d[2] }));
    H.nav(f, true, 0);
  }
  const SR = [
      ["Harbor Comics", "English, Português", 8],
      ["Fixture Comics", "English", 2],
      ["Fake Sources", "12 languages", 9],
      ["Paper Press", "English, Español", 4],
    ],
    T = ["Night Shift", "Eleven Ships", "Lantern St.", "Signal Fire", "The Bakery", "Deep Water", "Paper Moon", "Ledger"];
  const src = (p, x, y, w, d) => {
    const c = H.box(p, "source/" + d[0], x, y, w, 72, "surfaceContainer", 16);
    H.rect(c, "icon", 12, 12, 48, 48, P[d[2]], 14);
    H.text(c, d[0], 72, 14, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], 72, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
  };
  const shelf = (p, x, y, t, s, n, w, gap, right, o) => {
    H.text(p, t, x, y, 18, 600, "onSurface", { lh: 24 });
    if (right > 400) H.text(p, s, x + t.length * 9.4 + 10, y + 5, 12, 500, "primary", { lh: 16 });
    H.text(p, "See all", right - 60, y + 2, 14, 600, "primary", { w: 60, lh: 20, align: "right" });
    for (let i = 0; i < n; i++)
      H.card(p, x + i * (w + gap), y + 36, w, 0.6667, P[(i * 3 + o) % 10], T[(i + o) % 8], i % 3 ? "Ongoing" : "Complete", { more: false });
  };
  const types = (p, x, y, w, a) => {
    const r = H.row(p, "types", x, y, w, 32);
    r.flex.wrap = "nowrap";
    a.forEach((c) => H.chip(r, c, c === "Comics" ? "in" : undefined));
  };
  {
    const [f, m] = H.sx("Browse · expanded", 1360, 0, 2);
    H.srch(m, 24, 8, 720, "Search comics in 4 sources");
    H.tools(m, 1168, 24, ["tune", "more"]);
    types(m, 24, 80, 1128, ["Videos", "Live", "Music", "Podcasts", "Comics", "Books"]);
    SR.forEach((d, i) => src(m, 24 + i * 286, 128, 270, d));
    shelf(m, 24, 224, "Popular this week", "Harbor Comics", 8, 127, 16, 1152, 1);
    shelf(m, 24, 512, "Just updated", "Fixture Comics", 8, 127, 16, 1152, 4);
  }
  {
    const f = H.sc("Browse · compact", 1360, 900);
    H.srch(f, 16, 8, 318, "Search comics");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    types(f, 16, 76, 700, ["Comics", "Videos", "Live", "Music", "Podcasts", "Books"]);
    SR.slice(0, 2).forEach((d, i) => src(f, 16 + i * 232, 124, 220, d));
    shelf(f, 16, 216, "Popular this week", "", 4, 111, 12, 374, 1);
    shelf(f, 16, 480, "Just updated", "", 4, 111, 12, 374, 4);
    H.nav(f, true, 2);
  }
  const N = [
      "Chess After Dark",
      "Deep Dive Audio",
      "Fake Channel",
      "Linus Tech Notes",
      "Mountain Daily",
      "Night Owl Radio",
      "Pixel Kitchen",
      "Quiet Engineering",
      "Retro Bytes",
      "Speedrun Arena",
      "The Compiler Hour",
      "Weekly Changelog",
      "Lantern Films",
      "Dockside Radio",
      "Harbor Comics",
    ],
    S = [
      "2 new",
      "Up to date",
      "1 new",
      "4 new",
      "Up to date",
      "Live now",
      "Up to date",
      "1 new",
      "Up to date",
      "3 new",
      "Up to date",
      "1 new",
      "Up to date",
      "2 new",
      "4 new",
    ];
  const sub = (p, x, y, w, i) => {
    const c = H.box(p, "channel/" + N[i], x, y, w, 72, "surfaceContainer", 16);
    H.rect(c, "avatar", 12, 12, 48, 48, P[(i * 3) % 10], 24);
    H.text(c, N[i], 72, 14, 14, 600, "onSurface", { lh: 20 });
    H.text(c, S[i], 72, 38, 12, 500, S[i] === "Up to date" ? "onSurfaceVariant" : S[i] === "Live now" ? "tertiary" : "primary", { lh: 16 });
    H.icon(c, "bell", w - 84, 24, 24, i % 4 === 1 ? "outline" : "onSurface");
    H.icon(c, "more", w - 40, 24, 24, "onSurfaceVariant");
  };
  {
    const [f, m] = H.sx("Subscriptions · expanded", 2720, 0, 0);
    H.icon(m, "back", 24, 24, 24, "onSurface");
    H.srch(m, 64, 8, 520, "Search subscriptions");
    H.tools(m, 1168, 24, ["plus", "sort", "more"]);
    H.quick(m, 24, 72, 1128, ["All", "Videos", "Comics", "Music", "Podcasts"], 0, 0);
    N.forEach((_, i) => sub(m, 24 + (i % 3) * 381.33, 136 + Math.floor(i / 3) * 84, 365.33, i));
  }
  {
    const f = H.sc("Subscriptions · compact", 2720, 900);
    H.icon(f, "back", 16, 24, 24, "onSurface");
    H.srch(f, 56, 8, 278, "Search");
    H.icon(f, "more", 350, 24, 24, "onSurface");
    H.quick(f, 16, 72, 358, ["All", "Videos", "Comics", "Music"], 0, 0, true);
    N.slice(0, 8).forEach((_, i) => sub(f, 16, 132 + i * 80, 358, i));
    H.nav(f, true, 0);
  }
  const C = [
    [
      "App experience",
      [
        ["moon", "Appearance & accessibility"],
        ["play", "Playback"],
        ["book", "Reading"],
      ],
    ],
    [
      "Content",
      [
        ["home", "Feed & library"],
        ["eye", "Content & languages"],
        ["bell", "Notifications & refresh"],
        ["puzzle", "Sources & extensions"],
        ["ref", "Integrations & trackers"],
      ],
    ],
    [
      "Data & connectivity",
      [
        ["dl", "Downloads & storage"],
        ["pip", "Devices, sync & backup"],
        ["exp", "Network"],
      ],
    ],
    [
      "App",
      [
        ["lock", "Privacy & security"],
        ["info", "About & diagnostics"],
      ],
    ],
  ];
  const cats = (p, x, y, w, on, rh) => {
    C.forEach(([t, a]) => {
      H.text(p, t, x + 16, y, 12, 600, "primary", { lh: 16 });
      y += 20;
      a.forEach((d) => {
        const s = d[1] === on,
          c = H.box(p, "category/" + d[1], x, y, w, rh - 2, s ? "secondaryContainer" : null, (rh - 2) / 2);
        H.icon(c, d[0], 16, (rh - 26) / 2, 24, s ? "onSecondaryContainer" : "onSurfaceVariant");
        H.text(c, d[1], 56, (rh - 22) / 2, 14, s ? 600 : 500, s ? "onSecondaryContainer" : "onSurface", { lh: 20 });
        y += rh;
      });
      y += 6;
    });
  };
  const sw = (p, x, y, on) => {
    const s = H.box(p, "switch", x, y, 52, 32, on ? "primary" : "surfaceContainerHighest", 16);
    if (on) H.rect(s, "thumb", 24, 4, 24, 24, "onPrimary", 12);
    else {
      s.strokes = [{ strokeColor: H.hex("outline"), strokeOpacity: 1, strokeWidth: 2, strokeAlignment: "inner", strokeStyle: "solid" }];
      H.rect(s, "thumb", 8, 8, 16, 16, "outline", 8);
    }
  };
  const set = (p, x, y, w, t, s, on, r) => {
    const c = H.box(p, "setting/" + t, x, y, w, 72, "surfaceContainer", r);
    H.text(c, t, 20, 14, 16, 500, "onSurface", { lh: 24 });
    H.text(c, s, 20, 40, 12, 400, "onSurfaceVariant", { lh: 16 });
    on === null ? H.icon(c, "right", w - 44, 24, 24, "onSurfaceVariant") : sw(c, w - 72, 20, on);
  };
  const top = [20, 20, 4, 4],
    bot = [4, 4, 20, 20];
  {
    const [f, l] = H.sx("Settings · expanded", 4080, 0, 3, 336);
    l.name = "categories pane";
    H.srch(l, 16, 8, 304, "Search settings");
    cats(l, 8, 76, 320, "Appearance & accessibility", 45);
    const m = H.box(f, "detail pane", 440, 8, 832, 784, "surface", 16);
    m.clipContent = true;
    const x = 56,
      w = 720;
    H.text(m, "Appearance & accessibility", x, 20, 28, 600, "onSurface", { lh: 36 });
    H.text(m, "Theme", x, 80, 14, 600, "primary", { lh: 20 });
    H.text(m, "Only this device", x + w - 120, 80, 12, 400, "onSurfaceVariant", { w: 120, lh: 20, align: "right" });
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
    H.text(m, "Synced", x + w - 120, 516, 12, 400, "onSurfaceVariant", { w: 120, lh: 20, align: "right" });
    set(m, x, 544, w, "App language", "System default", null, top);
    set(m, x, 618, w, "Reduce motion", "Follows the system", false, 4);
    set(m, x, 692, w, "Color correction", "Off", null, bot);
  }
  {
    const f = H.sc("Settings · compact", 4080, 900);
    H.srch(f, 16, 8, 358, "Search settings");
    cats(f, 8, 76, 374, "", 50);
    H.nav(f, true, 3);
  }
}
