'use strict';
// 三维舞台：复用真实 MC 1.21.1 方块贴图、角色与妖兽骨骼模型。
window.Stage = (() => {
  const T = THREE, RAD = Math.PI / 180, G = window.GAME;
  const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const ease = x => { x = clamp(x); return x * x * (3 - 2 * x); };
  const span = (t, a, b) => clamp((t - a) / (b - a));
  const mix = (a, b, k) => a + (b - a) * k;
  const noise = (a, b = 0, c = 0) => { const s = Math.sin(a * 127.1 + b * 311.7 + c * 74.7) * 43758.5453; return s - Math.floor(s); };

  const maps = {};
  const decode = src => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });
  async function prepare() {
    const list = { blocks: G.blocks.image, ...G.textures };
    for (const [k, b] of Object.entries(G.beasts)) list['skin:' + k] = b.skin;
    await Promise.all(Object.entries(list).map(async ([k, src]) => {
      const image = await decode(src), t = maps[k] = new T.Texture(image);
      t.magFilter = t.minFilter = T.NearestFilter; t.generateMipmaps = false; t.flipY = false;
      t.encoding = T.sRGBEncoding; t.needsUpdate = true;
      if (k === 'water') t.wrapS = t.wrapT = T.RepeatWrapping;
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

  const log = n => [n + '_log_top', n + '_log', n + '_log_top'];
  const SIDES = {
    grass: ['grass_block_top', 'grass_block_side', 'dirt'],
    oak_log_: log('oak'),
    dark_oak_log_: log('dark_oak'),
    spruce_log_: log('spruce'),
    basalt_: ['basalt_top', 'basalt_side', 'basalt_top'],
    redstone_: ['red_sandstone_top', 'red_sandstone', 'red_sandstone_top'],
    carved_tuff: ['chiseled_tuff_bricks_top', 'chiseled_tuff_bricks', 'chiseled_tuff_bricks_top'],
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

  const bytes = s => { const r = atob(s), a = new Uint8Array(r.length); for (let i = 0; i < r.length; i++) a[i] = r.charCodeAt(i); return a.buffer; };
  const blades = {};
  function blade(name, size = 2) {
    const [xyz, uvs, map] = G.blades[name];
    const g = blades[name] ??= (() => {
      const p = new Int16Array(bytes(xyz)), u = new Uint16Array(bytes(uvs)), q = buffer(), a = new T.Vector3(), b = new T.Vector3();
      for (let i = 0; i < p.length / 12; i++) {
        const v = [0, 1, 2, 3].map(k => [p[i * 12 + k * 3] / 4096 - .27, p[i * 12 + k * 3 + 1] / 4096, p[i * 12 + k * 3 + 2] / 4096 - .5]);
        a.set(v[1][0] - v[0][0], v[1][1] - v[0][1], v[1][2] - v[0][2]); b.set(v[2][0] - v[0][0], v[2][1] - v[0][1], v[2][2] - v[0][2]); a.cross(b).normalize();
        quad(q, v, a.toArray(), [0, 1, 2, 3].map(k => [u[i * 8 + k * 2] / 65535, u[i * 8 + k * 2 + 1] / 65535]));
      }
      return geometry(q);
    })();
    const o = mesh(g, new T.MeshLambertMaterial({ map: maps[map], vertexColors: true, alphaTest: .4, side: T.DoubleSide }));
    o.scale.setScalar(size);
    return o;
  }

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
    const face = (dx, dz) => { outer.rotation.y = Math.atan2(-dx, -dz); };
    const hurt = k => skin.color.setRGB(1, 1 - .55 * k, 1 - .55 * k);
    return { root: outer, bones, pose, face, hurt };
  }

  const flat = hex => new T.Color(hex).convertSRGBToLinear();
  function glowing(w, h, d, color, opacity = 1) {
    const o = new T.Mesh(new T.BoxGeometry(w, h, d), new T.MeshBasicMaterial({ color: flat(color), transparent: true, opacity, depthWrite: false }));
    o.set = k => { o.visible = k > .01; o.material.opacity = clamp(k) * opacity; };
    return o;
  }
  function swarm(n, { colors = [0xffffff], glow = false, opacity = 1, cast = false, add = false } = {}, place) {
    const M = glow ? T.MeshBasicMaterial : T.MeshLambertMaterial;
    const o = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), new M({ color: 0xffffff, transparent: opacity < 1 || add, opacity, depthWrite: !add, blending: add ? T.AdditiveBlending : T.NormalBlending }), n);
    const m = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler(), p = new T.Vector3(), s = new T.Vector3(), c = new T.Color();
    for (let i = 0; i < n; i++) o.setColorAt(i, c.set(colors[i % colors.length]).convertSRGBToLinear());
    o.frustumCulled = false; o.castShadow = cast; o.receiveShadow = !glow;
    o.run = (t, k = 1) => {
      o.visible = k > .01; if (!o.visible) return;
      for (let i = 0; i < n; i++) {
        const v = place(i, t, k);
        if (v) { p.set(v[0], v[1], v[2]); s.set(v[3], v[4], v[5]); q.setFromEuler(e.set(v[7] || 0, v[6] || 0, 0)); }
        else s.setScalar(0);
        m.compose(p, q, s); o.setMatrixAt(i, m);
      }
      o.instanceMatrix.needsUpdate = true;
    };
    return o;
  }

  let renderer, scene, camera, sun, sky, holder, labels, current, W = 0, H = 0, drag = { yaw: 0, pitch: 0 };
  function light() {
    sky = new T.HemisphereLight(0xffffff, 0x777f86, .78);
    sun = new T.DirectionalLight(0xfff3dd, .92);
    sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); sun.shadow.bias = -.0006; sun.shadow.normalBias = .03;
    Object.assign(sun.shadow.camera, { left: -28, right: 28, top: 24, bottom: -24, near: 1, far: 96 });
    return [sky, sun, sun.target];
  }
  const LIFT = 56;
  function mount(el) {
    holder = el;
    renderer = new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
    renderer.outputEncoding = T.sRGBEncoding;
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = T.PCFSoftShadowMap;
    renderer.setClearColor(0, 0);
    el.prepend(renderer.domElement);
    camera = new T.PerspectiveCamera(25, 1, .5, 420);
    labels = document.createElement('div'); labels.className = 'pins'; el.append(labels);
    let hold = null;
    renderer.domElement.addEventListener('pointerdown', e => { hold = [e.clientX, e.clientY, drag.yaw, drag.pitch]; renderer.domElement.setPointerCapture(e.pointerId); });
    renderer.domElement.addEventListener('pointermove', e => { if (!hold) return; drag.yaw = hold[2] - (e.clientX - hold[0]) * .3; drag.pitch = clamp(hold[3] + (e.clientY - hold[1]) * .25, -22, 58); draw(); });
    for (const k of ['pointerup', 'pointercancel']) renderer.domElement.addEventListener(k, () => { hold = null; });
    renderer.domElement.addEventListener('dblclick', () => { drag = { yaw: 0, pitch: 0 }; draw(); });
    new ResizeObserver(resize).observe(el); resize();
  }
  function resize() {
    const w = holder.clientWidth, h = holder.clientHeight; if (!w || !h || (w === W && h === H)) return;
    W = w; H = h;
    renderer.setPixelRatio(Math.min(2, devicePixelRatio || 1));
    renderer.setSize(w, h);
    camera.aspect = w / h;
    camera.setViewOffset(w, h, 0, LIFT, w, h);
    draw();
  }
  const tone = new T.Color(), tone2 = new T.Color();
  const blend = (list, t) => { let i = list.findIndex(c => c[0] > t); if (i < 0) i = list.length; const a = list[Math.max(0, i - 1)], b = list[Math.min(list.length - 1, i)], k = a === b ? 0 : ease(span(t, a[0], b[0])); return { a, b, k }; };
  function scrap(root) {
    root.geometry?.dispose(); root.shadow?.map?.dispose(); if (root.isInstancedMesh) root.dispose(); root.children.forEach(scrap);
    for (const m of [root.material].flat()) if (m) { if (m.map?.own) m.map.dispose(); m.dispose(); }
  }
  function show(build) {
    if (scene) scrap(scene);
    scene = new T.Scene(); scene.add(...light()); drag = { yaw: 0, pitch: 0 };
    const world = new T.Group(); scene.add(world); current = build(world); current.time = 0;
    if (current.sunColor) sun.color.set(current.sunColor);
    labels.replaceChildren(...(current.pins || []).map(p => { const e = document.createElement('span'); e.className = 'pin ' + (p.kind || ''); e.textContent = p.text; p.el = e; return e; }));
    return current;
  }
  const where = new T.Vector3(), anchor = new T.Vector3();
  function aim(t) {
    const { a, b, k } = blend(current.cam, t);
    const at = [0, 1, 2].map(i => mix(a[1][i], b[1][i], k)), yaw = (mix(a[2], b[2], k) + drag.yaw) * RAD, pitch = clamp(mix(a[3], b[3], k) + drag.pitch, 4, 82) * RAD;
    const shake = current.shake ? current.shake(t) : 0, far = Math.exp(mix(Math.log(a[4]), Math.log(b[4]), k)) * Math.max(1, 1.48 / camera.aspect);
    camera.position.set(at[0] + Math.sin(yaw) * Math.cos(pitch) * far, at[1] + Math.sin(pitch) * far + Math.sin(t * 90) * shake, at[2] + Math.cos(yaw) * Math.cos(pitch) * far);
    camera.lookAt(at[0], at[1], at[2]); camera.updateMatrixWorld();
    sun.target.position.set(at[0], 0, at[2]); sun.position.set(at[0] - 16, 34, at[2] + 22); sun.castShadow = far < 110;
  }
  function draw(t = current?.time) {
    if (!current || !W) return; current.time = t; aim(t); current.update(t);
    const { a: c, b: d, k: n } = blend(current.air, t);
    for (const [i, name] of [[1, '--air'], [2, '--air-low']]) holder.style.setProperty(name, '#' + tone.set(c[i]).lerp(tone2.set(d[i]), n).getHexString());
    sky.intensity = mix(c[3] ?? .78, d[3] ?? .78, n); sun.intensity = mix(c[4] ?? .92, d[4] ?? .92, n);
    renderer.render(scene, camera);
    for (const p of current.pins || []) {
      const on = t >= (p.from ?? 0) && t <= (p.to ?? 1e9); p.el.classList.toggle('on', on); if (!on) continue;
      if (p.at.isObject3D) p.at.getWorldPosition(anchor); else anchor.fromArray(typeof p.at === 'function' ? p.at(t) : p.at);
      if (p.lift) anchor.y += p.lift;
      where.copy(anchor).project(camera);
      p.el.style.transform = `translate(${((where.x + 1) / 2 * W).toFixed(1)}px,${((1 - where.y) / 2 * H).toFixed(1)}px) translate(-50%,-100%)`;
    }
  }
  return { T, RAD, clamp, ease, span, mix, noise, prepare, terrain, blade, creature, glowing, swarm, mount, show, draw, get current() { return current; } };
})();
