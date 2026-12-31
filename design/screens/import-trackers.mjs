// Importing the lists of a tracking service, once: Settings > Backup, the choice of service and way, the reading, the preview, the report and what can stop it
import { sectionList } from "./sections.mjs";

const USER = "marina";
const WAYS = [
  ["AniList", `Signed in as ${USER}`],
  ["MyAnimeList", "Connect it first", "The list you export on its site"],
];
const KINDS = [
  ["series", "Series", 214, "12 already here · 202 to link"],
  ["comic", "Comics", 86, "4 already here · 82 to link"],
];

export function importTrackers(H) {
  const { TINTS, CATS, group, win } = sectionList(H);
  Object.assign(H.I, {
    devices: "M3 5h16v3M3 5v11h9M2 19h10M15 10h7v10h-7z",
    restore: "M5 8a8 8 0 1 1-1 6M4 3v5h5M12 8v5l3 2",
    mic: "M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0zM5 11a7 7 0 0 0 14 0M12 18v3",
    apps: "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM16.500 13v7M13 16.500h7",
    person: "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 20c1-4 4-5.500 8-5.500s7 1.500 8 5.500z",
    file: "M6 3h8l4 4v14H6zM14 3v5h4M9 13h6M9 17h6",
    checklist: "M3 7l2 2 3-4M3 16l2 2 3-4M11 7h10M11 16h10",
  });
  const corners = (i, n) => [i ? 4 : 20, i ? 4 : 20, i < n - 1 ? 4 : 20, i < n - 1 ? 4 : 20];
  const head = (p, t, x, y) => H.text(p, t, x, y, 14, 600, "primary", { lh: 20 });
  const lines = (t, w, em = 6.7) => Math.ceil((t.length * em) / w);
  const outlined = (p, label, x, y, w) => {
    const b = H.btn(p, label, x, y, w, 40, null, "primary");
    b.strokes = [{ strokeColor: H.hex("outline"), strokeOpacity: 1, strokeWidth: 1, strokeAlignment: "inner", strokeStyle: "solid" }];
    b.token = { strokeColor: "color.outline" };
  };

  // ---- a page of Settings: rows with one action each
  const setting = (p, x, y, w, rows) => {
    rows.forEach(([t, s, a], i) => {
      const bw = a.length * 7.4 + 48,
        tw = w - 40 - bw - 16,
        two = t.length * 8.2 > tw,
        h = 32 + (two ? 48 : 24) + lines(s, tw, 6.9) * 20;
      const c = H.box(p, "setting/" + t, x, y, w, h, "surfaceContainer", corners(i, rows.length));
      H.text(c, t, 20, 16, 16, 500, "onSurface", { w: tw, lh: 24 });
      H.text(c, s, 20, 16 + (two ? 48 : 24), 14, 400, "onSurfaceVariant", { w: tw, lh: 20 });
      outlined(c, a, w - bw - 20, (h - 40) / 2, bw);
      y += h + 2;
    });
    return y;
  };
  const backup = (p, x, y, w) =>
    setting(p, x, y, w, [
      ["Create backup", "Pick what goes in the file: titles, history, playlists, extensions and settings", "Back up"],
      ["Restore backup", "Pick a backup file, then what to restore from it", "Choose file"],
      ["Import from another app", "NewPipe, FreeTube, YouTube Takeout, Mihon or OPML. See what a file holds before it is added", "Choose file"],
      ["Import from a tracking service", "Your AniList or MyAnimeList lists, from your account, or a MyAnimeList file", "Import"],
      ["Automatic backup", "Off. Choose a folder to keep recent backups in it.", "Choose folder"],
    ]);
  const trackers = (p, x, y, w) => {
    const t = "Tyba sends the status, score, progress and dates of the works you link. It reads your lists only when you import them.";
    H.text(p, t, x + 4, y, 14, 400, "onSurfaceVariant", { w: w - 8, lh: 20 });
    y += lines(t, w - 8) * 20 + 16;
    y = setting(p, x, y, w, [
      ["AniList", `Signed in as ${USER}`, "Disconnect"],
      ["Import your AniList lists", "Read once, now", "Import"],
    ]);
    setting(p, x, y + 14, w, [["MyAnimeList", "Needs your own Client ID, made once", "Connect"]]);
  };
  const phonePage = (name, x, title, body, tab = 3) => {
    const f = H.sc(name, x, 900);
    H.icon(f, "back", 16, 28, 24, "onSurface");
    H.text(f, title, 56, 24, 22, 600, "onSurface", { lh: 32 });
    body(f, 16, 80, 358);
    H.nav(f, true, tab);
    return f;
  };
  const deskPage = (name, x, title, body, sel) => {
    const [l, m] = win(name, x, 0, 3, 360);
    H.srch(l, 8, 8, 344, "Search settings");
    let top = 80;
    CATS.forEach((g, k) => k && (top = group(l, 8, top, 344, 72, g, TINTS[k], sel)));
    H.icon(m, "back", 24, 28, 24, "onSurface");
    H.text(m, title, 64, 24, 22, 600, "onSurface", { lh: 32 });
    body(m, 44, 80, 720);
    return m.parent;
  };

  // ---- the dialog of the other imports: custom content on a wide window, a sheet on a compact one
  const dialog = (f, phone, h, title, action) => {
    H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.5 });
    const w = phone ? 390 : 560,
      d = H.box(f, "import dialog", phone ? 0 : (f.width - w) / 2, phone ? f.height - h - 32 : (f.height - h) / 2, w, phone ? h + 32 : h, phone ? "surfaceContainerLow" : "surfaceContainerHigh", phone ? [28, 28, 0, 0] : 28);
    d.clipContent = true;
    let y = 0;
    if (phone) {
      H.rect(d, "drag handle", w / 2 - 16, 16, 32, 4, "onSurfaceVariant", 2);
      y = 32;
    }
    H.icon(d, "x", 20, y + 20, 24, "onSurface");
    H.text(d, title, 60, y + 18, 22, 500, "onSurface", { lh: 28 });
    if (action === "Cancel") H.btn(d, action, w - 96, y + 12, 88, 40, null, "primary");
    else if (action) H.btn(d, action, w - 104, y + 12, 88, 40, "primary", "onPrimary");
    y += 64;
    H.rect(d, "divider", 0, y, w, 1, "outlineVariant");
    return [d, w, y];
  };
  const note = (d, t, w, y, color = "onSurfaceVariant") => {
    H.text(d, t, 20, y, 14, 400, color, { w: w - 40, lh: 20 });
    return y + lines(t, w - 40) * 20 + 12;
  };
  const wave = (d, w, y) => {
    H.rect(d, "progress track", 0, y, w, 4, "secondaryContainer", 2);
    H.rect(d, "progress", w * 0.3, y, w * 0.4, 4, "primary", 2);
  };
  const buttons = (d, w, y, second, first) => {
    const fw = first.length * 7.4 + 48,
      sw = second.length * 7.4 + 48;
    H.btn(d, first, w - fw - 16, y, fw, 40, "primary", "onPrimary");
    outlined(d, second, w - fw - sw - 24, y, sw);
  };
  const tiles = (d, w, y, rows, below, check, dim) => {
    rows.forEach((k, i) => {
      const c = H.box(d, "kind/" + k[1], 16, y, w - 32, 68, "surfaceContainerHighest", corners(i, rows.length));
      if (check) {
        H.rect(c, "checkbox", 20, 25, 18, 18, dim ? "outline" : "primary", 2);
        H.icon(c, "check", 20, 25, 18, dim ? "surface" : "onPrimary");
      } else H.icon(c, k[0], 16, 22, 24, "primary");
      H.text(c, k[1], 56, 12, 16, 500, dim ? "onSurfaceVariant" : "onSurface", { lh: 24 });
      H.text(c, below(k, i), 56, 36, 14, 400, "onSurfaceVariant", { w: w - 104, lh: 20 });
      y += 70;
    });
    return y + 14;
  };

  const STATES = {
    choose(f, phone) {
      const [d, w, top] = dialog(f, phone, phone ? 470 : 430, "Import your lists");
      let y = note(d, "The import reads your lists once and sends nothing. It is not a sync: what changes there later does not come by itself.", w, top + 16);
      WAYS.forEach(([name, account, file]) => {
        head(d, name, 20, y);
        y += 28;
        const ways = [["person", "From your account", account]];
        if (file) ways.push(["file", "From a file", file]);
        ways.forEach(([icon, t, s], i) => {
          const c = H.box(d, `${name}/${t}`, 16, y, w - 32, 68, "surfaceContainerHighest", corners(i, ways.length));
          H.icon(c, icon, 16, 22, 24, "primary");
          H.text(c, t, 56, 12, 16, 500, "onSurface", { lh: 24 });
          H.text(c, s, 56, 36, 14, 400, "onSurfaceVariant", { lh: 20 });
          H.icon(c, "right", w - 32 - 40, 22, 24, "onSurfaceVariant");
          y += 70;
        });
        y += 14;
      });
    },
    "not connected"(f, phone) {
      const [d, w, top] = dialog(f, phone, phone ? 332 : 292, "Import from MyAnimeList");
      H.text(d, "Connect MyAnimeList to read your lists", 20, top + 20, 16, 500, "onSurface", { w: w - 40, lh: 24 });
      let y = note(d, "The first time takes an ID of your own, made on its site. Tyba shows how, then comes back here.", w, top + 52);
      y = note(d, "While it is connected, Tyba also sends it the works you link. You can disconnect it after the import. A file needs no account.", w, y);
      buttons(d, w, y + 8, "Use a file", "Connect");
    },
    reading(f, phone) {
      const [d, w, top] = dialog(f, phone, 292, "Import from AniList", "Cancel");
      wave(d, w, top);
      const y = note(d, `Reading the lists of ${USER}. Nothing is added yet.`, w, top + 20);
      tiles(d, w, y, KINDS, (k, i) => (i ? "Next" : "150 works read"));
    },
    preview(f, phone, busy) {
      const [d, w, top] = dialog(f, phone, phone ? 424 : 404, "Import from AniList", busy ? "Cancel" : "Import");
      if (busy) wave(d, w, top);
      let y = note(d, "What is here stays: the lists are added to it, and importing them twice changes nothing.", w, top + 16);
      head(d, `From the account of ${USER}`, 20, y);
      y = tiles(d, w, y + 28, KINDS, (k) => `${k[2]} works`, true, busy);
      head(d, "What comes with each work", 20, y);
      note(d, "Status, score, progress, dates, times repeated and your notes", w, y + 24);
    },
    importing: (f, phone) => STATES.preview(f, phone, true),
    report(f, phone) {
      const [d, w, top] = dialog(f, phone, phone ? 392 : 372, "AniList import", "Done");
      let y = tiles(d, w, top + 16, KINDS, (k) => k[3]);
      head(d, "To link", 20, y);
      y = note(d, "284 works have no source yet. They wait in Library, with their status, score, progress and dates. 190 were found in your extensions.", w, y + 24);
      H.btn(d, "Open To link", w - 160, y, 144, 40, "secondaryContainer", "onSecondaryContainer");
      outlined(d, "Find extensions", w - 312, y, 144);
    },
    failed(f, phone) {
      const [d, w, top] = dialog(f, phone, phone ? 212 : 192, "Import from MyAnimeList");
      const y = note(d, "MyAnimeList did not answer, so its lists could not be read. Nothing was added.", w, top + 20, "error");
      buttons(d, w, y + 8, "Use a file", "Try again");
    },
    "signed out"(f, phone) {
      const [d, w, top] = dialog(f, phone, phone ? 212 : 192, "Import from MyAnimeList");
      const y = note(d, "MyAnimeList signed Tyba out, so its lists could not be read. Nothing was added.", w, top + 20, "error");
      buttons(d, w, y + 8, "Use a file", "Connect again");
    },
  };

  const name = (state, size) => `Import from a tracking service, ${state}, ${size}`;
  const BACKUP = "Devices, sync & backup";
  deskPage(name("Backup page", "expanded"), 0, "Backup", backup, BACKUP);
  phonePage(name("Backup page", "compact"), 0, "Backup", backup);
  Object.keys(STATES).forEach((s, i) => {
    STATES[s](deskPage(name(s, "expanded"), 1360 * (i + 1), "Backup", backup, BACKUP), false);
    STATES[s](phonePage(name(s, "compact"), 450 * (i + 1), "Backup", backup), true);
  });
  const n = Object.keys(STATES).length + 1;
  deskPage(name("Trackers page", "expanded"), 1360 * n, "Trackers", trackers, "Integrations & trackers");
  phonePage(name("Trackers page", "compact"), 450 * n, "Trackers", trackers);

  // ---- the introduction's step for what the user already has
  const BRING = [
    ["devices", "Pair with another device", "Phone, tablet or computer"],
    ["restore", "Restore a Tyba backup", "Choose the file and what to bring from it"],
    ["comic", "Import from Mihon", "Works, categories and progress"],
    ["checklist", "Import from a tracking service", "Your AniList or MyAnimeList lists"],
    ["apps", "Import from another app", "NewPipe, FreeTube or YouTube Takeout"],
    ["mic", "Import podcasts", "An OPML file from another app"],
  ];
  const bring = (phone) => {
    const f = phone ? H.sc(name("introduction", "compact"), 450 * (n + 1), 900) : H.box(null, name("introduction", "expanded"), 1360 * (n + 1), 0, 1280, 800, "surfaceContainerLow");
    const w = phone ? 390 : 720,
      h = phone ? 844 : 736,
      p = phone ? f : H.box(f, "first-run pane", 280, 32, w, h, "surface", 28),
      m = phone ? 16 : 40;
    H.icon(p, "back", m, 20, 24, "onSurface");
    for (let i = 0; i < 4; i++) H.rect(p, "step " + (i + 1), w / 2 - 62 + i * 32, 30, 28, 4, i < 3 ? "primary" : "surfaceContainerHighest", 2);
    H.btn(p, "Skip", w - 72, 12, 64, 40, null, "primary");
    H.text(p, "Already have a collection?", m, 72, 28, 600, "onSurface", { lh: 36 });
    H.text(p, "Bring what you use today. Everything here is optional.", m, 114, 14, 400, "onSurfaceVariant", { w: w - 2 * m, lh: 20 });
    let y = 152;
    BRING.forEach(([icon, t, s], i) => {
      const h2 = lines(s, w - 2 * m - 112, 7) > 1 ? 92 : 80;
      const b = H.box(p, "shortcut/" + t, m, y, w - 2 * m, h2, "surfaceContainer", corners(i, BRING.length));
      H.rect(b, "icon circle", 16, 20, 40, 40, "primaryContainer", 20);
      H.icon(b, icon, 24, 28, 24, "onPrimaryContainer");
      H.text(b, t, 72, 14, 16, 500, "onSurface", { lh: 24 });
      H.text(b, s, 72, 40, 14, 400, "onSurfaceVariant", { w: w - 2 * m - 112, lh: 20 });
      H.icon(b, "right", w - 2 * m - 36, 28, 24, "onSurfaceVariant");
      y += h2 + 2;
    });
    if (phone) {
      const bar = H.box(p, "actions", 0, 756, 390, 88, "surfaceContainer");
      H.btn(bar, "Continue", 16, 16, 358, 56, "primary", "onPrimary");
    } else H.btn(p, "Continue", w - m - 160, h - 64, 160, 48, "primary", "onPrimary");
  };
  bring(false);
  bring(true);
}
