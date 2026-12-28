// The pieces the AI pages share: rows, fields, dialogs, menus and what says that AI translated a text (milestone 50)
import { sectionList } from "./sections.mjs";

const ICONS = {
  chip: "M7 7h10v10H7zM10 3v4M14 3v4M10 17v4M14 17v4M3 10h4M3 14h4M17 10h4M17 14h4",
  server: "M4 5h16v6H4zM4 13h16v6H4zM8 8v.1M8 16v.1",
  cloud: "M7 18a4 4 0 0 1-.5-8A6 6 0 0 1 18 9.500a4.300 4.300 0 0 1-.5 8.500z",
  phone: "M7 3h10v18H7zM11 18h2",
  warn: "M12 4l9 16H3zM12 10v5M12 17.500v.1",
  trash: "M5 7h14M10 4h4M7 7l1 13h8l1-13M10 11v5M14 11v5",
  key: "M9 11a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 12l8-8M16 8l3 3",
  paste: "M8 5H5v16h14V5h-3M9 3h6v4H9z",
  open: "M13 5h6v6M19 5l-9 9M10 5H5v14h14v-5",
  gauge: "M4 17a8 8 0 1 1 16 0M12 17l4-5",
  saved: "M5 6c0-3 14-3 14 0v12c0 3-14 3-14 0zM5 6c0 3 14 3 14 0M5 12c0 3 14 3 14 0",
  busy: "M12 4a8 8 0 1 1-8 8",
  globe: "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM3 12h18M12 3c3.500 4 3.500 14 0 18M12 3c-3.500 4-3.500 14 0 18",
  swap: "M5 9h13M15 6l3 3-3 3M19 15H6M9 12l-3 3 3 3",
  calendar: "M5 6h14v14H5zM5 10h14M9 4v4M15 4v4",
  edit: "M4 20l1-4L16 5l3 3L8 19zM14 7l3 3",
};
// Roboto's widths in thousandths of the size, to break lines before a frame is drawn
const WIDTHS = Object.fromEntries(
  [
    ["'", 170],
    [",’", 200],
    [";", 210],
    [":ijl", 240],
    [" í", 250],
    ["!.·", 260],
    ["IÍ", 270],
    ["-", 280],
    ["t", 330],
    ["(r•", 340],
    [")f", 350],
    ["/", 410],
    ["?y", 470],
    ["v", 480],
    ["xz", 500],
    ["k", 510],
    ["csç", 520],
    ["eéê", 530],
    ["Laáàâã", 540],
    ["FJhnuúü", 550],
    ["0123456789bdgp", 560],
    ["+EoqóôõöÉ", 570],
    ["S", 590],
    ["TYZ", 600],
    ["#&BR", 620],
    ["KPX", 630],
    ["V", 640],
    ["ACUÁÚ", 650],
    ["D", 660],
    ["…", 670],
    ["G", 680],
    ["OQÓ", 690],
    ["HN", 710],
    ["%", 730],
    ["w", 750],
    ["M", 870],
    ["m", 880],
    ["W", 890],
  ].flatMap(([chars, width]) => [...chars].map((c) => [c, width])),
);
const measure = (s, size) => [...s].reduce((a, c) => a + (WIDTHS[c] ?? 560), 0) * size * 0.001;
export const lines = (s, w, size) => {
  let n = 1,
    x = 0;
  s.split(" ").forEach((word) => {
    const each = measure(word, size);
    if (x && x + size * 0.25 + each > w) {
      n++;
      x = each;
    } else x += (x ? size * 0.25 : 0) + each;
  });
  return n;
};
const cut = (s, w, size) => {
  if (measure(s, size) <= w) return s;
  let t = s;
  while (measure(`${t}…`, size) > w) t = t.slice(0, -1);
  return `${t.trimEnd()}…`;
};

export function aiKit(H) {
  const S = sectionList(H);
  Object.assign(H.I, ICONS);
  const LIGHT = H.theme === "light",
    suffix = LIGHT ? " · light" : "";
  // Settings has AI as its last section about content
  const CATS = S.CATS.map((g, i) => (i === 1 ? [...g, ["chip", "Artificial intelligence", "Translation, providers, history"]] : g));

  const line = (s, c = "outline", w = 1) => {
    s.strokes = [{ strokeColor: H.hex(c), strokeOpacity: 1, strokeWidth: w, strokeAlignment: "inner", strokeStyle: "solid" }];
    s.token = { ...s.token, strokeColor: `color.${c}` };
  };
  // Icons and texts one after the other: [icon, size, colour] or [text, size, weight, colour]
  const inline = (p, name, x, y, h, gap, parts, o = {}) => {
    const b = H.box(p, name, x, y, o.w || 10, h, o.bg || null, o.r);
    Object.assign(b.addFlexLayout(), {
      dir: "row",
      alignItems: "center",
      justifyContent: o.center ? "center" : "start",
      columnGap: gap,
      leftPadding: o.pad ?? 0,
      rightPadding: o.padEnd ?? o.pad ?? 0,
      horizontalSizing: o.w ? "fix" : "auto",
      verticalSizing: "fix",
    });
    b.clipContent = false;
    parts.forEach((d) =>
      b.appendChild(d.length === 3 ? H.icon(null, d[0], 0, 0, d[1], d[2]) : H.text(null, d[0], 0, 0, d[1], d[2], d[3], { lh: Math.round(d[1] * 1.43) })),
    );
    return b;
  };
  const label = (p, t, x, y, tone = "primary") => {
    H.text(p, t, x, y, 14, 600, tone, { lh: 20 });
    return y + 28;
  };

  // Rows of a group of settings. end: "go", "down", "check", "more", a switch, or the text of a value; lead: an icon in a circle, or "on"/"off" for a radio button
  const rows = (p, x, y, w, list) => {
    list.forEach((r, i) => {
      const a = i === 0 ? 16 : 4,
        b = i === list.length - 1 ? 16 : 4,
        left = r.lead ? 72 : 20,
        right = r.end === undefined ? 20 : typeof r.end === "boolean" ? 88 : 60,
        room = w - left - right,
        n = r.s ? lines(r.s, room, 14) : 0,
        h = r.s ? 52 + 20 * n + (r.state ? 24 : 0) : 56,
        c = H.box(p, `setting/${r.t}`, x, y, w, h, r.on ? "secondaryContainer" : "surfaceContainer", r.on ? 16 : [a, a, b, b]),
        fg = r.on ? "onSecondaryContainer" : "onSurface",
        dim = r.on ? "onSecondaryContainer" : "onSurfaceVariant";
      if (r.lead === "on" || r.lead === "off") {
        const o = H.box(c, "radio button", 26, h / 2 - 10, 20, 20, null, 10);
        line(o, r.lead === "on" ? "primary" : "onSurfaceVariant", 2);
        if (r.lead === "on") H.rect(o, "dot", 5, 5, 10, 10, "primary", 5);
      } else if (r.lead) {
        H.rect(c, "icon circle", 16, h / 2 - 20, 40, 40, r.tone === "error" ? "errorContainer" : "surfaceContainerHighest", 20);
        H.icon(c, r.lead, 24, h / 2 - 12, 24, r.tone === "error" ? "onErrorContainer" : "onSurfaceVariant");
      }
      const t = H.text(c, r.t, left, r.s ? 12 : 16, 16, 500, r.danger ? "error" : fg, { lh: 24 });
      const s = r.s && H.text(c, r.s, left, 38, 14, 400, dim, { w: room, lh: 20 });
      if (r.off) [t, s].forEach((e) => e && (e.opacity = 0.5));
      if (r.state)
        inline(c, "state", left, 40 + 20 * n, 20, 6, [
          [r.state[0], 16, r.state[2]],
          [r.state[1], 12, 500, r.state[2]],
        ]);
      if (typeof r.end === "boolean") H.sw(c, w - 72, h / 2 - 16, r.end);
      else if (r.end) H.icon(c, { go: "right" }[r.end] || r.end, w - 44, h / 2 - 12, 24, dim);
      y += h + 2;
    });
    return y + 14;
  };
  // The switch that turns a whole page on, as M3 asks of a page's main setting
  const hero = (p, x, y, w, on, t, s) => {
    const n = lines(s, w - 116, 14),
      h = 56 + 20 * n,
      c = H.box(p, `main switch/${t}`, x, y, w, h, on ? "primaryContainer" : "surfaceContainerHigh", 28);
    H.text(c, t, 24, 14, 18, 600, on ? "onPrimaryContainer" : "onSurface", { lh: 24 });
    H.text(c, s, 24, 40, 14, 400, on ? "onPrimaryContainer" : "onSurfaceVariant", { w: w - 116, lh: 20 });
    H.sw(c, w - 76, h / 2 - 16, on);
    return y + h + 20;
  };
  const TONES = {
    plain: ["surfaceContainerHigh", "onSurface", "onSurfaceVariant", "primary"],
    good: ["secondaryContainer", "onSecondaryContainer", "onSecondaryContainer", "onSecondaryContainer"],
    error: ["errorContainer", "onErrorContainer", "onErrorContainer", "onErrorContainer"],
  };
  // What a page has to say about its state, with at most two actions
  const notice = (p, x, y, w, { icon, t, s, tone = "plain", acts = [] }) => {
    const [bg, fg, dim, act] = TONES[tone],
      n = s ? lines(s, w - 76, 14) : 0,
      h = (s ? 44 + 20 * n : 52) + (acts.length ? 48 : 0) + (s ? 4 : 0),
      c = H.box(p, `notice/${t}`, x, y, w, h, bg, 16);
    H.icon(c, icon, 16, 14, 24, fg);
    H.text(c, t, 56, 16, 14, 600, fg, { w: w - 72, lh: 20 });
    if (s) H.text(c, s, 56, 38, 14, 400, dim, { w: w - 76, lh: 20 });
    let bx = 44;
    acts.forEach((a) => {
      const bw = Math.round(measure(a, 14) * 1.06 + 24);
      H.btn(c, a, bx, h - 48, bw, 40, null, act);
      bx += bw + 8;
    });
    return y + h + 16;
  };
  // An outlined field, its label over it as in the app's other forms
  const field = (p, x, y, w, name, value, o = {}) => {
    const c = o.error ? "error" : o.focus ? "primary" : "outline";
    H.text(p, name, x, y, 12, 600, o.error ? "error" : "primary", { lh: 16 });
    const b = H.box(p, `field/${name}`, x, y + 22, w, 56, null, 8);
    line(b, c, o.focus || o.error ? 2 : 1);
    H.text(b, cut(value || o.hint, w - 72, 16), 16, 16, 16, 400, value ? "onSurface" : "onSurfaceVariant", { lh: 24 });
    if (o.icon) H.icon(b, o.icon, w - 40, 16, 24, "onSurfaceVariant");
    if (o.off) b.opacity = 0.5;
    if (o.note) H.text(p, o.note, x, y + 82, 12, 400, o.error ? "error" : "onSurfaceVariant", { w, lh: 16 });
    return y + (o.note ? 94 + 16 * lines(o.note, w, 12) : 90);
  };
  // M3 connected button group, one choice
  const choice = (p, x, y, w, options, sel, off) => {
    const each = (w - 2 * (options.length - 1)) / options.length;
    options.forEach((t, i) => {
      const on = i === sel,
        a = i === 0 || on ? 20 : 8,
        b = i === options.length - 1 || on ? 20 : 8,
        c = H.btn(p, t, x + i * (each + 2), y, each, 40, on ? "primary" : "surfaceContainerHighest", on ? "onPrimary" : "onSurfaceVariant");
      H.rad(c, [a, b, b, a]);
      if (off) c.opacity = 0.5;
    });
  };
  // A type of text and when AI translates it
  const when = (p, x, y, w, i, n, [t, s, options, sel], off) => {
    const wide = w > 500,
      a = i === 0 ? 16 : 4,
      b = i === n - 1 ? 16 : 4,
      h = wide ? 80 : 132,
      c = H.box(p, `translate/${t}`, x, y, w, h, "surfaceContainer", [a, a, b, b]);
    H.text(c, t, 20, wide ? 16 : 12, 16, 500, "onSurface", { lh: 24 });
    H.text(c, s, 20, wide ? 42 : 38, 14, 400, "onSurfaceVariant", { lh: 20 });
    if (wide) choice(c, w - 392, 20, 372, options, sel, off);
    else choice(c, 16, 76, w - 32, options, sel, off);
    return y + h + 2;
  };

  let column = 0,
    row = 0;
  const flow = () => {
    column = 0;
    row += 1900;
  };
  if (LIGHT) row = 0;
  // A page of Settings: the open section beside the list, or the whole of a phone. draw(p, x, y, w, phone) fills both; over(f, phone) lays a dialog on them
  const page = (name, title, draw, o = {}) => {
    if (LIGHT && !o.light) return;
    const X = 1360 * column++,
      at = o.section || "Artificial intelligence";
    {
      const [l, m] = S.win(`${name} · expanded${suffix}`, X, row, 3, 360);
      H.srch(l, 8, 8, 344, "Search settings");
      let y = 80;
      CATS.forEach((g, k) => (y = S.group(l, 8, y, 344, 72, g, S.TINTS[k], at)));
      if (o.back !== false) H.icon(m, "back", 44, 26, 24, "onSurface");
      H.text(m, title, o.back === false ? 44 : 84, 20, 28, 600, "onSurface", { lh: 36 });
      if (o.tools) H.tools(m, 776, 26, o.tools);
      draw(m, 44, 80, 720, false);
      o.over?.(l.parent, false);
    }
    {
      const f = H.sc(`${name} · compact${suffix}`, X, row + 900);
      H.icon(f, "back", 16, 20, 24, "onSurface");
      H.text(f, title, 56, 18, 22, 600, "onSurface", { lh: 28 });
      if (o.tools) H.tools(f, 374, 20, o.tools);
      draw(f, 16, 68, 358, true);
      o.over?.(f, true);
    }
  };
  // Two frames that are no page of Settings
  const pair = (name, light, wide, phone) => {
    if (LIGHT && !light) return;
    const X = 1360 * column++;
    wide(`${name} · expanded${suffix}`, X, row);
    phone(`${name} · compact${suffix}`, X, row + 900);
  };

  const scrim = (f) => H.rect(f, "scrim", 0, 0, f.width, f.height, { c: "#000000", o: 0.5 });
  // A question with two answers: M3's basic dialog at every width
  const ask = (f, phone, { icon, t, s, no, yes, danger, facts = [] }) => {
    scrim(f);
    const w = phone ? 326 : 440,
      n = lines(s, w - 48, 14) * 20,
      tl = lines(t, w - 48, 24) * 32,
      fs = facts.reduce((a, d) => a + 8 + 20 * lines(d[1], w - 84, 14), 0),
      h = 24 + 36 + tl + 16 + n + (fs ? fs + 12 : 0) + 24 + 40 + 16,
      d = H.box(f, `dialog/${t}`, (f.width - w) / 2, (f.height - h) / 2, w, h, "surfaceContainerHigh", 28);
    H.icon(d, icon, w / 2 - 12, 24, 24, danger ? "error" : "primary");
    H.text(d, t, 24, 60, 24, 500, "onSurface", { w: w - 48, lh: 32, align: "center" });
    H.text(d, s, 24, 76 + tl, 14, 400, "onSurfaceVariant", { w: w - 48, lh: 20 });
    let y = 76 + tl + n + 12;
    facts.forEach(([i, l]) => {
      H.icon(d, i, 24, y + 6, 20, "primary");
      H.text(d, l, 60, y + 6, 14, 400, "onSurface", { w: w - 84, lh: 20 });
      y += 8 + 20 * lines(l, w - 84, 14);
    });
    const yw = Math.round(measure(yes, 14) * 1.06 + 28),
      nw = Math.round(measure(no, 14) * 1.06 + 28);
    H.btn(d, no, w - 24 - yw - 8 - nw, h - 56, nw, 40, null, "primary");
    H.btn(d, yes, w - 24 - yw, h - 56, yw, 40, null, danger ? "error" : "primary");
  };
  // A list or a form: a bottom sheet on a phone, a dialog from medium
  const sheet = (f, phone, t, h, draw, w = 560) => {
    scrim(f);
    const sw = phone ? 390 : w,
      d = phone
        ? H.box(f, `sheet/${t}`, 0, 844 - h - 48, 390, h + 48, "surfaceContainerLow", [28, 28, 0, 0])
        : H.box(f, `dialog/${t}`, (1280 - w) / 2, (800 - h) / 2, w, h, "surfaceContainerHigh", 28);
    if (phone) H.rect(d, "drag handle", 179, 12, 32, 4, "onSurfaceVariant", 2);
    const top = phone ? 32 : 24;
    H.text(d, t, phone ? 16 : 24, top, 22, 600, "onSurface", { lh: 28 });
    draw(d, phone ? 16 : 24, top + 44, sw - (phone ? 32 : 48));
    return d;
  };
  // A menu in segments, as the item menu's. An entry is [icon, text, what is at its end, error]; art is the head of an item's
  const menu = (p, x, y, w, groups, art) => {
    const m = H.box(p, "menu", x, y, w, groups.reduce((a, g) => a + g.length * 44 + 10, art ? 74 : 0) - 2, "surfaceContainerLow", 20);
    let cy = 0;
    if (art) {
      const c = H.box(m, "item", 0, 0, w, 72, "surfaceContainerHigh", [20, 20, 4, 4]);
      H.rect(c, "art", 12, 12, 80, 48, art[2], 8);
      H.text(c, cut(art[0], w - 116, 14), 104, 16, 14, 500, "onSurface", { lh: 20 });
      H.text(c, cut(art[1], w - 116, 12), 104, 38, 12, 400, "onSurfaceVariant", { lh: 16 });
      cy = 74;
    }
    groups.forEach((g, i) => {
      const a = i === 0 && !art ? 20 : 4,
        b = i === groups.length - 1 ? 20 : 4,
        c = H.box(m, "group", 0, cy, w, g.length * 44 + 8, "surfaceContainerHigh", [a, a, b, b]);
      g.forEach(([icon, t, end, danger], k) => {
        const fg = danger ? "error" : "onSurface";
        if (icon) H.icon(c, icon, 16, 14 + k * 44, 24, danger ? "error" : "onSurfaceVariant");
        H.text(c, t, icon ? 54 : 16, 16 + k * 44, 14, 500, fg, { lh: 20 });
        if (end === "check") H.icon(c, "check", w - 40, 14 + k * 44, 24, "primary");
        else if (end) H.text(c, end, w - 156, 18 + k * 44, 12, 400, "onSurfaceVariant", { w: 140, lh: 16, align: "right" });
      });
      cy += g.length * 44 + 10;
    });
    return m;
  };

  // What a page says about its text: the title's language chip, which AI's translation joins
  const PROVENANCE = {
    translated: ["translate", "Translated by AI", "down", "onSurfaceVariant"],
    original: ["translate", "Original · English", "down", "onSurfaceVariant"],
    offer: ["translate", "Translate", null, "onSurfaceVariant"],
    busy: ["busy", "Translating", "x", "primary"],
    failed: ["warn", "Not translated", "down", "error"],
  };
  const provenance = (p, x, y, state, center) => {
    const [icon, t, end, fg] = PROVENANCE[state],
      parts = [[icon, 18, fg], [t, 14, 500, fg], ...(end ? [[end, 18, fg]] : [])],
      w = Math.round(measure(t, 14) * 1.05 + 28 + 24 + (end ? 26 : 8)),
      c = inline(p, `provenance/${state}`, center ? x + (center - w) / 2 : x, y, 32, 8, parts, { pad: 8, padEnd: end ? 8 : 14, r: 8, w, center: true });
    line(c, state === "failed" ? "error" : "outlineVariant");
    return c;
  };
  const empty = (p, x, y, w, icon, t, d, act, actIcon) => {
    H.rect(p, "icon bg", x + w / 2 - 40, y, 80, 80, "surfaceContainerHigh", 28);
    H.icon(p, icon, x + w / 2 - 16, y + 24, 32, "primary");
    H.text(p, t, x, y + 100, 18, 600, "onSurface", { w, lh: 24, align: "center" });
    H.text(p, d, x + w / 2 - 160, y + 132, 14, 400, "onSurfaceVariant", { w: 320, lh: 20, align: "center" });
    if (act) H.btn(p, act, x + w / 2 - 110, y + 148 + 20 * lines(d, 320, 14), 220, 48, "secondaryContainer", "onSecondaryContainer", actIcon);
  };
  return {
    ...S,
    suffix,
    LIGHT,
    line,
    inline,
    label,
    rows,
    hero,
    notice,
    field,
    choice,
    when,
    flow,
    page,
    pair,
    scrim,
    ask,
    sheet,
    menu,
    provenance,
    empty,
    lines,
    cut,
    measure,
  };
}
