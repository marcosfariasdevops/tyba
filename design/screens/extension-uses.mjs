// What an extension used and may reach, on its page in Settings, and what is asked before it is installed
import { sectionList } from "./sections.mjs";

export function extensionUses(H) {
  const { TINTS, CATS, group, win } = sectionList(H);
  Object.assign(H.I, {
    globe: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM3 12h18M12 3c3 3 3 15 0 18c-3-3-3-15 0-18",
    shield: "M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6z",
    key: "M9 15a4 4 0 1 1 4-4M11 13l9 9M16 18l2-2",
    code: "M8 7l-5 5 5 5M16 7l5 5-5 5",
    read: "M4 5h16v14H4zM7 9h10M7 12h10M7 15h6",
    server: "M4 5h16v6H4zM4 13h16v6H4zM7 8h1M7 16h1",
  });
  const USED = [
    ["globe", "Hidden browser", "Opens pages out of sight and runs its own code on them", "46 pages", "Last today, 14:02"],
    ["shield", "Browser checks", "A site asked for a check, and you passed it in a window", "2 times", "Last yesterday"],
    ["key", "Cookies and sign-in", "Keeps what harbor.example left in the hidden browser", "6 cookies", "On this device only"],
    ["code", "Code before a page loads", "Changes how the page behaves as it starts", "Used", "Last today, 14:02"],
  ];
  const NOT = [
    ["read", "Read what a page receives", "The answers the site's pages get while they are open", "Not used", ""],
  ];
  const row = (p, d, x, y, w, i, n, phone, off) => {
    const [icon, name, about, fact, when] = d;
    const h = phone ? 108 : 76;
    const c = H.box(p, "use/" + name, x, y, w, h, "surfaceContainer", [i ? 6 : 24, i ? 6 : 24, i < n - 1 ? 6 : 24, i < n - 1 ? 6 : 24]);
    H.rect(c, "icon circle", 16, phone ? 14 : 18, 40, 40, off ? "surfaceContainerHighest" : "tertiaryContainer", 20);
    H.icon(c, icon, 24, phone ? 22 : 26, 24, off ? "onSurfaceVariant" : "onTertiaryContainer");
    const tw = phone ? w - 108 : w - 260;
    H.text(c, name, 72, phone ? 10 : 14, 16, 500, "onSurface", { w: tw, lh: 24 });
    H.text(c, about, 72, phone ? 36 : 44, phone ? 12 : 13, 400, "onSurfaceVariant", { w: tw, lh: phone ? 16 : 18 });
    if (phone) H.text(c, [fact, when].filter(Boolean).join(" · "), 72, 82, 12, 600, off ? "onSurfaceVariant" : "onSurface", { w: tw, lh: 16 });
    else {
      H.text(c, fact, w - 196, when ? 18 : 28, 14, 600, off ? "onSurfaceVariant" : "onSurface", { w: 144, lh: 20, align: "right" });
      if (when) H.text(c, when, w - 196, 42, 12, 400, "onSurfaceVariant", { w: 144, lh: 16, align: "right" });
    }
    H.icon(c, "right", w - 36, (h - 24) / 2, 24, "onSurfaceVariant");
    return y + h + 2;
  };
  const head = (p, t, x, y) => H.text(p, t, x, y, 14, 600, "primary", { lh: 20 });
  const lists = (p, x, y, w, phone) => {
    head(p, "What it used, last 30 days", x + 8, y);
    y += 28;
    USED.forEach((d, i) => (y = row(p, d, x, y, w, i, USED.length, phone)));
    y += 14;
    head(p, "It can also, but has not", x + 8, y);
    y += 28;
    NOT.forEach((d, i) => (y = row(p, d, x, y, w, i, NOT.length, phone, true)));
    return y;
  };
  const addresses = (p, x, y, w) => {
    head(p, "Addresses it may reach", x + 8, y);
    y += 28;
    [["harbor.example", "From the extension"], ["img.harbor.example", "From the extension"], ["harbor-mirror.example", "Added by you"]].forEach(([a, from], i) => {
      const c = H.box(p, "address/" + a, x, y, w, 48, "surfaceContainer", [i ? 6 : 24, i ? 6 : 24, i < 2 ? 6 : 24, i < 2 ? 6 : 24]);
      H.text(c, a, 16, 14, 14, 500, "onSurface", { lh: 20 });
      H.text(c, from, w - 176, 16, 12, 400, "onSurfaceVariant", { w: 160, lh: 16, align: "right" });
      y += 50;
    });
    return y;
  };
  const note = (p, x, y, w) => H.text(p, "Tyba shows what the extension asked it to do. It cannot tell why it asked.", x + 8, y, 12, 400, "onSurfaceVariant", { w: w - 16, lh: 16 });
  const avatar = (p, x, y, s) => {
    H.rect(p, "icon", x, y, s, s, H.P[2], 12);
    H.text(p, "H", x, y + s / 2 - 12, 20, 600, "#FFFFFF", { w: s, lh: 24, align: "center" });
  };
  const desktop = (name, x, y) => {
    const [l, m] = win(name, x, y, 3, 360);
    H.srch(l, 8, 8, 344, "Search settings");
    let top = 80;
    CATS.forEach((g, k) => (top = group(l, 8, top, 344, 72, g, TINTS[k], "Sources & extensions")));
    H.icon(m, "back", 24, 24, 24, "onSurface");
    avatar(m, 64, 12, 48);
    H.text(m, "Harbor Comics", 128, 12, 22, 600, "onSurface", { lh: 28 });
    H.text(m, "Version 1.2.0 · from Harbor repository", 128, 42, 13, 400, "onSurfaceVariant", { lh: 18 });
    return m;
  };
  {
    const m = desktop("Extension uses, expanded", 0, 0);
    const y = lists(m, 80, 80, 624, false);
    addresses(m, 80, y + 14, 624);
    note(m, 80, 760, 624);
  }
  {
    const m = desktop("Extension uses, hidden browser, expanded", 1360, 0);
    lists(m, 80, 80, 624, false);
    H.rect(m, "scrim", 0, 0, m.width, m.height, { c: "#000000", o: 0.5 });
    const d = H.box(m, "dialog", 164, 110, 456, 548, "surfaceContainerHigh", 28);
    H.icon(d, "globe", 216, 24, 24, "secondary");
    H.text(d, "Hidden browser", 24, 60, 24, 400, "onSurface", { w: 408, lh: 32, align: "center" });
    H.text(d, "A browser you do not see. The extension opens a page in it and runs its own code there, as if it were you, with the cookies it keeps.", 24, 104, 14, 400, "onSurfaceVariant", { w: 408, lh: 20 });
    head(d, "Pages opened, last 30 days", 24, 184);
    [["harbor.example", "41 pages", "Today, 14:02"], ["harbor-mirror.example", "5 pages", "Yesterday, 21:40"]].forEach(([a, n, t], i) => {
      const c = H.box(d, "site/" + a, 16, 212 + i * 62, 424, 60, "surfaceContainerHighest", [i ? 6 : 16, i ? 6 : 16, i ? 16 : 6, i ? 16 : 6]);
      H.text(c, a, 16, 10, 14, 500, "onSurface", { lh: 20 });
      H.text(c, t, 16, 32, 12, 400, "onSurfaceVariant", { lh: 16 });
      H.text(c, n, 264, 20, 14, 600, "onSurface", { w: 144, lh: 20, align: "right" });
    });
    H.text(d, "Only the addresses of this extension open there. Your own browser and its passwords are never used.", 24, 352, 14, 400, "onSurfaceVariant", { w: 408, lh: 20 });
    H.btn(d, "Clear cookies and sign-in", 24, 420, 408, 40, "secondaryContainer", "onSecondaryContainer");
    H.btn(d, "Close", 336, 488, 96, 40, "surfaceContainerHigh", "primary");
  }
  {
    const f = H.sc("Extension uses, compact", 0, 900);
    f.resize(390, 1120);
    H.icon(f, "back", 16, 28, 24, "onSurface");
    avatar(f, 56, 16, 48);
    H.text(f, "Harbor Comics", 120, 16, 22, 600, "onSurface", { lh: 28 });
    H.text(f, "Version 1.2.0", 120, 46, 13, 400, "onSurfaceVariant", { lh: 18 });
    const y = lists(f, 16, 88, 358, true);
    const z = addresses(f, 16, y + 14, 358);
    note(f, 16, z + 10, 358);
  }
  {
    const f = H.sc("Extension install approval, compact", 450, 900);
    H.rect(f, "scrim", 0, 0, 390, 844, { c: "#000000", o: 0.5 });
    const d = H.box(f, "dialog", 24, 156, 342, 520, "surfaceContainerHigh", 28);
    H.icon(d, "puzzle", 159, 24, 24, "secondary");
    H.text(d, "Install Harbor Comics?", 24, 60, 24, 400, "onSurface", { w: 294, lh: 32, align: "center" });
    head(d, "It may reach", 24, 112);
    H.text(d, "harbor.example\nimg.harbor.example", 24, 140, 14, 400, "onSurface", { w: 294, lh: 22 });
    head(d, "It uses a hidden browser", 24, 204);
    [["globe", "Opens pages out of sight and runs its own code on them"], ["key", "Keeps cookies and sign-in of those addresses on this device"], ["read", "May read what those pages receive"]].forEach(([i, t], k) => {
      H.icon(d, i, 24, 240 + k * 56, 24, "onSurfaceVariant");
      H.text(d, t, 64, 236 + k * 56, 14, 400, "onSurfaceVariant", { w: 254, lh: 20 });
    });
    H.text(d, "You can see what it did on its page in Settings.", 24, 412, 12, 400, "onSurfaceVariant", { w: 294, lh: 16 });
    H.btn(d, "Cancel", 118, 456, 88, 40, "surfaceContainerHigh", "primary");
    H.btn(d, "Install", 222, 456, 96, 40, "primary", "onPrimary");
  }
}
