// AI's translation on the app's own pages: one quiet mark on a card, and the title's language chip on a page (#2081)
import { aiKit } from "./ai.mjs";

export function aiContent(H) {
  const P = H.P;
  const { flow, pair, provenance, menu, cut, lines, inline, rows, LIGHT } = aiKit(H);

  // 1. The page of a work
  const COMIC = {
    c: ["#199a78", "#2ecb84"],
    r: 0.6667,
    by: "Mara Fielding",
    meta: "Comic · 2019 · Ongoing · Harbor Comics",
    metaShort: "Comic · Ongoing",
    act: "Continue · Vol. 3, Ch. 11",
    icon: "book",
    saved: "Reading",
    prog: "10 of 40 chapters",
    v: 0.25,
    facts: [
      ["Creator", "Mara Fielding", 1],
      ["Languages", "English"],
      ["Source", "Harbor Comics"],
      ["Genres", "Mystery, Drama", 1],
    ],
  };
  const PT = {
    t: "O Farol das Marés",
    about: "Duas faroleiras e uma lâmpada, num píer que ninguém visita, e um livro que dá nome a cada navio antes de ele afundar.",
    entries: [
      "A primeira noite da faroleira",
      "Sal na escada",
      "Uma lâmpada para ninguém",
      "O que a neblina deixou",
      "O caminho longo até o píer",
      "Onze navios",
    ],
  };
  const EN = {
    t: "The Lighthouse of the Tides",
    about: "Two keepers and one lamp, on a pier that nobody visits, and a ledger that names every ship before it sinks.",
    entries: ["The keeper’s first night", "Salt on the stairs", "A lamp for nobody", "What the fog left behind", "The long way to the pier", "Eleven ships"],
  };
  const entry = (p, x, y, w, i, t) => {
    const on = i === 0,
      r = H.box(p, `entry/${t}`, x, y, w, 64, on ? "secondaryContainer" : "surfaceContainer", 12);
    H.text(r, String(11 + i), 0, 20, 16, 600, on ? "primary" : "onSurface", { w: 56, lh: 24, align: "center" });
    H.text(r, cut(t, w - 160, 14.4), 60, 12, 14, 500, "onSurface", { lh: 20 });
    H.text(r, on ? "Page 7 of 24" : `English · Oct ${4 + i}`, 60, 34, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "dl", w - 84, 20, 24, "onSurfaceVariant");
    H.icon(r, "more", w - 40, 20, 24, "onSurfaceVariant");
  };
  const work = (state, words) => ({
    ...COMIC,
    ...words,
    under: (p, x, y, w) => {
      provenance(p, x, y - (w < 330 ? 6 : 4), state, w < 330 ? w : 0);
      return 40;
    },
  });
  const comic = (name, state, light, over) => {
    const words = state === "translated" ? PT : EN;
    pair(
      name,
      light,
      (n, X, Y) => {
        const [f, m] = H.main(n, X, Y, 1, COMIC.c[0]);
        H.tools(m, 816, 20, ["search", "sort", "more"]);
        for (let i = 0; i < 8; i++) {
          const x = 24 + i * 98.5;
          const c = H.rect(m, "cover", x, 64, 86.5, 130, P[i], 10);
          if (i < 2) c.opacity = 0.5;
          if (i === 2) c.strokes = [{ strokeColor: H.hex("primary"), strokeOpacity: 1, strokeWidth: 3, strokeAlignment: "inner", strokeStyle: "solid" }];
          H.text(m, `Volume ${i + 1}`, x, 200, 13, 500, i === 2 ? "primary" : "onSurface", { lh: 18 });
        }
        H.text(m, "Volume 3", 24, 244, 22, 600, "onSurface", { lh: 28 });
        H.text(m, "Chapters 11 to 17 · 0 of 7 read", 132, 250, 14, 400, "onSurfaceVariant", { lh: 20 });
        words.entries.forEach((t, i) => entry(m, 24, 288 + i * 72, 776, i, t));
        H.side(f, work(state, words));
        over?.(f, false);
      },
      (n, X, Y) => {
        const f = H.sc(n, X, Y);
        const y = H.head(f, work(state, words), "Chapters");
        H.text(f, "Volume 3", 16, y, 20, 600, "onSurface", { lh: 28 });
        H.tools(f, 382, y + 2, ["search", "sort"]);
        words.entries.slice(0, 5).forEach((t, i) => entry(f, 16, y + 40 + i * 72, 358, i, t));
        H.nav(f, true, 1);
        over?.(f, true);
      },
    );
  };
  const VERSIONS = (sel) => [
    [
      [null, "Portuguese (Brazil)", sel ? "By AI" : "check"],
      [null, "English", sel ? "check" : "Original"],
    ],
    [
      ["info", "About this translation"],
      ["ref", "Translate again"],
    ],
    [["eye", "Never for Harbor Comics"]],
  ];
  comic("Translated metadata", "translated", true);
  comic("Translated metadata, menu", "translated", false, (f, phone) => menu(f, phone ? 16 : 960, phone ? 276 : 382, 280, VERSIONS(false)));
  comic("Translated metadata, original", "original", false);
  comic("Translated metadata, translating", "busy", false);
  comic("Translated metadata, unavailable", "failed", false, (f, phone) =>
    menu(f, phone ? 16 : 960, phone ? 276 : 382, 280, [
      [
        ["warn", "Home server does not answer", null, true],
        ["ref", "Try again"],
        ["server", "See the provider"],
      ],
      [["eye", "Never for Harbor Comics"]],
    ]),
  );
  // Where the text came from, over the page: the same facts as the history's
  comic("Translated metadata, about", "translated", false, (f, phone) => {
    H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.5 });
    const w = phone ? 390 : 480,
      h = phone ? 480 : 440,
      d = H.box(
        f,
        "sheet/About this translation",
        phone ? 0 : (1280 - w) / 2,
        phone ? 844 - h : (800 - h) / 2,
        w,
        h,
        phone ? "surfaceContainerLow" : "surfaceContainerHigh",
        phone ? [28, 28, 0, 0] : 28,
      ),
      x = phone ? 16 : 24,
      inner = w - 2 * x;
    if (phone) H.rect(d, "drag handle", 179, 12, 32, 4, "onSurfaceVariant", 2);
    let y = phone ? 32 : 24;
    H.text(d, "About this translation", x, y, 22, 600, "onSurface", { lh: 28 });
    y = rows(d, x, y + 44, inner, [
      { t: EN.t, s: "Original · English" },
      { t: PT.t, s: "AI translation · Portuguese (Brazil)", on: true },
    ]);
    H.facts(d, x, y, inner, [
      ["Made", "May 18, 2026, 14:32"],
      ["Provider", "OpenRouter"],
      ["Model", "Qwen3 8B"],
      ["Key", "Personal reading · v2"],
    ]);
    H.btn(d, "See in the history", x, h - (phone ? 72 : 64), 176, 48, "secondaryContainer", "onSecondaryContainer");
    H.btn(d, "Close", w - x - 88, h - (phone ? 72 : 64), 88, 48, null, "primary");
  });
  flow();

  // 2. Cards: the Feed, a search and the Library. The mark is an icon before the line under the title, on AI's translations alone
  const D = [
    ["Por que nossa compilação leva 40 minutos", "Linus Tech Notes · 1 h", 1.7778, "#4b2f8f", "#7a1f63", "", "1:35", 0, 1],
    ["Luzes do porto", "3 episodes", 0.6667, "#23303b", "#3f5563", "Series", ""],
    ["Porto Neon: maré lenta", "Quiet Engineering · 4 h", 1, "#12262f", "#275466", "Music", "3:34", 0, 1],
    ["Restaurando um computador de 1987", "Mountain Daily · 10 h", 1.7778, "#128f7b", "#36d27c", "", "1:02:05", 0, 1],
    ["Rua das Lanternas", "Chapter 12", 0.6667, "#5a62cf", "#8a5cb8", "Comic", "", 0, 1],
    ["O custo das abstrações", "Deep Dive Audio · 7 h", 1, "#8e4750", "#7d3659", "Podcast", "30:22", 0, 1],
    ["Programando de madrugada", "Chess After Dark", 1.7778, "#e8874a", "#f0c341", "", "LIVE"],
    ["Diário de bordo: a oficina, parte 3", "Daily Build Log", 1.7778, "#16323f", "#2f6373", "", "12:40", 1, 1],
    ["Estação Lua de Papel", "S1 E1", 0.6667, "#e2463f", "#c42760", "Series", "", 0, 1],
    ["Histórias de software lento", "2 episodes", 1, "#d98d3c", "#e6b84c", "Podcast", "41:10", 0, 1],
    ["Fixture Press, vol. 2", "Book", 0.6667, "#199a78", "#2ecb84", "Book", ""],
    ["Atalhos que uso todo dia", "Hourly Shorts", 1.7778, "#3e63d6", "#a763b0", "", "0:45", 0, 1],
  ];
  const NEW = [
    ["Rua das Lanternas", "4 new chapters", 0.6667, 2],
    ["Rádio do Cais", "2 new episodes", 1, 1],
    ["O almanaque do porto", "New volume", 0.6667, 8],
    ["O pixel quieto", "1 new album", 1, 5],
    ["Estação Lua de Papel", "1 new episode", 0.6667, 4],
  ];
  const also = (p, x, y, w, d) => {
    const c = H.box(p, `highlight/${d[0]}`, x, y, w, 96, "surfaceContainer", 16),
      cw = d[2] < 1 ? 56 : 80;
    H.rect(c, "cover", 8, 8, cw, 80, P[d[3]], 10);
    H.text(c, d[0], cw + 24, 26, 14, 600, "onSurface", { lh: 20 });
    H.text(c, d[1], cw + 24, 50, 12, 500, "primary", { lh: 16 });
    H.icon(c, "right", w - 36, 36, 24, "onSurfaceVariant");
  };
  const KINDS = ["All", "Videos", "Series", "Comics", "Music", "Podcasts"];
  const feed = (name, light, over) =>
    pair(
      name,
      light,
      (n, X, Y) => {
        const [f, m] = H.sx(n, X, Y, 0, 824);
        H.srch(m, 24, 8, 520, "Search the feed");
        H.tools(m, 808, 24, ["subs", "ref", "more"]);
        H.tabs(m, 72, 824, 0);
        H.quick(m, 24, 124, 776, KINDS, 0, 0);
        H.flow(m, 24, 184, 776, 16, 200, 784, D);
        const s = H.pane(f, "highlights pane");
        H.text(s, "Also new", 16, 20, 22, 600, "onSurface", { lh: 28 });
        H.text(s, "New from what you follow", 16, 50, 12, 400, "onSurfaceVariant", { lh: 16 });
        H.icon(s, "x", 300, 22, 24, "onSurfaceVariant");
        NEW.forEach((d, i) => also(s, 16, 84 + i * 104, 312, d));
        H.btn(s, "Open the Inbox", 16, 612, 312, 48, "secondaryContainer", "onSecondaryContainer");
        over?.(f, false);
      },
      (n, X, Y) => {
        const f = H.sc(n, X, Y);
        H.srch(f, 16, 8, 262, "Search the feed");
        H.icon(f, "subs", 302, 24, 24, "onSurface");
        H.icon(f, "more", 350, 24, 24, "onSurface");
        H.tabs(f, 64, 390, 0);
        H.quick(f, 16, 116, 358, KINDS.slice(0, 4), 0, 0, true);
        H.flow(f, 16, 172, 358, 12, 190, 764, D, 2);
        H.nav(f, true);
        over?.(f, true);
      },
    );
  feed("Translated feed", true);
  const ITEM = [
    [
      ["queue", "Add to queue"],
      ["clock", "Watch later"],
    ],
    [
      ["dl", "Download"],
      ["check", "Mark as watched"],
      ["save", "Save to playlist"],
    ],
    [
      ["translate", "Show original"],
      ["info", "About this translation"],
      ["open", "Open in browser"],
    ],
  ];
  const ART = [D[0][0], "Linus Tech Notes · 1:35", ["#4b2f8f", "#7a1f63"]];
  feed("Translated feed, item menu", false, (f, phone) => {
    if (phone) {
      H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
      const s = H.box(f, "sheet/item", 0, 336, 390, 508, "surfaceContainerLow", [28, 28, 0, 0]);
      H.rect(s, "drag handle", 179, 12, 32, 4, "onSurfaceVariant", 2);
      menu(s, 16, 32, 358, ITEM, ART);
    } else menu(f, 372, 316, 280, ITEM, ART);
  });
  const COVERS = [
    ["O Farol das Marés", "Harbor Comics", 8, 1],
    ["Turno da noite", "Harbor Comics", 1, 1],
    ["O faroleiro", "Paper Press", 9, 0],
    ["Onze navios", "Harbor Comics", 3, 1],
    ["Vigia da maré", "Harbor Comics", 6, 1],
    ["Fogo de sinal", "Harbor Comics", 0, 1],
    ["Almanaque", "Paper Press", 4, 0],
    ["A padaria", "Harbor Comics", 7, 1],
    ["Luz de proa", "Harbor Comics", 5, 1],
    ["Mapa de sal", "Harbor Comics", 2, 1],
    ["Cais nove", "Paper Press", 6, 0],
    ["Água funda", "Paper Press", 0, 1],
    ["Porto lento", "Paper Press", 5, 1],
    ["Nove estáticas", "Paper Press", 3, 1],
  ];
  const SEEN = ["10 of 40", "4 of 40", "2 of 9", "Finished", "5 of 13", "1 of 10", "Planned", "On hold"];
  const covers = (p, x, y, cols, w, gap, list) =>
    list.forEach((d, i) =>
      H.card(p, x + (i % cols) * (w + gap), y + Math.floor(i / cols) * (w * 1.5 + 64), w, 0.6667, P[d[2]], cut(d[0], w - 4, 14.4), d[1], {
        ai: d[3],
        more: false,
      }),
    );
  const results = (p, x, y, w, t, n) => {
    H.text(p, t, x, y, 18, 600, "onSurface", { lh: 24 });
    H.text(p, `See all ${n}`, x + w - 100, y + 2, 14, 600, "primary", { w: 100, lh: 20, align: "right" });
  };
  pair(
    "Translated search",
    false,
    (n, X, Y) => {
      const [, m] = H.sx(n, X, Y, 2);
      H.srch(m, 24, 8, 720, "mistério");
      H.tools(m, 1168, 24, ["tune", "more"]);
      const r = H.row(m, "types", 24, 80, 1128, 32, true);
      ["Comics", "Books", "Videos", "Music"].forEach((t, i) => H.chip(r, t, i ? undefined : "in"));
      results(m, 24, 128, 1128, "Harbor Comics", 12);
      covers(
        m,
        24,
        164,
        8,
        127,
        16,
        COVERS.filter((d) => d[1] === "Harbor Comics"),
      );
      results(m, 24, 448, 1128, "Paper Press", 9);
      covers(
        m,
        24,
        484,
        8,
        127,
        16,
        COVERS.filter((d) => d[1] === "Paper Press"),
      );
    },
    (n, X, Y) => {
      const f = H.sc(n, X, Y);
      H.srch(f, 16, 8, 318, "mistério");
      H.icon(f, "more", 350, 24, 24, "onSurface");
      const r = H.row(f, "types", 16, 76, 500, 32, true);
      ["Comics", "Books", "Videos", "Music"].forEach((t, i) => H.chip(r, t, i ? undefined : "in"));
      results(f, 16, 124, 358, "Harbor Comics", 12);
      covers(f, 16, 160, 3, 111, 12, COVERS.filter((d) => d[1] === "Harbor Comics").slice(0, 3));
      results(f, 16, 400, 358, "Paper Press", 9);
      covers(
        f,
        16,
        436,
        3,
        111,
        12,
        COVERS.filter((d) => d[1] === "Paper Press"),
      );
      H.nav(f, true, 2);
    },
  );
  pair(
    "Translated library",
    false,
    (n, X, Y) => {
      const [, m] = H.sx(n, X, Y, 1);
      H.text(m, "Comics", 24, 16, 22, 600, "onSurface", { lh: 32 });
      H.tools(m, 1164, 20, ["search", "sort", "tune", "more"]);
      const r = H.row(m, "statuses", 24, 68, 800, 32, true);
      ["All", "Reading", "Plan to read", "Read", "On hold", "Dropped"].forEach((s, i) => H.chip(r, s, i ? undefined : "in"));
      H.text(m, "14 comics", 24, 120, 14, 600, "primary", { lh: 20 });
      covers(
        m,
        24,
        148,
        8,
        127,
        16,
        COVERS.map((d, i) => [d[0], SEEN[i % 8], d[2], d[3]]),
      );
    },
    (n, X, Y) => {
      const f = H.sc(n, X, Y);
      H.icon(f, "back", 16, 20, 24, "onSurface");
      H.text(f, "Comics", 56, 18, 22, 600, "onSurface", { lh: 28 });
      H.tools(f, 374, 20, ["search", "sort", "more"]);
      const r = H.row(f, "statuses", 16, 64, 700, 32, true);
      ["All", "Reading", "Plan to read", "Read"].forEach((s, i) => H.chip(r, s, i ? undefined : "in"));
      covers(
        f,
        16,
        112,
        3,
        111,
        12,
        COVERS.slice(0, 9).map((d, i) => [d[0], SEEN[i % 8], d[2], d[3]]),
      );
      H.nav(f, true, 1);
    },
  );
  flow();

  // 3. A video: the title came translated, the description waits to be asked for
  const DESC = {
    en: "The tide goes out further than it should, and the second tape turns up in the mud. Recorded over three nights on the old pier.",
    pt: "A maré recua mais do que deveria, e a segunda fita aparece na lama. Gravado em três noites no píer antigo.",
  };
  const picture = (p, x, y, w, h, r) => {
    const v = H.box(p, "video", x, y, w, h, null, r);
    v.clipContent = true;
    H.rect(v, "picture", 0, 0, w, h, P[6]);
    H.rect(v, "play", w / 2 - 36, h / 2 - 36, 72, 72, "primary", 24);
    H.icon(v, "pause", w / 2 - 14, h / 2 - 14, 28, "onPrimary");
    H.rect(v, "track", 24, h - 24, w - 48, 6, { c: "#FFFFFF", o: 0.3 }, 3);
    H.rect(v, "progress", 24, h - 24, (w - 48) * 0.52, 6, LIGHT ? "#B9ADFF" : "primary", 3);
    return v;
  };
  // The description's own line: ask for it, wait for it, or say whose it is
  const about = (p, x, y, w, state) => {
    const t = state === "done" ? DESC.pt : DESC.en,
      n = lines(t, w - 32, 14),
      h = 16 + n * 20 + 48,
      c = H.box(p, "description", x, y, w, h, "surfaceContainer", 12);
    H.text(c, t, 16, 14, 14, 400, "onSurface", { w: w - 32, lh: 20 });
    const PARTS = {
      offer: [
        ["translate", 18, "primary"],
        ["Translate description", 14, 600, "primary"],
      ],
      busy: [
        ["busy", 18, "primary"],
        ["Translating the description", 14, 500, "onSurfaceVariant"],
      ],
      done: [
        ["translate", 16, "onSurfaceVariant"],
        ["Translated by AI", 12, 500, "onSurfaceVariant"],
        ["Show original", 14, 600, "primary"],
      ],
      failed: [
        ["warn", 18, "error"],
        ["Could not translate", 14, 500, "error"],
        ["Try again", 14, 600, "primary"],
      ],
    };
    inline(c, `description/${state}`, 16, h - 42, 32, 8, PARTS[state]);
    return y + h;
  };
  const NEXT = ["3. A voz de outra pessoa", "4. O mestre do porto", "5. Debaixo do píer", "6. A última fita", "7. Estática", "8. Vigia da maré"];
  const next = (p, x, y, t, i, w) => {
    const r = H.box(p, `episode/${t}`, x, y, w, 72, null);
    H.rect(r, "thumbnail", 0, 0, 128, 72, P[(i * 3 + 5) % 10], 12);
    H.badge(r, "24:00", 122, 6, true);
    H.text(r, cut(t, w - 176, 14.4), 140, 8, 14, 500, "onSurface", { lh: 20 });
    H.icon(r, "translate", 140, 41, 14, "onSurfaceVariant");
    H.text(r, "Season 2", 158, 40, 12, 400, "onSurfaceVariant", { lh: 16 });
    H.icon(r, "more", w - 24, 24, 24, "onSurfaceVariant");
  };
  const actions = (p, x, y) => {
    H.btn(p, "340", x, y, 104, 48, "surfaceContainerHigh", "onSurface", "like");
    ["save", "dl", "more"].forEach((i, k) => H.ib(p, i, x + 112 + k * 56, y, "surfaceContainerHigh"));
  };
  const video = (name, state, light) =>
    pair(
      name,
      light,
      (n, X, Y) => {
        const f = H.box(null, n, X, Y, 1280, 800, "surfaceContainerLow");
        f.clipContent = true;
        const v = picture(f, 8, 8, 896, 480, 16);
        H.ib(v, "back", 12, 12, { c: "#1B1A22", o: 0.92 }, LIGHT ? "surface" : "onSurface");
        const d = H.box(f, "details", 8, 496, 896, 296, "surface", 16);
        d.clipContent = true;
        H.text(d, "2. Maré baixa", 24, 18, 24, 600, "onSurface", { lh: 32 });
        H.text(d, "As fitas de Tidewatch · Season 2 · Aug 28", 24, 52, 14, 500, "primary", { lh: 20 });
        actions(d, 608, 20);
        provenance(d, 24, 82, "translated");
        const y = about(d, 24, 126, 848, state);
        H.text(d, "Comments", 24, y + 16, 18, 600, "onSurface", { lh: 24 });
        H.rect(d, "avatar", 24, y + 48, 36, 36, P[4], 18);
        H.text(d, "Bo Reader", 72, y + 46, 12, 500, "onSurfaceVariant", { lh: 16 });
        H.text(d, "That cut to black at 09:12 is still the best thing they have done.", 72, y + 64, 14, 400, "onSurface", { lh: 20 });
        const s = H.box(f, "side panel", 912, 8, 360, 784, "surface", 16);
        const r = H.row(s, "panel", 16, 16, 328, 32, true);
        ["Up next", "Chapters", "Transcript"].forEach((t, i) => H.chip(r, t, i ? undefined : "in"));
        NEXT.forEach((t, i) => next(s, 16, 68 + i * 84, t, i, 328));
      },
      (n, X, Y) => {
        const f = H.sc(n, X, Y);
        const v = picture(f, 0, 0, 390, 220);
        H.ib(v, "back", 8, 8, { c: "#1B1A22", o: 0.92 }, LIGHT ? "surface" : "onSurface");
        H.text(f, "2. Maré baixa", 16, 234, 22, 600, "onSurface", { lh: 28 });
        H.text(f, "As fitas de Tidewatch · Season 2", 16, 264, 14, 500, "primary", { lh: 20 });
        provenance(f, 16, 294, "translated");
        actions(f, 16, 340);
        const y = about(f, 16, 402, 358, state);
        H.text(f, "Up next", 16, y + 16, 18, 600, "onSurface", { lh: 24 });
        NEXT.slice(0, 4).forEach((t, i) => next(f, 16, y + 52 + i * 84, t, i, 358));
      },
    );
  video("Translated video", "offer", true);
  video("Translated video, description on its way", "busy", false);
  video("Translated video, description", "done", false);
  video("Translated video, description failed", "failed", false);
  flow();

  // 4. A series, and a source that AI never translates
  const SERIES = {
    c: ["#5a62cf", "#8a5cb8"],
    r: 0.6667,
    t: "As fitas de Tidewatch",
    by: "Pier Nine Pictures",
    meta: "Series · 2021 · Ongoing · Harbor Shows",
    metaShort: "Series · Ongoing",
    about: "Uma caixa de fitas chega à praia, e todas elas foram gravadas no ano que vem.",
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
    under: work("translated", {}).under,
  };
  const EPISODES = ["1. O primeiro rolo está em branco", "2. Maré baixa", ...NEXT, "9. A volta"];
  const seasons = (p, x, y) => {
    const r = H.row(p, "seasons", x, y, 420, 32, true);
    ["Season 1", "Season 2", "Season 3", "Specials"].forEach((s, i) => H.chip(r, s, i === 1 ? "in" : undefined));
  };
  pair(
    "Translated series",
    false,
    (n, X, Y) => {
      const [f, m] = H.main(n, X, Y, 1, SERIES.c[0]);
      H.tools(m, 816, 20, ["search", "sort", "more"]);
      seasons(m, 24, 72);
      EPISODES.forEach((t, i) =>
        H.card(m, 24 + (i % 3) * 264, 124 + Math.floor(i / 3) * 212, 248, 1.7778, P[(i * 3 + 2) % 10], t, i === 1 ? "Resumes at 12:30" : `Aug ${20 + i}`, {
          dur: "24:00",
          on: i === 1,
          p: i === 1 ? 0.52 : undefined,
          done: i === 0,
        }),
      );
      H.side(f, SERIES);
    },
    (n, X, Y) => {
      const f = H.sc(n, X, Y);
      const y = H.head(f, SERIES, "Episodes");
      seasons(f, 16, y);
      EPISODES.slice(0, 4).forEach((t, i) => {
        const r = H.box(f, `episode/${t}`, 16, y + 48 + i * 92, 358, 80, null);
        H.rect(r, "thumbnail", 0, 0, 142, 80, P[(i * 3 + 2) % 10], 12);
        H.badge(r, "24:00", 136, 6, true);
        H.text(r, t, 154, 10, 14, 500, i === 1 ? "primary" : "onSurface", { w: 172, lh: 20 });
        H.text(r, i === 1 ? "Resumes at 12:30" : `Aug ${20 + i}`, 154, 54, 12, 400, "onSurfaceVariant", { lh: 16 });
        H.icon(r, "more", 334, 28, 24, "onSurfaceVariant");
      });
      H.nav(f, true, 1);
    },
  );
  // Undo for the choice made in the chip's menu
  comic("Translated metadata, off for the source", "original", false, (f, phone) => {
    const w = phone ? 358 : 480,
      s = H.box(f, "snackbar", phone ? 16 : 400, phone ? 700 : 728, w, 48, LIGHT ? "surfaceContainerHighest" : "onSurface", 8);
    H.text(s, "No more AI for Harbor Comics", 16, 14, 14, 400, "surface", { lh: 20 });
    H.text(s, "Undo", w - 56, 14, 14, 600, "primaryContainer", { lh: 20 });
  });
}
