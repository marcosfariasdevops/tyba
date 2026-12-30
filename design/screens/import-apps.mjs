// Importing another app's file: Settings > Backup, the dialog's preview, progress and report, what still waits for a source, and the introduction's way in
import { sectionList } from "./sections.mjs";

const APP = "NewPipe";
const KINDS = [
  ["subs", "Subscriptions", "132 channels · 4 groups", "120 imported · 10 already here · 2 not imported"],
  ["list", "Playlists", "210 items · 6 playlists", "180 imported · 30 not imported"],
  ["clock", "History", "1204 watched items", "1204 imported"],
  ["play", "Progress", "310 started items", "308 imported · 2 not imported"],
];
const NEEDS = [
  ["media.ccc.example", "26 entries"],
  ["peertube.example", "6 entries"],
];
const LEFT = [
  ["Rebuilding a computer from 1987", "Playlists · No extension for its site"],
  ["Signals from the pier", "Playlists · No extension for its site"],
  ["Trail report: the Alps", "Progress · The extension does not recognise its link"],
];

export function importApps(H) {
  const { TINTS, CATS, group, win } = sectionList(H);
  Object.assign(H.I, {
    devices: "M3 5h16v3M3 5v11h9M2 19h10M15 10h7v10h-7z",
    restore: "M5 8a8 8 0 1 1-1 6M4 3v5h5M12 8v5l3 2",
    comic: "M4 4h16v16H4zM4 11h16M13 4v7M9 11v9",
    mic: "M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0zM5 11a7 7 0 0 0 14 0M12 18v3",
    apps: "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM16.500 13v7M13 16.500h7",
  });
  const corners = (i, n) => [i ? 4 : 20, i ? 4 : 20, i < n - 1 ? 4 : 20, i < n - 1 ? 4 : 20];
  const head = (p, t, x, y) => H.text(p, t, x, y, 14, 600, "primary", { lh: 20 });
  const outlined = (p, label, x, y, w) => {
    const b = H.btn(p, label, x, y, w, 40, null, "primary");
    b.strokes = [{ strokeColor: H.hex("outline"), strokeOpacity: 1, strokeWidth: 1, strokeAlignment: "inner", strokeStyle: "solid" }];
    b.token = { strokeColor: "color.outline" };
  };
  const wave = (p, x, y, w, v) => {
    H.rect(p, "progress track", x, y, w, 4, "secondaryContainer", 2);
    H.rect(p, "progress", x + w * v, y, w * 0.4, 4, "primary", 2);
  };

  // ---- the page: the new row between Restore backup and Automatic backup, and what a finished import still waits for
  const page = (p, x, y, w, waiting) => {
    if (waiting) {
      const phone = w < 500;
      const c = H.box(p, "waiting import", x, y, w, phone ? 148 : 108, "secondaryContainer", 20);
      H.icon(c, "puzzle", 20, 20, 24, "onSecondaryContainer");
      H.text(c, `32 entries of the ${APP} file wait for a source`, 60, 16, 16, 500, "onSecondaryContainer", { w: w - 80, lh: 24 });
      if (!phone) H.text(c, "Install an extension for their sites, then try again", 60, 40, 14, 400, "onSecondaryContainer", { w: w - 80, lh: 20 });
      H.btn(c, "Dismiss", w - 228, phone ? 96 : 60, 88, 40, null, "onSecondaryContainer");
      H.btn(c, "See the report", w - 144, phone ? 96 : 60, 128, 40, "primary", "onPrimary");
      y += (phone ? 148 : 108) + 16;
    }
    const rows = [
      ["Create backup", "Pick what goes in the file: titles, history, playlists, extensions and settings", "Back up"],
      ["Restore backup", "Pick a backup file, then what to restore from it", "Choose file"],
      ["Import from another app", "NewPipe, FreeTube, YouTube Takeout, Mihon or OPML. See what a file holds before it is added", "Choose file"],
      ["Automatic backup", "Off. Choose a folder to keep recent backups in it.", "Choose folder"],
      ["Sections of automatic backups", "What each automatic backup holds", "Choose"],
    ];
    rows.forEach(([t, s, a], i) => {
      const bw = a.length * 7.4 + 48,
        tw = w - 40 - bw - 16,
        lines = Math.ceil((s.length * 6.9) / tw),
        two = t.length * 8.4 > tw,
        h = 32 + (two ? 48 : 24) + lines * 20;
      const c = H.box(p, "setting/" + t, x, y, w, h, "surfaceContainer", corners(i, rows.length));
      H.text(c, t, 20, 16, 16, 500, "onSurface", { w: tw, lh: 24 });
      H.text(c, s, 20, 16 + (two ? 48 : 24), 14, 400, "onSurfaceVariant", { w: tw, lh: 20 });
      outlined(c, a, w - bw - 20, (h - 40) / 2, bw);
      y += h + 2;
    });
  };
  const phonePage = (name, x, waiting) => {
    const f = H.sc(name, x, 900);
    H.icon(f, "back", 16, 28, 24, "onSurface");
    H.text(f, "Backup", 56, 24, 22, 600, "onSurface", { lh: 32 });
    page(f, 16, 80, 358, waiting);
    H.nav(f, true, 3);
    return f;
  };
  const deskPage = (name, x, waiting) => {
    const [l, m] = win(name, x, 0, 3, 360);
    H.srch(l, 8, 8, 344, "Search settings");
    let top = 80;
    CATS.forEach((g, k) => k && (top = group(l, 8, top, 344, 72, g, TINTS[k], "Devices, sync & backup")));
    H.icon(m, "back", 24, 28, 24, "onSurface");
    H.text(m, "Backup", 64, 24, 22, 600, "onSurface", { lh: 32 });
    page(m, 44, 80, 720, waiting);
    return m.parent;
  };

  // ---- the dialog: Material's custom-content dialog on a wide window, a sheet on a compact one, as the Mihon import
  const dialog = (f, phone, title, action) => {
    H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.5 });
    const w = phone ? 390 : 560,
      h = phone ? 780 : 560,
      d = H.box(f, "import dialog", phone ? 0 : (f.width - w) / 2, phone ? 64 : 120, w, h, phone ? "surfaceContainerLow" : "surfaceContainerHigh", phone ? [28, 28, 0, 0] : 28);
    d.clipContent = true;
    let y = 0;
    if (phone) {
      H.rect(d, "drag handle", w / 2 - 16, 16, 32, 4, "onSurfaceVariant", 2);
      y = 32;
    }
    H.icon(d, "x", 20, y + 20, 24, action === "Cancel" ? "outline" : "onSurface");
    H.text(d, title, 60, y + 18, 22, 500, "onSurface", { lh: 28 });
    const aw = 88;
    if (action === "Cancel") H.btn(d, action, w - aw - 8, y + 12, aw, 40, null, "primary");
    else H.btn(d, action, w - aw - 16, y + 12, aw, 40, "primary", "onPrimary");
    y += 64;
    H.rect(d, "divider", 0, y, w, 1, "outlineVariant");
    return [d, w, y];
  };
  const checkbox = (c, x, y, dim) => {
    const b = H.rect(c, "checkbox", x, y, 18, 18, dim ? "outline" : "primary", 2);
    H.icon(c, "check", x, y, 18, dim ? "surface" : "onPrimary");
    return b;
  };
  const kinds = (d, w, y, field, dim) => {
    KINDS.forEach((k, i) => {
      const long = field === 3 && w < 500 && k[field].length > 40,
        h = long ? 88 : 68,
        c = H.box(d, "kind/" + k[1], 16, y, w - 32, h, "surfaceContainerHighest", corners(i, KINDS.length));
      if (field === 2) checkbox(c, 20, 25, dim);
      else H.icon(c, k[0], 16, h / 2 - 12, 24, "primary");
      H.text(c, k[1], 56, 12, 16, 500, dim ? "onSurfaceVariant" : "onSurface", { lh: 24 });
      H.text(c, k[field], 56, 36, 14, 400, "onSurfaceVariant", { w: w - 104, lh: 20 });
      y += h + 2;
    });
    return y + 14;
  };
  const sites = (d, w, y) => {
    NEEDS.forEach(([host, n], i) => {
      const c = H.box(d, "site/" + host, 16, y, w - 32, 52, "surfaceContainerHighest", corners(i, NEEDS.length));
      H.icon(c, "puzzle", 16, 14, 24, "onSurfaceVariant");
      H.text(c, host, 56, 14, 16, 400, "onSurface", { lh: 24 });
      H.text(c, n, w - 152, 16, 14, 400, "onSurfaceVariant", { w: 104, lh: 20, align: "right" });
      y += 54;
    });
    return y + 10;
  };
  const note = (d, t, w, y, lines = Math.ceil((t.length * 6.6) / (w - 40))) => {
    H.text(d, t, 20, y, 14, 400, "onSurfaceVariant", { w: w - 40, lh: 20 });
    return y + lines * 20 + 12;
  };
  const preview = (f, phone, state) => {
    const [d, w, top] = dialog(f, phone, `Import from ${APP}`, state === "importing" ? "Cancel" : "Import");
    let y = top + 16;
    if (state === "importing") wave(d, 0, top, w, 0.3);
    if (state === "failed") {
      H.text(d, "Failed: database is locked", 20, y, 14, 400, "error", { lh: 20 });
      y += 32;
    }
    y = note(d, "What is here stays: the file is added to it, and importing it twice changes nothing.", w, y);
    head(d, "What to import", 20, y);
    y = kinds(d, w, y + 28, 2, state === "importing");
    head(d, "Sources needed", 20, y);
    y = note(d, "No installed extension opens these sites. Import the rest now, and try these again once one is installed.", w, y + 24);
    y = sites(d, w, y);
    H.text(d, "3 rows of the file could not be read", 20, y, 14, 400, "onSurfaceVariant", { lh: 20 });
  };
  const report = (f, phone) => {
    const [d, w, top] = dialog(f, phone, `${APP} import`, "Done");
    let y = kinds(d, w, top + 16, 3);
    head(d, "Sources needed", 20, y);
    y = note(d, "32 entries wait for an extension that opens their site. Install one, then try again.", w, y + 24);
    y = sites(d, w, y);
    H.btn(d, "Try again", w - 128, y, 112, 40, "secondaryContainer", "onSecondaryContainer");
    outlined(d, "Find extensions", w - 280, y, 144);
    y += 56;
    head(d, "Not imported (34)", 20, y);
    y += 28;
    LEFT.forEach(([t, why], i) => {
      const c = H.box(d, "left out/" + t, 16, y, w - 32, 64, "surfaceContainerHighest", corners(i, LEFT.length + 1));
      H.text(c, t, 20, 10, 16, 400, "onSurface", { lh: 24 });
      H.text(c, why, 20, 34, 14, 400, "onSurfaceVariant", { lh: 20 });
      y += 66;
    });
  };

  deskPage("Import from another app, Backup page, expanded", 0);
  phonePage("Import from another app, Backup page, compact", 0);
  [["preview"], ["importing"], ["failed"]].forEach(([state], i) => {
    preview(deskPage(`Import from another app, ${state}, expanded`, 1360 * (i + 1)), false, state);
    preview(phonePage(`Import from another app, ${state}, compact`, 450 * (i + 1)), true, state);
  });
  report(deskPage("Import from another app, report, expanded", 1360 * 4), false);
  report(phonePage("Import from another app, report, compact", 450 * 4), true);
  deskPage("Import from another app, entries waiting, expanded", 1360 * 5, true);
  phonePage("Import from another app, entries waiting, compact", 450 * 5, true);

  // ---- the introduction's step for what the user already has
  const BRING = [
    ["devices", "Pair with another device", "Phone, tablet or computer"],
    ["restore", "Restore a Tyba backup", "Choose the file and what to bring from it"],
    ["comic", "Import from Mihon", "Works, categories and progress"],
    ["apps", "Import from another app", "NewPipe, FreeTube or YouTube Takeout"],
    ["mic", "Import podcasts", "An OPML file from another app"],
  ];
  const bring = (phone) => {
    const name = `Import from another app, introduction, ${phone ? "compact" : "expanded"}`;
    const f = phone ? H.sc(name, 450 * 6, 900) : H.box(null, name, 1360 * 6, 0, 1280, 800, "surfaceContainerLow");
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
      const ok = icon === "apps";
      const words = ok ? "Imported 1812, already here 10, not imported 34" : s,
        h2 = words.length * 6.6 > w - 2 * m - 112 ? 92 : 80;
      const b = H.box(p, "shortcut/" + t, m, y, w - 2 * m, h2, "surfaceContainer", corners(i, BRING.length));
      H.rect(b, "icon circle", 16, 20, 40, 40, ok ? "primary" : "primaryContainer", 20);
      H.icon(b, ok ? "check" : icon, 24, 28, 24, ok ? "onPrimary" : "onPrimaryContainer");
      H.text(b, t, 72, 14, 16, 500, "onSurface", { lh: 24 });
      H.text(b, words, 72, 40, 14, 400, ok ? "primary" : "onSurfaceVariant", { w: w - 2 * m - 112, lh: 20 });
      H.icon(b, "right", w - 2 * m - 36, 28, 24, "onSurfaceVariant");
      y += h2 + 2;
    });
    H.text(p, "Each option opens its own screen and comes back here.", m, y + 12, 14, 400, "onSurfaceVariant", { w: w - 2 * m, lh: 20 });
    if (phone) {
      const bar = H.box(p, "actions", 0, 756, 390, 88, "surfaceContainer");
      H.btn(bar, "Continue", 16, 16, 358, 56, "primary", "onPrimary");
    } else H.btn(p, "Continue", w - m - 160, h - 64, 160, 48, "primary", "onPrimary");
  };
  bring(false);
  bring(true);
}
