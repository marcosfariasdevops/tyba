// Approved: the lists the user makes, on a page of their own that the side bar opens with one entry
import { mediaIcons } from "./access.mjs";
export function lists(H) {
  Object.assign(H.I, mediaIcons, { spark: "M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z" });
  const C = [["#9b27e0", "#d513b9"], ["#152a33", "#264653"], ["#f8473f", "#e52f62"], ["#1aae87", "#2ed982"], ["#f2a14a", "#f4c04a"], ["#5e68d3", "#9a68bc"], ["#29292b", "#3b3b3e"]];
  // title, colour, line, score
  const DONE = [
    ["Paper Moon Station", 3, "24 episodes · Mar 2026", "★9"],
    ["Harbor Lights", 0, "12 episodes · Feb 2026", "★10"],
    ["The Keeper of Tests", 5, "9 episodes · Jan 2026", "★9"],
    ["Night Shift", 4, "25 episodes · 2025", "★10"],
    ["A Field Guide to Fixtures", 2, "13 episodes · 2025", "★8"],
  ];
  const card = (p, [title, c, line, score], x, y, w) => {
    const h = w * 1.5,
      b = H.box(p, "work card/" + title, x, y, w, h + 76, null);
    H.rect(b, "cover", 0, 0, w, h, C[c], 12);
    H.badge(b, score, w - 6, 6, true);
    H.rect(b, "state bg", 6, 6, 24, 24, "primary", 12);
    H.icon(b, "check", 10, 10, 16, "onPrimary");
    H.text(b, title, 0, h + 8, 14, 500, "onSurface", { w: w - 24, lh: 20 });
    H.icon(b, "more", w - 20, h + 8, 20, "onSurfaceVariant");
    H.text(b, line, 0, h + (title.length * 7 > w - 24 ? 50 : 32), 12, 400, "onSurfaceVariant", { lh: 16, w });
  };
  const MINE = [
    ["Watched in 2026", "rules", 14, [3, 0, 5], true],
    ["Best romance films", "hand", 7, [4, 2, 0], true],
    ["Cozy", "hand", 12, [1, 5, 3]],
    ["To watch with Ana", "hand", 5, [2, 6, 4]],
    ["Watched in 2025", "rules", 31, [0, 3, 1]],
    ["Top rated", "rules", 18, [5, 4, 2]],
    ["Ghibli marathon", "hand", 9, [6, 1, 0]],
    ["Short series", "rules", 22, [3, 2, 5]],
    ["Manga to reread", "hand", 4, [1, 0, 6]],
    ["Christmas", "hand", 6, [2, 3, 4]],
  ];
  const KIND = { rules: ["spark", "By rules"], hand: ["list", "By hand"] };
  const side = (l, on) => {
    H.text(l, "Library", 24, 16, 22, 600, "onSurface", { lh: 32 });
    let y = 64;
    const group = (name, a) => {
      H.text(l, name, 24, y, 14, 500, "onSurfaceVariant", { lh: 20 });
      y += 28;
      a.forEach(([i, t, n]) => {
        const c = H.box(l, "section/" + t, 8, y, 248, 48, t === on ? "secondaryContainer" : "surfaceContainer", t === on ? 24 : 8);
        H.icon(c, i, 16, 12, 24, "onSurface");
        H.text(c, t, 52, 14, 14, 600, "onSurface", { lh: 20 });
        if (n) H.text(c, n, 200, 14, 14, 500, "onSurfaceVariant", { w: 32, lh: 20, align: "right" });
        y += 50;
      });
      y += 10;
    };
    group("Media", [["lib", "All", "214"], ["series", "Series", "9"], ["video", "Videos", "61"], ["comic", "Comics", "14"]]);
    group("Lists", [["heart", "My lists", "10"], ["clock", "History"], ["queue", "Queue"], ["list", "Playlists"]]);
  };
  const listCard = (p, d, x, y, w) => {
    const [name, kind, n, covers, pinned] = d;
    const c = H.box(p, "list card/" + name, x, y, w, 176, "surfaceContainer", 16);
    covers.forEach((k, i) => H.rect(c, "cover", 12 + i * ((w - 24) / 3), 12, (w - 24) / 3 - 6, 100, C[k], 8));
    H.text(c, name, 12, 122, 14, 600, "onSurface", { lh: 20, w: w - 44 });
    H.icon(c, KIND[kind][0], 12, 148, 16, "onSurfaceVariant");
    H.text(c, n + " works · " + KIND[kind][1].toLowerCase(), 34, 148, 12, 400, "onSurfaceVariant", { lh: 16 });
    if (pinned) H.icon(c, "flag", w - 30, 122, 20, "primary");
  };
  const kinds = (p, x, y, w) => {
    const r = H.row(p, "list kinds", x, y, w, 32, true);
    H.chip(r, "All  10", "in");
    H.chip(r, "By hand  6", undefined, undefined, "list");
    H.chip(r, "By rules  4", undefined, undefined, "spark");
  };
  {
    const [f, l] = H.sx("Lists · my lists", 0, 0, 1, 264);
    side(l, "My lists");
    const m = H.box(f, "detail pane", 368, 8, 904, 784, "surface", 16);
    m.clipContent = true;
    H.text(m, "My lists", 24, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(m, 888, 20, ["search", "sort", "more"]);
    kinds(m, 24, 68, 600);
    H.text(m, "Pinned", 24, 116, 14, 600, "primary", { lh: 20 });
    MINE.slice(0, 2).forEach((d, i) => listCard(m, d, 24 + i * 216, 144, 204));
    H.text(m, "Others · last changed", 24, 340, 14, 600, "primary", { lh: 20 });
    MINE.slice(2).forEach((d, i) => listCard(m, d, 24 + (i % 4) * 216, 368 + Math.floor(i / 4) * 188, 204));
    H.btn(m, "New list", 752, 712, 132, 56, "primary", "onPrimary", "plus");
  }
  {
    const [f, m] = H.sx("Lists · add to list", 1360, 0, 1, 1176);
    H.text(m, "Series", 24, 16, 22, 600, "onSurface", { lh: 32 });
    DONE.forEach((d, i) => card(m, d, 24 + i * 184, 72, 168));
    const d = H.box(f, "menu", 420, 250, 300, 280, "surfaceContainerHigh", 16);
    H.text(d, "Add to list", 20, 16, 16, 600, "onSurface", { lh: 24 });
    [["Best romance films", true], ["Cozy", false], ["To watch with Ana", false]].forEach(([t, on], i) => {
      H.rect(d, "checkbox", 20, 60 + i * 48, 20, 20, on ? "primary" : "surfaceContainerHighest", 4);
      if (on) H.icon(d, "check", 20, 60 + i * 48, 20, "onPrimary");
      H.text(d, t, 56, 60 + i * 48, 14, 500, "onSurface", { lh: 20 });
    });
    H.icon(d, "plus", 18, 208, 24, "primary");
    H.text(d, "New list", 56, 210, 14, 600, "primary", { lh: 20 });
    H.text(d, "Lists by rules fill themselves", 20, 248, 12, 400, "onSurfaceVariant", { lh: 16 });
  }
  {
    const f = H.sc("Lists · phone", 2720, 0);
    H.icon(f, "back", 16, 20, 24, "onSurface");
    H.text(f, "My lists", 56, 16, 22, 600, "onSurface", { lh: 32 });
    H.tools(f, 374, 20, ["search", "sort"]);
    kinds(f, 16, 68, 358);
    MINE.slice(0, 6).forEach((d, i) => listCard(f, d, 16 + (i % 2) * 185, 116 + Math.floor(i / 2) * 188, 173));
    H.btn(f, "New list", 242, 692, 132, 56, "primary", "onPrimary", "plus");
    H.nav(f, true, 1);
  }
}
