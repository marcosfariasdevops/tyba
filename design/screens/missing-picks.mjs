// Approved: a saved view offers to drop the picks that are gone from this device, asking first which of them
export function missingPicks(H) {
  Object.assign(H.I, {
    warn: "M12 4L2.500 20h19zM12 10v5M12 17.500v.1",
    del: "M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13",
    filter: "M4 7h16M7 12h10M10 17h4",
  });
  const VIEW = "Morning";
  // a text button that ends at `end`; returns where it starts
  const text = (p, label, end, y, color = "primary", icon) => {
    const w = Math.round(label.length * 7.3 + (icon ? 54 : 24));
    H.btn(p, label, end - w, y, w, 40, null, color, icon);
    return end - w;
  };
  const tabs = (p, x, y) => {
    H.rad(H.btn(p, "Recent", x, y, 84, 40, "primary", "onPrimary"), 20);
    H.rad(H.btn(p, "Inbox", x + 86, y, 80, 40, "surfaceContainerHigh", "onSurfaceVariant"), [8, 20, 20, 8]);
  };
  const media = (p, x, y, w) => {
    const r = H.row(p, "media chips", x, y, w, 32, true);
    ["All", "Videos", "Music", "Podcasts"].forEach((l, i) => H.chip(r, l, i ? undefined : "in"));
  };
  const applied = (p, x, y, w) => {
    const r = H.row(p, "applied filters", x, y, w, 32, true);
    [VIEW, "Podcasts", "Videos"].forEach((l) => H.chip(r, l, "in", "x"));
  };
  const notice = (p, x, y) => {
    const t = "Not here any more: News, Sports";
    H.icon(p, "warn", x, y + 11, 18, "onSurfaceVariant");
    H.text(p, t, x + 26, y + 12, 12, 400, "onSurfaceVariant", { lh: 16 });
    text(p, "Remove", x + 26 + Math.round(t.length * 5.7) + 84, y);
  };
  const items = [0, 5, 3, 9, 11, 7, 15, 14].map((i) => H.D[i].slice(0, 7));
  const phone = (name, x, y) => {
    const f = H.sc(name, x, y);
    H.rect(f, "app bar", 0, 0, 390, 76, "surfaceContainer");
    tabs(f, 16, 24);
    H.tools(f, 374, 32, ["search", "subs", "more"]);
    media(f, 16, 84, 318);
    H.icon(f, "filter", 350, 88, 24, "onSurface");
    applied(f, 16, 132, 360);
    notice(f, 16, 168);
    H.flow(f, 16, 216, 358, 12, 130, 720, items);
    H.nav(f, true, 0);
    return f;
  };
  const wide = (name, x, y) => {
    const [f, m] = H.sx(name, x, y, 0);
    tabs(m, 24, 24);
    media(m, 206, 28, 500);
    H.tools(m, 1168, 32, ["search", "filter", "subs", "more"]);
    applied(m, 24, 80, 600);
    notice(m, 24, 116);
    H.flow(m, 24, 164, 1128, 16, 170, 780, items);
    return f;
  };
  const confirm = (f, w, lines) => {
    const h = 72 + lines * 20 + 12 + 120 + 24 + 60;
    H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.6 });
    const d = H.box(f, "dialog", Math.round((f.width - w) / 2), Math.round((f.height - h) / 2), w, h, "surfaceContainerHigh", 28);
    H.text(d, `Remove from “${VIEW}”?`, 24, 24, 24, 500, "onSurface", { w: w - 48, lh: 32 });
    H.text(d, "The checked filters leave the view, on your synced devices too. Uncheck what another device still has.", 24, 72, 14, 400, "onSurfaceVariant", { w: w - 48, lh: 20 });
    [
      ["News", "Group · hidden"],
      ["Sports", "Category · hidden"],
    ].forEach(([name, was], i) => {
      const y = 84 + lines * 20 + i * 60;
      H.icon(H.box(d, "checkbox", 27, y + 19, 18, 18, "primary", 2), "check", 1, 1, 16, "onPrimary");
      H.text(d, name, 64, y + 8, 16, 400, "onSurface", { lh: 24 });
      H.text(d, was, 64, y + 32, 14, 400, "onSurfaceVariant", { lh: 20 });
    });
    text(d, "Cancel", text(d, "Remove", w - 16, h - 60, "error", "del") - 8, h - 60);
  };
  phone("Missing picks 1 Notice · compact", 0, 0);
  confirm(phone("Missing picks 2 Confirm · compact", 450, 0), 342, 3);
  wide("Missing picks 1 Notice · expanded", 0, 920);
  confirm(wide("Missing picks 2 Confirm · expanded", 1340, 920), 480, 2);
}
