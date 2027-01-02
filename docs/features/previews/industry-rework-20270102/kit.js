'use strict';
// 设备造型工具：方料、车削件、弯管、薄板，配上画好的 32 像素材质。单位是格，材质每格铺一次。
window.Kit = (() => {
  const S = Stage, T = S.T, { noise, mix, clamp } = S, N = 32, TAU = Math.PI * 2, cache = {};

  // ---------------------------------------------------------------- 材质
  const rgb = h => [h >> 16 & 255, h >> 8 & 255, h & 255];
  // 五级色阶按噪点取色，再叠花纹；花纹函数给 -1..1，正的提亮，负的压暗
  const wrap = (v, n) => ((v % n) + n) % n;
  const cloudy = (x, y, s, seed) => { const a = x / s, b = y / s, i = Math.floor(a), j = Math.floor(b), m = N / s, u = a - i, v = b - j, n = (p, q) => noise(wrap(p, m), wrap(q, m), seed); return mix(mix(n(i, j), n(i + 1, j), u), mix(n(i, j + 1), n(i + 1, j + 1), u), v); };
  const grain = (seed, big = .74) => (x, y) => cloudy(x, y, 8, seed) * big + noise(x, y, seed) * (1 - big);
  const line = (pts, w = 2) => { const hit = new Set(); for (let i = 1; i < pts.length; i++) { const [a, b] = pts[i - 1], [c, d] = pts[i], n = Math.max(Math.abs(c - a), Math.abs(d - b), 1); for (let k = 0; k <= n; k++) for (let p = 0; p < w; p++) for (let q = 0; q < w; q++) hit.add(wrap(Math.round(mix(a, c, k / n)) + p, N) + ',' + wrap(Math.round(mix(b, d, k / n)) + q, N)); } return (x, y) => hit.has(x + ',' + y); };
  const meander = line([[2, 28], [2, 4], [28, 4], [28, 24], [8, 24], [8, 10], [22, 10], [22, 18], [14, 18], [14, 15]]);
  const relief = on => (x, y) => on(x, y) ? .75 : on(wrap(x - 2, N), wrap(y - 2, N)) ? -.7 : -.12; // 阳纹：亮线，右下一道影
  const scales = (x, y) => { let v = 0; for (let row = -1; row < 4; row++) for (let c = -1; c < 3; c++) { const cx = c * 16 + (row & 1) * 8 + 8, cy = row * 8 + 16, d = Math.hypot(x + .5 - cx, y + .5 - cy); if (d < 9 && y + .5 <= cy) v = [.2, -.5, .6, -.35, .3][Math.min(4, Math.floor(d / 2))] ?? 0; } return v; };
  const cracks = (() => { const c = Array.from({ length: 9 }, (_, i) => [noise(i, 1, 77) * N, noise(i, 2, 77) * N]); return (x, y) => { let a = 99, b = 99; for (const [p, q] of c) for (const i of [-N, 0, N]) for (const j of [-N, 0, N]) { const d = Math.hypot(x - p - i, y - q - j); if (d < a) { b = a; a = d; } else if (d < b) b = d; } return b - a < 1.3; }; })();
  const studs = (x, y) => { const u = x % 16 - 7.5, v = y % 16 - 7.5, d = Math.hypot(u, v); return d < 4.4 ? (u + v < -1 ? .9 : u + v > 4 ? -.7 : .25) : d < 5.6 ? -.7 : 0; };
  const curl = (() => { const p = []; for (let a = 0; a < 15; a += .25) p.push([11 + Math.cos(a) * (2 + a * .55), 15 + Math.sin(a) * (2 + a * .5)]); return line([...p, [25, 12], [31, 16], [31, 22], [20, 27], [2, 27]]); })();
  const bolts_ = (x, y) => { const e = Math.min(x, y, N - 1 - x, N - 1 - y); if (e === 0) return -.8; if (x === 1 || y === 1) return .5; for (const [a, b] of [[4, 4], [27, 4], [4, 27], [27, 27]]) { const d = Math.hypot(x - a, y - b); if (d < 1.9) return x + y < a + b ? .9 : .1; if (d < 2.9) return -.5; } return 0; };
  const planks = (x, y) => { const k = y % 8; return k === 0 ? -.9 : k === 1 ? .35 : Math.sin(x * .35 + Math.floor(y / 8) * 9 + Math.sin(x * .11) * 3) > .75 ? -.35 : 0; };
  const uprights = (x, y) => planks(y, x);
  const bark = (x, y) => { const k = wrap(x + Math.round(Math.sin(y * .4) * 1.4 + Math.sin(y * .196) * 1.6), 8); return k === 0 ? -1 : k === 1 ? -.4 : k === 4 ? .5 : 0; };
  const facets = (x, y) => { const k = wrap(x + y, 32), m = wrap(x * 2 - y, 32); return (k < 3 ? .9 : k < 9 ? .3 : 0) + (m < 2 ? .6 : m > 24 ? -.35 : 0); };
  const PAL = { // 五级色阶
    bronze: [0x2b2119, 0x3f2f20, 0x574028, 0x705231, 0x8d6a3e], copper: [0x6b3a1c, 0x8f5227, 0xb06b33, 0xcb8644, 0xe5ab66], gold: [0x8a5c1c, 0xb58028, 0xd9a441, 0xf0c564, 0xffe6a0],
    iron: [0x15191f, 0x1f252c, 0x2b333b, 0x3a444d, 0x515d67], silver: [0x5d6d7c, 0x7f909f, 0x9fb0bc, 0xc0ced7, 0xe6eff4], red: [0x3d0f0e, 0x5a1714, 0x77211b, 0x922e24, 0xb54a37], ink: [0x0f0f16, 0x181822, 0x22232f, 0x2e303e, 0x444759],
    indigo: [0x141d38, 0x1d2a4d, 0x283a66, 0x365083, 0x5272a8], teal: [0x0d3236, 0x14474a, 0x1d5d5e, 0x2b7876, 0x4b9d96], jade: [0x2c6454, 0x3f8069, 0x57a085, 0x7cc0a4, 0xb2e2cb], stone: [0x3f4544, 0x4e5553, 0x5f6663, 0x737a75, 0x8d948c],
    wood: [0x2f1a10, 0x472a19, 0x5e3a22, 0x774c2d, 0x95643c], oak: [0x5b4327, 0x76582f, 0x92703c, 0xab874c, 0xc6a466], bark: [0x2c2319, 0x40331f, 0x574628, 0x6d5932, 0x897344], ice: [0x6aa6d6, 0x8cc3e8, 0xaedcf4, 0xd0effc, 0xffffff], skin: [0xa98b60, 0xc4a878, 0xd9c292, 0xe8d6ae, 0xf6ebce],
    violet: [0x3b1f66, 0x56308f, 0x7546b8, 0x9a69da, 0xd0a8ff], ember: [0xb52d08, 0xe2540f, 0xff8420, 0xffb13f, 0xffe187], leaf: [0x2c4f20, 0x3c6a2a, 0x528737, 0x6fa648, 0x9aca66], moss: [0x3b4f2a, 0x4c6633, 0x60803f, 0x7a994f, 0x98b268], petal: [0xc2688c, 0xdd8cab, 0xefb0c6, 0xf9d0dd, 0xffeff3], marble: [0x9aa8a4, 0xb6c2bd, 0xced8d3, 0xe2e9e4, 0xf7faf7],
  };
  // 名称: [色阶, 花纹, 花纹力度, 反光]
  const SKIN = {
    bronze: ['bronze', null, 0, .5], bronzePlate: ['bronze', bolts_, .5, .5], meander: ['bronze', relief(meander), .62, .5], cloud: ['bronze', relief(curl), .6, .5], studs: ['bronze', studs, .6, .5],
    copper: ['copper', null, 0, .7], copperPlate: ['copper', bolts_, .42, .7], gold: ['gold', null, 0, 1], goldMeander: ['gold', relief(meander), .5, 1], goldCloud: ['gold', relief(curl), .5, 1],
    iron: ['iron', null, 0, .35], ironPlate: ['iron', bolts_, .45, .35], silver: ['silver', null, 0, .8], silverCrack: ['silver', (x, y) => cracks(x, y) ? .8 : -.1, .5, .8], silverCloud: ['silver', relief(curl), .5, .8],
    red: ['red', null, 0, .4], redPlank: ['red', uprights, .3, .3], ink: ['ink', null, 0, .5], indigo: ['indigo', null, 0, .4], indigoCloud: ['indigo', relief(curl), .55, .4], teal: ['teal', null, 0, .4], tealScale: ['teal', scales, .6, .4], jadeScale: ['jade', scales, .5, .5], jade: ['jade', null, 0, .6],
    stone: ['stone', null, 0, 0], stoneTile: ['stone', (x, y) => { const k = y < 16 ? x : wrap(x + 16, 32); return y % 16 === 0 || k === 0 ? -.9 : y % 16 === 1 || k === 1 ? .5 : 0; }, .42, 0], stoneScale: ['stone', scales, .42, 0], stoneMeander: ['stone', relief(meander), .5, 0],
    wood: ['wood', planks, .5, 0], woodUp: ['wood', uprights, .5, 0], oak: ['oak', planks, .5, 0], bark: ['bark', bark, .62, 0], ice: ['ice', facets, .5, 1], violet: ['violet', facets, .55, 1], leaf: ['leaf', (x, y) => noise(x >> 1, y >> 1, 5) > .7 ? .9 : noise(x >> 1, y >> 1, 6) > .75 ? -1 : 0, .6, 0], moss: ['moss', null, 0, 0], petal: ['petal', (x, y) => noise(x >> 1, y >> 1, 8) > .78 ? -.9 : 0, .5, 0], marble: ['marble', (x, y) => cracks(x, y) ? -.5 : 0, .5, .3],
    skin: ['skin', (x, y) => { const u = x - 15.5, v = y - 15.5, d = Math.hypot(u, v); if (d > 14) return -1.6; if (d > 11.6 && d < 13) return Math.floor(Math.atan2(v, u) * 3.5) % 2 ? -1.5 : -.5; const a = wrap(Math.atan2(v, u) * 3 / 6.283 + d * .09, 1); return d < 8 && a < .42 ? -2 : 0; }, .6, 0],
    ember: ['ember', null, 0, 0, 1], dial: ['gold', (x, y) => { const u = (x - 79.5) / 80, v = (y - 79.5) / 80, d = Math.hypot(u, v), a = wrap(Math.atan2(v, u) / TAU * 24 + .5, 1) - .5, b = wrap(Math.atan2(v, u) / TAU * 8 + .5, 1) - .5, edge = r => Math.abs(d - r) < .012; if (edge(.95) || edge(.74) || edge(.7) || edge(.36)) return -1.4; if (d > .76 && d < .93) return Math.abs(a) * d < .035 ? -1.2 : 0; if (d > .38 && d < .68) { const w = .3 * (1 - (d - .38) / .3); return Math.abs(b) < w ? (b > 0 ? .5 : -.45) : -.12; } return d > .95 ? -.5 : .15; }, .7, 1, 0, 160],
  };
  function paint(name) {
    const [pal, pattern, force, , , n = N] = SKIN[name], c = document.createElement('canvas'); c.width = c.height = n; const x2 = c.getContext('2d'), img = x2.createImageData(n, n), g = grain(pal.length * 7 + pal.charCodeAt(0)), stops = PAL[pal].map(rgb);
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { const v = clamp(.5 + (g(x, y) - .5) * (pal === 'gold' ? .3 : .42) + (pattern ? pattern(x, y) * force : 0)), p = stops[Math.min(4, Math.floor(v * 5))]; img.data.set([...p, 255], (y * n + x) * 4); }
    x2.putImageData(img, 0, 0); const t = new T.CanvasTexture(c); t.wrapS = t.wrapT = T.RepeatWrapping; t.magFilter = T.NearestFilter; t.minFilter = T.LinearMipmapLinearFilter; t.anisotropy = 4; t.encoding = T.sRGBEncoding; return t;
  }
  const SHINE = { ice: 0xbfe0ff, violet: 0xd9b0ff, silver: 0xdfeaf2, silverCrack: 0xdfeaf2, silverCloud: 0xdfeaf2, jade: 0xbfe8d6, jadeScale: 0xbfe8d6 };
  function material(name) {
    return cache[name] ??= (() => {
      const [, , , shine, lit] = SKIN[name], base = { map: paint(name), vertexColors: true, side: T.DoubleSide };
      if (lit) return new T.MeshBasicMaterial(base); if (!shine) return new T.MeshLambertMaterial(base);
      const m = new T.MeshPhongMaterial({ ...base, specular: new T.Color(SHINE[name] ?? 0xffd9a0).multiplyScalar(shine * .38), shininess: 26 }); if (name === 'ice') { m.emissive = new T.Color(0x3f7fae); m.emissiveIntensity = .22; } if (name === 'violet') { m.emissive = new T.Color(0x6a2fc0); m.emissiveIntensity = .3; } return m;
    })();
  }

  // ---------------------------------------------------------------- 形体
  const v3 = (x, y, z) => new T.Vector3(x, y, z), A = v3(), B = v3(), C = v3();
  function kit() {
    const sets = {}, stack = [new T.Matrix4()], me = {};
    const top = () => stack[stack.length - 1];
    function face(mat, pts, uvs, shade = 1) {
      const b = sets[mat] ??= { p: [], n: [], u: [], c: [], i: [] }, s = b.p.length / 3, q = pts.map(p => v3(...p).applyMatrix4(top())); A.subVectors(q[1], q[0]); B.subVectors(q[2], q[0]); C.crossVectors(A, B); if (C.lengthSq() < 1e-12 && q[3]) { B.subVectors(q[3], q[0]); A.subVectors(q[2], q[0]); C.crossVectors(A, B); } C.normalize();
      q.forEach((p, k) => { b.p.push(p.x, p.y, p.z); b.n.push(C.x, C.y, C.z); b.u.push(...uvs[k]); const l = Array.isArray(shade) ? shade[k] : shade; b.c.push(l, l, l); }); for (let k = 2; k < q.length; k++) b.i.push(s, s + k - 1, s + k);
    }
    me.face = face;
    // 在挪动、旋转过的坐标里继续搭
    me.at = (x, y, z, fn, { rx = 0, ry = 0, rz = 0, s = 1 } = {}) => { const m = new T.Matrix4().compose(v3(x, y, z), new T.Quaternion().setFromEuler(new T.Euler(rx, ry, rz, 'YXZ')), Array.isArray(s) ? v3(...s) : v3(s, s, s)); stack.push(top().clone().multiply(m)); fn(me); stack.pop(); return me; };
    // 绕竖轴摆 n 份
    me.around = (n, fn, from = 0) => { for (let i = 0; i < n; i++) { const a = from + i / n * Math.PI * 2; me.at(0, 0, 0, () => fn(i, a), { ry: a }); } return me; };
    // 方料，cut 是倒角；fit 让一张材质铺满一面
    me.box = (mat, x0, y0, z0, x1, y1, z1, cut = 0, fit = false) => {
      const lo = [x0, y0, z0], hi = [x1, y1, z1], c = Math.min(cut, (x1 - x0) / 2.01, (y1 - y0) / 2.01, (z1 - z0) / 2.01);
      const at = (sx, sy, sz, axis) => [sx, sy, sz].map((s, i) => (s ? hi[i] : lo[i]) + (i === axis ? 0 : s ? -c : c));
      const uv = (p, axis) => { const [a, b] = axis === 0 ? [2, 1] : axis === 1 ? [0, 2] : [0, 1]; return fit ? [(p[a] - lo[a]) / (hi[a] - lo[a]), 1 - (p[b] - lo[b]) / (hi[b] - lo[b])] : [p[a] + .013, -p[b]]; };
      for (let axis = 0; axis < 3; axis++) for (const s of [0, 1]) { const o = [0, 1, 2].filter(i => i !== axis), pts = [[0, 0], [1, 0], [1, 1], [0, 1]].map(([u, v]) => { const k = [0, 0, 0]; k[axis] = s; k[o[0]] = u; k[o[1]] = v; return at(...k, axis); }); face(mat, pts, pts.map(p => uv(p, axis)), axis === 1 && !s ? .7 : 1); }
      if (c > 0) for (let axis = 0; axis < 3; axis++) { const o = [0, 1, 2].filter(i => i !== axis); for (const [u, v] of [[0, 0], [0, 1], [1, 0], [1, 1]]) { const k = s => { const r = [0, 0, 0]; r[axis] = s; r[o[0]] = u; r[o[1]] = v; return r; }, pts = [at(...k(0), o[0]), at(...k(1), o[0]), at(...k(1), o[1]), at(...k(0), o[1])]; face(mat, pts, pts.map(p => uv(p, o[0])), 1.14); } }
      return me;
    };
    // 车削件：profile 是 [半径, 高] 折线，n 是边数；across 是一圈铺几次材质
    me.lathe = (mat, profile, { n = 16, turn = 0, across, arc = [0, 1], shade = 1, fitV = false } = {}) => {
      const big = Math.max(...profile.map(p => p[0])), rep = across ?? Math.max(1, Math.round(big * 6.283)); let run = 0; const total = profile.reduce((a, p, i) => i ? a + Math.hypot(p[0] - profile[i - 1][0], p[1] - profile[i - 1][1]) : 0, 0);
      for (let j = 1; j < profile.length; j++) {
        const [r0, y0] = profile[j - 1], [r1, y1] = profile[j], len = Math.hypot(r1 - r0, y1 - y0), a0 = fitV ? run / total : run, a1 = fitV ? (run + len) / total : run + len; run += len; if (len < 1e-5) continue;
        for (let i = 0; i < n; i++) { const u0 = mix(arc[0], arc[1], i / n), u1 = mix(arc[0], arc[1], (i + 1) / n), p = u0 * 6.283185 + turn, q = u1 * 6.283185 + turn, at = (r, a, y) => [Math.sin(a) * r, y, Math.cos(a) * r]; const pts = [at(r0, p, y0), at(r0, q, y0), at(r1, q, y1), at(r1, p, y1)], uvs = [[u0 * rep, 1 - a0], [u1 * rep, 1 - a0], [u1 * rep, 1 - a1], [u0 * rep, 1 - a1]]; if (r0 < 1e-4) face(mat, [pts[0], pts[2], pts[3]], [uvs[0], uvs[2], uvs[3]], shade); else if (r1 < 1e-4) face(mat, [pts[0], pts[1], pts[2]], [uvs[0], uvs[1], uvs[2]], shade); else face(mat, pts, uvs, shade); }
      }
      return me;
    };
    // 环：内外半径、上下高
    me.ring = (mat, r0, r1, y0, y1, o = {}) => { const { side = mat, ...rest } = o; me.lathe(side, [[r1, y0], [r1, y1]], rest); me.lathe(mat, [[r1, y1], [r0, y1]], rest); me.lathe(side, [[r0, y1], [r0, y0]], { ...rest, shade: .78 }); return me.lathe(mat, [[r0, y0], [r1, y0]], { ...rest, shade: .7 }); };
    // 薄板：xy 平面里的轮廓，沿 z 拉厚
    me.plate = (mat, pts, z0, z1, edge = mat) => {
      const flat = pts.map(p => new T.Vector2(...p)); if (T.ShapeUtils.area(flat) < 0) { flat.reverse(); }
      for (const t of T.ShapeUtils.triangulateShape(flat, [])) for (const z of [z0, z1]) { const q = t.map(i => flat[i]); face(mat, (z === z1 ? q : [...q].reverse()).map(p => [p.x, p.y, z]), (z === z1 ? q : [...q].reverse()).map(p => [p.x, -p.y])); }
      let run = 0; flat.forEach((p, i) => { const q = flat[(i + 1) % flat.length], l = p.distanceTo(q); face(edge, [[p.x, p.y, z0], [q.x, q.y, z0], [q.x, q.y, z1], [p.x, p.y, z1]], [[run, z0], [run + l, z0], [run + l, z1], [run, z1]], 1); run += l; }); return me;
    };
    // 弯管：沿折线走，粗细可变
    me.tube = (mat, path, radii, n = 6, { smooth = 3, spin = 0 } = {}) => {
      const curve = new T.CatmullRomCurve3(path.map(p => v3(...p)), false, 'centripetal'), steps = (path.length - 1) * smooth, size = k => { if (!Array.isArray(radii)) return radii; const f = k * (radii.length - 1), i = Math.min(radii.length - 2, Math.floor(f)); return mix(radii[i], radii[i + 1], f - i); };
      const ps = Array.from({ length: steps + 1 }, (_, i) => curve.getPoint(i / steps)), dir = i => v3().subVectors(ps[Math.min(steps, i + 1)], ps[Math.max(0, i - 1)]).normalize(); let nrm = Math.abs(dir(0).y) > .9 ? v3(1, 0, 0) : v3(0, 1, 0), run = 0; const rings = ps.map((p, i) => { const d = dir(i); nrm = nrm.clone().addScaledVector(d, -nrm.dot(d)).normalize(); const bi = v3().crossVectors(d, nrm), r = size(i / steps); return Array.from({ length: n }, (_, k) => { const a = k / n * 6.283185 + spin; return p.clone().addScaledVector(nrm, Math.cos(a) * r).addScaledVector(bi, Math.sin(a) * r).toArray(); }); });
      for (let i = 1; i <= steps; i++) { const l = ps[i].distanceTo(ps[i - 1]); for (let k = 0; k < n; k++) { const m = (k + 1) % n; face(mat, [rings[i - 1][k], rings[i - 1][m], rings[i][m], rings[i][k]], [[k / n, -run], [(k + 1) / n, -run], [(k + 1) / n, -run - l], [k / n, -run - l]]); } run += l; }
      for (const [r, s] of [[rings[0], -1], [rings[steps], 1]]) face(mat, s > 0 ? r : [...r].reverse(), r.map((_, k) => [.5 + Math.cos(k) * .1, .5 + Math.sin(k) * .1])); return me;
    };
    // 尖晶：底下收一点，肩上收尖
    me.spike = (mat, r, h, n = 6, turn = 0) => me.lathe(mat, [[0, 0], [r * .7, 0], [r, h * .22], [r * .82, h * .72], [0, h]], { n, turn, across: 2 });
    me.done = (cast = true) => { const g = new T.Group(); for (const [name, b] of Object.entries(sets)) { const q = new T.BufferGeometry(); q.setAttribute('position', new T.Float32BufferAttribute(b.p, 3)); q.setAttribute('normal', new T.Float32BufferAttribute(b.n, 3)); q.setAttribute('uv', new T.Float32BufferAttribute(b.u, 2)); q.setAttribute('color', new T.Float32BufferAttribute(b.c, 3)); q.setIndex(b.i); const o = new T.Mesh(q, material(name)); o.castShadow = cast && name !== 'ember'; o.receiveShadow = name !== 'ember'; g.add(o); } return g; };
    return me;
  }
  return { kit, material, paint, SKIN };
})();
