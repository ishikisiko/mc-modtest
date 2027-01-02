'use strict';
// 舞台核心（供 kit.js 像素造型与 MC 井道方块共用）
window.Stage = (() => {
  const T = THREE, RAD = Math.PI / 180, G = window.LIFT_DATA;
  const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const ease = x => { x = clamp(x); return x * x * (3 - 2 * x); };
  const span = (t, a, b) => clamp((t - a) / (b - a));
  const mix = (a, b, k) => a + (b - a) * k;
  const noise = (a, b = 0, c = 0) => { const s = Math.sin(a * 127.1 + b * 311.7 + c * 74.7) * 43758.5453; return s - Math.floor(s); };

  const maps = {};
  const decode = src => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });
  async function prepare() {
    const list = { blocks: G.blocks.image };
    for (const [k, b] of Object.entries(G.beasts)) list['skin:' + k] = b.skin;
    await Promise.all(Object.entries(list).map(async ([k, src]) => {
      const image = await decode(src), t = maps[k] = new T.Texture(image);
      t.magFilter = t.minFilter = T.NearestFilter; t.generateMipmaps = false; t.flipY = false;
      t.encoding = T.sRGBEncoding; t.needsUpdate = true;
    }));
  }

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
  const SIDES = {
    dark_oak_log_: ['dark_oak_log_top', 'dark_oak_log', 'dark_oak_log_top'],
    carved_tuff: ['chiseled_tuff_bricks_top', 'chiseled_tuff_bricks', 'chiseled_tuff_bricks_top'],
    froglight: ['ochre_froglight_top', 'ochre_froglight_side', 'ochre_froglight_top'],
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

  function voxelMesh(cells) {
    const key = (x, y, z) => x + ',' + y + ',' + z;
    const solid = (x, y, z) => cells.has(key(x, y, z));
    const b = buffer();
    for (const [at, name] of cells) {
      const [x, y, z] = at.split(',').map(Number);
      const bright = (name === 'froglight' || name === 'sea_lantern') ? 1.45 : 1.0;
      for (const f of FACES) {
        if (solid(x + f.n[0], y + f.n[1], z + f.n[2])) continue;
        const shade = f.v.map(v => {
          const d = f.a.map(axis => v[axis] ? 1 : -1), o = [x + f.n[0], y + f.n[1], z + f.n[2]];
          const p = [...o], q = [...o], r = [...o];
          p[f.a[0]] += d[0]; q[f.a[1]] += d[1]; r[f.a[0]] += d[0]; r[f.a[1]] += d[1];
          const s1 = solid(...p), s2 = solid(...q), s3 = solid(...r);
          return [1, .84, .7, .56][s1 && s2 ? 3 : s1 + s2 + s3] * bright;
        });
        quad(b, f.v.map(v => [x + v[0], y + v[1], z + v[2]]), f.n, tileUv(faceName(name, f.k)), shade);
      }
    }
    const m = new T.Mesh(geometry(b), new T.MeshLambertMaterial({ map: maps.blocks, vertexColors: true, alphaTest: .4 }));
    m.castShadow = true; m.receiveShadow = true;
    return m;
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
        const m = new T.Mesh(geometry(q), skin); m.castShadow = true; m.receiveShadow = true; o.add(m);
      }
    }
    const catmull = (k, a, b, c, d) => .5 * (2 * b + (c - a) * k + (2 * a - 5 * b + 4 * c - d) * k * k + (3 * b - a - 3 * c + d) * k * k * k);
    function sample(keys, t, out) {
      let j = keys.findIndex(k => k[0] > t); if (j < 0) j = keys.length - 1;
      const i = Math.max(0, j - 1), a = keys[i], b = keys[j], k = j === i ? 0 : clamp((t - a[0]) / (b[0] - a[0]));
      for (let n = 1; n < 4; n++) out[n - 1] = b[4] ? catmull(k, keys[Math.max(0, i - 1)][n], a[n], b[n], keys[Math.min(keys.length - 1, j + 1)][n]) : mix(a[n], b[n], k);
      return out;
    }
    const v = [0, 0, 0];
    function pose(name, time = 0) {
      for (const o of Object.values(bones)) {
        const b = o.userData; o.position.set(b.o[0] / 16, b.o[1] / 16, b.o[2] / 16); o.rotation.set(b.r[0] * RAD, b.r[1] * RAD, b.r[2] * RAD); o.scale.set(1, 1, 1);
      }
      const clip = d.clips[name]; if (!clip) return;
      const at = clip.l ? ((time % clip.n) + clip.n) % clip.n : clamp(time, 0, clip.n);
      for (const [bone, kind, keys] of clip.c) {
        const o = bones[bone]; if (!o) continue; sample(keys, at, v);
        if (kind === 'r') { o.rotation.x += v[0] * RAD; o.rotation.y += v[1] * RAD; o.rotation.z += v[2] * RAD; }
        else if (kind === 'p') { o.position.x += v[0] / 16; o.position.y -= v[1] / 16; o.position.z += v[2] / 16; }
        else { o.scale.x += v[0] - 1; o.scale.y += v[1] - 1; o.scale.z += v[2] - 1; }
      }
    }
    pose('idle', 0);
    const face = (dx, dz) => { outer.rotation.y = Math.atan2(-dx, -dz); };
    return { root: outer, pose, face };
  }

  const flat = hex => new T.Color(hex).convertSRGBToLinear();
  function glowing(w, h, d, color, opacity = 1) {
    const o = new T.Mesh(new T.BoxGeometry(w, h, d), new T.MeshBasicMaterial({ color: flat(color), transparent: true, opacity, depthWrite: false }));
    o.set = k => { o.visible = k > .01; o.material.opacity = clamp(k) * opacity; };
    return o;
  }
  function swarm(n, { colors = [0xffffff], opacity = 1 } = {}, place) {
    const o = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity, depthWrite: false, blending: T.AdditiveBlending }), n);
    const m = new T.Matrix4(), q = new T.Quaternion(), e = new T.Euler(), p = new T.Vector3(), s = new T.Vector3(), c = new T.Color();
    for (let i = 0; i < n; i++) o.setColorAt(i, c.set(colors[i % colors.length]).convertSRGBToLinear());
    o.frustumCulled = false;
    o.run = (t, k = 1) => {
      o.visible = k > .01; if (!o.visible) return;
      for (let i = 0; i < n; i++) {
        const v = place(i, t, k);
        if (v) { p.set(v[0], v[1], v[2]); s.set(v[3], v[4], v[5]); q.setFromEuler(e.set(0, v[6] || 0, 0)); }
        else s.setScalar(0);
        m.compose(p, q, s); o.setMatrixAt(i, m);
      }
      o.instanceMatrix.needsUpdate = true;
    };
    return o;
  }

  // 主舞台与缩略图离屏渲染
  let renderer, scene, camera, sun, sky, holder, W = 0, H = 0;
  const orbit = { yaw: 28, pitch: 18, dist: 16, target: new T.Vector3(0, 4.5, 0) };
  function mount(el) {
    holder = el;
    renderer = new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
    renderer.outputEncoding = T.sRGBEncoding;
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = T.PCFSoftShadowMap;
    renderer.setClearColor(0, 0);
    el.prepend(renderer.domElement);
    camera = new T.PerspectiveCamera(26, 1, .3, 240);
    scene = new T.Scene();
    sky = new T.HemisphereLight(0xf6fbff, 0x5c6872, .82);
    sun = new T.DirectionalLight(0xfff4e0, .96);
    sun.castShadow = true; sun.shadow.mapSize.set(2048, 2048); sun.shadow.bias = -.0005; sun.shadow.normalBias = .03;
    Object.assign(sun.shadow.camera, { left: -16, right: 16, top: 18, bottom: -12, near: 1, far: 70 });
    scene.add(sky, sun, sun.target);

    let drag = null;
    renderer.domElement.addEventListener('pointerdown', e => { drag = [e.clientX, e.clientY, orbit.yaw, orbit.pitch]; renderer.domElement.setPointerCapture(e.pointerId); });
    renderer.domElement.addEventListener('pointermove', e => { if (!drag) return; orbit.yaw = drag[2] - (e.clientX - drag[0]) * .35; orbit.pitch = clamp(drag[3] + (e.clientY - drag[1]) * .28, -10, 65); render(); });
    for (const k of ['pointerup', 'pointercancel']) renderer.domElement.addEventListener(k, () => { drag = null; });
    renderer.domElement.addEventListener('wheel', e => { e.preventDefault(); orbit.dist = clamp(orbit.dist * (e.deltaY > 0 ? 1.08 : .92), 6, 36); render(); }, { passive: false });
    new ResizeObserver(resize).observe(el); resize();
  }
  function resize() {
    const w = holder.clientWidth, h = holder.clientHeight; if (!w || !h || (w === W && h === H)) return;
    W = w; H = h;
    renderer.setPixelRatio(Math.min(2, devicePixelRatio || 1));
    renderer.setSize(w, h);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
    render();
  }
  function render() {
    if (!renderer || !W) return;
    const a = orbit.yaw * RAD, b = orbit.pitch * RAD;
    camera.position.set(orbit.target.x + Math.sin(a) * Math.cos(b) * orbit.dist, orbit.target.y + Math.sin(b) * orbit.dist, orbit.target.z + Math.cos(a) * Math.cos(b) * orbit.dist);
    camera.lookAt(orbit.target);
    sun.target.position.copy(orbit.target);
    sun.position.set(orbit.target.x - 12, orbit.target.y + 18, orbit.target.z + 16);
    renderer.render(scene, camera);
  }

  let small;
  function snapshot(canvas, obj, { yaw = 30, pitch = 20, dist = 9.5, target = [0, 1.6, 0] } = {}) {
    const w = canvas.width, h = canvas.height;
    small ??= (() => { const r = new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true }); r.outputEncoding = T.sRGBEncoding; r.setClearColor(0, 0); return r; })();
    small.setSize(w, h, false);
    const s = new T.Scene();
    const l = new T.DirectionalLight(0xfff5e4, .92); l.position.set(-8, 14, 14);
    s.add(new T.HemisphereLight(0xf6fbff, 0x67727c, .86), l, obj);
    const cam = new T.PerspectiveCamera(26, w / h, .3, 120);
    const a = yaw * RAD, b = pitch * RAD;
    cam.position.set(target[0] + Math.sin(a) * Math.cos(b) * dist, target[1] + Math.sin(b) * dist, target[2] + Math.cos(a) * Math.cos(b) * dist);
    cam.lookAt(...target);
    small.render(s, cam);
    const ctx = canvas.getContext('2d'); ctx.clearRect(0, 0, w, h); ctx.drawImage(small.domElement, 0, 0, w, h);
    s.remove(obj);
  }

  return { T, clamp, ease, span, mix, noise, prepare, voxelMesh, creature, glowing, swarm, mount, render, snapshot, orbit, get scene() { return scene; } };
})();
