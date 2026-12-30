// AI, in Settings and on a work's page: this device as a provider, the download of its languages and the question about a text of no stated language
import { aiKit } from "./ai.mjs";

export function aiDevice(H) {
  const { label, rows, notice, pair, page, ask, sheet, flow } = aiKit(H);
  H.I.phone = "M7 3h10v18H7zM11 18h2";
  const SAVED = [
    { lead: "phone", t: "This device", s: "TinyTranslate · Portuguese (Brazil)", state: ["check", "Ready. Text never leaves this device", "onSurfaceVariant"], end: "go" },
    { lead: "server", t: "Home server", s: "Ollama · Qwen3 8B", state: ["check", "Connected, on your network", "onSurfaceVariant"], end: "go" },
    { lead: "cloud", t: "OpenRouter", s: "Qwen3 8B · Personal reading", state: ["cloud", "Sends text to an outside service", "onSurfaceVariant"], end: "go" },
  ];
  const list = (p, x, y, w, phone) => {
    H.text(p, "Set them up here, then pick one for each kind of text.", x, y - 4, 14, 400, "onSurfaceVariant", { w, lh: 20 });
    y = rows(p, x, y + (phone ? 52 : 32), w, SAVED);
    H.btn(p, "Add provider", x, y + 4, phone ? w : 180, 48, "secondaryContainer", "onSecondaryContainer", "plus");
  };
  page("On device, 2 add", "Providers", list, {
    over: (f, phone) =>
      sheet(f, phone, "Add provider", phone ? 380 : 352, (d, x, y, w) => {
        y = rows(d, x, y, w, [
          { lead: "phone", t: "This device", s: "No server and no key", end: "go" },
          { lead: "server", t: "Your own server", s: "Ollama, LM Studio or alike. Text stays on your network", end: "go" },
          { lead: "cloud", t: "Outside service", s: "Any API compatible with OpenAI, with your own key", end: "go" },
        ]);
        H.text(d, "You can keep several and switch between them.", x, y, 14, 400, "onSurfaceVariant", { w, lh: 20 });
      }),
  });
  const intro = (p, x, y, w) =>
    notice(p, x, y - 4, w, { icon: "phone", t: "Translates on this device", s: "Expect some mistakes, above all in names. The original is one tap away." });
  const empty = (p, x, y, w, phone) => {
    y = intro(p, x, y, w);
    y = label(p, "Into Portuguese (Brazil)", x, y);
    y = rows(p, x, y, w, [{ t: "From English", s: "45 MB to download", end: "dl" }, { t: "From another language", s: "Japanese, Spanish and 79 more", end: "go" }]);
  };
  page("On device, 3 nothing downloaded", "This device", empty);
  flow();
  page("On device, 4 confirm download", "This device", empty, {
    over: (f, phone) => ask(f, phone, { icon: "dl", t: "Download 45 MB?", s: "Needed once to translate from English into Portuguese (Brazil). Each other language adds 10 MB.", no: "Cancel", yes: "Download" }),
  });
  page("On device, 5 downloading", "This device", (p, x, y, w) => {
    y = intro(p, x, y, w);
    y = label(p, "Into Portuguese (Brazil)", x, y);
    y = rows(p, x, y, w, [{ t: "From English", s: "Downloading · 18 of 45 MB", end: "x" }]);
    H.prog(p, x + 20, y - 18, w - 40, 0.4);
  });
  page("On device, 6 downloaded", "This device", (p, x, y, w, phone) => {
    y = intro(p, x, y, w);
    y = label(p, "Into Portuguese (Brazil)", x, y);
    y = rows(p, x, y, w, [{ t: "From English", s: "45 MB", end: "trash" }, { t: "From Japanese", s: "10 MB", end: "trash" }, { t: "Add a language", s: "About 10 MB each", end: "plus" }]);
  });
  flow();
  const failed = (title, o) => (p, x, y, w) => {
    y = notice(p, x, y - 4, w, { icon: "warn", tone: "error", ...o });
    y = label(p, "Into Portuguese (Brazil)", x, y);
    rows(p, x, y, w, [{ t: "From English", s: "Not downloaded", end: "dl" }, { t: "Import from files", s: "Pick the files you saved from the Tyba releases page", end: "go" }]);
  };
  page("On device, 8 download failed", "This device", failed("", { t: "The download stopped", s: "18 of 45 MB arrived. Check your connection and try again.", acts: ["Try again"] }));
  page("On device, 9 file does not match", "This device", failed("", { t: "That file does not match", s: "It was not the file Tyba expects, so it was deleted. Nothing changed.", acts: ["Download again"] }));
  flow();
  const DESC = "After the party of heroes defeated the Demon King, they restored peace to the land and returned to lives of solitude.";
  const about = (p, x, y, w) => {
    H.text(p, "About", x, y, 14, 600, "primary", { lh: 20 });
    H.text(p, DESC, x, y + 28, 14, 400, "onSurface", { w, lh: 20 });
  };
  const which = (f, phone) =>
    sheet(f, phone, "What language is this?", phone ? 372 : 360, (d, x, y, w) => {
      H.text(d, "Your source did not say, and this device can't tell by itself.", x, y - 4, 14, 400, "onSurfaceVariant", { w, lh: 20 });
      rows(d, x, y + (phone ? 52 : 36), w, [
        { lead: "on", on: true, t: "English", s: "Downloaded" },
        { lead: "off", t: "Japanese", s: "Downloaded" },
        { lead: "off", t: "Another language", s: "10 MB to download" },
      ]);
    });
  pair(
    "On device, 7 language not known",
    false,
    (name, X, Y) => {
      const [f, m] = H.sx(name, X, Y, 2);
      H.icon(m, "back", 24, 24, 24, "onSurface");
      H.text(m, "Harbor Lights", 72, 18, 28, 600, "onSurface", { lh: 36 });
      about(m, 72, 90, 640);
      which(f, false);
    },
    (name, X, Y) => {
      const f = H.sc(name, X, Y);
      H.icon(f, "back", 16, 20, 24, "onSurface");
      H.text(f, "Harbor Lights", 56, 18, 22, 600, "onSurface", { lh: 28 });
      about(f, 16, 80, 358);
      which(f, true);
    },
  );
}
