// Voice typing: the microphone of a text field, what it says while it listens, its first use and its page in Settings
import { aiKit } from "./ai.mjs";

export function voice(H) {
  const { label, rows, hero, pair, page, ask, sheet, flow, scrim, line } = aiKit(H);
  Object.assign(H.I, {
    phone: "M7 3h10v18H7zM11 18h2",
    mic: "M12 4a3 3 0 0 0-3 3v5a3 3 0 0 0 6 0V7a3 3 0 0 0-3-3zM6 11a6 6 0 0 0 12 0M12 17v4",
    halt: "M8 8h8v8H8z",
  });
  const search = (p, x, y, w, o = {}) => {
    const s = H.box(p, "search bar", x, y, w, 56, "surfaceContainerHigh", 28);
    H.icon(s, "search", 16, 16, 24, "onSurface");
    H.text(s, o.text || "Search your library", 52, 16, 16, 400, o.text ? "onSurface" : "onSurfaceVariant", { lh: 24 });
    if (o.listening) {
      H.rect(s, "stop", w - 52, 8, 40, 40, "primary", 20);
      H.icon(s, "halt", w - 44, 16, 24, "onPrimary");
    } else H.icon(s, "mic", w - 44, 16, 24, "onSurfaceVariant");
  };
  const covers = (p, x, y, w, n) => {
    const cw = (w - 16 * (n - 1)) / n;
    for (let i = 0; i < n * 2; i++) H.rect(p, "cover", x + (i % n) * (cw + 16), y + Math.floor(i / n) * (cw * 1.45 + 16), cw, cw * 1.45, H.P[i % H.P.length], 12);
  };
  // What is shown while the microphone is open: level, language and the way to stop
  const listening = (p, x, y, w, t = "Listening") => {
    const b = H.box(p, "listening", x, y, w, 56, "primaryContainer", 28);
    [10, 20, 28, 16, 8].forEach((h, i) => H.rect(b, "level", 20 + i * 8, 28 - h / 2, 4, h, "onPrimaryContainer", 2));
    H.text(b, t, 72, 18, 14, 600, "onPrimaryContainer", { lh: 20 });
    const c = H.box(b, "language", w - 172, 12, 156, 32, null, 8);
    line(c, "onPrimaryContainer");
    H.text(c, "Português", 14, 6, 14, 500, "onPrimaryContainer", { lh: 20 });
    H.icon(c, "down", 130, 7, 18, "onPrimaryContainer");
  };
  const library = (name, draw, o = {}) =>
    pair(
      name,
      false,
      (n, X, Y) => {
        const [f, m] = H.sx(n, X, Y, 1);
        draw(m, 44, 24, 720, false);
        o.over?.(f, false);
      },
      (n, X, Y) => {
        const f = H.sc(n, X, Y);
        draw(f, 16, 16, 358, true);
        o.over?.(f, true);
      },
    );
  library("Voice 1, microphone in the field", (p, x, y, w, phone) => {
    search(p, x, y, w);
    covers(p, x, y + 80, w, phone ? 3 : 5);
  });
  library("Voice 2, listening", (p, x, y, w, phone) => {
    search(p, x, y, w, { text: "frieren além da", listening: true });
    covers(p, x, y + 80, w, phone ? 3 : 5);
    listening(p, x + (w - (phone ? w : 420)) / 2, phone ? 760 : 700, phone ? w : 420);
  });
  library("Voice 3, language", (p, x, y, w, phone) => {
    search(p, x, y, w, { listening: true });
    covers(p, x, y + 80, w, phone ? 3 : 5);
  }, {
    over: (f, phone) =>
      sheet(f, phone, "Speak in", 344, (d, x, y, w) => {
        rows(d, x, y, w, [
          { lead: "on", on: true, t: "Português" },
          { lead: "off", t: "English" },
          { lead: "off", t: "Español" },
          { lead: "off", t: "Italiano" },
        ]);
      }, 420),
  });
  flow();
  const field = (d, x, y, w, name, value, h, mic) => {
    H.text(d, name, x, y, 12, 600, "primary", { lh: 16 });
    const b = H.box(d, `field/${name}`, x, y + 22, w, h, null, 8);
    line(b, mic === "on" ? "primary" : "outline", mic === "on" ? 2 : 1);
    H.text(b, value, 16, 16, 16, 400, "onSurface", { w: w - 72, lh: 24 });
    if (mic === "on") {
      H.rect(b, "stop", w - 48, h - 48, 40, 40, "primary", 20);
      H.icon(b, "halt", w - 40, h - 40, 24, "onPrimary");
    } else if (mic) H.icon(b, "mic", w - 40, h - 40, 24, "onSurfaceVariant");
    return y + h + 38;
  };
  library("Voice 4, long text", (p, x, y, w, phone) => {
    search(p, x, y, w);
    covers(p, x, y + 80, w, phone ? 3 : 5);
  }, {
    over: (f, phone) =>
      sheet(f, phone, "New list", 440, (d, x, y, w) => {
        y = field(d, x, y, w, "Name", "Para o fim de semana", 56, true);
        y = field(d, x, y, w, "Description", "Coisas curtas que dá pra terminar numa tarde, sem", 120, "on");
        listening(d, x, y - 4, w);
      }),
  });
  library("Voice 5, first use", (p, x, y, w, phone) => {
    search(p, x, y, w);
    covers(p, x, y + 80, w, phone ? 3 : 5);
  }, {
    over: (f, phone) => ask(f, phone, { icon: "mic", t: "Dictate on this device?", s: "A 34 MB download, needed once, for Portuguese, English, Spanish and Italian. Your voice never leaves this device.", no: "Cancel", yes: "Download" }),
  });
  library("Voice 6, downloading", (p, x, y, w, phone) => {
    search(p, x, y, w);
    covers(p, x, y + 80, w, phone ? 3 : 5);
    const bw = phone ? w : 420,
      b = H.box(p, "download", x + (w - bw) / 2, phone ? 744 : 684, bw, 72, "surfaceContainerHighest", 20);
    H.text(b, "Downloading voice typing · 18 of 34 MB", 20, 16, 14, 500, "onSurface", { lh: 20 });
    H.icon(b, "x", bw - 40, 14, 24, "onSurfaceVariant");
    H.prog(b, 20, 50, bw - 40, 0.53);
  });
  library("Voice 7, microphone not allowed", (p, x, y, w, phone) => {
    search(p, x, y, w);
    covers(p, x, y + 80, w, phone ? 3 : 5);
  }, {
    over: (f, phone) => ask(f, phone, { icon: "mic", t: "Tyba can't use the microphone", s: "Allow it in your system settings, then tap the microphone again.", no: "Not now", yes: "Open settings" }),
  });
  flow();
  const settings = (on) => (p, x, y, w) => {
    y = hero(p, x, y - 4, w, on, "Voice typing", "A microphone in text fields. Your voice never leaves this device.");
    if (!on) return;
    y = label(p, "Languages", x, y);
    y = rows(p, x, y, w, [
      { t: "Portuguese, English, Spanish, Italian", s: "34 MB", end: "trash" },
      { t: "Add languages", s: "75 available, 30 to 40 MB per group", end: "plus" },
    ]);
    rows(p, x, y, w, [
      { t: "Start in", s: "The app's language", end: "down" },
      { t: "Import from files", s: "Pick the files you saved from the Tyba releases page", end: "go" },
    ]);
  };
  page("Voice 8, settings", "Voice typing", settings(true));
  page("Voice 9, settings off", "Voice typing", settings(false));
  page("Voice 10, add languages", "Voice typing", settings(true), {
    over: (f, phone) =>
      sheet(f, phone, "Add languages", 420, (d, x, y, w) => {
        rows(d, x, y, w, [
          { t: "French, German", s: "34 MB", end: "dl" },
          { t: "Japanese", s: "41 MB", end: "dl" },
          { t: "Chinese", s: "39 MB", end: "dl" },
          { t: "Korean", s: "40 MB", end: "dl" },
          { t: "Russian, Ukrainian, English", s: "35 MB", end: "dl" },
        ].slice(0, 4));
      }),
  });
}
