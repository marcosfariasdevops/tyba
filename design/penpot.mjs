// Writes measured frames to a .penpot file with Penpot's own library, colour roles bound to the tokens.
import * as penpot from "@penpot/library";
import svgpath from "svgpath";

const round = (v) => Math.round(v * 100) / 100;
const fillsOf = (fills) =>
  fills.map((f) => {
    const g = f.fillColorGradient,
      fillOpacity = f.fillOpacity ?? 1;
    if (!g) return { fillColor: f.fillColor.toLowerCase(), fillOpacity };
    return { fillOpacity, fillColorGradient: { ...g, stops: g.stops.map((s) => ({ ...s, color: s.color.toLowerCase() })) } };
  });

const baseOf = (s) => ({
  name: s.name,
  x: round(s.x),
  y: round(s.y),
  width: round(s.w),
  height: round(s.h),
  ...(s.opacity !== 1 && { opacity: s.opacity }),
  ...(s.radii && { r1: s.radii[0], r2: s.radii[1], r3: s.radii[2], r4: s.radii[3] }),
  ...(s.token && { appliedTokens: s.token }),
});

function pathOf(s) {
  const content = [],
    add = (command, params) => content.push({ command, params });
  let path = svgpath(s.svg.match(/<path d="([^"]+)"/)[1]);
  if (s.flipY) path = path.translate(0, -24).scale(1, -1);
  path
    .scale(s.w / 24)
    .translate(s.x, s.y)
    .abs()
    .unarc()
    .unshort()
    .iterate(([c, ...v], _, x, y) => {
      if (c === "M") add("move-to", { x: v[0], y: v[1] });
      else if (c === "L") add("line-to", { x: v[0], y: v[1] });
      else if (c === "H") add("line-to", { x: v[0], y });
      else if (c === "V") add("line-to", { x, y: v[0] });
      else if (c === "C") add("curve-to", { c1x: v[0], c1y: v[1], c2x: v[2], c2y: v[3], x: v[4], y: v[5] });
      else if (c.toUpperCase() === "Z") add("close-path", {});
      else throw new Error(`${s.name}: no path command ${c}`);
    });
  const strokeColor = s.svg.match(/stroke="(#[0-9a-f]+)"/i)[1].toLowerCase(),
    strokeWidth = (Number(s.svg.match(/stroke-width="([\d.]+)"/)[1]) * s.w) / 24;
  return {
    name: s.name,
    appliedTokens: s.token,
    content,
    fills: [],
    strokes: [
      {
        strokeColor,
        strokeOpacity: 1,
        strokeWidth,
        strokeStyle: "solid",
        strokeAlignment: "center",
        strokeCapStart: "round",
        strokeCapEnd: "round",
      },
    ],
  };
}

function textOf(s) {
  const weight = String(s.fontWeight),
    base = baseOf(s);
  const style = {
    fontId: `gfont-${s.fontFamily.toLowerCase()}`,
    fontFamily: s.fontFamily,
    fontVariantId: weight === "400" ? "regular" : weight,
    fontWeight: weight,
    fontStyle: "normal",
    fontSize: s.fontSize,
    lineHeight: s.lineHeight,
    letterSpacing: "0",
    textDecoration: s.textDecoration || "none",
    textTransform: "none",
    fills: fillsOf(s.fills),
  };
  // why: a width measured with another font renderer may be a fraction short, which would wrap the last word
  if (s.growType === "auto-width") base.width = Math.ceil(s.w) + 1;
  return {
    ...base,
    growType: s.growType,
    content: {
      type: "root",
      children: [
        {
          type: "paragraph-set",
          children: [{ type: "paragraph", textAlign: s.align || "left", ...style, children: [{ text: s.characters, ...style }] }],
        },
      ],
    },
  };
}

function add(context, s) {
  if (s.type === "text") return context.addText(textOf(s));
  if (s.type === "icon") return context.addPath(pathOf(s));
  const strokes = s.strokes.map((k) => ({ ...k, strokeColor: k.strokeColor.toLowerCase() }));
  const params = { ...baseOf(s), fills: fillsOf(s.fills), strokes };
  if (s.type === "rect") return context.addRect(params);
  if (s.type === "circle") return context.addCircle(params);
  context.addBoard({ ...params, showContent: !s.clipContent });
  s.children.forEach((c) => add(context, c));
  return context.closeBoard();
}

export async function penpotFile(name, tokens, pages) {
  const context = penpot.createBuildContext();
  context.addFile({ name });
  context.addTokensLib(tokens);
  for (const page of pages) {
    context.addPage({ name: page.name });
    page.frames.forEach((f) => add(context, f));
    context.closePage();
  }
  context.closeFile();
  return penpot.exportAsBytes(context);
}
