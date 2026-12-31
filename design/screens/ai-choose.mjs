// AI, in Settings and in the player: for each kind of text, who translates it and when
import { aiKit } from "./ai.mjs";

export function aiChoose(H) {
  const { label, rows, notice, choice, pair, page, sheet, flow } = aiKit(H);
  H.I.phone = "M7 3h10v18H7zM11 18h2";
  const WHAT = [
    ["Titles", "This device · On demand"],
    ["Descriptions", "This device · Automatic"],
    ["Comments", "Off"],
    ["Subtitles", "Home server · Automatic"],
    ["Books", "Off"],
  ];
  const what = (p, x, y, w) => {
    y = notice(p, x, y - 4, w, { icon: "check", t: "Your source comes first", s: "Only what it does not offer in your language is translated." });
    y = rows(p, x, y, w, [{ t: "Same for everything", s: "Set who and when in one go", end: "go" }]);
    y = label(p, "Each kind of text", x, y);
    rows(p, x, y, w, WHAT.map(([t, s]) => ({ t, s, end: "go" })));
  };
  const radios = (d, x, y, w, sel, items) => rows(d, x, y, w, items.map(([t, s], i) => ({ lead: i === sel ? "on" : "off", on: i === sel, t, s })));
  // One kind of text: who translates, then when
  const kind = (title, sel, device, h, extra) => (f, phone) =>
    sheet(f, phone, title, phone ? h : h - 20, (d, x, y, w) => {
      y = label(d, "Who translates", x, y - 4);
      y = radios(d, x, y, w, sel, [["This device", device], ["Home server", "Ollama · Qwen3 8B"], ["OpenRouter", "Sends text to an outside service"], ["Nobody", "Stays as your source writes it"]]);
      y = label(d, "When", x, y - 4);
      choice(d, x, y, w, ["Automatic", "On demand"], title === "Titles" ? 1 : 0);
      extra?.(d, x, y + 52, w);
    });
  page("Choose, 1 what to translate", "What to translate", what);
  page("Choose, 2 titles", "What to translate", what, { over: kind("Titles", 0, "Names often come out wrong", 636) });
  page("Choose, 3 subtitles not tested", "What to translate", what, {
    over: kind("Subtitles", 1, "Not tested on this device yet", 692, (d, x, y, w) => H.btn(d, "Test this device", x, y, w, 40, "secondaryContainer", "onSecondaryContainer", "play")),
  });
  flow();
  page("Choose, 4 subtitles tested", "What to translate", what, {
    over: kind("Subtitles", 0, "Tested: an episode takes about 20 s", 692, (d, x, y, w) => H.text(d, "Example figure. The app shows what it measured here.", x, y, 12, 400, "onSurfaceVariant", { w, lh: 16 })),
  });
  page("Choose, 5 same for everything", "What to translate", what, {
    over: (f, phone) =>
      sheet(f, phone, "Same for everything", phone ? 600 : 560, (d, x, y, w) => {
        y = label(d, "Who translates", x, y - 4);
        y = radios(d, x, y, w, 0, [["This device", "Text never leaves it"], ["Home server", "Ollama · Qwen3 8B"], ["OpenRouter", "Sends text to an outside service"]]);
        y = label(d, "When", x, y - 4);
        choice(d, x, y, w, ["Automatic", "On demand"], 1);
        H.text(d, "You can still change one kind of text afterwards.", x, y + 56, 14, 400, "onSurfaceVariant", { w, lh: 20 });
        H.btn(d, "Apply to everything", x, y + 100, w, 48, "primary", "onPrimary");
      }),
  });
  page("Choose, 6 providers", "Providers", (p, x, y, w, phone) => {
    H.text(p, "Set them up here, then pick one for each kind of text.", x, y - 4, 14, 400, "onSurfaceVariant", { w, lh: 20 });
    y = rows(p, x, y + (phone ? 52 : 32), w, [
      { lead: "phone", t: "This device", s: "Titles, Descriptions", state: ["check", "Ready. Text never leaves this device", "onSurfaceVariant"], end: "go" },
      { lead: "server", t: "Home server", s: "Subtitles", state: ["check", "Connected, on your network", "onSurfaceVariant"], end: "go" },
      { lead: "cloud", t: "OpenRouter", s: "Not used", state: ["cloud", "Sends text to an outside service", "onSurfaceVariant"], end: "go" },
    ]);
    H.btn(p, "Add provider", x, y + 4, phone ? w : 180, 48, "secondaryContainer", "onSecondaryContainer", "plus");
  });
  flow();
  const film = (p, x, y, w, h, r, z) => {
    const v = H.box(p, "video", x, y, w, h, null, r);
    H.rect(v, "picture", 0, 0, w, h, H.P[6]);
    const b = H.box(v, "subtitle", w * 0.12, h - z * 3, w * 0.76, z * 2, { c: "#000000", o: 0.65 }, 6);
    H.text(b, "Você ouviu isso? Vem de baixo do píer.", 8, z * 0.3, z * 0.9, 500, "#FFFFFF", { w: w * 0.76 - 16, lh: z * 1.4, align: "center" });
  };
  const subs = (p, x, y, w) => {
    H.text(p, "Subtitles", x, y, 22, 600, "onSurface", { lh: 28 });
    y = rows(p, x, y + 44, w, [
      { lead: "on", on: true, t: "Portuguese (Brazil)", s: "This device, from English · 3 min ahead" },
      { lead: "off", t: "English", s: "From your source" },
      { lead: "off", t: "Off" },
    ]);
    rows(p, x, y, w, [{ t: "Translate with", s: "This device", end: "go" }]);
  };
  pair(
    "Choose, 7 subtitles in the player",
    false,
    (n, X, Y) => {
      const f = H.box(null, n, X, Y, 1280, 800, "surfaceContainerLow");
      f.clipContent = true;
      film(f, 8, 8, 896, 784, 16, 24);
      const s = H.box(f, "side panel", 912, 8, 360, 784, "surface", 16);
      s.clipContent = true;
      subs(s, 16, 20, 328);
    },
    (n, X, Y) => {
      const f = H.sc(n, X, Y);
      film(f, 0, 0, 390, 220, 0, 15);
      subs(f, 16, 240, 358);
    },
  );
}
