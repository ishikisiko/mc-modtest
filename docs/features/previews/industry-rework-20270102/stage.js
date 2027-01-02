'use strict';
// 三维舞台。所有画面都是时间 t 的函数，所以进度条可以来回拖。
window.Stage = (() => {
  const T = THREE, RAD = Math.PI / 180, G = window.GAME;
  const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const ease = x => { x = clamp(x); return x * x * (3 - 2 * x); };
  const span = (t, a, b) => clamp((t - a) / (b - a));
  const mix = (a, b, k) => a + (b - a) * k;
  const noise = (a, b = 0, c = 0) => { const s = Math.sin(a * 127.1 + b * 311.7 + c * 74.7) * 43758.5453; return s - Math.floor(s); };

  // ---------------------------------------------------------------- 贴图
  const maps = {}, images = {};
  const decode = src => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });
  async function prepare() {
    const list = { blocks: G.blocks.image, items: G.sheet.image, shulker: G.shulker, spark: G.spark, ...G.textures };
    for (const [k, b] of Object.entries(G.beasts)) list['skin:' + k] = b.skin;
    await Promise.all(Object.entries(list).map(async ([k, src]) => {
      const image = images[k] = await decode(src), t = maps[k] = new T.Texture(image);
      t.magFilter = t.minFilter = T.NearestFilter; t.generateMipmaps = false; t.flipY = false;
      t.encoding = T.sRGBEncoding; t.needsUpdate = true;
    }));
  }
  const lit = {};
  const material = (map, extra = {}) => lit[map + JSON.stringify(extra)] ??= new T.MeshLambertMaterial({ map: maps[map], vertexColors: true, alphaTest: .4, ...extra });

  function geometry(b) {
    const g = new T.BufferGeometry();
    g.setAttribute('position', new T.Float32BufferAttribute(b.p, 3));
    g.setAttribute('normal', new T.Float32BufferAttribute(b.n, 3));
    g.setAttribute('uv', new T.Float32BufferAttribute(b.u, 2));
    g.setAttribute('color', new T.Float32BufferAttribute(b.c, 3));
    g.setIndex(b.i);
    return g;
  }
  const buffer = () => ({ p: [], n: [], u: [], c: [], i: [] });
  function quad(b, points, normal, uv, shade = [1, 1, 1, 1]) {
    const s = b.p.length / 3;
    points.forEach((q, k) => { b.p.push(...q); b.n.push(...normal); b.u.push(...uv[k]); b.c.push(shade[k], shade[k], shade[k]); });
    if (shade[0] + shade[2] < shade[1] + shade[3]) b.i.push(s, s + 1, s + 3, s + 1, s + 2, s + 3);
    else b.i.push(s, s + 1, s + 2, s, s + 2, s + 3);
  }
  function mesh(g, m, cast = true) { const o = new T.Mesh(g, m); o.castShadow = cast; o.receiveShadow = true; return o; }

  // ---------------------------------------------------------------- 地块
  const SIDES = {
    grass: ['grass_block_top', 'grass_block_side', 'dirt'], log: ['jungle_log_top', 'jungle_log', 'jungle_log_top'],
    snowy: ['snow', 'grass_block_snow', 'dirt'], redstone_: ['red_sandstone_top', 'red_sandstone', 'red_sandstone_top'],
    soil: ['farmland_moist', 'dirt', 'dirt'],
  };
  const FACES = [
    { n: [0, 1, 0], k: 0, v: [[0, 1, 0], [0, 1, 1], [1, 1, 1], [1, 1, 0]], a: [0, 2] },
    { n: [0, -1, 0], k: 2, v: [[0, 0, 1], [0, 0, 0], [1, 0, 0], [1, 0, 1]], a: [0, 2] },
    { n: [0, 0, 1], k: 1, v: [[0, 1, 1], [0, 0, 1], [1, 0, 1], [1, 1, 1]], a: [0, 1] },
    { n: [0, 0, -1], k: 1, v: [[1, 1, 0], [1, 0, 0], [0, 0, 0], [0, 1, 0]], a: [0, 1] },
    { n: [1, 0, 0], k: 1, v: [[1, 1, 1], [1, 0, 1], [1, 0, 0], [1, 1, 0]], a: [1, 2] },
    { n: [-1, 0, 0], k: 1, v: [[0, 1, 0], [0, 0, 0], [0, 0, 1], [0, 1, 1]], a: [1, 2] },
  ];
  function tileUv(name) {
    const i = G.blocks.index[name], s = G.blocks.side, e = .004;
    const x = i % s / s, y = Math.floor(i / s) / s, w = 1 / s;
    return [[x + e, y + e], [x + e, y + w - e], [x + w - e, y + w - e], [x + w - e, y + e]];
  }
  const faceName = (name, k) => SIDES[name] ? SIDES[name][k] : name;
  // place(set) 里用 set(x, y, z, 名称) 摆方块；相邻面不画，顶点带环境遮蔽。
  function terrain(place) {
    const cells = new Map(), key = (x, y, z) => x + ',' + y + ',' + z;
    place((x, y, z, name) => name ? cells.set(key(x, y, z), name) : cells.delete(key(x, y, z)));
    const solid = (x, y, z) => cells.has(key(x, y, z)), b = buffer();
    for (const [at, name] of cells) {
      const [x, y, z] = at.split(',').map(Number);
      for (const f of FACES) {
        if (solid(x + f.n[0], y + f.n[1], z + f.n[2])) continue;
        const shade = f.v.map(v => {
          const d = f.a.map(axis => v[axis] ? 1 : -1), o = [x + f.n[0], y + f.n[1], z + f.n[2]];
          const p = [...o], q = [...o], r = [...o];
          p[f.a[0]] += d[0]; q[f.a[1]] += d[1]; r[f.a[0]] += d[0]; r[f.a[1]] += d[1];
          const s1 = solid(...p), s2 = solid(...q), s3 = solid(...r);
          return [1, .84, .7, .56][s1 && s2 ? 3 : s1 + s2 + s3];
        });
        quad(b, f.v.map(v => [x + v[0], y + v[1], z + v[2]]), f.n, tileUv(faceName(name, f.k)), shade);
      }
    }
    return mesh(geometry(b), material('blocks'));
  }
  function block(name, extra) {
    const b = buffer();
    for (const f of FACES) quad(b, f.v.map(v => [v[0] - .5, v[1], v[2] - .5]), f.n, tileUv(faceName(name, f.k)));
    return mesh(geometry(b), material('blocks', extra));
  }
  function water(x0, z0, x1, z1, y = -.12) {
    const g = new T.PlaneGeometry(x1 - x0, z1 - z0); g.rotateX(-Math.PI / 2);
    const o = new T.Mesh(g, new T.MeshLambertMaterial({ color: 0x3d84b8, transparent: true, opacity: .62, depthWrite: false }));
    o.position.set((x0 + x1) / 2, y, (z0 + z1) / 2); o.receiveShadow = true; return o;
  }

  // ---------------------------------------------------------------- 方块模型（机器）
  const BOX = {
    up: { n: [0, 1, 0], q: (a, b) => [[a[0], b[1], a[2]], [a[0], b[1], b[2]], [b[0], b[1], b[2]], [b[0], b[1], a[2]]], uv: (a, b) => [a[0], a[2], b[0], b[2]] },
    down: { n: [0, -1, 0], q: (a, b) => [[a[0], a[1], b[2]], [a[0], a[1], a[2]], [b[0], a[1], a[2]], [b[0], a[1], b[2]]], uv: (a, b) => [a[0], 16 - b[2], b[0], 16 - a[2]] },
    south: { n: [0, 0, 1], q: (a, b) => [[a[0], b[1], b[2]], [a[0], a[1], b[2]], [b[0], a[1], b[2]], [b[0], b[1], b[2]]], uv: (a, b) => [a[0], 16 - b[1], b[0], 16 - a[1]] },
    north: { n: [0, 0, -1], q: (a, b) => [[b[0], b[1], a[2]], [b[0], a[1], a[2]], [a[0], a[1], a[2]], [a[0], b[1], a[2]]], uv: (a, b) => [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]] },
    east: { n: [1, 0, 0], q: (a, b) => [[b[0], b[1], b[2]], [b[0], a[1], b[2]], [b[0], a[1], a[2]], [b[0], b[1], a[2]]], uv: (a, b) => [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]] },
    west: { n: [-1, 0, 0], q: (a, b) => [[a[0], b[1], a[2]], [a[0], a[1], a[2]], [a[0], a[1], b[2]], [a[0], b[1], b[2]]], uv: (a, b) => [a[2], 16 - b[1], b[2], 16 - a[1]] },
  };
  const corners = ([u0, v0, u1, v1]) => [[u0 / 16, v0 / 16], [u0 / 16, v1 / 16], [u1 / 16, v1 / 16], [u1 / 16, v0 / 16]];
  function model(name, offset = [0, 0, 0]) {
    const groups = {}, root = new T.Group();
    for (const [order, e] of G.models[name].entries()) {
      const spin = e.r && new T.Matrix4().makeRotationAxis(new T.Vector3(+(e.r.axis === 'x'), +(e.r.axis === 'y'), +(e.r.axis === 'z')), e.r.angle * RAD);
      for (const [side, [map, uv, turn]] of Object.entries(e.f)) {
        const f = BOX[side], b = groups[map] ??= buffer();
        let uvs = corners(uv || f.uv(e.a, e.b));
        for (let k = 0; k < (turn || 0) / 90; k++) uvs = [uvs[1], uvs[2], uvs[3], uvs[0]];
        let n = f.n;
        const pts = f.q(e.a, e.b).map(p => {
          if (!spin) return p;
          const v = new T.Vector3(...p).sub(new T.Vector3(...e.r.origin)).applyMatrix4(spin).add(new T.Vector3(...e.r.origin));
          return v.toArray();
        });
        if (spin) n = new T.Vector3(...n).applyMatrix4(spin).toArray();
        const out = order * .0008; // 后面的部件往外让一丝，重合的面不闪
        quad(b, pts.map(p => [p[0] / 16 - .5 + offset[0] + n[0] * out, p[1] / 16 + offset[1] + n[1] * out, p[2] / 16 - .5 + offset[2] + n[2] * out]), n, uvs);
      }
    }
    for (const [map, b] of Object.entries(groups)) root.add(mesh(geometry(b), material(map)));
    return root;
  }
  // 新增器物：盒子列表 [x0,y0,z0, x1,y1,z1, 列, 行]，单位 1/16 格，取工坊贴图的 32 像素材质块。
  function parts(list, extra) {
    const b = buffer();
    for (const [x0, y0, z0, x1, y1, z1, col, row] of list) {
      const a = [x0, y0, z0], c = [x1, y1, z1];
      for (const f of Object.values(BOX)) {
        const size = f.n[1] ? [x1 - x0, z1 - z0] : f.n[0] ? [z1 - z0, y1 - y0] : [x1 - x0, y1 - y0];
        const u = col * 2 + .02, v = row * 2 + .02, w = Math.min(1.94, size[0] * .125), h = Math.min(1.94, size[1] * .125);
        quad(b, f.q(a, c).map(p => p.map(k => k / 16)), f.n, corners([u, v, u + w, v + h]));
      }
    }
    return mesh(geometry(b), material('industry', extra));
  }

  // ---------------------------------------------------------------- 物品：按像素挤出厚度
  let pixels;
  const itemCache = {};
  function item(id, size = .5) {
    if (!pixels) {
      const c = document.createElement('canvas'), i = images.items; c.width = i.width; c.height = i.height;
      const x = c.getContext('2d'); x.drawImage(i, 0, 0); pixels = x.getImageData(0, 0, i.width, i.height);
    }
    const g = itemCache[id] ??= (() => {
      const at = G.items[id][1], sx = at % G.sheet.side * 32, sy = Math.floor(at / G.sheet.side) * 32, W = pixels.width, H = pixels.height;
      const on = (x, y) => x >= 0 && y >= 0 && x < 32 && y < 32 && pixels.data[((sy + y) * W + sx + x) * 4 + 3] > 100;
      const b = buffer(), d = 1 / 32, uv = (x, y) => [(sx + x) / W, (sy + y) / H];
      for (const s of [1, -1]) {
        const z = s * d, l = s > 0 ? [[-.5, .5], [-.5, -.5], [.5, -.5], [.5, .5]] : [[.5, .5], [.5, -.5], [-.5, -.5], [-.5, .5]];
        quad(b, l.map(([x, y]) => [x, y, z]), [0, 0, s], l.map(([x, y]) => uv((x + .5) * 32, (.5 - y) * 32)));
      }
      for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) {
        if (!on(x, y)) continue;
        const X = x / 32 - .5, Y = .5 - y / 32, c = Array(4).fill(uv(x + .5, y + .5));
        if (!on(x - 1, y)) quad(b, [[X, Y, -d], [X, Y - d, -d], [X, Y - d, d], [X, Y, d]], [-1, 0, 0], c);
        if (!on(x + 1, y)) quad(b, [[X + d, Y, d], [X + d, Y - d, d], [X + d, Y - d, -d], [X + d, Y, -d]], [1, 0, 0], c);
        if (!on(x, y - 1)) quad(b, [[X, Y, -d], [X, Y, d], [X + d, Y, d], [X + d, Y, -d]], [0, 1, 0], c);
        if (!on(x, y + 1)) quad(b, [[X, Y - d, d], [X, Y - d, -d], [X + d, Y - d, -d], [X + d, Y - d, d]], [0, -1, 0], c);
      }
      return geometry(b);
    })();
    const o = mesh(g, material('items')); o.scale.setScalar(size); return o;
  }

  // ---------------------------------------------------------------- 骨骼模型
  const bytes = s => { const r = atob(s), a = new Uint8Array(r.length); for (let i = 0; i < r.length; i++) a[i] = r.charCodeAt(i); return a.buffer; };
  function cubeQuads(c, size) {
    const [w, h, d] = c.size, [u, v] = c.uv, g = c.inflate || 0, [W, H] = size;
    const x0 = c.origin[0] - g, y0 = c.origin[1] - g, z0 = c.origin[2] - g, x1 = c.origin[0] + w + g, y1 = c.origin[1] + h + g, z1 = c.origin[2] + d + g;
    const r = (a, b, e, f) => [[e / W, b / H], [a / W, b / H], [a / W, f / H], [e / W, f / H]];
    return [
      [[[x1, y0, z1], [x1, y0, z0], [x1, y1, z0], [x1, y1, z1]], [1, 0, 0], r(u + d + w, v + d, u + d + w + d, v + d + h)],
      [[[x0, y0, z0], [x0, y0, z1], [x0, y1, z1], [x0, y1, z0]], [-1, 0, 0], r(u, v + d, u + d, v + d + h)],
      [[[x1, y0, z1], [x0, y0, z1], [x0, y0, z0], [x1, y0, z0]], [0, -1, 0], r(u + d, v, u + d + w, v + d)],
      [[[x1, y1, z0], [x0, y1, z0], [x0, y1, z1], [x1, y1, z1]], [0, 1, 0], r(u + d + w, v + d, u + d + w + w, v)],
      [[[x1, y0, z0], [x0, y0, z0], [x0, y1, z0], [x1, y1, z0]], [0, 0, -1], r(u + d, v + d, u + d + w, v + d + h)],
      [[[x0, y0, z1], [x1, y0, z1], [x1, y1, z1], [x0, y1, z1]], [0, 0, 1], r(u + d + w + d, v + d, u + d + w + d + w, v + d + h)],
    ];
  }
  function creature(id) {
    const d = G.beasts[id], outer = new T.Group(), flip = new T.Group(), origin = new T.Group(), bones = {};
    const skin = new T.MeshLambertMaterial({ map: maps['skin:' + id], vertexColors: true, alphaTest: .4, side: T.DoubleSide });
    flip.scale.set(-d.scale, -d.scale, d.scale); origin.position.y = -1.501; outer.add(flip); flip.add(origin);
    for (const b of d.bones) {
      const o = bones[b.n] = new T.Group(); o.rotation.order = 'ZYX'; o.userData = b; (bones[b.p] || origin).add(o);
      if (b.c.length) {
        const q = buffer();
        for (const c of b.c) for (const [p, n, uv] of cubeQuads(c, d.size)) quad(q, p.map(v => v.map(k => k / 16)), n, uv);
        o.add(mesh(geometry(q), skin));
      }
    }
    for (const [bone, xyz, uvs, glow] of d.parts || []) {
      const p = new Int16Array(bytes(xyz)), u = new Uint16Array(bytes(uvs)), q = buffer(), a = new T.Vector3(), b = new T.Vector3();
      const lamps = new Set(glow);
      for (let i = 0; i < p.length / 12; i++) {
        const v = [0, 1, 2, 3].map(k => [0, 1, 2].map(j => p[i * 12 + k * 3 + j] / 4096));
        a.set(v[1][0] - v[0][0], v[1][1] - v[0][1], v[1][2] - v[0][2]); b.set(v[2][0] - v[0][0], v[2][1] - v[0][1], v[2][2] - v[0][2]);
        a.cross(b).normalize();
        quad(q, v, a.toArray(), [0, 1, 2, 3].map(k => [u[i * 8 + k * 2] / 65535, u[i * 8 + k * 2 + 1] / 65535]), Array(4).fill(lamps.has(i) ? 1.5 : 1));
      }
      bones[bone].add(mesh(geometry(q), skin));
    }
    const catmull = (k, a, b, c, d) => .5 * (2 * b + (c - a) * k + (2 * a - 5 * b + 4 * c - d) * k * k + (3 * b - a - 3 * c + d) * k * k * k);
    function sample(keys, t, out) {
      let j = keys.findIndex(k => k[0] > t); if (j < 0) j = keys.length - 1;
      const i = Math.max(0, j - 1), a = keys[i], b = keys[j], k = j === i ? 0 : clamp((t - a[0]) / (b[0] - a[0]));
      for (let n = 1; n < 4; n++) out[n - 1] = b[4] ? catmull(k, keys[Math.max(0, i - 1)][n], a[n], b[n], keys[Math.min(keys.length - 1, j + 1)][n]) : mix(a[n], b[n], k);
      return out;
    }
    const v = [0, 0, 0];
    // pose('walk', t) 或 pose([['walk', t, .4], ['idle', t, .6]])
    function pose(list, t = 0) {
      if (typeof list === 'string') list = [[list, t, 1]];
      for (const o of Object.values(bones)) {
        const b = o.userData; o.position.set(b.o[0] / 16, b.o[1] / 16, b.o[2] / 16); o.rotation.set(b.r[0] * RAD, b.r[1] * RAD, b.r[2] * RAD); o.scale.set(1, 1, 1);
      }
      for (const [name, time, w = 1] of list) {
        const clip = d.clips[name]; if (!clip || !w) continue;
        const at = clip.l ? ((time % clip.n) + clip.n) % clip.n : clamp(time, 0, clip.n);
        for (const [bone, kind, keys] of clip.c) {
          const o = bones[bone]; if (!o) continue; sample(keys, at, v);
          if (kind === 'r') { o.rotation.x += v[0] * RAD * w; o.rotation.y += v[1] * RAD * w; o.rotation.z += v[2] * RAD * w; }
          else if (kind === 'p') { o.position.x += v[0] / 16 * w; o.position.y -= v[1] / 16 * w; o.position.z += v[2] / 16 * w; }
          else { o.scale.x += (v[0] - 1) * w; o.scale.y += (v[1] - 1) * w; o.scale.z += (v[2] - 1) * w; }
        }
      }
    }
    pose('idle', 0);
    // 头朝 -Z；face(dx, dz) 让它看向这个方向。
    const face = (dx, dz) => { outer.rotation.y = Math.atan2(-dx, -dz); };
    const hurt = k => skin.color.setRGB(1, 1 - .55 * k, 1 - .55 * k);
    return { root: outer, bones, pose, face, hurt, clips: d.clips };
  }
  function shulker() {
    const root = new T.Group(), flip = new T.Group(), skin = new T.MeshLambertMaterial({ map: maps.shulker, vertexColors: true, alphaTest: .4, side: T.DoubleSide });
    flip.scale.set(-1, -1, 1); flip.position.y = 1.5; root.add(flip);
    const make = (origin, size, uv, y) => {
      const q = buffer(); for (const [p, n, u] of cubeQuads({ origin, size, uv }, [64, 64])) quad(q, p.map(v => v.map(k => k / 16)), n, u);
      const o = mesh(geometry(q), skin); o.position.y = y / 16; flip.add(o); return o;
    };
    const lid = make([-8, -16, -8], [16, 12, 16], [0, 0], 24); make([-8, -8, -8], [16, 8, 16], [0, 28], 24); make([-3, 0, -3], [6, 6, 6], [0, 52], 12);
    return { root, open: k => { lid.position.y = (24 - 8 * k) / 16; lid.rotation.y = k * 270 * RAD; } };
  }

  // ---------------------------------------------------------------- 光和粒子
  const glowMap = (() => {
    const c = document.createElement('canvas'); c.width = c.height = 64; const x = c.getContext('2d'), g = x.createRadialGradient(32, 32, 0, 32, 32, 32);
    g.addColorStop(0, 'rgba(255,255,255,1)'); g.addColorStop(.3, 'rgba(255,255,255,.38)'); g.addColorStop(1, 'rgba(255,255,255,0)');
    x.fillStyle = g; x.fillRect(0, 0, 64, 64); return new T.CanvasTexture(c);
  })();
  function halo(color, size) {
    const s = new T.Sprite(new T.SpriteMaterial({ map: glowMap, color, transparent: true, depthWrite: false, blending: T.AdditiveBlending }));
    s.scale.setScalar(size); s.set = k => { s.visible = k > .01; s.material.opacity = clamp(k); }; s.set(0); return s;
  }
  function glowing(w, h, d, color, opacity = 1) {
    const o = new T.Mesh(new T.BoxGeometry(w, h, d), new T.MeshBasicMaterial({ color, transparent: true, opacity }));
    o.set = k => { o.visible = k > .01; o.material.opacity = clamp(k) * opacity; }; return o;
  }
  function beam(color, width = .09) {
    const g = new T.Group(), core = glowing(1, 1, 1, 0xffffff), skin = glowing(1, 1, 1, color, .5); g.add(core, skin);
    skin.material.blending = T.AdditiveBlending; skin.material.depthWrite = false;
    const a = new T.Vector3(), b = new T.Vector3();
    g.set = (from, to, k = 1) => {
      a.fromArray(from); b.fromArray(to); const l = a.distanceTo(b); g.visible = k > .01 && l > .01; if (!g.visible) return;
      g.position.copy(a).lerp(b, .5); g.lookAt(b); core.scale.set(width * .45, width * .45, l); skin.scale.set(width * 1.5, width * 1.5, l); core.set(k); skin.set(k);
    };
    g.visible = false; return g;
  }
  function lightning(from, to, color = 0xb9a4ff) {
    const g = new T.Group(), sets = [];
    for (let s = 0; s < 4; s++) {
      const one = new T.Group(), n = 11; let prev = from;
      for (let i = 1; i <= n; i++) {
        const k = i / n, j = i === n ? 0 : .55;
        const next = [0, 1, 2].map(a => mix(from[a], to[a], k) + (a === 1 ? 0 : (noise(s * 9 + i, a) - .5) * 2 * j));
        const seg = beam(color, .13); seg.set(prev, next); one.add(seg);
        if (noise(s, i, 5) > .7 && i < n - 2) { const side = beam(color, .07); side.set(next, [next[0] + (noise(s, i, 7) - .5) * 2.4, next[1] - 1.1, next[2] + (noise(s, i, 8) - .5) * 2.4]); one.add(side); }
        prev = next;
      }
      g.add(one); sets.push(one);
    }
    g.strike = (t, at, length = .55) => { const k = t - at, on = k >= 0 && k < length; sets.forEach((o, i) => { o.visible = on && Math.floor(k * 14) % 4 === i && !(k > .2 && k < .28); }); };
    g.strike(-1, 0); return g;
  }
  // 小方块碎屑：start 秒迸出，位置只由 t 决定。
  function burst({ at, n = 40, colors = [0xffffff], start, life = .9, speed = 2.4, up = 2, gravity = 7, size = .11, seed = 1, glow = false, floor = 0, spread = 0, dir = [0, 0, 0], stagger = 0 }) {
    const o = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), glow ? new T.MeshBasicMaterial({ color: 0xffffff }) : new T.MeshLambertMaterial({ color: 0xffffff }), n);
    const m = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler(), p = new T.Vector3(), s = new T.Vector3(), c = new T.Color();
    for (let i = 0; i < n; i++) o.setColorAt(i, c.set(colors[i % colors.length]).multiplyScalar(.8 + noise(i, seed, 9) * .35));
    o.frustumCulled = false; o.castShadow = !glow;
    o.update = t => {
      o.visible = t > start && t < start + life + stagger; if (!o.visible) return;
      for (let i = 0; i < n; i++) {
        const born = start + stagger * noise(i, seed, 11), k = t - born, r = (i, x) => noise(i, seed, x);
        const a = r(i, 1) * 6.283, v = speed * (.35 + r(i, 2) * .8), alive = k > 0 && k < life;
        p.set(at[0] + (r(i, 4) - .5) * spread + (Math.cos(a) * v + dir[0]) * k, at[1] + (up * (.4 + r(i, 3)) + dir[1]) * k - gravity * k * k / 2, at[2] + (r(i, 5) - .5) * spread + (Math.sin(a) * v + dir[2]) * k);
        if (p.y < floor + size / 2) p.y = floor + size / 2;
        s.setScalar(alive ? size * (.6 + r(i, 6) * .8) * (1 - ease(k / life) * .9) : 0);
        m.compose(p, q.setFromEuler(e.set(k * 4 * r(i, 7), k * 5 * r(i, 8), 0)), s); o.setMatrixAt(i, m);
      }
      o.instanceMatrix.needsUpdate = true;
    };
    o.update(-1); return o;
  }
  // 沿路线流动的光点
  function stream(color, n = 14, size = .1) {
    const o = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), new T.MeshBasicMaterial({ color }), n), m = new T.Matrix4(); o.frustumCulled = false;
    o.run = (path, t, k = 1, rate = .5) => {
      o.visible = k > .01; if (!o.visible) return;
      for (let i = 0; i < n; i++) {
        const u = (i / n + t * rate) % 1, p = path(u), s = size * (.5 + .7 * noise(i)) * Math.sin(Math.PI * u) * k;
        m.makeScale(s, s, s); m.setPosition(p[0] + (noise(i, 2) - .5) * .18, p[1] + (noise(i, 3) - .5) * .18, p[2] + (noise(i, 4) - .5) * .18); o.setMatrixAt(i, m);
      }
      o.instanceMatrix.needsUpdate = true;
    };
    o.visible = false; return o;
  }

  // ---------------------------------------------------------------- 取景
  let renderer, scene, camera, sun, sky, holder, labels, current, W = 0, H = 0, drag = { yaw: 0, pitch: 0, zoom: 1 };
  function light() {
    sky = new T.HemisphereLight(0xffffff, 0x777f86, .78); sun = new T.DirectionalLight(0xfff3dd, .92);
    sun.position.set(-7, 15, 9); sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); sun.shadow.bias = -.0006; sun.shadow.normalBias = .03;
    Object.assign(sun.shadow.camera, { left: -13, right: 13, top: 13, bottom: -13, near: 1, far: 45 });
    return [sky, sun, sun.target];
  }
  function mount(el) {
    holder = el; renderer = new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
    renderer.outputEncoding = T.sRGBEncoding; renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap;
    renderer.setClearColor(0, 0); el.prepend(renderer.domElement); camera = new T.PerspectiveCamera(24, 1, .5, 120);
    labels = document.createElement('div'); labels.className = 'pins'; el.append(labels);
    let hold = null;
    renderer.domElement.addEventListener('pointerdown', e => { hold = [e.clientX, e.clientY, drag.yaw, drag.pitch]; renderer.domElement.setPointerCapture(e.pointerId); });
    renderer.domElement.addEventListener('pointermove', e => { if (!hold) return; drag.yaw = hold[2] - (e.clientX - hold[0]) * .35; drag.pitch = clamp(hold[3] + (e.clientY - hold[1]) * .25, -24, 46); draw(); });
    for (const k of ['pointerup', 'pointercancel']) renderer.domElement.addEventListener(k, () => { hold = null; });
    renderer.domElement.addEventListener('dblclick', () => { drag = { yaw: 0, pitch: 0, zoom: 1 }; draw(); });
    new ResizeObserver(resize).observe(el); resize();
  }
  function resize() {
    const w = holder.clientWidth, h = holder.clientHeight; if (!w || !h || (w === W && h === H)) return; W = w; H = h;
    renderer.setPixelRatio(Math.min(2, devicePixelRatio || 1)); renderer.setSize(w, h); camera.aspect = w / h; camera.updateProjectionMatrix(); draw();
  }
  function show(build) {
    scene = new T.Scene(); scene.add(...light()); drag = { yaw: 0, pitch: 0, zoom: 1 };
    const world = new T.Group(); scene.add(world); current = build(world); current.time = 0;
    sky.intensity = current.sky ?? .78; sun.intensity = current.sun ?? .92; if (current.sunColor) sun.color.set(current.sunColor);
    holder.style.setProperty('--air', current.air[0]); holder.style.setProperty('--air-low', current.air[1]);
    labels.replaceChildren(...(current.pins || []).map(p => { const e = document.createElement('span'); e.className = 'pin ' + (p.add ? 'add' : 'old'); e.textContent = p.text; p.el = e; return e; }));
    return current;
  }
  const where = new T.Vector3(), anchor = new T.Vector3();
  function draw(t = current?.time) {
    if (!current || !W) return; current.time = t; current.update(t);
    const list = current.cam; let i = list.findIndex(c => c[0] > t); if (i < 0) i = list.length;
    const a = list[Math.max(0, i - 1)], b = list[Math.min(list.length - 1, i)], k = a === b ? 0 : ease(span(t, a[0], b[0]));
    const at = [0, 1, 2].map(n => mix(a[1][n], b[1][n], k)), yaw = (mix(a[2], b[2], k) + drag.yaw) * RAD, pitch = clamp(mix(a[3], b[3], k) + drag.pitch, 3, 85) * RAD;
    const shake = current.shake ? current.shake(t) : 0, far = mix(a[4], b[4], k) * Math.max(1, 1.62 / camera.aspect);
    camera.position.set(at[0] + Math.sin(yaw) * Math.cos(pitch) * far, at[1] + Math.sin(pitch) * far + Math.sin(t * 90) * shake, at[2] + Math.cos(yaw) * Math.cos(pitch) * far);
    camera.lookAt(at[0], at[1], at[2]); renderer.render(scene, camera);
    for (const p of current.pins || []) {
      const on = t >= (p.from ?? 0) && t <= (p.to ?? 1e9); p.el.classList.toggle('on', on); if (!on) continue;
      if (p.at.isObject3D) p.at.getWorldPosition(anchor); else anchor.fromArray(typeof p.at === 'function' ? p.at(t) : p.at);
      if (p.lift) anchor.y += p.lift;
      where.copy(anchor).project(camera); p.el.style.transform = `translate(${((where.x + 1) / 2 * W).toFixed(1)}px,${((1 - where.y) / 2 * H).toFixed(1)}px) translate(-50%,-100%)`;
    }
  }
  // 给新增器物渲染一张小图，当作界面图标。
  function thumb(object, size = 96, yaw = 32, pitch = 26) {
    const r = thumb.r ??= new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true }); r.outputEncoding = T.sRGBEncoding; r.setSize(size, size);
    const s = new T.Scene(); s.add(new T.HemisphereLight(0xffffff, 0x8b9196, .95)); const l = new T.DirectionalLight(0xffffff, .8); l.position.set(-3, 5, 6); s.add(l, object);
    const box = new T.Box3().setFromObject(object), c = box.getCenter(new T.Vector3()), radius = box.getSize(new T.Vector3()).length() / 2;
    const cam = new T.OrthographicCamera(-radius, radius, radius, -radius, .1, 50);
    cam.position.set(c.x + Math.sin(yaw * RAD) * Math.cos(pitch * RAD) * 10, c.y + Math.sin(pitch * RAD) * 10, c.z + Math.cos(yaw * RAD) * Math.cos(pitch * RAD) * 10);
    cam.zoom = 1.22; cam.updateProjectionMatrix(); cam.lookAt(c); r.render(s, cam); return r.domElement.toDataURL();
  }
  return { T, RAD, clamp, ease, span, mix, noise, prepare, terrain, block, water, model, parts, item, creature, shulker, halo, glowing, beam, lightning, burst, stream, mount, show, draw, thumb, get current() { return current; } };
})();
