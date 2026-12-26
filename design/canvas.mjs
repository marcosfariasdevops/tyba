// The shapes a frame is made of, with the part of Penpot's plugin API the kit uses. page.js draws them as HTML and penpot.mjs
// writes them to a .penpot file. x and y are absolute, and moving a shape moves its children.
class Shape {
  constructor(type) {
    Object.assign(this, {
      type,
      name: "",
      _x: 0,
      _y: 0,
      width: 100,
      height: 100,
      children: [],
      fills: [],
      strokes: [],
      radii: null,
      opacity: 1,
      parent: null,
      clipContent: true,
    });
  }
  get x() {
    return this._x;
  }
  set x(v) {
    const d = v - this._x;
    this._x = v;
    this.children.forEach((c) => {
      c.x += d;
    });
  }
  get y() {
    return this._y;
  }
  set y(v) {
    const d = v - this._y;
    this._y = v;
    this.children.forEach((c) => {
      c.y += d;
    });
  }
  resize(w, h) {
    this.width = w;
    this.height = h;
  }
  appendChild(s) {
    s.parent = this;
    this.children.push(s);
  }
  addFlexLayout() {
    return (this.flex = { leftPadding: 0, rightPadding: 0, columnGap: 0, rowGap: 0 });
  }
  set borderRadius(v) {
    this.radii = [v, v, v, v];
  }
  set borderRadiusTopLeft(v) {
    (this.radii ??= [0, 0, 0, 0])[0] = v;
  }
  set borderRadiusTopRight(v) {
    (this.radii ??= [0, 0, 0, 0])[1] = v;
  }
  set borderRadiusBottomRight(v) {
    (this.radii ??= [0, 0, 0, 0])[2] = v;
  }
  set borderRadiusBottomLeft(v) {
    (this.radii ??= [0, 0, 0, 0])[3] = v;
  }
}

export function makeCanvas() {
  const shapes = [];
  const add = (s) => {
    shapes.push(s);
    return s;
  };
  return {
    frames: () => shapes.filter((s) => !s.parent),
    createBoard: () => add(new Shape("board")),
    createRectangle: () => add(new Shape("rect")),
    createEllipse: () => add(new Shape("circle")),
    createText: (characters) => add(Object.assign(new Shape("text"), { characters })),
    // filled paths in one view box, in Material icons, flags and pictures; not part of Penpot's plugin API
    createVector: (layers, viewWidth, viewHeight) => add(Object.assign(new Shape("vector"), { layers, viewWidth, viewHeight })),
    createShapeFromSvg: (svg) => {
      const size = Number(svg.match(/width="([\d.]+)"/)[1]);
      return add(Object.assign(new Shape("icon"), { svg, width: size, height: size }));
    },
  };
}
