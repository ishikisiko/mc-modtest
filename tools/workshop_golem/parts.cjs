"use strict";

// 骨骼局部坐标向上为 +Y，正面为 +Z，每格 16 单位。
function mulberry32(seed) {
  return () => {
    seed = (seed + 0x6D2B79F5) | 0;
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
function clamp(v) { return Math.max(0, Math.min(255, Math.round(v))); }
function shiftRgb(c, d) { return [clamp(c[0] + d), clamp(c[1] + d), clamp(c[2] + d)]; }
function mixRgb(a, b, t) { return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t]; }

function pxRect(ctx, x, y, w, h, rgb) {
  const left = Math.round(x);
  const top = Math.round(y);
  const right = Math.min(ctx.width, left + Math.round(w));
  const bottom = Math.min(ctx.height, top + Math.round(h));
  const color = rgb.map(clamp);
  for (let py = Math.max(0, top); py < bottom; py++) {
    for (let px = Math.max(0, left); px < right; px++) {
      ctx.pixels.set(color, (py * ctx.width + px) * 3);
    }
  }
}

// 立体铆钉（2x2 或 3x3，左上高光+右下阴影）
function drawRivet(ctx, x, y, metalRgb) {
  pxRect(ctx, x, y, 2, 2, shiftRgb(metalRgb, -36));
  pxRect(ctx, x, y, 1, 1, shiftRgb(metalRgb, 48));
  pxRect(ctx, x + 1, y, 1, 1, shiftRgb(metalRgb, 12));
  pxRect(ctx, x, y + 1, 1, 1, shiftRgb(metalRgb, -6));
}

// 按材质绘制底纹、边缘高光和接缝阴影。
function fillCraft(ctx, w, h, baseRgb, opts = {}) {
  const rng = mulberry32(opts.seed || 101);
  const grain = opts.grain ?? 5.5;
  const mode = opts.mode || "solid";
  const bevel = opts.bevel ?? 1;
  const aoTop = opts.aoTop ?? 0;
  const aoBot = opts.aoBot ?? 0;
  const trimRgb = opts.trimRgb || null;
  const patinaRgb = opts.patina || [86, 158, 134];

  for (let y = 0; y < h; y++) {
    const ny = h > 1 ? y / (h - 1) : 0.5;
    for (let x = 0; x < w; x++) {
      const nx = w > 1 ? x / (w - 1) : 0.5;
      let c = [...baseRgb];
      const n = (rng() - 0.5) * 2 * grain;

      if (mode === "wood") {
        // 细腻直木理 + 淡淡漆面垂直渐变
        const wave = Math.sin(x * 0.65 + Math.sin(y * 0.14) * 1.4) * 5.2;
        const fine = ((x * 5 + Math.floor(y / 6)) % 7 - 3) * 1.6;
        c = shiftRgb(c, wave + fine + n * 0.45 + (0.45 - ny) * 14);
      } else if (mode === "lacquer") {
        // 漆面光泽（斜向柔和反光带）
        const sheen = Math.exp(-Math.pow((nx * 0.7 + ny * 0.5 - 0.36) * 4.2, 2)) * 24;
        c = shiftRgb(c, sheen + n * 0.35 + (0.45 - ny) * 12);
      } else if (mode === "bronze") {
        // 青铜包浆：凹边积锈 + 细腻锤纹
        const edgeProx = Math.max(0, 1 - Math.min(x, w - 1 - x, y, h - 1 - y) / 3.5);
        const pat = Math.sin(x * 0.42 + y * 0.31) * Math.cos(x * 0.28 - y * 0.48);
        const patAmt = Math.max(0, pat * 0.45 + edgeProx * 0.38 - 0.16);
        if (patAmt > 0) c = mixRgb(c, patinaRgb, Math.min(0.55, patAmt));
        c = shiftRgb(c, n * 0.7 + (0.45 - ny) * 14);
      } else if (mode === "gold" || mode === "copper") {
        // 抛光金属斜向高光带
        const band = Math.exp(-Math.pow((nx * 0.85 + ny * 0.55 - 0.42) * 3.8, 2)) * (mode === "gold" ? 38 : 26);
        const band2 = Math.exp(-Math.pow((nx * 0.85 + ny * 0.55 - 0.86) * 5.0, 2)) * 14;
        c = shiftRgb(c, band + band2 + n * 0.5 + (0.4 - ny) * 16);
      } else if (mode === "cloth") {
        // 细腻织锦：柔和垂坠褶皱 + 微暗织纹
        const fold = Math.sin(nx * Math.PI * 3.2) * 7.5;
        const weave = ((x + y) % 2 === 0 ? 2 : -2);
        c = shiftRgb(c, fold + weave + n * 0.3 + (0.45 - ny) * 12);
      } else if (mode === "jade") {
        // 切面灵玉宝石渐变（左上晶亮、右下深邃）
        const d = (nx * 0.55 + ny * 0.65);
        const gemHi = Math.exp(-Math.pow((nx - 0.26) * 3.4, 2) - Math.pow((ny - 0.24) * 3.4, 2)) * 68;
        c = shiftRgb(c, (0.42 - d) * 46 + gemHi + n * 0.25);
      } else {
        c = shiftRgb(c, n + (0.45 - ny) * 10);
      }

      // 左上边缘受光，右下边缘收暗。
      if (bevel) {
        if (y === 0) c = shiftRgb(c, 22);
        else if (y === h - 1) c = shiftRgb(c, -26);
        if (x === 0) c = shiftRgb(c, 10);
        else if (x === w - 1) c = shiftRgb(c, -16);
      }
      if (aoTop > 0 && y < aoTop) {
        c = shiftRgb(c, -Math.round((aoTop - y) * 11));
      }
      if (aoBot > 0 && y >= h - aoBot) {
        c = shiftRgb(c, -Math.round((y - (h - aoBot) + 1) * 9));
      }
      if (trimRgb && (x === 0 || x === w - 1 || y === 0 || y === h - 1)) {
        c = mixRgb(c, trimRgb, 0.82);
      }

      ctx.pixels.set(c.map(clamp), (y * w + x) * 3);
    }
  }
}

class Bone {
  constructor(x = 0, y = 0, z = 0) {
    this.pivot = [x, y, z];
    this.faces = [];
    this.boxes = [];
  }

  toJSON() {
    // 只剔除被同一骨骼上的方块完全包住的面。不同骨骼在动作中可能分开。
    const visible = ({corners, normal}) => {
      const outside = corners.map(point => point.map((v, i) => v + normal[i] * 1e-5));
      return !this.boxes.some(({min, max}) => outside.every(point =>
        point.every((v, i) => min[i] <= v && v <= max[i])));
    };
    return {pivot: this.pivot, faces: this.faces.filter(visible)};
  }
}

// 每个面的顶点由画面左上角开始，依次为右上、右下、左下。
const FACE_SPEC = [
  { key: "pz", n: [0, 0, 1],  c: (hx,hy,hz) => [[-hx, hy, hz], [ hx, hy, hz], [ hx,-hy, hz], [-hx,-hy, hz]], dim: (w,h,d) => [w, h] },
  { key: "nz", n: [0, 0,-1],  c: (hx,hy,hz) => [[ hx, hy,-hz], [-hx, hy,-hz], [-hx,-hy,-hz], [ hx,-hy,-hz]], dim: (w,h,d) => [w, h] },
  { key: "px", n: [1, 0, 0],  c: (hx,hy,hz) => [[ hx, hy, hz], [ hx, hy,-hz], [ hx,-hy,-hz], [ hx,-hy, hz]], dim: (w,h,d) => [d, h] },
  { key: "nx", n: [-1,0, 0],  c: (hx,hy,hz) => [[-hx, hy,-hz], [-hx, hy, hz], [-hx,-hy, hz], [-hx,-hy,-hz]], dim: (w,h,d) => [d, h] },
  { key: "py", n: [0, 1, 0],  c: (hx,hy,hz) => [[-hx, hy,-hz], [ hx, hy,-hz], [ hx, hy, hz], [-hx, hy, hz]], dim: (w,h,d) => [w, d] },
  { key: "ny", n: [0,-1, 0],  c: (hx,hy,hz) => [[-hx,-hy, hz], [ hx,-hy, hz], [ hx,-hy,-hz], [-hx,-hy,-hz]], dim: (w,h,d) => [w, d] }
];

function mcBox(bone, x, y, z, w, h, d, defaultPainter, painters = {}, density = 4) {
  bone.boxes.push({
    min: [x - w / 2, y - h / 2, z - d / 2],
    max: [x + w / 2, y + h / 2, z + d / 2],
  });
  for (const face of FACE_SPEC) {
    const [fw, fh] = face.dim(w, h, d);
    const width = Math.max(4, Math.round(fw * density));
    const height = Math.max(4, Math.round(fh * density));
    const pixels = Buffer.alloc(width * height * 3);
    const painter = painters[face.key] ?? defaultPainter;
    const draw = painter.draw ?? painter;
    draw({width, height, pixels}, width, height, face.key);
    const corners = face.c(w / 2, h / 2, d / 2).map(([dx, dy, dz]) => [x + dx, y + dy, z + dz]);
    bone.faces.push({
      corners, normal: face.n, emissive: painter.emissive ?? false,
      tile: [width, height, pixels.toString("base64")],
    });
  }
}

function rig(body, head, arms, legs, extra) {
  const [right_arm, left_arm] = arms;
  const [right_leg, left_leg] = legs;
  const bones = {body, head, left_arm, right_arm, left_leg, right_leg};
  if (extra?.faces.length) bones.extra = extra;
  return bones;
}

module.exports = { Bone, mcBox, rig, drawRivet, fillCraft, mixRgb, mulberry32, pxRect, shiftRgb };
