// Runs in the browser page of build.mjs: draws a frame as HTML, and measures it so the .penpot file gets the same places.
const rgba = (c, o) => {
  const n = parseInt(c.slice(1), 16);
  return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${o ?? 1})`;
};

function draw(s, px, py, inFlex) {
  const e = document.createElement("div"),
    st = e.style;
  s.el = e;
  st.boxSizing = "border-box";
  if (inFlex) Object.assign(st, { position: "relative", flex: "none" });
  else Object.assign(st, { position: "absolute", left: `${s.x - px}px`, top: `${s.y - py}px` });
  st.opacity = s.opacity;
  if (s.type === "text") {
    e.textContent = s.characters;
    st.font = `${s.fontWeight} ${s.fontSize}px/${s.lineHeight} ${s.fontFamily}`;
    Object.assign(st, {
      color: rgba(s.fills[0].fillColor, s.fills[0].fillOpacity),
      textDecoration: s.textDecoration || "",
      textAlign: s.align || "left",
    });
    if (s.growType === "auto-width") st.whiteSpace = "pre";
    else st.width = `${s.width}px`;
    return e;
  }
  Object.assign(st, { width: `${s.width}px`, height: `${s.height}px` });
  if (s.type === "vector") {
    const paths = s.layers.map((l) => `<path d="${l.d}" fill="${l.fill}" fill-opacity="${l.opacity ?? 1}"/>`).join("");
    e.innerHTML = `<svg width="${s.width}" height="${s.height}" viewBox="0 0 ${s.viewWidth} ${s.viewHeight}" preserveAspectRatio="none">${paths}</svg>`;
    st.lineHeight = 0;
    return e;
  }
  if (s.type === "icon") {
    e.innerHTML = s.svg;
    st.lineHeight = 0;
    if (s.flipY) st.transform = "scaleY(-1)";
    return e;
  }
  if (s.flex?.horizontalSizing === "auto") st.width = "max-content";
  if (s.type === "circle") st.borderRadius = "50%";
  if (s.radii) st.borderRadius = s.radii.map((v) => `${v}px`).join(" ");
  const f = s.fills[0],
    g = f?.fillColorGradient,
    k = s.strokes[0];
  if (g)
    st.background = `linear-gradient(${g.startX === g.endX ? "180deg" : "to bottom right"},${g.stops.map((q) => `${rgba(q.color, q.opacity)} ${q.offset * 100}%`).join(",")})`;
  else if (f) st.background = rgba(f.fillColor, f.fillOpacity);
  if (k) st.boxShadow = `${k.strokeAlignment === "outer" ? "" : "inset "}0 0 0 ${k.strokeWidth}px ${k.strokeColor}`;
  if (s.type === "board" && s.clipContent) st.overflow = "hidden";
  if (s.flex) {
    const x = s.flex;
    Object.assign(st, {
      display: "flex",
      alignItems: x.alignItems,
      justifyContent: x.justifyContent || "start",
      columnGap: `${x.columnGap}px`,
      rowGap: `${x.rowGap}px`,
      flexWrap: x.wrap || "nowrap",
      alignContent: x.alignContent || "start",
      padding: `0 ${x.rightPadding}px 0 ${x.leftPadding}px`,
    });
  }
  s.children.forEach((c) => e.appendChild(draw(c, s.x, s.y, Boolean(s.flex))));
  return e;
}

function measure(s, ox, oy) {
  const r = s.el.getBoundingClientRect();
  const {
    type,
    name,
    opacity,
    radii,
    fills,
    strokes,
    token,
    svg,
    layers,
    viewWidth,
    viewHeight,
    flipY,
    clipContent,
    characters,
    fontFamily,
    fontWeight,
    fontSize,
    lineHeight,
    align,
    growType,
    textDecoration,
  } = s;
  return {
    type,
    name,
    opacity,
    radii,
    fills,
    strokes,
    token,
    svg,
    layers,
    viewWidth,
    viewHeight,
    flipY,
    clipContent,
    characters,
    fontFamily,
    fontWeight,
    fontSize,
    lineHeight,
    align,
    growType,
    textDecoration,
    x: r.left + ox,
    y: r.top + oy,
    w: r.width,
    h: r.height,
    children: s.children.map((c) => measure(c, ox, oy)),
  };
}

window.show = async (s) => {
  document.getElementById("root").replaceChildren(draw(s, s.x, s.y));
  await document.fonts.ready;
  return measure(s, s.x, s.y);
};
