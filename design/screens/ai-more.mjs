// The AI pieces in all their states, and what may come later: concepts, not for this milestone
import { aiKit } from "./ai.mjs";

export function aiComponents(H) {
  const P = H.P;
  const { rows, hero, notice, field, choice, provenance, menu, inline, line, label } = aiKit(H);
  const f = H.box(null, "AI components and states", 0, 0, 1840, 1104, "surface");
  const title = (t, x, y) => {
    H.text(f, t, x, y, 18, 600, "onSurface", { lh: 24 });
    return y + 36;
  };
  const W = 420,
    C = [40, 500, 960, 1420];
  // What a pointer, a key or a finger lays over a piece: 8%, 10% and 10% of its content's colour, and the ring of focus
  const over = (p, w, h, o, r) => H.rect(p, "state layer", 0, 0, w, h, { c: H.hex("onSurface"), o }, r);

  let y = title("New: the title chip, by state", C[0], 32);
  ["translated", "original", "offer", "busy", "failed"].forEach((s, i) => provenance(f, C[0] + (i % 2) * 200, y + Math.floor(i / 2) * 44, s));
  y = title("New: the chip under a pointer", C[0], y + 156);
  [
    ["Hovered", 0.08],
    ["Focused", 0.1],
    ["Pressed", 0.1],
    ["Disabled", 0],
  ].forEach(([t, o], i) => {
    const x = C[0] + (i % 2) * 200,
      at = y + Math.floor(i / 2) * 68,
      c = provenance(f, x, at, "translated");
    if (o) H.rect(f, "state layer", x, at, c.width, 32, { c: H.hex("onSurface"), o }, 8);
    else c.opacity = 0.38;
    if (t === "Focused") {
      const ring = H.box(f, "focus ring", x - 4, at - 4, c.width + 8, 40, null, 12);
      line(ring, "secondary", 3);
    }
    H.text(f, t, x, at + 40, 12, 400, "onSurfaceVariant", { lh: 16 });
  });
  y = title("New: the mark on a card", C[0], y + 152);
  H.card(f, C[0], y, 200, 1.7778, P[5], "Por que nossa compilação", "Linus Tech Notes", { ai: true, dur: "1:35" });
  H.card(f, C[0] + 220, y, 200, 1.7778, P[1], "Luzes do porto", "Translated by its source", { dur: "24:00" });
  y = title("New: a description's line", C[0], y + 188);
  [
    [
      ["translate", 18, "primary"],
      ["Translate description", 14, 600, "primary"],
    ],
    [
      ["busy", 18, "primary"],
      ["Translating the description", 14, 500, "onSurfaceVariant"],
    ],
    [
      ["translate", 16, "onSurfaceVariant"],
      ["Translated by AI", 12, 500, "onSurfaceVariant"],
      ["Show original", 14, 600, "primary"],
    ],
    [
      ["warn", 18, "error"],
      ["Could not translate", 14, 500, "error"],
      ["Try again", 14, 600, "primary"],
    ],
  ].forEach((d, i) => inline(f, "description line", C[0], y + i * 36, 32, 8, d));
  y = title("Reused: menu in segments", C[0], y + 164);
  menu(f, C[0], y, 280, [
    [
      [null, "Portuguese (Brazil)", "check"],
      [null, "English", "Original"],
    ],
    [
      ["info", "About this translation"],
      ["ref", "Translate again"],
    ],
  ]);

  y = title("New: a provider's row, by state", C[1], 32);
  y = rows(f, C[1], y, W, [
    {
      lead: "on",
      on: true,
      t: "In use and connected",
      s: "Ollama · Qwen3 8B",
      state: ["check", "Connected, on your network", "onSecondaryContainer"],
      end: "go",
    },
    { lead: "off", t: "Saved", s: "Qwen3 8B · Personal reading", state: ["cloud", "Sends text to an outside service", "onSurfaceVariant"], end: "go" },
    { lead: "off", t: "Waiting for permission", s: "Qwen3 8B · Personal reading", state: ["lock", "Not allowed to send text yet", "tertiary"], end: "go" },
    { lead: "off", t: "Not answering", s: "LM Studio · Gemma 3 4B", state: ["warn", "No answer since yesterday", "error"], end: "go" },
  ]);
  y = title("New: what a test says", C[1], y + 8);
  y = notice(f, C[1], y, W, { icon: "busy", t: "Testing the connection", s: "No text of yours is sent.", acts: ["Stop"] }) - 8;
  y = notice(f, C[1], y, W, { icon: "check", tone: "good", t: "Connected", s: "The key works and Qwen3 8B answered in 0.8 s." }) - 8;
  y = notice(f, C[1], y, W, { icon: "key", tone: "error", t: "Key not accepted", s: "The address answers, so only the key is wrong." }) - 8;
  notice(f, C[1], y, W, {
    icon: "warn",
    tone: "error",
    t: "Could not connect",
    s: "Check that the server is on and accepts other devices.",
    acts: ["Try again"],
  });

  y = title("New: a translation's row, by state", C[2], 32);
  const record = (t, o = {}) => {
    const c = H.box(f, `translation/${t}`, C[2], y, W, 72, o.on ? "secondaryContainer" : "surfaceContainer", 16);
    H.rect(c, "art", 20, 8, 40, 56, P[6], 8);
    H.text(c, "O Farol das Marés", 84, 16, 14, 600, o.on ? "onSecondaryContainer" : "onSurface", { lh: 20 });
    H.text(c, "Title · English to Portuguese (Brazil)", 84, 38, 12, 400, o.on ? "onSecondaryContainer" : "onSurfaceVariant", { lh: 16 });
    H.text(c, t, W - 116, 16, 12, 500, o.on ? "onSecondaryContainer" : "onSurfaceVariant", { w: 96, lh: 20, align: "right" });
    if (o.layer) over(c, W, 72, o.layer, 16);
    if (o.focus) line(c, "secondary", 3);
    y += 80;
  };
  record("Resting");
  record("Hovered", { layer: 0.08 });
  record("Focused", { layer: 0.1, focus: true });
  record("Pressed", { layer: 0.1 });
  record("Selected", { on: true });
  y = title("New: when to translate", C[2], y + 12);
  choice(f, C[2], y, W, ["Off", "On demand", "Automatic"], 2);
  choice(f, C[2], y + 52, W, ["Off", "On demand", "Automatic"], 1, true);
  H.text(f, "The second one is disabled: no provider yet.", C[2], y + 100, 12, 400, "onSurfaceVariant", { lh: 16 });
  y = title("Reused: a page's main switch", C[2], y + 140);
  y = hero(f, C[2], y, W, true, "Use AI", "Translates titles and descriptions that your sources do not.") - 8;
  hero(f, C[2], y, W, false, "Use AI", "Translates titles and descriptions that your sources do not.");

  y = title("Reused: fields", C[3], 32);
  const w3 = 380;
  y = field(f, C[3], y, w3, "Empty", "", { hint: "What you call it" });
  y = field(f, C[3], y, w3, "Focused", "OpenRouter", { focus: true });
  y = field(f, C[3], y, w3, "Saved key", "••••••••••••••••", { icon: "edit", note: "Never shown again, only replaced" });
  y = field(f, C[3], y, w3, "With an error", "http://192.168.0.20:11434/v1", { error: true, note: "Nothing answers at this address" });
  y = field(f, C[3], y, w3, "Disabled", "", { off: true, hint: "Can't be saved now", icon: "paste" });
  y = title("Reused: rows of settings", C[3], y + 8);
  y = rows(f, C[3], y, w3, [
    { t: "Opens a page", s: "Its value or what it holds", end: "go" },
    { t: "Turns something on", s: "What it does", end: true },
    { t: "Can't be used now", s: "The reason, in words", off: true },
    { t: "Can't be undone", s: "What stays and what goes", danger: true },
  ]);
  y = label(f, "Buttons", C[3], y + 8, "onSurface");
  H.btn(f, "Save", C[3], y, 112, 48, "primary", "onPrimary");
  H.btn(f, "Test", C[3] + 120, y, 112, 48, "secondaryContainer", "onSecondaryContainer");
  H.btn(f, "Cancel", C[3] + 240, y, 100, 48, null, "primary");
}

// Each frame's name starts with Future, and a band on it says so
export function aiFuture(H) {
  const { page, rows, hero, label, when, choice, pair, LIGHT } = aiKit(H);
  if (LIGHT) return;
  const band = (f, top) => {
    const b = H.box(f, "concept band", 0, top ? 0 : f.height - 32, f.width, 32, "tertiaryContainer");
    H.text(b, "Future concept, not for this milestone", 0, 6, 12, 600, "onTertiaryContainer", { w: f.width, lh: 20, align: "center" });
  };
  page(
    "Future, AI settings",
    "Artificial intelligence",
    (p, x, y, w, phone) => {
      y = hero(p, x, y - 4, w, true, "Use AI", "Each part below has its own switch. All of them start off.");
      if (phone) y -= 8;
      y = label(p, "Text", x, y);
      y = rows(p, x, y, w, [
        {
          lead: "translate",
          t: "Translation",
          s: phone ? "Titles, subtitles, books, comics" : "Titles, descriptions, comments, subtitles, books and comics",
          end: "go",
        },
        { lead: "list", t: "Summaries without spoilers", s: "Off", end: "go" },
      ]);
      y = label(p, "Sound", x, y);
      y = rows(p, x, y, w, [
        { lead: "mic", t: "Transcripts and subtitles", s: "Off", end: "go" },
        { lead: "vol", t: "Read books aloud", s: "Off", end: "go" },
      ]);
      y = label(p, "Finding things", x, y);
      rows(p, x, y, w, [
        { lead: "search", t: "Search by meaning", s: "Off", end: "go" },
        { lead: "chat", t: "Ask about what you are watching", s: "Off", end: "go" },
      ]);
    },
    { back: false, over: (f) => band(f) },
  );
  page(
    "Future, what to translate",
    "What to translate",
    (p, x, y, w, phone) => {
      const SHORT = ["Off", "On demand", "Automatic"];
      const all = [
        ["Titles", "In lists, search and pages", SHORT, 2],
        ["Descriptions", "On the page of a work or a video", SHORT, 1],
        ["Comments", "Below a video", SHORT, 0],
        ["Subtitles", "Prepared a few minutes ahead", SHORT, 1],
        ["Books", "From a selection to all of it", ["Selection", "Chapter", "Book"], 0],
        ["Comics", "Reads the page's own lettering", ["Selection", "Page", "Automatic"], 1],
      ];
      const list = phone ? all.slice(0, 5) : all;
      y -= 4;
      list.forEach((d, i) => (y = when(p, x, y, w, i, list.length, d)));
      if (!phone) rows(p, x, y + 14, w, [{ t: "Two languages at once in subtitles", s: "The original above, the translation below", end: false }]);
    },
    { over: (f) => band(f) },
  );
  page(
    "Future, models on this device",
    "On this device",
    (p, x, y, w) => {
      const c = H.box(p, "space", x, y - 4, w, 92, "surfaceContainer", 16);
      H.text(c, "5.2 GB of models", 20, 14, 16, 600, "onSurface", { lh: 24 });
      H.text(c, "38 GB free on this device", 20, 38, 14, 400, "onSurfaceVariant", { lh: 20 });
      H.prog(c, 20, 70, w - 40, 0.12, 8);
      y = label(p, "Downloaded", x, y + 108);
      y = rows(p, x, y, w, [{ lead: "on", on: true, t: "Qwen3 8B", s: "5.2 GB · Titles, descriptions, subtitles", end: "more" }]);
      y = label(p, "To download", x, y);
      y = rows(p, x, y, w, [
        { lead: "dl", t: "Gemma 3 4B", s: "3.3 GB · Faster, for titles", end: "dl" },
        { lead: "mic", t: "Whisper small", s: "490 MB · Transcripts and subtitles", end: "dl" },
      ]);
      y = label(p, "Rules", x, y);
      rows(p, x, y, w, [
        { t: "Download on Wi-Fi only", s: "Models are large", end: true },
        { t: "Only while charging", s: "For long work, such as a whole book", end: true },
      ]);
    },
    { over: (f) => band(f) },
  );
  // The panel of audio and subtitles, with AI as one more way to get a language
  const subs = (p, x, y, w) => {
    H.text(p, "Subtitles", x, y, 22, 600, "onSurface", { lh: 28 });
    y = label(p, "Your languages", x, y + 44);
    y = rows(p, x, y, w, [
      { lead: "on", on: true, t: "Portuguese (Brazil)", s: "AI, from English · Ready until 24:00" },
      { lead: "off", t: "English", s: "From the source" },
    ]);
    y = rows(p, x, y, w, [{ t: "Two languages at once", s: "English above, Portuguese below", end: true }]);
    choice(p, x, y, w, ["Small", "Medium", "Large"], 1);
  };
  const film = (p, x, y, w, h, r, z) => {
    const v = H.box(p, "video", x, y, w, h, null, r);
    H.rect(v, "picture", 0, 0, w, h, H.P[6]);
    const b = H.box(v, "subtitle", w * 0.12, h - z * 5, w * 0.76, z * 3.4, { c: "#000000", o: 0.65 }, 6);
    H.text(b, "Did you hear that? It comes from under the pier.", 8, z * 0.3, z * 0.8, 400, "#FFFFFF", { w: w * 0.76 - 16, lh: z * 1.2, align: "center" });
    H.text(b, "Você ouviu isso? Vem de baixo do píer.", 8, z * 1.6, z, 500, "#FFFFFF", { w: w * 0.76 - 16, lh: z * 1.4, align: "center" });
  };
  pair(
    "Future, subtitles in two languages",
    false,
    (n, X, Y) => {
      const f = H.box(null, n, X, Y, 1280, 800, "surfaceContainerLow");
      f.clipContent = true;
      film(f, 8, 40, 896, 752, 16, 24);
      const s = H.box(f, "side panel", 912, 40, 360, 752, "surface", 16);
      s.clipContent = true;
      subs(s, 16, 20, 328);
      band(f, true);
    },
    (n, X, Y) => {
      const f = H.sc(n, X, Y);
      film(f, 0, 0, 390, 220, 0, 15);
      subs(f, 16, 240, 358);
      band(f);
    },
  );
}
