// Draws the frames of the design: one image per frame in frames/, and Tyba-design.penpot, which Penpot imports.
// Usage: npm ci && node build.mjs   (needs Chromium: CHROMIUM=<path>, or the one Playwright finds)
import { chromium } from "playwright-core";
import fs from "node:fs";
import { fileURLToPath } from "node:url";
import { makeCanvas } from "./canvas.mjs";
import { makeKit } from "./kit.mjs";
import { penpotFile } from "./penpot.mjs";
import { pages } from "./pages.mjs";

process.chdir(fileURLToPath(new URL(".", import.meta.url)));
const tokens = JSON.parse(fs.readFileSync("tokens.json"));
const colors = (theme) => Object.fromEntries(Object.entries(tokens[`color/${theme}`].color).map(([k, t]) => [k, t.$value.toUpperCase()]));

const face = (family, weight) => {
  const id = family.toLowerCase(),
    data = fs.readFileSync(`node_modules/@fontsource/${id}/files/${id}-latin-${weight}-normal.woff2`);
  return `@font-face{font-family:${family};font-weight:${weight};src:url(data:font/woff2;base64,${data.toString("base64")})}`;
};
const css = `${[400, 500, 600].map((w) => face("Roboto", w)).join("")}${face("Literata", 400)}body{margin:0;background:#000}`;

const browser = await chromium.launch({ executablePath: process.env.CHROMIUM });
const tab = await browser.newPage({ deviceScaleFactor: 1 });
await tab.setContent(`<style>${css}</style><div id="root"></div>`);
await tab.addScriptTag({ path: "page.js" });
const plain = ({ parent, _x, _y, children, x, y, ...s }) => ({ ...s, x: _x, y: _y, children: children.map(plain) });
// why: the file's active theme is the dark one, so a role bound to a token would turn a light frame dark
const unbound = ({ token, children, ...s }) => ({ ...s, children: children.map(unbound) });

fs.rmSync("frames", { recursive: true, force: true });
fs.mkdirSync("frames");
const measured = [];
for (const [name, screen, theme = "dark"] of pages) {
  const canvas = makeCanvas();
  screen(makeKit(canvas, colors(theme), theme), canvas);
  const frames = [];
  for (const f of canvas.frames()) {
    await tab.setViewportSize({ width: f.width, height: f.height });
    frames.push(await tab.evaluate((s) => window.show(s), plain(f)));
    await tab.screenshot({ path: `frames/${f.name.toLowerCase().replace(/[^a-z0-9]+/g, "-")}.jpg`, type: "jpeg", quality: 90 });
  }
  measured.push({ name, frames: theme === "dark" ? frames : frames.map(unbound) });
}
await browser.close();
if (process.env.DUMP) fs.writeFileSync(process.env.DUMP, JSON.stringify(measured));
fs.writeFileSync("Tyba-design.penpot", await penpotFile("Tyba design", tokens, measured));
console.log(`${measured.flatMap((p) => p.frames).length} frames`);
