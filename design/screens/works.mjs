// A comic, a video series and a podcast
export function works(H, penpot) {
  const P = H.P;
  H.comic = {
    c: ["#199a78", "#2ecb84"],
    r: 0.6667,
    t: "The Lighthouse Ledger",
    by: "Mara Fielding",
    meta: "Comic · 2019 · Ongoing · Harbor Comics",
    metaShort: "Comic · Ongoing",
    about: "Two keepers and one lamp, on a pier that nobody visits, and a ledger that names every ship before it sinks.",
    act: "Continue · Vol. 3, Ch. 11",
    icon: "book",
    saved: "Reading",
    prog: "10 of 40 chapters",
    v: 0.25,
    facts: [
      ["Creator", "Mara Fielding", 1],
      ["Languages", "English, Português"],
      ["Source", "Harbor Comics"],
      ["Genres", "Mystery, Drama", 1],
    ],
  };
  H.anime = {
    c: ["#5a62cf", "#8a5cb8"],
    r: 0.6667,
    t: "The Tidewatch Tapes",
    by: "Pier Nine Pictures",
    meta: "Series · 2021 · Ongoing · Harbor Shows",
    metaShort: "Series · Ongoing",
    about: "A box of tapes washes ashore, and every one of them was recorded next year.",
    act: "Continue · S2 E2, 12:30",
    icon: "play",
    saved: "Watching",
    prog: "5 of 13 episodes",
    v: 0.38,
    facts: [
      ["Studio", "Pier Nine Pictures", 1],
      ["Year", "2021"],
      ["Source", "Harbor Shows"],
      ["Genres", "Mystery, Drama", 1],
    ],
  };
  H.pod = {
    c: ["#d98d3c", "#e6b84c"],
    r: 1,
    t: "Dockside Radio",
    by: "Ines Calder",
    meta: "Podcast · 2023 · Weekly · Harbor Radio",
    metaShort: "Podcast · Weekly",
    about: "One harbor, one microphone, and everyone who passes by.",
    act: "Continue · Episode 3",
    icon: "play",
    saved: "Listening",
    prog: "2 of 6 episodes",
    v: 0.33,
    facts: [
      ["Host", "Ines Calder", 1],
      ["Schedule", "Weekly"],
      ["Source", "Harbor Radio"],
    ],
  };
  const CH = [
    ["11", "The keeper’s first night", "Page 7 of 24", 1],
    ["12", "Salt on the stairs", "English · Oct 5", 0],
    ["13", "A lamp for nobody", "English · Oct 6", 0],
    ["14", "What the fog left behind", "English · Oct 7", 2],
    ["15", "The long way to the pier", "English · Oct 8", 2],
    ["16", "Eleven ships", "English · Oct 9", 2],
  ];
  const ent = (p, x, y, w, d) => {
    const r = H.box(p, "entry/" + d[1], x, y, w, 64, d[3] === 1 ? "secondaryContainer" : "surfaceContainer", 12);
    H.text(r, d[0], 0, 20, 16, 600, d[3] === 1 ? "primary" : "onSurface", { w: 56, lh: 24, align: "center" });
    H.text(r, d[1], 60, 12, 14, 500, "onSurface", { lh: 20 });
    H.text(r, d[2], 60, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (d[3] === 2) {
      H.rect(r, "new", w - 136, 22, 40, 20, "tertiaryContainer", 10);
      H.text(r, "New", w - 136, 22, 12, 600, "onTertiaryContainer", { w: 40, lh: 20, align: "center" });
    }
    H.icon(r, "dl", w - 84, 20, 24, "onSurfaceVariant");
    H.icon(r, "more", w - 40, 20, 24, "onSurfaceVariant");
  };
  const vol = (p, x, y, w, i) => {
    const c = H.box(p, "volume " + (i + 1), x, y, w, w * 1.5 + 42, null);
    const t = H.rect(c, "cover", 0, 0, w, w * 1.5, P[i % 10], 10);
    if (i < 2) {
      t.opacity = 0.5;
      H.rect(c, "done", 6, 6, 24, 24, { c: "#000000", o: 0.78 }, 12);
      H.icon(c, "check", 6, 6, 24, "primary");
    }
    if (i === 2)
      t.strokes = [{ strokeColor: H.hex("primary"), strokeOpacity: 1, strokeWidth: 3, strokeAlignment: "inner", strokeStyle: "solid" }];
    H.text(c, "Volume " + (i + 1), 0, w * 1.5 + 6, 13, 500, i === 2 ? "primary" : "onSurface", { lh: 18 });
    H.text(c, i < 2 ? "Read" : i === 2 ? "0 of 7" : "5 chapters", 0, w * 1.5 + 24, 12, 400, "onSurfaceVariant", { lh: 16 });
  };
  const shelf = (p, x, y, n, w) => {
    for (let i = 0; i < n; i++) vol(p, x + i * (w + 12), y, w, i);
  };
  const E07 = [
    ["1. The first reel is blank", "Aug 21", "24:00", 1],
    ["2. Low water", "Resumes at 12:30", "24:00", 0, 0.52],
    ["3. Someone else’s voice", "New · Sep 4", "24:00"],
    ["4. The harbor master", "New · Sep 11", "24:00"],
    ["5. Under the pier", "Sep 18", "24:00"],
    ["6. The last cassette", "Sep 25", "24:00"],
    ["7. Static", "Oct 2", "24:00"],
    ["8. Tidewatch", "Oct 9", "48:00"],
    ["9. The return", "Oct 16", "24:00"],
  ];
  const E08 = [
    ["A map drawn from memory", "Oct 8 · 48 min", "New"],
    ["Who owns the storm", "Oct 1 · 48 min", "New"],
    ["Salt, rope and other debts", "Sep 24 · 45 min", ""],
    ["The last ferry keeper", "25 min left", "", 0.45],
    ["A ferry with no passengers", "Sep 10 · 52 min", ""],
    ["What the tide left on the pier", "Sep 3 · 41 min", ""],
    ["The lighthouse that moved", "Aug 27 · 50 min", ""],
    ["Pilot: a harbor speaks", "Aug 20 · 33 min", ""],
  ];
  const col = (p, x, y, w, n) => CH.slice(0, n).forEach((d, i) => ent(p, x, y + i * 72, w, d));
  {
    const [f, m] = H.main("Comic · expanded", 0, 0, 1, H.comic.c[0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    shelf(m, 24, 64, 8, 86.5);
    H.text(m, "Volume 3", 24, 252, 22, 600, "onSurface", { lh: 28 });
    H.text(m, "Chapters 11 to 17 · 0 of 7 read", 132, 258, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.btn(m, "Download volume", 624, 246, 176, 40, null, "primary", "dl");
    const r = H.row(m, "chapter filters", 24, 296, 776, 32);
    ["Unread", "Downloaded", "New", "English"].forEach((c, i) => H.chip(r, c, i === 3 ? "in" : undefined));
    col(m, 24, 344, 776, 6);
    H.side(f, H.comic);
  }
  {
    const f = H.sc("Comic · compact", 0, 900);
    let y = H.head(f, H.comic, "Chapters");
    shelf(f, 16, y, 5, 72);
    y += 160;
    H.text(f, "Volume 3", 16, y, 20, 600, "onSurface", { lh: 28 });
    H.tools(f, 382, y + 2, ["search", "sort"]);
    col(f, 16, y + 38, 358, 3);
    H.nav(f, true, 1);
  }
  {
    const f = H.sc("Comic, About · compact", 470, 900);
    let y = H.head(f, H.comic, "Chapters", 1);
    H.text(f, H.comic.about, 16, y + 4, 16, 400, "onSurface", { w: 358, lh: 24 });
    H.text(f, "Details", 16, y + 92, 14, 600, "primary", { lh: 20 });
    H.facts(f, 16, y + 120, 358, [...H.comic.facts, ["Year", "2019"], ["Status", "Ongoing"]]);
    H.text(f, "Your library entry", 16, y + 304, 14, 600, "primary", { lh: 20 });
    H.nav(f, true, 1);
  }
  const ep = (p, x, y, d, i) => {
    const r = H.box(p, "episode/" + d[0], x, y, 358, 80, null);
    const t = H.rect(r, "thumbnail", 0, 0, 142, 80, P[(i * 3 + 2) % 10], 12);
    if (d[3]) t.opacity = 0.5;
    H.badge(r, d[2], 136, 6, true);
    if (d[3]) {
      H.rect(r, "done", 6, 6, 24, 24, { c: "#000000", o: 0.78 }, 12);
      H.icon(r, "check", 6, 6, 24, "primary");
    }
    if (d[4]) H.prog(r, 8, 70, 126, d[4]);
    H.text(r, d[0], 154, 12, 14, 500, i === 1 ? "primary" : "onSurface", { w: 172, lh: 20 });
    H.text(r, d[1], 154, 54, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", 334, 28, 24, "onSurfaceVariant");
  };
  const S = (p, x, y, w) => {
    const r = H.row(p, "seasons", x, y, w, 32, true);
    H.chip(r, "Season 1");
    H.chip(r, "Season 2", "in");
    H.chip(r, "Season 3");
    H.chip(r, "Specials");
  };
  {
    const [f, m] = H.main("Anime · expanded", 1360, 0, 1, H.anime.c[0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    S(m, 24, 72, 500);
    H.btn(m, "Download season", 624, 68, 176, 40, null, "primary", "dl");
    E07.forEach((d, i) =>
      H.card(m, 24 + (i % 3) * 264, 124 + Math.floor(i / 3) * 212, 248, 1.7778, P[(i * 3 + 2) % 10], d[0], d[1], {
        dur: d[2],
        done: d[3],
        p: d[4],
        on: i === 1,
      }),
    );
    H.side(f, H.anime);
  }
  {
    const f = H.sc("Anime · compact", 1360, 900);
    let y = H.head(f, H.anime, "Episodes");
    S(f, 16, y + 4, 420);
    E07.slice(0, 4).forEach((d, i) => ep(f, 16, y + 52 + i * 92, d, i));
    H.nav(f, true, 1);
  }
  const pr = (p, x, y, w, d) => {
    const on = d[3] !== undefined;
    const r = H.box(p, "episode/" + d[0], x, y, w, 72, on ? "secondaryContainer" : "surfaceContainer", 16);
    H.ib(r, on ? "pause" : "play", 12, 12, on ? "primary" : "surfaceContainerHighest", on ? "onPrimary" : "onSurface");
    H.text(r, d[0], 76, 14, w < 500 ? 14 : 16, 500, "onSurface", { lh: 24 });
    H.text(r, (d[2] ? d[2] + " · " : "") + d[1], 76, 40, 12, 400, d[2] ? "tertiary" : "onSurfaceVariant", { lh: 16 });
    if (on && w > 500) H.prog(r, w - 300, 34, 180, d[3]);
    if (w > 500) H.icon(r, "dl", w - 92, 24, 24, "onSurfaceVariant");
    H.icon(r, "more", w - 44, 24, 24, "onSurfaceVariant");
  };
  {
    const [f, m] = H.main("Podcast · expanded", 2720, 0, 1, H.pod.c[0]);
    H.tools(m, 816, 20, ["search", "sort", "more"]);
    H.text(m, "Episodes", 24, 68, 22, 600, "onSurface", { lh: 28 });
    const r = H.row(m, "episode filters", 24, 108, 776, 32);
    ["Not played", "Downloaded", "New"].forEach((c) => H.chip(r, c));
    E08.forEach((d, i) => pr(m, 24, 156 + i * 80, 776, d));
    H.side(f, H.pod);
  }
  {
    const f = H.sc("Podcast · compact", 2720, 900);
    let y = H.head(f, H.pod, "Episodes");
    const r = H.row(f, "episode filters", 16, y + 4, 300, 32, true);
    ["Not played", "Downloaded", "New"].forEach((c) => H.chip(r, c));
    H.icon(f, "sort", 350, y + 8, 24, "onSurface");
    E08.slice(0, 5).forEach((d, i) => pr(f, 16, y + 52 + i * 80, 358, d));
    H.nav(f, true, 1);
  }
}
