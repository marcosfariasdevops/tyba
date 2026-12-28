// Settings > Artificial intelligence > Translation history: finding a translation and all that is known of it (#2079, #2080)
import { aiKit } from "./ai.mjs";

export function aiHistory(H) {
  const P = H.P;
  const { notice, choice, flow, pair, ask, inline, menu, empty, lines, cut } = aiKit(H);
  const TO = "Portuguese (Brazil)";

  // The first one is the example of the brief
  const WORK = {
    title: "O Farol das Marés",
    from: "The Lighthouse of the Tides",
    art: 6,
    field: "Title",
    source: "Example library",
    date: "May 18, 2026, 14:32",
    provider: "OpenRouter",
    model: "Qwen3 8B",
    key: "Personal reading",
    version: "v2",
  };
  const ABOUT = {
    ...WORK,
    field: "Description",
    date: "May 18, 2026, 14:31",
    fromText:
      "Every evening the keeper lights a lamp that no ship has asked for. When the tide starts to leave letters on the steps, she learns who has been answering it.",
    text: "Toda noite a faroleira acende uma lâmpada que nenhum navio pediu. Quando a maré começa a deixar cartas nos degraus, ela descobre quem vinha respondendo.",
  };
  // Title, art, wide art, field, from, model, time
  const LIST = [
    [
      "Today",
      [
        ["O Farol das Marés", 6, 0, "Title", "English", "Qwen3 8B", "14:32"],
        ["O Farol das Marés", 6, 0, "Description", "English", "Qwen3 8B", "14:31"],
        ["Por que nossa compilação leva 40 minutos", 5, 1, "Title", "English", "Qwen3 8B", "11:05"],
        ["A história incrivelmente longa do faroleiro que contava as ondas", 0, 0, "Title", "German", "Qwen3 8B", "11:05"],
      ],
    ],
    [
      "Yesterday",
      [
        ["Sinais do píer", 9, 2, "Title", "English", "Gemma 3 4B", "22:18"],
        ["O livro-caixa do farol", 8, 0, "Title", "English", "Gemma 3 4B", "22:17"],
        ["Rua das Lanternas", 2, 0, "Title", "Spanish", "Gemma 3 4B", "19:40"],
        ["Restaurando um computador de 1987", 1, 1, "Title", "English", "Gemma 3 4B", "08:12"],
      ],
    ],
  ];
  const record = (p, x, y, w, d, i, n, on, phone) => {
    const [title, art, shape, fieldName, from, model, time] = d,
      a = i === 0 || on ? 16 : 4,
      b = i === n - 1 || on ? 16 : 4,
      h = phone ? 88 : 72,
      c = H.box(p, `translation/${title}`, x, y, w, h, on ? "secondaryContainer" : "surfaceContainer", [a, a, b, b]),
      fg = on ? "onSecondaryContainer" : "onSurface",
      dim = on ? "onSecondaryContainer" : "onSurfaceVariant",
      [aw, ah] = [
        [40, 56],
        [56, 32],
        [48, 48],
      ][shape];
    H.rect(c, "art", 12 + (56 - aw) / 2, (h - ah) / 2, aw, ah, P[art], 8);
    const room = w - 84 - (phone ? 20 : 160);
    H.text(c, cut(title, room, 14.4), 84, phone ? 14 : 16, 14, 600, fg, { lh: 20 });
    H.text(c, cut(phone ? `${fieldName} · ${from} to Portuguese` : `${fieldName} · ${from} to ${TO}`, room, 12.4), 84, phone ? 36 : 38, 12, 400, dim, {
      lh: 16,
    });
    if (phone) H.text(c, `${model} · ${time}`, 84, 54, 12, 400, dim, { lh: 16 });
    else {
      H.text(c, model, w - 160, 16, 12, 500, fg, { w: 140, lh: 20, align: "right" });
      H.text(c, time, w - 160, 38, 12, 400, dim, { w: 140, lh: 16, align: "right" });
    }
    return y + h + 2;
  };
  const bar = (p, W, phone, tools) => {
    H.icon(p, "back", phone ? 16 : 24, 20, 24, "onSurface");
    H.text(p, "Translation history", phone ? 56 : 64, phone ? 18 : 16, 22, 600, "onSurface", { lh: phone ? 28 : 32 });
    H.tools(p, W - (phone ? 16 : 12), 20, tools || ["more"]);
  };
  const FILTERS = ["Any date", "Provider", "Model", "Key", "Type"];
  // The search and the filters stay in view; what they hold is "in" with its value
  const find = (p, x, y, w, phone, o = {}) => {
    const s = H.box(p, "search bar", x, y, w, 48, "surfaceContainerHigh", 24);
    H.icon(s, "search", 16, 12, 24, "onSurface");
    H.text(s, o.query || "Search by title", 52, 12, 16, 400, o.query ? "onSurface" : "onSurfaceVariant", { lh: 24 });
    if (o.query) H.icon(s, "x", w - 40, 12, 24, "onSurfaceVariant");
    const r = H.row(p, "filters", x, y + 60, phone ? 600 : w, 32, true);
    if (o.on) o.on.forEach((t) => H.chip(r, t, "in", "x"));
    if (phone) H.chip(r, "Filters", undefined, "tune");
    (o.on ? ["Model", "Type"] : FILTERS).forEach((t) => H.chip(r, t, undefined, "down"));
    return y + 108;
  };
  const count = (p, x, y, w, t) => {
    H.text(p, t, x, y + 4, 14, 500, "onSurfaceVariant", { lh: 20 });
    inline(p, "order", x + w - 112, y, 28, 6, [
      ["sort", 20, "onSurface"],
      ["Newest first", 14, 500, "onSurface"],
    ]);
    return y + 36;
  };
  const list = (p, x, y, w, phone, sel, data = LIST) => {
    data.forEach(([day, items]) => {
      H.text(p, day, x, y, 14, 600, "primary", { lh: 20 });
      y += 28;
      items.forEach((d, i) => (y = record(p, x, y, w, d, i, items.length, sel === d, phone)));
      y += 14;
    });
    return y;
  };

  // All that is known of one translation
  const text = (p, x, y, w, name, t, on, first) => {
    const size = t.length < 60 ? 18 : 14,
      lh = size === 18 ? 24 : 20,
      n = lines(t, w - 32, size * 1.02),
      h = 44 + n * lh + 14,
      c = H.box(p, `text/${name}`, x, y, w, h, on ? "secondaryContainer" : "surfaceContainer", first ? [16, 16, 4, 4] : [4, 4, 16, 16]);
    H.text(c, name, 16, 14, 12, 500, on ? "onSecondaryContainer" : "onSurfaceVariant", { lh: 16 });
    H.text(c, t, 16, 36, size, size === 18 ? 500 : 400, on ? "onSecondaryContainer" : "onSurface", { w: w - 32, lh });
    return y + h + 2;
  };
  const details = (p, x, y, w, d, o = {}) => {
    H.rect(p, "cover", x, y, 56, 84, P[d.art], 10);
    H.text(p, d.title, x + 72, y + 8, 18, 600, "onSurface", { w: w - 72, lh: 24 });
    H.text(p, `${d.field} translation`, x + 72, y + 36, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.text(p, d.date, x + 72, y + 58, 12, 400, "onSurfaceVariant", { lh: 16 });
    y += 100;
    if (o.compare !== undefined) {
      choice(p, x, y, w, ["Both", "Original", "Translation"], o.compare);
      y += 52;
    }
    y = text(p, x, y, w, "Original · English", d.fromText || d.from, false, true);
    y = text(p, x, y, w, `AI translation · ${TO}`, d.text || d.title, true, false) + 14;
    if (o.busy) y = notice(p, x, y, w, { icon: "busy", t: "Translating again", s: "This text stays until the new one is ready.", acts: ["Stop"] });
    const facts = [
      ["Source", d.source],
      ["Provider", d.provider],
      ["Model", d.model],
      ["Key", o.gone ? `${d.key} (removed)` : d.key],
      ["Key version", d.version],
    ];
    H.facts(p, x, y + 2, w, facts);
    y += facts.length * 28 + 8;
    if (o.reused) {
      const n = lines(o.reused, w - 28, 12);
      H.icon(p, "saved", x, y - 1, 18, "onSurfaceVariant");
      H.text(p, o.reused, x + 28, y, 12, 400, "onSurfaceVariant", { w: w - 28, lh: 16 });
      y += n * 16 + 12;
    }
    const half = (w - 8) / 2;
    H.btn(p, "Open work", x, y + 4, half, 48, "secondaryContainer", "onSecondaryContainer", "open");
    H.btn(p, "Translate again", x + half + 8, y + 4, half, 48, "secondaryContainer", "onSecondaryContainer");
    return y + 60;
  };
  const REUSED = "Shown from the saved text since then, with no new request.";
  const pane = (f, d, o) => {
    const s = H.pane(f, "details pane");
    H.text(s, "Details", 16, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(s, 336, 20, ["trash", "x"]);
    details(s, 16, 68, 312, d, o);
    return s;
  };
  const wide = (name, X, Y, tools) => {
    const [f, m] = H.sx(name, X, Y, 3, 824);
    bar(m, 824, false, tools);
    return [f, m];
  };
  const phonePage = (name, X, Y, title, tools) => {
    const f = H.sc(name, X, Y);
    if (title) {
      H.icon(f, "back", 16, 20, 24, "onSurface");
      H.text(f, title, 56, 18, 22, 600, "onSurface", { lh: 28 });
      H.tools(f, 374, 20, tools);
    } else bar(f, 390, true, tools);
    return f;
  };
  const full = (p, x, y, w, phone, sel) => list(p, x, count(p, x, find(p, x, y, w, phone), w, "128 translations"), w, phone, sel);

  // 1. The list, with the details beside it on a wide window
  pair(
    "Translation history",
    true,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][0]);
      pane(f, WORK, { reused: REUSED });
    },
    (n, X, Y) => full(phonePage(n, X, Y), 16, 64, 358, true),
  );
  // 2. The details as a page of its own on a phone
  pair(
    "Translation details",
    true,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][1]);
      pane(f, ABOUT, { compare: 0 });
    },
    (n, X, Y) => details(phonePage(n, X, Y, "Details", ["trash"]), 16, 72, 358, WORK, { reused: REUSED }),
  );
  pair(
    "Translation details, description",
    false,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][1]);
      pane(f, ABOUT, { gone: true });
    },
    (n, X, Y) => details(phonePage(n, X, Y, "Details", ["trash"]), 16, 72, 358, ABOUT, { compare: 0, gone: true }),
  );
  pair(
    "Translation details, translating again",
    false,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][0]);
      pane(f, WORK, { busy: true });
    },
    (n, X, Y) => details(phonePage(n, X, Y, "Details", ["trash"]), 16, 72, 358, WORK, { busy: true }),
  );
  flow();

  // 3. The filters: a pane in the place of the details, a sheet on a phone
  const GROUPS = [
    ["Date", ["Any", "Today", "7 days", "30 days", "Pick dates"], 2],
    ["Provider", ["Home server", "OpenRouter", "Work laptop"], 1],
    ["Model", ["Qwen3 8B", "Gemma 3 4B"]],
    ["Key", ["Personal reading", "Home server key", "No key"], 0],
    ["Text", ["Titles", "Descriptions"]],
    ["Type of work", ["Videos", "Series", "Comics", "Books", "Podcasts", "Music"]],
  ];
  const panel = (p, w, h, phone) => {
    let y = phone ? 28 : 16;
    if (phone) H.rect(p, "drag handle", w / 2 - 16, 12, 32, 4, "onSurfaceVariant", 2);
    H.text(p, "Filters", 16, y, 22, 600, "onSurface", { lh: 32 });
    H.icon(p, "x", w - 40, y + 4, 24, "onSurface");
    y += 44;
    GROUPS.forEach(([t, all, on]) => {
      H.text(p, t, 16, y, 14, 600, "primary", { lh: 20 });
      const two = all.join("").length * 7.4 + all.length * 32 > w - 24,
        r = H.row(p, `filter/${t}`, 16, y + 26, w - 32, two ? 72 : 32);
      all.forEach((l, i) => H.chip(r, l, i === on ? "in" : undefined));
      y += two ? 112 : 70;
    });
    H.btn(p, "Reset", 16, h - 64, 88, 48, null, "primary");
    H.btn(p, "Show 14", w - 156, h - 64, 140, 48, "primary", "onPrimary");
  };
  const NARROW = [
    ["Today", LIST[0][1].slice(0, 2)],
    [
      "May 15",
      [
        ["A lâmpada do fundo do mar", 7, 1, "Title", "English", "Qwen3 8B", "20:41"],
        ["Onze navios", 4, 0, "Title", "English", "Qwen3 8B", "20:40"],
        ["O que a neblina deixou", 8, 0, "Title", "English", "Qwen3 8B", "20:40"],
      ],
    ],
  ];
  const ON = ["7 days", "OpenRouter", "Personal reading"];
  pair(
    "Translation history, filters",
    false,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      const y = count(m, 24, find(m, 24, 68, 776, false, { on: ON }), 776, "14 of 128 translations");
      list(m, 24, y, 776, false, null, NARROW);
      panel(H.pane(f, "filters pane", "surfaceContainerHigh"), 344, 784, false);
    },
    (n, X, Y) => {
      const f = phonePage(n, X, Y);
      full(f, 16, 64, 358, true);
      H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
      panel(H.box(f, "filters sheet", 0, 156, 390, 688, "surfaceContainerLow", [28, 28, 0, 0]), 390, 688, true);
    },
  );
  // 4. Nothing yet, nothing found, still loading and a list that could not be read
  const state = (name, draw, light) =>
    pair(
      name,
      light,
      (n, X, Y) => {
        const [f, m] = wide(n, X, Y);
        draw(m, 24, 68, 776, false);
        const s = H.pane(f, "details pane");
        H.text(s, "Pick a translation to see its text and how it was made.", 32, 372, 14, 400, "onSurfaceVariant", { w: 280, lh: 20, align: "center" });
      },
      (n, X, Y) => draw(phonePage(n, X, Y), 16, 64, 358, true),
    );
  state("Translation history, empty", (p, x, y, w, phone) =>
    empty(
      p,
      x,
      phone ? 260 : 220,
      w,
      "translate",
      "No translations yet",
      "When AI translates a title or a description, it shows here with the model and the key it used.",
      "What to translate",
    ),
  );
  state("Translation history, no results", (p, x, y, w, phone) => {
    find(p, x, y, w, phone, { query: "farol verde" });
    empty(
      p,
      x,
      phone ? 280 : 260,
      w,
      "search",
      "Nothing with “farol verde”",
      "Titles are searched in the original language and in the translation.",
      "Clear search",
    );
  });
  state("Translation history, loading", (p, x, y, w, phone) => {
    y = find(p, x, y, w, phone) + 8;
    for (let i = 0; i < 6; i++) {
      const c = H.box(p, "placeholder", x, y, w, phone ? 88 : 72, "surfaceContainer", [i ? 4 : 16, i ? 4 : 16, i === 5 ? 16 : 4, i === 5 ? 16 : 4]);
      H.rect(c, "art", 20, phone ? 16 : 8, 40, 56, "surfaceContainerHighest", 8);
      H.rect(c, "title", 84, phone ? 20 : 20, w * (i % 2 ? 0.34 : 0.46), 12, "surfaceContainerHighest", 6);
      H.rect(c, "line", 84, phone ? 42 : 42, w * 0.28, 10, "surfaceContainerHighest", 5);
      y += phone ? 90 : 74;
    }
  });
  state("Translation history, error", (p, x, y, w, phone) =>
    empty(
      p,
      x,
      phone ? 260 : 220,
      w,
      "warn",
      "The history could not be read",
      "Your translations are still on this device. Try again, or see what went wrong in Diagnostics.",
      "Try again",
      "ref",
    ),
  );
  flow();

  // 5. Deleting one, or all
  pair(
    "Translation history, delete one",
    false,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][0]);
      pane(f, WORK, { reused: REUSED });
      ask(f, false, ONE);
    },
    (n, X, Y) => {
      const f = phonePage(n, X, Y, "Details", ["trash"]);
      details(f, 16, 72, 358, WORK, { reused: REUSED });
      ask(f, true, ONE);
    },
  );
  pair(
    "Translation history, menu",
    false,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][0]);
      pane(f, WORK, { reused: REUSED });
      menu(f, 640, 56, 264, MENU);
    },
    (n, X, Y) => {
      const f = phonePage(n, X, Y);
      full(f, 16, 64, 358, true);
      menu(f, 110, 52, 264, MENU);
    },
  );
  pair(
    "Translation history, clear",
    false,
    (n, X, Y) => {
      const [f, m] = wide(n, X, Y);
      full(m, 24, 68, 776, false, LIST[0][1][0]);
      pane(f, WORK, { reused: REUSED });
      ask(f, false, ALL);
    },
    (n, X, Y) => {
      const f = phonePage(n, X, Y);
      full(f, 16, 64, 358, true);
      ask(f, true, ALL);
    },
  );
}
const ONE = {
  icon: "trash",
  danger: true,
  t: "Delete this translation?",
  s: "Its saved text goes too. The title shows in English until it is translated again.",
  no: "Cancel",
  yes: "Delete",
};
const ALL = {
  icon: "trash",
  danger: true,
  t: "Clear the history?",
  s: "This deletes the 128 translations and their saved text on this device. It can't be undone. New ones are made as titles show, and count toward your limit.",
  no: "Cancel",
  yes: "Clear all",
};
const MENU = [
  [
    ["tune", "What to translate"],
    ["gauge", "Usage and limits"],
  ],
  [["trash", "Clear the history", null, true]],
];
