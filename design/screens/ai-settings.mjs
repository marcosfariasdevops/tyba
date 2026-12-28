// Settings > Artificial intelligence: the switch, the provider and its key, what is translated, limits and privacy (#2078, #2080)
import { aiKit } from "./ai.mjs";

const HOST = "openrouter.ai";
const DASH = "••••••••••••••••";

export function aiSettings(H) {
  const { label, rows, hero, notice, field, when, flow, page, ask, sheet } = aiKit(H);

  // 1. The section
  const HERO = ["Use AI", "Translates titles and descriptions that your sources do not."];
  const hub = (p, x, y, w, phone, provider) => {
    y = hero(p, x, y - 4, w, true, ...HERO);
    if (provider) provider(y);
    else {
      y = label(p, "Translation", x, y);
      y = rows(p, x, y, w, [
        { t: "What to translate", s: "Titles automatic, descriptions on demand", end: "go" },
        { t: "Languages", s: "You read Portuguese. The rest goes to Portuguese (Brazil)", end: "go" },
      ]);
      y = label(p, "Provider", x, y);
      y = rows(p, x, y, w, [{ lead: "server", t: "Home server", s: "Qwen3 8B · Connected", end: "go" }]);
      y = label(p, "Activity and privacy", x, y);
      rows(p, x, y, w, [
        { t: "Translation history", s: "128 translations, the last one today", end: "go" },
        { t: "Usage and limits", s: "36 of 200 requests today", end: "go" },
        { t: "Privacy and saved text", s: phone ? "Text stays on your network" : "Text stays on your network · 3.1 MB saved", end: "go" },
      ]);
    }
  };
  page("AI settings", "Artificial intelligence", hub, { light: true, back: false });
  page(
    "AI settings, off",
    "Artificial intelligence",
    (p, x, y, w, phone) => {
      y = hero(p, x, y - 4, w, false, ...HERO) + 8;
      [
        ["check", "Your source comes first", "When it has the text in your language, that is what you see. AI fills in the rest."],
        ["server", "You choose where it runs", "On a server of yours, such as Ollama or LM Studio, or on an outside service with your own key."],
        ["lock", "Nothing leaves without your word", "Turning this on sends nothing. An outside service asks for permission first."],
        ["swap", "The original is always there", "Every translated text says so, and one tap brings the original back."],
      ].forEach(([i, t, s]) => {
        const n = H.text(p, s, x + 44, y + 22, 14, 400, "onSurfaceVariant", { w: w - 60, lh: 20 });
        H.icon(p, i, x + 4, y + 2, 24, "primary");
        H.text(p, t, x + 44, y, 14, 600, "onSurface", { lh: 20 });
        y += phone ? (n.characters.length > 80 ? 100 : 80) : 64;
      });
      y = label(p, "Kept from before", x, y + 8);
      rows(p, x, y, w, [{ t: "Translation history", s: "128 translations, the last one on May 18", end: "go" }]);
    },
    { light: true, back: false },
  );
  // The kinds of provider, for a first choice in the page and for the sheet of Add provider
  const KINDS = [
    { lead: "server", t: "Your own server", s: "Ollama, LM Studio or alike. Text stays on your network", end: "go" },
    { lead: "cloud", t: "Outside service", s: "Any API compatible with OpenAI, with your own key", end: "go" },
  ];
  page(
    "AI settings, no provider",
    "Artificial intelligence",
    (p, x, y, w, phone) =>
      hub(p, x, y, w, phone, (y) => {
        H.text(p, "Where should text be translated?", x, y + 4, 18, 600, "onSurface", { lh: 24 });
        H.text(p, "Nothing is translated until you pick one.", x, y + 32, 14, 400, "onSurfaceVariant", { lh: 20 });
        y = rows(p, x, y + 68, w, KINDS);
        y = label(p, "Until then", x, y + 4);
        rows(p, x, y, w, [
          { t: "What to translate", s: "Needs a provider", off: true, end: "go" },
          { t: "Languages", s: "You read Portuguese. The rest goes to Portuguese (Brazil)", end: "go" },
        ]);
      }),
    { back: false },
  );
  flow();

  // 2. Providers
  const SAVED = [
    { lead: "on", on: true, t: "Home server", s: "Ollama · Qwen3 8B", state: ["check", "Connected, on your network", "onSecondaryContainer"], end: "go" },
    { lead: "off", t: "OpenRouter", s: "Qwen3 8B · Personal reading", state: ["cloud", "Sends text to an outside service", "onSurfaceVariant"], end: "go" },
    { lead: "off", t: "Work laptop", s: "LM Studio · Gemma 3 4B", state: ["warn", "No answer since yesterday", "error"], end: "go" },
  ];
  const list = (p, x, y, w, phone, first = SAVED) => {
    H.text(p, "One provider translates at a time. The others wait here with their settings.", x, y - 4, 14, 400, "onSurfaceVariant", { w, lh: 20 });
    y = rows(p, x, y + (phone ? 52 : 32), w, first);
    H.btn(p, "Add provider", x, y + 4, phone ? w : 180, 48, "secondaryContainer", "onSecondaryContainer", "plus");
    return y + 68;
  };
  page("AI providers", "Providers", list, { light: true });
  page("AI providers, unavailable", "Providers", (p, x, y, w, phone) => {
    y = notice(p, x, y - 4, w, {
      icon: "warn",
      tone: "error",
      t: "Home server does not answer",
      s: "Titles show in their original language for now. Nothing goes to another provider by itself.",
      acts: ["Try again", "Edit"],
    });
    list(p, x, y + 4, w, phone, [{ ...SAVED[0], state: ["warn", "No answer since 14:32", "onSecondaryContainer"] }, ...SAVED.slice(1)]);
  });
  page("AI providers, add", "Providers", list, {
    over: (f, phone) =>
      sheet(f, phone, "Add provider", phone ? 296 : 272, (d, x, y, w) => {
        y = rows(d, x, y, w, KINDS);
        H.text(d, "You can keep several and switch between them.", x, y, 14, 400, "onSurfaceVariant", { w, lh: 20 });
      }),
  });
  page("AI providers, delete", "Providers", list, {
    over: (f, phone) =>
      ask(f, phone, {
        icon: "trash",
        danger: true,
        t: "Delete OpenRouter?",
        s: "Its address and its key leave this device. Translations it made stay in the history, with the name of the key.",
        no: "Cancel",
        yes: "Delete",
      }),
  });
  flow();

  // 3. One provider: the form and what its test says
  const FORM = { name: "OpenRouter", address: `https://${HOST}/api/v1`, alias: "Personal reading", key: DASH, model: "Qwen3 8B", send: true };
  const form = (o) => (p, x, y, w, phone) => {
    const d = { ...FORM, ...o },
      half = (w - 16) / 2;
    // Side by side where they fit, one under the other on a phone
    const put = (a, b) => {
      if (phone) {
        y = field(p, x, y, w, ...a);
        y = field(p, x, y, w, ...b);
      } else y = Math.max(field(p, x, y, half, ...a), field(p, x + half + 16, y, half, ...b));
    };
    y -= 4;
    if (d.top) y = notice(p, x, y, w, d.top);
    put(["Name", d.name, { hint: "What you call it" }], ["API address", d.address, { hint: "https://", ...d.addressState }]);
    put(["Key name", d.alias, { hint: "Such as Home server" }], ["API key", d.key, { hint: "Paste it here", icon: d.key ? "edit" : "paste", ...d.keyState }]);
    if (d.model !== null) y = field(p, x, y, w, "Model", d.model, { hint: "Test the connection to list them", icon: "down", ...d.modelState });
    if (d.send !== null) y = rows(p, x, y + 2, w, [{ t: `Send text to ${d.address ? HOST : "this service"}`, s: "Titles and descriptions only", end: d.send }]);
    if (d.test) notice(p, x, y - 4, w, d.test);
    if (phone) {
      H.rect(p, "actions", 0, 772, 390, 72, "surface");
      H.btn(p, "Test", 16, 784, 116, 48, "secondaryContainer", "onSecondaryContainer");
      H.btn(p, "Save", 140, 784, 234, 48, d.ready === false ? "surfaceContainerHighest" : "primary", d.ready === false ? "onSurfaceVariant" : "onPrimary");
    } else {
      H.btn(p, "Test connection", x, 716, 172, 48, "secondaryContainer", "onSecondaryContainer");
      H.btn(
        p,
        "Save",
        x + w - 140,
        716,
        140,
        48,
        d.ready === false ? "surfaceContainerHighest" : "primary",
        d.ready === false ? "onSurfaceVariant" : "onPrimary",
      );
    }
  };
  const OK = { icon: "check", tone: "good", t: "Connected", s: "The key works and Qwen3 8B answered in 0.8 s." };
  const KEEP = { note: "Stays on this device, locked in its secure store" };
  page("AI provider", "OpenRouter", form({ test: OK, keyState: KEEP }), { light: true, tools: ["trash"] });
  page("AI provider, new", "Outside service", form({ name: "", address: "", alias: "", key: "", model: "", send: false, ready: false, keyState: KEEP }));
  page(
    "AI provider, testing",
    "OpenRouter",
    form({
      keyState: KEEP,
      ready: false,
      test: { icon: "busy", t: "Testing the connection", s: "Asking for the list of models. No text of yours is sent.", acts: ["Stop"] },
    }),
    {
      tools: ["trash"],
    },
  );
  page(
    "AI provider, no connection",
    "Home server",
    form({
      name: "Home server",
      address: "http://192.168.0.20:11434/v1",
      alias: "",
      key: "",
      send: null,
      addressState: { error: true, note: "Nothing answers at this address" },
      keyState: { hint: "None", note: "Leave it empty if your server asks for none" },
      test: {
        icon: "warn",
        tone: "error",
        t: "Could not connect",
        s: "Check that the server is on, that it accepts other devices and that you are on the same network.",
      },
    }),
    { tools: ["trash"] },
  );
  page(
    "AI provider, key rejected",
    "OpenRouter",
    form({
      ready: false,
      keyState: { error: true, note: "The service did not accept this key" },
      test: { icon: "key", tone: "error", t: "Key not accepted", s: "The address answers, so only the key is wrong. Paste a new one and test again." },
    }),
    { tools: ["trash"] },
  );
  flow();
  page("AI provider, model", "OpenRouter", form({ test: OK, keyState: KEEP }), {
    tools: ["trash"],
    over: (f, phone) =>
      sheet(f, phone, "Model", phone ? 516 : 476, (d, x, y, w) => {
        H.box(d, "search field", x, y, w, 48, "surfaceContainerHighest", 24);
        H.icon(d, "search", x + 16, y + 12, 24, "onSurfaceVariant");
        H.text(d, "Search 214 models", x + 52, y + 12, 16, 400, "onSurfaceVariant", { lh: 24 });
        y = rows(d, x, y + 60, w, [
          { lead: "on", on: true, t: "Qwen3 8B", s: "qwen/qwen3-8b" },
          { lead: "off", t: "Gemma 3 12B", s: "google/gemma-3-12b-it" },
          { lead: "off", t: "Llama 3.3 70B", s: "meta-llama/llama-3.3-70b-instruct" },
          { lead: "off", t: "Another model", s: "Type the name the provider uses" },
        ]);
        H.text(d, "The list comes from the provider.", x, y, 12, 400, "onSurfaceVariant", { w, lh: 16 });
      }),
  });
  page(
    "AI provider, consent",
    "OpenRouter",
    form({
      keyState: KEEP,
      send: false,
      test: { icon: "lock", t: "Waiting for your permission", s: "The connection works. Nothing is translated here until you allow it." },
    }),
    {
      light: true,
      tools: ["trash"],
      over: (f, phone) =>
        ask(f, phone, {
          icon: "cloud",
          t: `Send text to ${HOST}?`,
          s: "To translate a title, Tyba sends it to this service, which has its own rules on what it keeps.",
          facts: [
            ["check", "Sent: the title or the description, and the two languages"],
            ["lock", "Never sent: your library, your history, your accounts"],
          ],
          no: "Not now",
          yes: "Allow",
        }),
    },
  );
  page("AI provider, replace key", "OpenRouter", form({ test: null, keyState: KEEP }), {
    tools: ["trash"],
    over: (f, phone) =>
      sheet(f, phone, "Replace the key", phone ? 316 : 312, (d, x, y, w) => {
        H.text(d, "Personal reading goes from v2 to v3. The history still says which one made each translation.", x, y - 4, 14, 400, "onSurfaceVariant", {
          w,
          lh: 20,
        });
        y = field(d, x, y + 52, w, "New API key", "", {
          hint: "Paste it here",
          icon: "paste",
          focus: true,
          note: "The saved key can't be read back, only replaced",
        });
        H.btn(d, "Remove the key", x, y + 20, 144, 48, null, "error");
        H.btn(d, "Replace", x + w - 124, y + 20, 124, 48, "surfaceContainerHighest", "onSurfaceVariant");
      }),
  });
  page("AI provider, remove key", "OpenRouter", form({ test: null, keyState: KEEP }), {
    tools: ["trash"],
    over: (f, phone) =>
      ask(f, phone, {
        icon: "key",
        danger: true,
        t: "Remove Personal reading?",
        s: "OpenRouter stops translating until you give it another key. The history keeps the name Personal reading, never the key.",
        no: "Cancel",
        yes: "Remove",
      }),
  });
  page(
    "AI provider, no secure store",
    "OpenRouter",
    form({
      key: "",
      model: "",
      send: null,
      ready: false,
      top: {
        icon: "lock",
        tone: "error",
        t: "The system keyring is not available",
        s: "A key can't be saved until it is. A server that asks for no key works as usual.",
        acts: ["Check again"],
      },
      keyState: { off: true, hint: "Can't be saved now" },
    }),
    { tools: ["trash"] },
  );
  flow();

  // 4. What is translated, and where the languages are
  const TYPES = [
    ["Titles", "In lists, search and pages", ["Off", "On demand", "Automatic"], 2],
    ["Descriptions", "On the page of a work or a video", ["Off", "On demand", "Automatic"], 1],
  ];
  page(
    "AI translation settings",
    "What to translate",
    (p, x, y, w) => {
      y = notice(p, x, y - 4, w, { icon: "check", t: "Your source comes first", s: "AI translates only what it does not offer in Portuguese (Brazil)." });
      TYPES.forEach((d, i) => (y = when(p, x, y, w, i, TYPES.length, d)));
      y = label(p, "Sources with their own choice", x, y + 14);
      rows(p, x, y, w, [
        { t: "Paper Press", s: "Never translated by AI", end: "go" },
        { t: "Telegram", s: "Always off: its terms do not allow AI", off: true },
        { t: "Choose for another source", s: "38 follow the choices above", end: "go" },
      ]);
    },
    { light: true },
  );
  page(
    "Content and languages, AI",
    "Content & languages",
    (p, x, y, w) => {
      y = label(p, "Reading languages", x, y);
      y = rows(p, x, y, w, [{ t: "Reading languages", s: "Portuguese (Brazil), English", end: "go" }]);
      y = label(p, "Titles and descriptions", x, y);
      y = rows(p, x, y, w, [
        { t: "Languages I read", s: "Portuguese. Never translated", end: "go" },
        { t: "Other languages", s: "App language: Portuguese (Brazil)", end: "go" },
        { t: "When the source has no translation", s: "With AI: titles automatic, descriptions on demand", end: "go" },
      ]);
      y = label(p, "Hide", x, y);
      rows(p, x, y, w, [
        { t: "Comments below the video", s: "Shown", end: false },
        { t: "Shorts", s: "Shown", end: false },
        { t: "Live streams", s: "Shown", end: false },
      ]);
    },
    { back: false, section: "Content & languages" },
  );
  page(
    "Source settings, AI",
    "Paper Press",
    (p, x, y, w) => {
      y = label(p, "Settings", x, y);
      y = rows(p, x, y, w, [
        { t: "Titles and descriptions", s: "Same as Content & languages", end: "go" },
        { t: "Translate with AI", s: "Never for this source", end: "down" },
        { t: "Comments", s: "Shown", end: true },
      ]);
      y = label(p, "About", x, y);
      rows(p, x, y, w, [
        { t: "Can reach", s: "paperpress.example", end: "go" },
        { t: "Uninstall", s: "Your library keeps its works", danger: true },
      ]);
    },
    {
      section: "Sources & extensions",
      over: (f, phone) => {
        const c = H.box(f, "menu", phone ? 94 : 988, phone ? 246 : 266, 260, 152, "surfaceContainerHighest", 16);
        [
          ["Same as the app", "Titles automatic"],
          ["Only on demand", ""],
          ["Never", ""],
        ].forEach(([t], i) => {
          if (i === 2) H.rect(c, "selected", 4, 4 + i * 48, 252, 48, "secondaryContainer", 12);
          H.text(c, t, 20, 18 + i * 48, 14, 500, i === 2 ? "onSecondaryContainer" : "onSurface", { lh: 20 });
          if (i === 2) H.icon(c, "check", 220, 16 + i * 48, 24, "onSecondaryContainer");
        });
      },
    },
  );
  flow();

  // 5. Limits, privacy and the saved text
  page("AI usage and limits", "Usage and limits", (p, x, y, w) => {
    const c = H.box(p, "today", x, y - 4, w, 124, "surfaceContainer", 16);
    H.text(c, "36", 20, 14, 32, 600, "onSurface", { lh: 40 });
    H.text(c, "of 200 requests today", 64, 26, 14, 400, "onSurfaceVariant", { lh: 20 });
    H.prog(c, 20, 66, w - 40, 0.18, 8);
    H.text(c, "At the limit, titles show in their original language until midnight.", 20, 84, 12, 400, "onSurfaceVariant", { w: w - 40, lh: 16 });
    y = label(p, "Limits", x, y + 140);
    y = rows(p, x, y, w, [
      { t: "Requests a day", s: "200", end: "go" },
      { t: "Longest text", s: "2,000 characters. A longer one waits for you to ask", end: "go" },
      { t: "On metered connections", s: "Only what you ask for", end: "go" },
    ]);
    y = label(p, "Last 30 days", x, y);
    rows(p, x, y, w, [
      { t: "Home server", s: "412 requests · Qwen3 8B" },
      { t: "OpenRouter", s: "96 requests · Qwen3 8B" },
    ]);
  });
  page("AI privacy", "Privacy and saved text", (p, x, y, w, phone) => {
    y = label(p, "Where text goes", x, y);
    y = rows(p, x, y, w, [
      { lead: "server", t: "Home server", s: "Your network. Nothing goes outside" },
      { lead: "cloud", t: "OpenRouter", s: "Allowed on May 12. Not in use now", end: true },
    ]);
    H.text(
      p,
      "Only the text to translate and its languages are sent. The history is on this device alone: it is not synced and not in backups.",
      x + 4,
      y - 6,
      12,
      400,
      "onSurfaceVariant",
      {
        w: w - 8,
        lh: 16,
      },
    );
    y = label(p, "On this device", x, y + (phone ? 52 : 36));
    rows(p, x, y, w, [
      { t: "Translation history", s: "128 translations", end: "go" },
      { t: "Saved text", s: "3.1 MB, so nothing is translated twice" },
      { t: "Clear saved text", s: "The history stays. Titles are translated again when they show", danger: true },
    ]);
  });
}
