// Approved: one word and one signal per status on saved works; the status chips carry the covers' icons
import { mediaIcons } from "./access.mjs";
export function status(H) {
  Object.assign(H.I, mediaIcons);
  const C = [["#9b27e0", "#d513b9"], ["#152a33", "#264653"], ["#f8473f", "#e52f62"], ["#1aae87", "#2ed982"], ["#f2a14a", "#f4c04a"], ["#5e68d3", "#9a68bc"], ["#29292b", "#3b3b3e"]];
  // title, colour, state, fraction, line as it was, line, score
  const DONE = [
    ["Paper Moon Station", 3, "done", 1, "Finished", "24 episodes · Mar 2026", "★9"],
    ["Harbor Lights", 0, "done", 1, "Finished", "12 episodes · Feb 2026", "★10"],
    ["The Keeper of Tests", 5, "done", 1, "Finished", "9 episodes · Jan 2026", "★9"],
    ["Night Shift", 4, "done", 1, "Finished", "25 episodes · 2025", "★10"],
    ["A Field Guide to Fixtures", 2, "done", 1, "Finished", "13 episodes · 2025", "★8"],
  ];
  const ALL = [
    ["Harbor Lights", 0, "now", 0.25, "3 of 12", "3 of 12", "★8"],
    ["Paper Moon Station", 3, "done", 1, "24 of 24", "24 episodes · Mar 2026", "★10"],
    ["Night Shift", 4, "planned", 0, "Not started", "Planned"],
    ["The Keeper of Tests", 5, "paused", 0.22, "2 of 9", "On hold · 2 of 9"],
    ["Static on Channel Nine", 6, "dropped", 0.1, "1 of 10", "Dropped · 1 of 10", "★4"],
    ["A Field Guide to Fixtures", 2, "now", 0.3, "30%", "30%"],
  ];
  const ICON = { now: "play", done: "check", planned: "flag", paused: "pause", dropped: "stop" };
  const FILL = { done: ["primary", "onPrimary"], planned: ["secondaryContainer", "onSecondaryContainer"], paused: ["surfaceContainerHighest", "onSurfaceVariant"], dropped: ["errorContainer", "onErrorContainer"] };
  const card = (p, d, x, y, w) => {
    const [title, c, st, frac, , next, score] = d, h = w * 1.5;
    const b = H.box(p, "work card/" + title, x, y, w, h + 76, null);
    H.rect(b, "cover", 0, 0, w, h, C[c], 12);
    if (score) H.badge(b, score, w - 6, 6, true);
    const bar = () => {
      H.rect(b, "track", 8, h - 10, w - 16, 4, { c: "#000000", o: 0.55 }, 2);
      H.rect(b, "progress", 8, h - 10, Math.max(4, (w - 16) * frac), 4, "primary", 2);
    };
    if (FILL[st] && !(st === "now" && frac > 0)) {
      const [bg, fg] = FILL[st];
      H.rect(b, "state bg", 6, 6, 24, 24, bg, 12);
      H.icon(b, ICON[st], 10, 10, 16, fg);
    }
    if (frac > 0 && st === "now") bar();
    H.text(b, title, 0, h + 8, 14, 500, "onSurface", { w: w - 24, lh: 20 });
    H.icon(b, "more", w - 20, h + 8, 20, "onSurfaceVariant");
    H.text(b, next, 0, h + (title.length * 7 > w - 24 ? 50 : 32), 12, 400, "onSurfaceVariant", { lh: 16, w });
  };
  const STATE_ICON = { All: "lib", Watching: "play", Watched: "check", "In progress": "play", Completed: "check", Planned: "flag", "On hold": "pause", Dropped: "stop" };
  const chips = (p, x, y, w, a, sel) => {
    const r = H.row(p, "status chips", x, y, w, 32, true);
    a.forEach((t, i) => H.chip(r, t, i === sel ? "in" : undefined, undefined, STATE_ICON[t.split("  ")[0]]));
  };
  const series = (name, x) => {
    const [f, m] = H.sx(name, x, 0, 1, 1176);
    H.text(m, "Series", 24, 16, 22, 600, "onSurface", { lh: 32 });
    chips(m, 120, 16, 600, ["All  8", "Watching  3", "Watched  5"], 2);
    DONE.forEach((d, i) => card(m, d, 24 + i * 184, 72, 168));
  };
  series("Status · Series", 0);
  {
    const [f, m] = H.sx("Status · All works", 1360, 0, 1, 1176);
    H.text(m, "All works", 24, 16, 22, 600, "onSurface", { lh: 32 });
    chips(m, 150, 16, 800, ["All  6", "In progress  2", "Completed  1", "Planned  1", "On hold  1", "Dropped  1"], 0);
    ALL.forEach((d, i) => card(m, d, 24 + i * 184, 72, 168));
  }
  {
    const f = H.sc("Status · phone", 2720, 0);
    H.text(f, "All works", 16, 16, 22, 600, "onSurface", { lh: 32 });
    chips(f, 16, 60, 374, ["All  6", "In progress  2", "Completed  1"], 0);
    ALL.forEach((d, i) => card(f, d, 16 + (i % 3) * 122, 108 + Math.floor(i / 3) * 256, 112));
    H.nav(f, true, 1);
  }
}
