'use strict';
// 设备造型工具：方料、多棱件、薄板，配逐笔画的像素纹样；明暗烘在顶点色里。单位是格，一格 32 像素。
window.Kit = (() => {
  const S = Stage, T = S.T, { noise, mix, clamp } = S, TAU = Math.PI * 2, PX = 32;

  // ---------------------------------------------------------------- 色阶：每种料五级，从暗到亮
  const PAL = {
    night: [0x0c1220, 0x141d30, 0x1e2a43, 0x2b3a59, 0x435679], iron: [0x101418, 0x1a2026, 0x262e36, 0x36414b, 0x56636e], bronze: [0x17130f, 0x241d16, 0x342a1f, 0x4a3b2a, 0x6e5940],
    teal: [0x0a1f24, 0x113138, 0x19464d, 0x266066, 0x448a8b], lacquer: [0x0e0b12, 0x17131d, 0x221c2b, 0x31293d, 0x50445f], jade: [0x245346, 0x37705d, 0x4f9179, 0x77b39a, 0xb6dfcb],
    gold: [0x6b4414, 0x9a6a22, 0xc89338, 0xe6bd62, 0xfbe7ad], silver: [0x4d5b6b, 0x73849a, 0x9db0c0, 0xc6d5df, 0xf1f8fb], copper: [0x4c2817, 0x74402a, 0x9d5f3c, 0xc08556, 0xe3b585],
    marble: [0x8d979b, 0xadb7b8, 0xcbd3d1, 0xe1e7e3, 0xf8fbf7], slate: [0x23292f, 0x323a41, 0x454e55, 0x5c666c, 0x7f898d], sand: [0x5b3b2c, 0x7b5340, 0x9a6d54, 0xb68a6d, 0xd5b194], mossy: [0x2f3a2b, 0x414f39, 0x566548, 0x6f7f5c, 0x94a27c],
    ice: [0x4f8fc4, 0x7ab6e0, 0xa6d6f2, 0xcfedfb, 0xffffff], violet: [0x2c1550, 0x4a2880, 0x7044b4, 0x9d70dc, 0xd9bcff], ember: [0x9c2406, 0xdb4c0c, 0xff8a24, 0xffc255, 0xfff0b8], skin: [0x8f7550, 0xb39a70, 0xd3bd92, 0xe8d8b4, 0xfaf1d8],
    water: [0x2f6f9c, 0x4a94c4, 0x74b8de, 0xa8d8f0, 0xe4f6ff],
    bark: [0x241a12, 0x38291b, 0x4e3b27, 0x685036, 0x8a6d4b], paper: [0xa9a08c, 0xcfc8b4, 0xe9e4d4, 0xf6f3e8, 0xffffff], red: [0x4a100e, 0x741c17, 0xa02c22, 0xc64a36, 0xe88466], violetglow: [0x6a38c0, 0x8f5ae6, 0xb78aff, 0xdcc2ff, 0xffffff], sunglow: [0xc97a14, 0xf0a52c, 0xffd060, 0xffe9a4, 0xffffff],
  };
  const ramp = Object.fromEntries(Object.entries(PAL).map(([k, l]) => [k, l.map(h => [h >> 16 & 255, h >> 8 & 255, h & 255])]));
  const tint = (pal, v) => { const r = ramp[pal], x = clamp(Math.round(v * 2) / 2, 0, 4), i = Math.min(3, Math.floor(x)), f = x - i; return r[i].map((c, k) => Math.round(mix(c, r[i + 1][k], f))); };

  // ---------------------------------------------------------------- 像素画布
  function pix(w, h, pal, { seed = 1, grain = .055, long = 4, tall = false, lv = 2, fade = 0 } = {}) {
    const pals = new Array(w * h).fill(pal), val = new Float32Array(w * h).fill(lv), glow = new Uint8Array(w * h), p = { w, h };
    const inside = (x, y) => x >= 0 && y >= 0 && x < w && y < h, at = (x, y) => y * w + x;
    // 底子只撒少量短划，亮暗各半
    for (let i = 0; i < w * h * grain / 2; i++) { const x = Math.floor(noise(i, seed, 1) * w), y = Math.floor(noise(i, seed, 2) * h), l = 1 + Math.floor(noise(i, seed, 3) * long), d = noise(i, seed, 4) > .5 ? .5 : -.5; for (let k = 0; k < l; k++) { const a = tall ? x : x + k, b = tall ? y + k : y; if (inside(a, b)) val[at(a, b)] = lv + d; } }
    if (fade) for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) val[at(x, y)] += fade * (.5 - y / h);
    p.set = (x, y, pl, v, g = 0) => { x = Math.round(x); y = Math.round(y); if (inside(x, y)) { const i = at(x, y); pals[i] = pl ?? pals[i]; val[i] = v; glow[i] = g; } };
    p.add = (x, y, v) => { if (inside(x, y)) val[at(x, y)] += v; };
    p.rect = (x0, y0, x1, y1, pl, v, g = 0) => { for (let y = Math.round(y0); y < y1; y++) for (let x = Math.round(x0); x < x1; x++) p.set(x, y, pl, v, g); };
    // 一笔：折线落成像素，粗细 t
    const pen = () => { const m = new Set(), q = { m }; q.dot = (x, y, t = 1) => { for (let a = 0; a < t; a++) for (let b = 0; b < t; b++) if (inside(x + a, y + b)) m.add(at(x + a, y + b)); return q; };
      q.line = (pts, t = 1) => { for (let i = 1; i < pts.length; i++) { const [a, b] = pts[i - 1], [c, d] = pts[i], n = Math.max(1, Math.round(Math.max(Math.abs(c - a), Math.abs(d - b)))); for (let k = 0; k <= n; k++) q.dot(Math.round(mix(a, c, k / n)), Math.round(mix(b, d, k / n)), t); } return q; };
      q.arc = (x, y, r, a = 0, b = TAU, t = 1, ry = r) => { const n = Math.max(8, Math.ceil(r * Math.abs(b - a))); return q.line(Array.from({ length: n + 1 }, (_, i) => { const k = mix(a, b, i / n); return [x + Math.cos(k) * r, y + Math.sin(k) * ry]; }), t); };
      q.fill = (x0, y0, x1, y1) => { for (let y = Math.round(y0); y < y1; y++) for (let x = Math.round(x0); x < x1; x++) q.dot(x, y); return q; };
      q.poly = pts => { const ys = pts.map(v => v[1]); for (let y = Math.floor(Math.min(...ys)); y <= Math.max(...ys); y++) for (let x = 0; x < w; x++) { let c = false; for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) { const [a, b] = pts[i], [e, f] = pts[j]; if ((b > y + .5) !== (f > y + .5) && x + .5 < (e - a) * (y + .5 - b) / (f - b) + a) c = !c; } if (c) q.dot(x, y); } return q; };
      // 左右对称的纹样画一半，翻过去
      q.mirror = () => { for (const i of [...m]) m.add(at(w - 1 - i % w, Math.floor(i / w))); return q; }; return q; };
    p.pen = pen;
    // 压成阳纹：受光边亮一级，右下落一道影；glow 让线自己发光
    p.ink = (q, pl, { v = 2.5, raise = true, light = 0 } = {}) => { const m = q.m; if (raise) for (const i of m) for (const d of [w, 1, w + 1]) { const j = i + d; if (!m.has(j) && (d !== 1 || (i + 1) % w) && j < w * h && !glow[j]) val[j] = Math.max(0, val[j] - 1.1); }
      for (const i of m) { const up = m.has(i - w), left = m.has(i - 1), down = m.has(i + w); pals[i] = pl; val[i] = v + (raise ? (!up ? 1 : !left ? .5 : !down ? -.5 : 0) : 0); glow[i] = light ? Math.round(light * 255) : 0; } return p; };
    // 沉线：刻进去的缝
    p.carve = (q, d = 1.1) => { for (const i of q.m) { val[i] = Math.max(0, val[i] - d); const j = i + w; if (!q.m.has(j) && j < w * h) val[j] += .5; } return p; };
    p.canvas = lights => { const c = document.createElement('canvas'); c.width = w; c.height = h; const x = c.getContext('2d'), img = x.createImageData(w, h); for (let i = 0; i < w * h; i++) { const [r, g, b] = tint(pals[i], val[i]), k = lights ? glow[i] / 255 : 1; img.data.set([r * k, g * k, b * k, 255], i * 4); } x.putImageData(img, 0, 0); return c; };
    p.lit = () => glow.some(g => g); return p;
  }

  // ---------------------------------------------------------------- 纹样
  // 方回纹：从外往里转的折线
  const coil = (x, y, s, flip = 1, step = 3) => { const pts = []; let a = 0, b = 0, c = s, d = s; const X = v => flip > 0 ? x + v : x + s - v; pts.push([X(0), y + s]); while (c - a > step - 1 && d - b > step - 1) { pts.push([X(a), y + b], [X(c), y + b], [X(c), y + d - step]); a += step; d -= step; if (c - a < step) break; pts.push([X(a), y + d]); b += step; c -= step; if (d - b < step) break; } return pts; };
  // 一排回纹
  const fret = (p, q, x0, y0, x1, s, t = 1) => { const n = Math.max(1, Math.round((x1 - x0) / (s + 3))), gap = (x1 - x0) / n; for (let i = 0; i < n; i++) q.line(coil(Math.round(x0 + i * gap + (gap - s) / 2), y0, s, i % 2 ? -1 : 1, t + 2), t); return q; };
  // 委角框：四角往里退一步
  const frame = (q, x0, y0, x1, y1, n = 3, t = 1) => q.line([[x0 + n, y0], [x1 - n, y0], [x1 - n, y0 + n], [x1, y0 + n], [x1, y1 - n], [x1 - n, y1 - n], [x1 - n, y1], [x0 + n, y1], [x0 + n, y1 - n], [x0, y1 - n], [x0, y0 + n], [x0 + n, y0 + n], [x0 + n, y0]], t);
  // 细雷纹地：压暗一点的小回纹，铺满
  const ground = (p, s = 8, d = .7) => { const q = p.pen(); for (let y = 2, r = 0; y < p.h - 2; y += s + 2, r++) for (let x = 2; x < p.w - 2; x += s + 2) q.line(coil(x, y, s - 2, (r + Math.round(x / (s + 2))) % 2 ? 1 : -1, 2)); return p.carve(q, d); };
  // 如意云头：中间一朵，两边拖尾
  const ruyi = (q, x, y, s, t = 1) => { for (const d of [-1, 1]) { q.arc(x + d * s * .55, y, s * .5, d > 0 ? 2.6 : .54, d > 0 ? -2.1 : 5.24, t); q.arc(x + d * s * .55, y, s * .2, 0, TAU, t); q.line([[x + d * s, y + s * .2], [x + d * s * 1.5, y + s * .6], [x + d * s * 2.5, y + s * .6], [x + d * s * 2.9, y + s * .25]], t); } q.arc(x, y - s * .55, s * .5, Math.PI * .9, Math.PI * 2.1, t); return q; };
  const ART = {
    // 素面：上亮下暗，四边压一道
    plain: (p) => { const q = p.pen(); q.line([[0, p.h - 1], [p.w - 1, p.h - 1]]).line([[p.w - 1, 0], [p.w - 1, p.h - 1]]); p.carve(q, .8); for (let x = 0; x < p.w; x++) p.add(x, 0, 1); for (let y = 0; y < p.h; y++) p.add(0, y, .5); },
    edged: (p, c) => { ART.plain(p); if (p.w > 12 && p.h > 12) p.ink(frame(p.pen(), 3, 3, p.w - 5, p.h - 5, 3), c.trim); },
    fret: (p, c) => { ART.plain(p); const s = Math.max(5, Math.min(13, p.h - 8)), y = Math.floor((p.h - s) / 2), q = p.pen(); if (p.h > 15) { q.line([[0, y - 3], [p.w, y - 3]]).line([[0, y + s + 3], [p.w, y + s + 3]]); } p.ink(fret(p, q, 2, y, p.w - 3, s), c.trim); },
    tiles: (p) => { const q = p.pen(); for (let y = 0, r = 0; y < p.h; y += 16, r++) { q.line([[0, y], [p.w, y]]); for (let x = r % 2 ? 16 : 0; x < p.w; x += 32) q.line([[x, y], [x, y + 15]]); } p.carve(q, 1); },
    ruyi: (p, c) => { ART.plain(p); const s = Math.min(p.h * .26, p.w * .13), n = Math.max(1, Math.round(p.w / (s * 7))), q = frame(p.pen(), 3, 3, p.w - 5, p.h - 5, 3); for (let i = 0; i < n; i++) ruyi(q, p.w * (i + .5) / n, p.h * .5, s); p.ink(q, c.trim); },
    // 兽面：雷纹地上一张左右对称的脸，眼睛发光
    beast: (p, c) => {
      ground(p); ART.plain(p); const u = p.h / 78, X = v => p.w / 2 - .5 + v * u * 1.06, Y = v => v * u, t = Math.max(2, Math.round(2 * u)), q = p.pen(), P = (...l) => l.map(([a, b]) => [X(a), Y(b)]);
      q.poly(P([0, 5], [5, 11], [3, 17], [5, 24], [4, 46], [10, 50], [10, 56], [0, 56])).line(P([14, 24], [14, 7], [52, 7], [52, 24], [41, 24], [41, 15], [25, 15]), t).line(P([10, 30], [16, 25], [36, 25], [46, 31], [58, 31], [58, 18]), t + 1).line(P([14, 40], [20, 35], [34, 35], [40, 41], [33, 47], [19, 47], [14, 40]), t)
        .line(P([46, 38], [62, 38], [62, 58], [48, 58], [48, 46], [56, 46], [56, 52]), t).line(P([10, 60], [22, 60], [28, 54], [40, 54], [44, 64], [34, 64]), t); for (const a of [14, 30]) q.poly(P([a, 62], [a + 7, 62], [a + 3, 73])); q.poly(P([64, 6], [66, 6], [66, 62], [64, 62]));
      p.ink(q.mirror(), c.trim); const e = p.pen().poly(P([21, 38], [33, 38], [35, 41], [32, 44], [21, 44], [18, 41])).mirror(); p.ink(e, 'ember', { v: 3, raise: false, light: 1 }); const b = p.pen().fill(X(25), Y(38), X(28.5), Y(45)).mirror(); p.ink(b, 'bronze', { v: 0, raise: false });
    },
    // 雷纹板：细雷纹地，当中一道折电
    bolt: (p, c) => { ground(p); ART.plain(p); p.ink(frame(p.pen(), 3, 3, p.w - 5, p.h - 5, 4), c.trim); const q = p.pen(), x = p.w / 2, tall = p.h > p.w; if (tall) { const n = Math.max(3, Math.round(p.h / 15)), a = Math.min(6, p.w * .17); q.line(Array.from({ length: n + 1 }, (_, i) => [x + (i % 2 ? a : -a), mix(9, p.h - 11, i / n)]), 2); } else for (const d of [-1, 1]) q.line([[x + d * p.w * .12, p.h * .5], [x + d * p.w * .2, p.h * .32], [x + d * p.w * .26, p.h * .68], [x + d * p.w * .34, p.h * .32], [x + d * p.w * .42, p.h * .5]], 2); p.ink(q, c.line, { v: 2.5, raise: false, light: .9 }); },
    // 海水：叠弧，顶上一道浪沫
    wave: (p, c) => { const q = p.pen(), r = 11; for (let y = p.h + 4, k = 0; y > 9; y -= 6, k++) for (let x = (k % 2) * r; x < p.w + r; x += r * 2) { q.arc(x, y, r - 1, Math.PI, TAU); q.arc(x, y, r - 5, Math.PI, TAU); } p.carve(q, .8); ART.plain(p); const f = p.pen(); for (let x = 0; x < p.w + 12; x += 16) f.arc(x, 9, 5, Math.PI, TAU, 2).arc(x + 4, 8, 2.4, Math.PI * .9, TAU * .98); f.line([[0, 2], [p.w, 2]]); p.ink(f, c.trim); },
    // 冰裂：银线随机折断，几朵六出花
    crack: (p, c) => { const pts = Array.from({ length: Math.ceil(p.w * p.h / 420) + 3 }, (_, i) => [noise(i, 1, 31) * p.w, noise(i, 2, 31) * p.h]), q = p.pen(); for (let y = 0; y < p.h; y++) for (let x = 0; x < p.w; x++) { let a = 1e9, b = 1e9; for (const [m, n] of pts) { const d = Math.hypot(x - m, y - n); if (d < a) { b = a; a = d; } else if (d < b) b = d; } if (b - a < .95) q.dot(x, y); } p.ink(q, c.trim, { v: 1.5, raise: false }); ART.plain(p); const f = frame(p.pen(), 3, 3, p.w - 5, p.h - 5, 4); if (p.h > 26) for (let i = 0, n = Math.max(1, Math.round(p.w / 44)); i < n; i++) for (let k = 0; k < 6; k++) { const a = k / 6 * TAU, x = p.w * (i + .5) / n, y = p.h / 2; f.line([[x, y], [x + Math.cos(a) * 8, y + Math.sin(a) * 8]]); f.line([[x + Math.cos(a) * 5, y + Math.sin(a) * 5], [x + Math.cos(a + .5) * 8, y + Math.sin(a + .5) * 8]]); } p.ink(f, c.trim, { v: 3 }); },
    // 刻度：一圈长短线
    ticks: (p, c) => { ART.plain(p); const q = p.pen(); q.line([[0, 2], [p.w, 2]]).line([[0, p.h - 3], [p.w, p.h - 3]]); for (let x = 2, i = 0; x < p.w; x += 4, i++) q.line([[x, 3], [x, i % 4 ? p.h * .4 : p.h * .68]]); p.ink(q, c.trim); },
    studs: (p, c) => { ART.plain(p); const q = p.pen(), n = Math.max(2, Math.round(p.w / 12)), m = Math.max(1, Math.round(p.h / 12)); for (let i = 0; i < n; i++) for (let j = 0; j < m; j++) q.arc(p.w * (i + .5) / n, p.h * (j + .5) / m, 1.6, 0, TAU, 2); p.ink(q, c.trim); },
    bark: (p) => { const q = p.pen(); for (let x = 0; x < p.w; x += 5) { const o = Math.floor(noise(x, 3) * 9), pts = []; for (let y = -4; y < p.h + 6; y += 6) pts.push([x + Math.round(Math.sin(y * .21 + x) * 1.6), y + o % 4]); q.line(pts); } p.carve(q, 1.2); },
    facet: (p) => { for (let y = 0; y < p.h; y++) for (let x = 0; x < p.w; x++) { const k = (x * .9 + y * .55) / p.w, m = (x * 1.4 - y * .4) / p.w; p.add(x, y, (k % 1 < .18 ? 1 : k % 1 < .45 ? .4 : -.3) + ((m + 9) % .7 < .08 ? 1 : 0)); } },
    drum: (p, c) => { const n = p.w, m = n / 2 - .5; for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { const d = Math.hypot(x - m, y - m) / m; if (d > .86) p.set(x, y, 'gold', d > .96 ? 1 : 2.5 + (y < m ? .5 : -.5)); else if (d > .8) p.set(x, y, 'red', 1); } const q = p.pen(); for (let i = 0; i < 3; i++) for (let k = 0; k < 40; k++) { const a = i / 3 * TAU + k / 40 * 2.5, r = m * mix(.62, .1, k / 40), w = Math.round(m * .2 * Math.sin((k + 4) / 44 * 3.1) + 1); q.dot(Math.round(m + Math.cos(a) * r - w / 2), Math.round(m + Math.sin(a) * r - w / 2), w); } p.ink(q, 'violet', { v: 2, raise: false, light: .35 }); },
    // 谷纹璧：内外两道弦，当中一圈圈谷粒
    bi: (p, c) => { const m = p.w / 2 - .5, q = p.pen(); q.arc(m, m, m - 3, 0, TAU, 2).arc(m, m, m * .63, 0, TAU, 2).arc(m, m, m * .58).arc(m, m, m * .3, 0, TAU, 2); for (const [r, n] of [[.86, 30], [.72, 26], [.5, 18], [.4, 14]]) for (let i = 0; i < n; i++) { const a = (i + (r * 10 % 2 > 1 ? .5 : 0)) / n * TAU, x = m + Math.cos(a) * r * m, y = m + Math.sin(a) * r * m; q.dot(Math.round(x - 1), Math.round(y - 1), 3); } p.ink(q, 'jade', { v: 3 }); },
    dial: (p, c) => { const m = p.w / 2 - .5, q = p.pen(); for (const r of [.96, .8, .5, .44]) q.arc(m, m, m * r, 0, TAU, 1); for (let i = 0; i < 96; i++) { const a = i / 96 * TAU, r = i % 8 ? .86 : .81; q.line([[m + Math.cos(a) * m * r, m + Math.sin(a) * m * r], [m + Math.cos(a) * m * .95, m + Math.sin(a) * m * .95]]); } for (let i = 0; i < 12; i++) { const a = i / 12 * TAU; q.poly([[m + Math.cos(a) * m * .76, m + Math.sin(a) * m * .76], [m + Math.cos(a + .1) * m * .56, m + Math.sin(a + .1) * m * .56], [m + Math.cos(a - .1) * m * .56, m + Math.sin(a - .1) * m * .56]]); } p.ink(q, c.trim); },
    // 阵台面：大石板，当中一圈阵图；线的颜色随各州
    floor: (p, c) => {
      const g = p.pen(), m = p.w / 2 - .5; for (let y = 0, r = 0; y < p.h; y += 32, r++) { g.line([[0, y], [p.w, y]]); for (let x = r % 2 ? 24 : 0; x < p.w; x += 48) g.line([[x, y], [x, y + 31]]); } p.carve(g, .9);
      const R = Math.min(p.w, p.h) / 2 - 8, cy = p.h / 2 - .5, q = p.pen(); q.arc(m, cy, R, 0, TAU, 2).arc(m, cy, R - 5).arc(m, cy, R * .68, 0, TAU, 2).arc(m, cy, R * .64);
      [7, 3, 5, 1, 0, 4, 2, 6].forEach((bits, i) => { const a = i / 8 * TAU - Math.PI / 2, u = [Math.cos(a), Math.sin(a)], v = [-u[1], u[0]]; for (let k = 0; k < 3; k++) { const r = R * (.74 + k * .065), l = R * .11, seg = bits >> k & 1 ? [[-l, l]] : [[-l, -l * .22], [l * .22, l]]; for (const [s, e] of seg) q.line([[m + u[0] * r + v[0] * s, cy + u[1] * r + v[1] * s], [m + u[0] * r + v[0] * e, cy + u[1] * r + v[1] * e]], 3); } });
      for (let i = 0; i < 16; i++) { const a = (i + .5) / 16 * TAU; q.line([[m + Math.cos(a) * R * .6, cy + Math.sin(a) * R * .6], [m + Math.cos(a + .196) * R * .46, cy + Math.sin(a + .196) * R * .46], [m + Math.cos(a + .393) * R * .6, cy + Math.sin(a + .393) * R * .6]]); } p.ink(q, c.line, { v: 2.5, raise: false, light: c.shine ?? .55 }); },
    slot: (p, c) => { ART.plain(p); p.ink(frame(p.pen(), 3, 3, p.w - 5, p.h - 5, 3), c.trim); const q = frame(p.pen(), 11, Math.round(p.h / 2) - 5, p.w - 13, Math.round(p.h / 2) + 4, 2); p.ink(q, c.line, { v: 3, raise: false, light: 1 }); },
  };
  // 材质名写成“料:纹样:包边:发光线”，例如 night:bolt:gold
  const made = {}, glows = {};
  const big = { floor: 1, drum: 1, bi: 1, dial: 1 };
  function skin(name, w = 1, h = 1) {
    const [pal, art = 'plain', trim = 'gold', line = trim] = name.split(':'), W = Math.max(4, Math.round(w * PX)), H = Math.max(4, Math.round(h * PX)), key = name + '|' + W + 'x' + H;
    return made[key] ??= (() => {
      const p = pix(W, H, pal, { seed: pal.length * 3 + W, tall: art === 'bark', grain: pal === 'ember' ? .2 : ['ice', 'violet'].includes(pal) ? .02 : .05, fade: big[art] || ['ice', 'violet', 'ember'].includes(pal) ? 0 : .5 }); ART[art](p, { trim, line });
      const map = texture(p.canvas()), lit = ['ember', 'violetglow', 'sunglow'].includes(pal), m = lit ? new T.MeshBasicMaterial({ map, vertexColors: true, side: T.DoubleSide }) : new T.MeshLambertMaterial({ map, vertexColors: true, side: T.DoubleSide });
      if (!lit && p.lit()) { m.emissive = new T.Color(0xffffff); m.emissiveMap = texture(p.canvas(true)); (glows[line] ??= []).push(m); if (art === 'bolt') (glows.bolt ??= []).push(m); } if (pal === 'ice') { m.emissive = new T.Color(0x2f76ad); m.emissiveIntensity = .34; } if (pal === 'violet') { m.emissive = new T.Color(0x5a22b4); m.emissiveIntensity = .36; }
      m.userData.lit = lit; return m;
    })();
  }
  function texture(c) { const t = new T.CanvasTexture(c); t.shared = true; t.magFilter = T.NearestFilter; t.minFilter = T.LinearMipmapLinearFilter; t.anisotropy = 8; t.encoding = T.sRGBEncoding; t.wrapS = t.wrapT = T.RepeatWrapping; return t; }
  const shine = (line, k) => (glows[line] || []).forEach(m => { m.emissiveIntensity = k; });

  // ---------------------------------------------------------------- 形体
  const v3 = (x, y, z) => new T.Vector3(x, y, z), A = v3(), B = v3(), C = v3();
  function kit() {
    const list = [], stack = [new T.Matrix4()], me = { list }, top = () => stack[stack.length - 1];
    // 一个面：四角逆时针，uv 铺满一张专门画的图；mat 是材质名，w、h 是这张图的格数
    me.face = (mat, pts, uvs, { w = 1, h = 1, shade = 1 } = {}) => {
      const q = pts.map(p => v3(...p).applyMatrix4(top())); A.subVectors(q[1], q[0]); B.subVectors(q[2], q[0]); C.crossVectors(A, B); if (C.lengthSq() < 1e-10 && q[3]) { B.subVectors(q[3], q[0]); A.subVectors(q[2], q[0]); C.crossVectors(A, B); } if (C.lengthSq() < 1e-12) return me;
      list.push({ m: skin(mat, w, h), q, uvs, n: C.clone().normalize(), shade }); return me;
    };
    const full = [[0, 0], [1, 0], [1, 1], [0, 1]], len = (a, b) => Math.hypot(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
    me.quad = (mat, pts, shade) => me.face(mat, pts, full, { w: (len(pts[0], pts[1]) + len(pts[3], pts[2])) / 2, h: (len(pts[0], pts[3]) + len(pts[1], pts[2])) / 2, shade });
    me.at = (x, y, z, fn, { rx = 0, ry = 0, rz = 0, s = 1 } = {}) => { const m = new T.Matrix4().compose(v3(x, y, z), new T.Quaternion().setFromEuler(new T.Euler(rx, ry, rz, 'YXZ')), Array.isArray(s) ? v3(...s) : v3(s, s, s)); stack.push(top().clone().multiply(m)); fn(me); stack.pop(); return me; };
    me.around = (n, fn, from = 0) => { for (let i = 0; i < n; i++) { const a = from + i / n * TAU; me.at(0, 0, 0, () => fn(i, a), { ry: a }); } return me; };
    // 上下两个矩形之间的台体：[x, z, 半宽, 半深, 高]。skins 可以分面给：front back left right top bottom side
    me.loft = (mat, a, b, skins = {}) => {
      const r = ([x, z, w, d, y]) => [[x - w, y, z + d], [x + w, y, z + d], [x + w, y, z - d], [x - w, y, z - d]], lo = r(a), hi = r(b), side = skins.side ?? mat;
      [['front', 0, 1], ['right', 1, 2], ['back', 2, 3], ['left', 3, 0]].forEach(([k, i, j]) => skins[k] !== null && me.quad(skins[k] ?? side, [lo[i], lo[j], hi[j], hi[i]])); if (skins.top !== null) me.quad(skins.top ?? mat, hi, 1.06); if (skins.bottom !== null && a[4] > .02) me.quad(skins.bottom ?? mat, [lo[3], lo[2], lo[1], lo[0]], .8); return me;
    };
    // 方料，cut 是倒棱；棱面亮一点，轮廓就清楚
    me.box = (mat, x0, y0, z0, x1, y1, z1, cut = 0, skins = {}) => {
      const c = Math.min(cut, (x1 - x0) / 2.2, (y1 - y0) / 2.2, (z1 - z0) / 2.2), cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, w = (x1 - x0) / 2, d = (z1 - z0) / 2; if (c <= 0) return me.loft(mat, [cx, cz, w, d, y0], [cx, cz, w, d, y1], skins);
      const side = skins.side ?? mat, edge = mat.split(':')[0], r = (q, e) => [[x0 + q, 0, z1 - e], [x1 - q, 0, z1 - e], [x1 - e, 0, z1 - q], [x1 - e, 0, z0 + q], [x1 - q, 0, z0 + e], [x0 + q, 0, z0 + e], [x0 + e, 0, z0 + q], [x0 + e, 0, z1 - q]], lift = (p, y) => [p[0], y, p[2]], o = r(c, 0), t = r(c, c), names = ['front', , 'right', , 'back', , 'left'];
      for (let i = 0; i < 8; i++) { const j = (i + 1) % 8, flat = i % 2 === 0, m = flat ? skins[names[i]] ?? side : edge, l = flat ? 1 : 1.22; me.quad(m, [lift(o[i], y0 + c), lift(o[j], y0 + c), lift(o[j], y1 - c), lift(o[i], y1 - c)], l); if (flat) { me.quad(edge, [lift(o[i], y1 - c), lift(o[j], y1 - c), lift(t[j], y1), lift(t[i], y1)], 1.3); me.quad(edge, [lift(t[i], y0), lift(t[j], y0), lift(o[j], y0 + c), lift(o[i], y0 + c)], .8); } else { me.face(edge, [lift(o[i], y1 - c), lift(o[j], y1 - c), lift(t[i], y1)], [[0, 0], [1, 0], [.5, 1]], { w: c, h: c, shade: 1.3 }); } }
      me.quad(skins.top ?? mat, [[x0 + c, y1, z1 - c], [x1 - c, y1, z1 - c], [x1 - c, y1, z0 + c], [x0 + c, y1, z0 + c]], 1.06); return me.quad(skins.bottom ?? mat, [[x0 + c, y0, z0 + c], [x1 - c, y0, z0 + c], [x1 - c, y0, z1 - c], [x0 + c, y0, z1 - c]], .8);
    };
    // 多棱件：profile 是 [半径, 高, 材质] 折线，外壁由下往上、再往里收。turn 让棱面正对前方
    me.prism = (profile, n = 8, { turn = Math.PI / n, mat, every = 1, shade = 1 } = {}) => {
      const at = (r, k, y) => { const a = k / n * TAU - turn; return [Math.sin(a) * r, y, Math.cos(a) * r]; };
      for (let j = 1; j < profile.length; j++) { const [r0, y0] = profile[j - 1], [r1, y1, m = mat] = profile[j]; if (m === null || Math.hypot(r1 - r0, y1 - y0) < 1e-5) continue; for (let i = 0; i < n; i += 1) { const p = [at(r0, i, y0), at(r0, i + 1, y0), at(r1, i + 1, y1), at(r1, i, y1)]; if (r0 < 1e-4) me.face(m, [p[0], p[2], p[3]], [[.5, 0], [1, 1], [0, 1]], { w: len(p[2], p[3]), h: Math.hypot(r1 - r0, y1 - y0), shade }); else if (r1 < 1e-4) me.face(m, [p[0], p[1], p[2]], [[0, 0], [1, 0], [.5, 1]], { w: len(p[0], p[1]), h: Math.hypot(r1 - r0, y1 - y0), shade }); else me.quad(m, p, shade); } } return me;
    };
    // 环：r0 内径 r1 外径。face 上下两面，rim 外壁，hole 内壁
    me.hoop = (r0, r1, y0, y1, { n = 24, face, rim = face, hole = face, turn = 0 } = {}) => me.prism([[r0, y0], [r1, y0, face], [r1, y1, rim], [r0, y1, face], [r0, y0, hole]], n, { turn });
    // 圆面：整张图贴一个圆
    me.disc = (mat, r, y, n = 24, s = r * 2) => { const p = Array.from({ length: n }, (_, i) => { const a = i / n * TAU; return [Math.sin(a) * r, y, Math.cos(a) * r]; }), u = Array.from({ length: n }, (_, i) => { const a = i / n * TAU; return [.5 + Math.sin(a) * .5, .5 - Math.cos(a) * .5]; }); for (let i = 1; i < n - 1; i++) me.face(mat, [p[0], p[i], p[i + 1]], [u[0], u[i], u[i + 1]], { w: s, h: s }); return me; };
    // 薄板：xy 平面里的轮廓，沿 z 拉厚；整张图铺在外框上
    me.plate = (mat, pts, z0, z1, edge = mat, shade = 1) => {
      const flat = pts.map(p => new T.Vector2(...p)); if (T.ShapeUtils.area(flat) < 0) flat.reverse(); const xs = flat.map(p => p.x), ys = flat.map(p => p.y), x = Math.min(...xs), y = Math.min(...ys), w = Math.max(...xs) - x, h = Math.max(...ys) - y, uv = p => [(p.x - x) / w, (p.y - y) / h];
      for (const t of T.ShapeUtils.triangulateShape(flat, [])) { const q = t.map(i => flat[i]); me.face(mat, q.map(p => [p.x, p.y, z1]), q.map(uv), { w, h, shade }); q.reverse(); me.face(mat, q.map(p => [p.x, p.y, z0]), q.map(uv), { w, h, shade }); }
      flat.forEach((p, i) => { const q = flat[(i + 1) % flat.length]; me.quad(edge, [[p.x, p.y, z0], [q.x, q.y, z0], [q.x, q.y, z1], [p.x, p.y, z1]], 1.15); }); return me;
    };
    // 晶：六棱，肩上收尖
    me.spike = (mat, r, h, n = 6, turn = 0) => me.prism([[r * .72, 0], [r, h * .2, mat], [r * .8, h * .7, mat], [0, h, mat]], n, { turn });

    // ---------------------------------------------------------------- 烘明暗：把形体记进小格子，每个顶点往外打一圈线，挡得越多越暗
    me.done = ({ floor = 0, cast = true, soft = 1 } = {}) => {
      const lo = v3(1e9, 1e9, 1e9), hi = v3(-1e9, -1e9, -1e9); for (const f of list) for (const p of f.q) { lo.min(p); hi.max(p); } const c = .125, nx = Math.ceil((hi.x - lo.x) / c) + 2, ny = Math.ceil((hi.y - lo.y) / c) + 2, nz = Math.ceil((hi.z - lo.z) / c) + 2, grid = new Uint8Array(nx * ny * nz), cell = (x, y, z) => { const i = Math.floor((x - lo.x) / c) + 1, j = Math.floor((y - lo.y) / c) + 1, k = Math.floor((z - lo.z) / c) + 1; return i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz ? -1 : (k * ny + j) * nx + i; };
      for (const { q, n } of list) for (let t = 2; t < q.length; t++) { const a = q[0], b = q[t - 1], d = q[t], u = Math.max(1, Math.ceil(a.distanceTo(b) / .1)), v = Math.max(1, Math.ceil(a.distanceTo(d) / .1)), m = Math.max(u, v); for (let i = 0; i <= m; i++) for (let j = 0; j <= m - i; j++) { const s = i / m, r = j / m, k = cell(a.x + (b.x - a.x) * s + (d.x - a.x) * r - n.x * .07, a.y + (b.y - a.y) * s + (d.y - a.y) * r - n.y * .07, a.z + (b.z - a.z) * s + (d.z - a.z) * r - n.z * .07); if (k >= 0) grid[k] = 1; } }
      const seen = new Map(), N = 14, FAR = 1.7, dirs = Array.from({ length: N }, (_, i) => { const z = Math.sqrt(1 - (i + .5) / N * .96), r = Math.sqrt(1 - z * z), a = i * 2.39996; return [Math.cos(a) * r, Math.sin(a) * r, z]; });
      const dark = (p, n) => { const key = Math.round((p.x - lo.x) * 32) * 73856093 ^ Math.round((p.y - lo.y) * 32) * 19349663 ^ Math.round((p.z - lo.z) * 32) * 83492791 ^ Math.round(n.x * 7 + 8) * 40503 ^ Math.round(n.y * 7 + 8) * 2654435 ^ Math.round(n.z * 7 + 8) * 97; const old = seen.get(key); if (old !== undefined) return old;
        const t = Math.abs(n.y) > .9 ? [1, 0, 0] : [0, 1, 0], bx = t[1] * n.z - t[2] * n.y, by = t[2] * n.x - t[0] * n.z, bz = t[0] * n.y - t[1] * n.x, l = Math.hypot(bx, by, bz), X = [bx / l, by / l, bz / l], Y = [n.y * X[2] - n.z * X[1], n.z * X[0] - n.x * X[2], n.x * X[1] - n.y * X[0]]; let hit = 0;
        for (const [a, b, d] of dirs) { const dx = X[0] * a + Y[0] * b + n.x * d, dy = X[1] * a + Y[1] * b + n.y * d, dz = X[2] * a + Y[2] * b + n.z * d; for (let s = .17; s < FAR; s += .14) { const y = p.y + dy * s; if (y < floor) { hit += .55 * (1 - s / FAR); break; } const k = cell(p.x + dx * s, y, p.z + dz * s); if (k >= 0 && grid[k]) { hit += 1 - s / FAR * .7; break; } } }
        const v = 1 - Math.min(1, hit / N * 1.25) * .68 * soft; seen.set(key, v); return v; };
      const sets = new Map(), V = v3(), put = (b, p, n, uv, l) => { b.p.push(p.x, p.y, p.z); b.n.push(n.x, n.y, n.z); b.u.push(uv[0], uv[1]); b.c.push(l, l, l); };
      for (const { m, q, uvs, n, shade } of list) { const b = sets.get(m) ?? { p: [], n: [], u: [], c: [], i: [] }; sets.set(m, b); const lit = m.userData.lit, lum = p => lit ? shade : shade * dark(p, n) * mix(.86, 1, clamp((p.y - floor) / 2.6));
        if (q.length === 4) { const a = Math.max(1, Math.min(16, Math.round(Math.max(q[0].distanceTo(q[1]), q[3].distanceTo(q[2])) / .42))), d = Math.max(1, Math.min(16, Math.round(Math.max(q[0].distanceTo(q[3]), q[1].distanceTo(q[2])) / .42))), s = b.p.length / 3, bi = (f, i, j) => mix(mix(f(0), f(1), i), mix(f(3), f(2), i), j); for (let j = 0; j <= d; j++) for (let i = 0; i <= a; i++) { V.set(bi(k => q[k].x, i / a, j / d), bi(k => q[k].y, i / a, j / d), bi(k => q[k].z, i / a, j / d)); put(b, V, n, [bi(k => uvs[k][0], i / a, j / d), bi(k => uvs[k][1], i / a, j / d)], lum(V)); } for (let j = 0; j < d; j++) for (let i = 0; i < a; i++) { const o = s + j * (a + 1) + i, c0 = b.c[o * 3] + b.c[(o + a + 2) * 3], c1 = b.c[(o + 1) * 3] + b.c[(o + a + 1) * 3]; if (c0 >= c1) b.i.push(o, o + 1, o + a + 2, o, o + a + 2, o + a + 1); else b.i.push(o, o + 1, o + a + 1, o + 1, o + a + 2, o + a + 1); } }
        else for (let k = 2; k < q.length; k++) { const split = (p, u, deep) => { const e = [p[0].distanceTo(p[1]), p[1].distanceTo(p[2]), p[2].distanceTo(p[0])], w = e.indexOf(Math.max(...e)); if (deep > 7 || e[w] < .6) { const s = b.p.length / 3; p.forEach((v, i) => put(b, v, n, u[i], lum(v))); b.i.push(s, s + 1, s + 2); return; } const x = (w + 1) % 3, y = (w + 2) % 3, mid = p[w].clone().lerp(p[x], .5), um = [(u[w][0] + u[x][0]) / 2, (u[w][1] + u[x][1]) / 2]; split([p[w], mid, p[y]], [u[w], um, u[y]], deep + 1); split([mid, p[x], p[y]], [um, u[x], u[y]], deep + 1); }; split([q[0], q[k - 1], q[k]], [uvs[0], uvs[k - 1], uvs[k]], 0); } }
      const g = new T.Group(); for (const [m, b] of sets) { const o = new T.BufferGeometry(); o.setAttribute('position', new T.Float32BufferAttribute(b.p, 3)); o.setAttribute('normal', new T.Float32BufferAttribute(b.n, 3)); o.setAttribute('uv', new T.Float32BufferAttribute(b.u, 2)); o.setAttribute('color', new T.Float32BufferAttribute(b.c, 3)); o.setIndex(b.i); const s = new T.Mesh(o, m); s.castShadow = cast && !m.userData.lit; s.receiveShadow = !m.userData.lit; g.add(s); } return g;
    };
    return me;
  }
  return { kit, skin, shine, PAL, ART, pix, texture, coil, fret, frame, ruyi };
})();
