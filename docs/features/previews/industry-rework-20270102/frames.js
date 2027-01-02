'use strict';
// 八座石框：框体、框里那州的天地，以及从框里涌到承台上的天气。
window.Frames = (() => {
  const S = Stage, T = S.T, { ease, span, mix, noise, clamp } = S, B = (x0, y0, z0, x1, y1, z1, c, r = 0) => [x0, y0, z0, x1, y1, z1, c, r];
  const KINDS = {
    fire: { char: '火', region: '东荒', name: '地火框', color: 0xff9a3d }, ice: { char: '寒', region: '北原', name: '寒风框', color: 0x9fe4ff },
    tide: { char: '潮', region: '东海', name: '潮水框', color: 0x58c6e8 }, storm: { char: '雷', region: '西漠', name: '雷暴框', color: 0xc39bff },
    wood: { char: '木', region: '南疆', name: '活木框', color: 0x8fdc6a }, fall: { char: '瀑', region: '灵岳', name: '悬瀑框', color: 0xbfe6e0 },
    crystal: { char: '晶', region: '魔域', name: '鸣晶框', color: 0xe08bff }, sun: { char: '日', region: '中州', name: '正阳框', color: 0xffe08a },
  };

  // ---------------------------------------------------------------- 框体
  const shared = {};
  // 六层石料分开存，立框那一段可以一层层落下来。
  function courses() {
    return shared.courses ??= [0, 1, 2, 3, 4, 5].map(y => {
      const m = S.terrain(set => {
        for (let x = -3; x <= 3; x++) if (y === 0 || y === 5 || Math.abs(x) === 3) set(x, y, 0, Math.abs(x) === 3 && (y === 0 || y === 5) ? 'carved' : y === 0 || y === 5 ? 'tuff_bricks' : y === 3 ? 'chiseled_tuff' : 'polished_tuff');
      });
      return m.geometry;
    });
  }
  const trim = () => shared.trim ??= S.parts([
    // 檐口两层，两头出挑
    B(-60, 96, -12, 60, 99, 12, 0), B(-66, 99, -15, 66, 102, 15, 0), B(-62, 102, -7, 62, 105, 7, 1), B(-70, 101, -15.5, -62, 106.5, 15.5, 1), B(62, 101, -15.5, 70, 106.5, 15.5, 1),
    // 窗口四边的铜条
    B(-41, 15, 6.5, 41, 17, 9, 6), B(-41, 79, 6.5, 41, 81, 9, 6), B(-41, 17, 6.5, -39, 79, 9, 6), B(39, 17, 6.5, 41, 79, 9, 6),
    // 匾
    B(-9, 79, 8, 9, 97, 10.5, 4), B(-7.5, 80.5, 10, 7.5, 95.5, 10.9, 7),
    // 台脚
    B(-59, 0, -11, 59, 4, 11, 0),
  ]).geometry;
  const socket = () => shared.socket ??= S.parts([B(-5, -5, 0, 5, 5, 1.5, 1), B(-6, -6, 0, -4, 6, 3, 4), B(4, -6, 0, 6, 6, 3, 4), B(-4, -6, 0, 4, -4, 3, 4), B(-4, 4, 0, 4, 6, 3, 4)]).geometry;
  const lambert = map => shared['m' + map] ??= new T.MeshLambertMaterial({ map: S.maps[map], vertexColors: true, alphaTest: .4 });
  const solid = (g, map) => { const o = new T.Mesh(g, lambert(map)); o.castShadow = o.receiveShadow = true; return o; };
  function glyph(char, color) {
    const c = document.createElement('canvas'); c.width = c.height = 32; const x = c.getContext('2d');
    x.fillStyle = '#' + new T.Color(color).getHexString(); x.font = '29px Drafting,FangSong,serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.setTransform(1.16, 0, 0, 1, 16, 16); x.fillText(char, 0, 1);
    const t = new T.CanvasTexture(c); t.magFilter = T.NearestFilter; t.encoding = T.sRGBEncoding;
    return new T.Mesh(new T.PlaneGeometry(.9, .9), new T.MeshBasicMaterial({ map: t, transparent: true }));
  }
  // 阵眼：铜圈里卡着一小块天气
  function eye(color = 0x8a97a0, charged = true) {
    const g = new T.Group();
    g.add(solid(shared.eye ??= S.parts([B(-4, -5.5, -1, 4, -4, 1, 4), B(-4, 4, -1, 4, 5.5, 1, 4), B(-5.5, -4, -1, -4, 4, 1, 4), B(4, -4, -1, 5.5, 4, 1, 4), B(-1, 5.5, -.7, 1, 7, .7, 5), B(-1, -7, -.7, 1, -5.5, .7, 5), B(-7, -1, -.7, -5.5, 1, .7, 5), B(5.5, -1, -.7, 7, 1, .7, 5)]).geometry, 'industry'));
    const core = S.glowing(.3, .3, .3, color), halo = S.halo(color, 1.3); core.rotation.set(.6, .78, 0); g.add(core, halo);
    g.charge = (k, t = 0) => { core.visible = k > .01; core.scale.setScalar(.25 + .75 * clamp(k)); core.rotation.y = t * 1.5; core.rotation.x = .6 + t; halo.set(k * .75); }; g.charge(charged ? 1 : 0); return g;
  }
  // 承台：框前三格，铁坯放在上面
  function stand() {
    return solid(shared.stand ??= S.parts([B(-8, 0, -8, 8, 3, 8, 0), B(-6, 3, -6, 6, 11, 6, 2), B(-6.6, 6, -6.6, 6.6, 8, 6.6, 4), B(-8, 11, -8, 8, 14, 8, 0), B(-8.5, 12.5, -8.5, -5, 15.5, -5, 4), B(5, 12.5, -8.5, 8.5, 15.5, -5, 4), B(-8.5, 12.5, 5, -5, 15.5, 8.5, 4), B(5, 12.5, 5, 8.5, 15.5, 8.5, 4)]).geometry, 'industry');
  }
  function build(kind, { open = 1, lit = 1, stacked = false } = {}) {
    const root = new T.Group(), k = KINDS[kind], rows = courses().map(g => { const o = solid(g, 'blocks'); o.position.set(-.5, 0, -.5); root.add(o); return o; }), cap = solid(trim(), 'industry'); root.add(cap);
    const seat = solid(socket(), 'industry'); seat.position.set(3, 2.5, .5); root.add(seat);
    const heart = eye(k?.color); heart.scale.setScalar(.72); heart.position.set(3, 2.5, .68); root.add(heart); heart.visible = !!k && !stacked;
    const lines = []; // 从阵眼往两边走的亮线
    if (k) {
      const strip = (x, y, w, h) => { const o = S.glowing(w, h, .03, k.color); o.position.set(x, y, .52); root.add(o); lines.push(o); return o; };
      for (const y of [1.4, 1.1]) strip(3, y, .12, .2); for (let i = 0; i < 4; i++) strip(3, 3.35 + i * .45, .12, .34);
      for (let i = 0; i < 6; i++) if (i < 2 || i > 2) strip(2.6 - i * .95, 5.5, i === 2 ? .1 : .7, .12);
      for (let i = 0; i < 9; i++) strip(-3, 4.9 - i * .45, .12, .34);
      const word = glyph(k.char, k.color); word.position.set(0, 5.5, .7); word.material.opacity = 0; root.add(word); root.userData.word = word;
      const spill = S.halo(k.color, 9); spill.position.set(0, 2.6, .9); root.add(spill); root.userData.spill = spill;
    }
    const f = { root, rows, cap, seat, heart, kind };
    if (k) {
      const v = VIEWS[kind](); f.view = v; f.portal = S.portal(root, 5, 4, 3); f.portal.inside.add(...v.lights); const far = new T.Group(); far.scale.setScalar(.5); far.position.y = 1.6; far.add(...v.parts); f.portal.root.add(v.dome, far); // 框里的景缩一半，窗口不大也能看到一整片 f.portal.open = open;
    }
    f.set = (light, wide) => {
      lines.forEach((o, i) => o.set(span(light * 1.3, i / lines.length, i / lines.length + .3))); if (!k) return;
      root.userData.word.material.opacity = span(light, .55, 1); root.userData.word.visible = light > .5; f.portal.open = wide; root.userData.spill.set(wide * .13);
    };
    f.run = (t, power = .4) => { heart.charge?.(heart.visible ? 1 : 0, t); f.portal && f.portal.open > .01 && f.portal.seen !== false && f.view.run(t, power); };
    f.set(lit, open); return f;
  }

  // ---------------------------------------------------------------- 框里的天地。窗口在 z=0，里面往 -z 延伸，地势往远处降，平视就能看到天。
  const smooth = (x, z, seed, size = 4) => { const a = x / size, b = z / size, i = Math.floor(a), j = Math.floor(b), u = ease(a - i), v = ease(b - j); return mix(mix(noise(i, j, seed), noise(i + 1, j, seed), u), mix(noise(i, j + 1, seed), noise(i + 1, j + 1, seed), u), v); };
  const choose = (list, x, y, z) => list[Math.floor(noise(x * 1.7, y * 2.3, z * 1.3) * list.length)];
  function land(height, paint, extra, { x = [-20, 20], z = [-20, -1], base = -9 } = {}) {
    return S.terrain(set => { for (let i = x[0]; i < x[1]; i++) for (let k = z[0]; k <= z[1]; k++) { const h = Math.round(height(i + .5, k + .5)); for (let y = base; y < h; y++) set(i, y, k, paint(i, y, k, h)); } extra?.(set); });
  }
  const lamps = (top, low, k, sun, s) => { const a = new T.HemisphereLight(top, low, k), b = new T.DirectionalLight(sun, s); b.position.set(-5, 9, 7); return [a, b]; };
  const loop = (t, n, at = 0) => ((t - at) % n + n) % n;
  const VIEWS = {
    fire() {
      const rock = land((x, z) => { const side = Math.max(0, Math.abs(x + 1) - 5.5), back = Math.max(0, -z - 12); return -5 + side * 2.4 + back * 3.4 + smooth(x, z, 3, 3) * 2; }, (x, y, z, h) => y > -5 && y === h - 1 && noise(x, y, z) > .9 ? 'magma' : choose(['deepslate', 'deepslate', 'smooth_basalt', 'tuff'], x, y, z), set => {
        for (let x = -20; x < 20; x++) for (let z = -20; z < 0; z++) { const d = 6 + smooth(x, z, 9, 2) * -4; for (let y = Math.round(d); y < 9; y++) set(x, y, z, choose(['deepslate', 'smooth_basalt'], x, y, z)); }
        for (const [x, z, h] of [[-4, -6, -1], [4, -8, 0], [2, -4, -2]]) for (let y = -6; y < h; y++) { set(x, y, z, 'smooth_basalt'); if (y < h - 1) set(x + 1, y, z, 'deepslate'); }
      }, { base: -7 });
      const lake = new T.Mesh(new T.PlaneGeometry(40, 22).rotateX(-Math.PI / 2), new T.MeshBasicMaterial({ map: S.maps.lava })); lake.position.set(0, -3.1, -10); const uv = lake.geometry.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * 20, uv.getY(i) * 11);
      const fall = S.swarm(70, { colors: [0xffb347, 0xff8a26, 0xffd27a], glow: true }, (i, t) => { const k = loop(t * .32 + noise(i), 1), col = i % 2; return [col ? 3.6 + noise(i, 2) * 1.2 : -7.4 + noise(i, 3), 5 - k * 8.4, -12.2 + noise(i, 4) * .4, .42, 1.1, .3]; });
      const sparks = S.swarm(60, { colors: [0xffd27a, 0xff8a3d, 0xff5a1f], glow: true }, (i, t) => { const k = loop(t * (.16 + noise(i) * .2) + noise(i, 5), 1); return [(noise(i, 1) - .5) * 14 + Math.sin(t + i) * .4, -4 + k * 9, -2 - noise(i, 2) * 10, .12 * (1 - k), .12 * (1 - k), .12 * (1 - k)]; });
      const jets = [[-2, -7, 0], [3, -10, 1.7], [.6, -5.4, 3]].map(([x, z, at], n) => { const b = S.burst({ at: [x, -3, z], n: 46, colors: [0xffc764, 0xff8a26, 0xff5a1f], start: 0, life: 1.5, stagger: .7, speed: 1.1, up: 8, gravity: 7.4, size: .34, glow: true, floor: -3.1, seed: n + 3 }); return [b, at]; });
      return { dome: S.dome([[0, '#5b1d08'], [.4, '#3a1206'], [1, '#120808']]), lights: lamps(0xff9a52, 0xff6a1f, 1.15, 0xffb070, .55), parts: [rock, lake, fall, sparks, ...jets.map(j => j[0])], run(t, p) { S.maps.lava.offset.set(Math.floor(t * 4) / 64, Math.floor(t * 2.6) / 64); fall.run(t); sparks.run(t); jets.forEach(([b, at]) => b.update(loop(t, 4.4 - p * 1.8, at))); } };
    },
    ice() {
      const spires = [[-5, -8, 5, 2.2], [-8, -12, 4, 2.6], [4, -10, 4, 2], [7, -7, 2, 1.6], [0, -14, 1, 2.4], [10, -13, 3, 2.4], [-2, -5, -1, 1]];
      const ground = (x, z) => -1.4 + z * .26 + smooth(x, z, 5) * 2.2;
      const rock = land((x, z) => { let h = ground(x, z); for (const [a, b, top, r] of spires) { const d = Math.hypot(x - a, z - b); if (d < r) h = Math.max(h, top - d * d * 1.3); } return h; }, (x, y, z, h) => h > ground(x + .5, z + .5) + 1.2 ? (y === h - 1 && noise(x, z) > .5 ? 'snow' : choose(['packed_ice', 'packed_ice', 'blue_ice'], x, y, z)) : y >= h - 2 ? 'snow' : 'stone');
      const light = S.swarm(44, { colors: [0x7dffcf, 0x63e6ff, 0x8f9bff], glow: true, opacity: .3, add: true }, (i, t) => { const band = i % 2, u = (i >> 1) / 21, x = -20 + u * 40, lift = Math.sin(u * 7 + t * .5 + band * 2) * 1.6; return [x, 3 + band * 3.4 + lift, -24 - band * 3 + Math.sin(u * 5 + t * .3) * 2, 2.1, 3.2 + Math.sin(u * 11 - t) * 1.1, .2]; });
      const stars = S.swarm(70, { glow: true }, i => [(noise(i, 1) - .5) * 64, 1 + noise(i, 2) * 17, -34, .13, .13, .1]);
      const snow = S.swarm(150, { colors: [0xffffff, 0xdff3ff], glow: true }, (i, t, p) => { const k = loop(t * (.3 + noise(i) * .2) * (.7 + p) + noise(i, 7), 1); return [-12 + k * 24, 6 - noise(i, 2) * 9 + Math.sin(k * 9 + i) * .6, -1 - noise(i, 3) * 11, .28 + p * .2, .07, .07]; });
      return { dome: S.dome([[0, '#3a6c93'], [.38, '#26486f'], [.7, '#101f3f'], [1, '#070d22']]), lights: lamps(0xbfe3ff, 0x50739a, .98, 0xcfe6ff, .42), parts: [rock, light, stars, snow], run(t, p) { light.run(t); stars.run(t); snow.run(t, p); } };
    },
    tide() {
      const rock = land((x, z) => { const d = Math.abs(x + Math.sin(z * .6) * 1.2); return d > 5 ? -2 + (d - 5) * 1.3 + smooth(x, z, 8, 3) * 2 : -7; }, (x, y, z, h) => y < -2 ? choose(['dark_prismarine', 'prismarine'], x, y, z) : y === h - 1 && y < 0 ? 'sand' : choose(['prismarine', 'stone', 'andesite'], x, y, z), set => {
        for (const [x, z, h, r] of [[-5, -9, 3, 1], [5, -12, 4, 2], [2, -15, 1, 1]]) for (let i = -r; i <= r; i++) for (let k = -r; k <= r; k++) if (Math.abs(i) + Math.abs(k) <= r) for (let y = -8; y < h - (Math.abs(i) + Math.abs(k)) * 2; y++) set(x + i, y, z + k, choose(['prismarine', 'dark_prismarine', 'stone'], x + i, y, z + k));
      });
      const sea = S.swell(-22, -34, 44, 33, 1, -8, 1);
      return { dome: S.dome([[0, '#2f7fa8'], [.2, '#3f93b4'], [.24, '#e9dcb9'], [.42, '#a7d3dc'], [1, '#4f9cc4']]), lights: lamps(0xf2fbff, 0x4f8da5, .95, 0xfff0cf, .62), parts: [rock, sea],
        level: t => Math.sin(loop(t, 3.2) / 3.2 * 6.283 - 1.2), run(t, p) { const h = this.level(t); sea.run((x, z) => { const far = clamp(-z / 30), w = Math.sin(z * .8 + t * 2.1) + .5 * Math.sin(x * .5 + t); const rise = (h * (.5 + p * .7)) * (1 - far * .7); return [-2.4 - far * 2.2 + rise + w * .3 * (1 - far), clamp((w - .95) * 1.3) * (1 - far * .6)]; }); } };
    },
    storm() {
      const band = ['red_sandstone', 'terracotta', 'orange_terracotta', 'red_sandstone', 'orange_terracotta', 'terracotta'], mesas = [[-6, -8, 4, 2.6], [4.5, -11, 2, 2.1], [9, -7, 3, 2], [-1, -15, 0, 2.2], [-11, -13, 3, 2.6], [1.5, -5, -1.4, 1]];
      const ground = (x, z) => -2.2 + z * .24 + smooth(x, z, 11) * 1.5;
      const rock = land((x, z) => { let h = ground(x, z); for (const [a, b, top, r] of mesas) { const d = Math.max(Math.abs(x - a), Math.abs(z - b)) + noise(Math.floor(x), Math.floor(z), 4) * .7; if (d < r) h = Math.max(h, top); else if (d < r + 1.2) h = Math.max(h, top - 3); } return h; }, (x, y, z, h) => h > ground(x + .5, z + .5) + 1 ? (y === h - 1 ? 'redstone_' : band[((y % 6) + 6) % 6]) : y === h - 1 ? 'red_sand' : 'red_sandstone');
      const clouds = S.swarm(74, { colors: [0x3a2f52, 0x2c2443, 0x463a63, 0x211b33] }, (i, t) => { const x = loop(noise(i, 1) * 44 + t * .9, 44) - 22, z = -3 - noise(i, 2) * 24; return [x, 5.2 + noise(i, 3) * 2.6 + z * .2, z, 2.5 + noise(i, 4) * 4, .9 + noise(i, 5) * 1.3, 2.4 + noise(i, 6) * 3]; });
      const bolts = [[-6, -8, 4, 0], [4.5, -11, 2, 1.3], [-1, -15, 0, 2.1], [9, -7, 3, 2.9], [1.5, -5, -1.4, 3.5]].map(([x, z, y, at]) => [S.lightning([x + 1, 6.4, z], [x, y, z]), at]), glow = S.halo(0xcbb2ff, 26); glow.position.set(0, 5, -14);
      return { dome: S.dome([[0, '#553a55'], [.3, '#7a5168'], [.4, '#4a3860'], [.6, '#2a2143'], [1, '#171329']]), lights: lamps(0xc9b8e6, 0x7a4f48, .66, 0xffc9a0, .36), parts: [rock, clouds, ...bolts.map(b => b[0]), glow],
        run(t, p) { clouds.run(t); const n = 4.4 - p * 2.2; let g = 0; bolts.forEach(([b, at]) => { const k = loop(t, n, at * n / 4.4); b.strike(k, 0); g = Math.max(g, k < .4 ? 1 - k * 2.5 : 0); }); glow.set(g * .55); this.lights[0].intensity = .66 + g * .9; } };
    },
    wood() {
      const roots = [0, 1, 2, 3, 4, 5].map(i => i * 1.05 + .3), trunk = (x, z) => { const dx = x + 5, dz = z + 13, d = Math.hypot(dx, dz), a = Math.atan2(dz, dx); const fin = Math.max(...roots.map(r => Math.cos(a - r))) ** 14; return { d, fin }; };
      const ground = (x, z) => -3.2 + z * .1 + smooth(x, z, 21) * 2.2, clumps = [[-5, 8, -13, 6], [6, 5, -12, 3], [-10, 4, -11, 3.4], [9, 3, -7, 2.2], [3, 7, -5, 2.6], [-8, 7, -5, 2.6]];
      const rock = land((x, z) => { const { d, fin } = trunk(x, z); if (d < 2.3) return 9; const r = 2.3 + fin * 4.2; return d < r ? Math.max(ground(x, z), 3.6 - (d - 2.3) * 1.9) : ground(x, z); }, (x, y, z, h) => trunk(x + .5, z + .5).d < 6.6 && h > ground(x + .5, z + .5) + .9 ? 'jungle_log_' : y === h - 1 ? choose(['moss_block', 'moss_block', 'grass'], x, y, z) : 'rooted_dirt', set => {
        for (const [a, b, c, r] of clumps) for (let x = -Math.ceil(r); x <= r; x++) for (let y = -2; y <= 2; y++) for (let z = -Math.ceil(r); z <= r; z++) if (c + z < 0 && Math.hypot(x, y * 1.9, z) + noise(x, y, z + a) < r) set(a + x, b + y, c + z, 'jungle_leaves');
        for (const [x, z] of [[6, -12], [-10, -11], [9, -7]]) for (let y = -8; y < 4; y++) set(x, y, z, 'jungle_log_');
      });
      const vines = S.swarm(46, { colors: [0x4f8f36, 0x3f7a2c, 0x68a848] }, (i, t) => { const n = Math.floor(i / 2), long = 1.6 + noise(n, 3) * 3.4; return [(noise(n, 1) - .5) * 17 + Math.sin(t * .8 + n) * .08, 5.6 - long / 2, -3 - noise(n, 2) * 8, i % 2 ? .12 : .32, i % 2 ? long : .3, .12]; });
      const flies = S.swarm(44, { colors: [0xd9ff8a, 0xa4f07a, 0xffef9a], glow: true }, (i, t) => { const s = .1 * (.5 + .5 * Math.sin(t * 2 + i * 1.7)); return [(noise(i, 1) - .5) * 15 + Math.sin(t * .5 + i) * 1.1, -2 + noise(i, 2) * 6 + Math.sin(t * .8 + i * 2) * .5, -2 - noise(i, 3) * 9, s, s, s]; });
      const rays = S.swarm(6, { colors: [0xf4ffc0], glow: true, opacity: .1, add: true }, (i, t) => [-9 + i * 4 + Math.sin(t * .2 + i) * .4, 2, -11 - i % 3, 1.1, 18, .2, .4]);
      return { dome: S.dome([[0, '#3f6b3c'], [.35, '#8fbf72'], [.55, '#cfe6a0'], [1, '#6aa86a']]), lights: lamps(0xeaffd2, 0x4f7040, .92, 0xfff6c8, .6), parts: [rock, vines, flies, rays], run(t) { vines.run(t); flies.run(t); rays.run(t); } };
    },
    fall() {
      const gap = x => Math.abs(x) < 1.6, rock = land((x, z) => { const side = Math.abs(x) > 5 ? 2.5 + smooth(x, z, 31, 3) * 4 - Math.max(0, z + 5) * .9 : 0; if (z < -9) return gap(x) ? 4.4 : 6 + smooth(x, z, 32, 2) * 3; if (Math.abs(x) > 5) return Math.max(-6, side); return -7; }, (x, y, z, h) => y === h - 1 && h > 2 ? 'moss_block' : choose(['stone', 'stone', 'andesite', 'mossy_cobblestone'], x, y, z), set => {
        for (const [a, b, c, r] of [[-3, 0, -5, 2], [3, 2, -7, 2], [4, -2, -4, 1]]) for (let x = -r; x <= r; x++) for (let z = -r; z <= r; z++) { const d = Math.hypot(x, z); if (d > r + .3) continue; set(a + x, b, c + z, 'grass'); for (let y = 1; y <= (r - d) * 1.6 + 1; y++) set(a + x, b - y, c + z, choose(['stone', 'andesite'], x, y, z)); }
        for (const [x, y, z] of [[-3, 1, -5], [3, 3, -7]]) { for (let k = 0; k < 2; k++) set(x, y + k, z, 'spruce_log_'); for (let i = -1; i <= 1; i++) for (let k = -1; k <= 1; k++) if (Math.abs(i) + Math.abs(k) < 2) { set(x + i, y + 2, z + k, 'spruce_leaves'); } set(x, y + 3, z, 'spruce_leaves'); }
      });
      const water = S.swarm(150, { colors: [0xcfeef4, 0x9fd6e8, 0xffffff, 0x86c4de] }, (i, t) => { const k = loop(t * (.5 + noise(i) * .12) + noise(i, 3), 1), y = 4.4 - k * k * 10.5; return [-1.45 + (i % 8) * .41, y, -8.7 + k * .9, .4, 1.5, .3]; });
      const mist = S.swarm(50, { colors: [0xffffff, 0xe4f6f6], opacity: .5 }, (i, t) => { const k = loop(t * .22 + noise(i, 2), 1), s = .5 + k * 1.5; return [(noise(i, 1) - .5) * 9, -6 + k * 3.4, -8 + noise(i, 4) * 5, s, s * .7, s]; }), pool = S.swell(-6, -10, 12, 9, 1, -8, 1);
      return { dome: S.dome([[0, '#a9cfd0'], [.3, '#d9ece4'], [.6, '#a6d1dc'], [1, '#6aaecb']]), lights: lamps(0xf6ffff, 0x7f9c98, .94, 0xfff4da, .6), parts: [rock, water, pool, mist], run(t) { water.run(t); mist.run(t); pool.run((x, z) => [-6 + Math.sin(z * 1.4 - t * 4) * .14, clamp(1 - Math.hypot(x, z + 8) / 4)]); } };
    },
    crystal() {
      const ground = (x, z) => -3 + z * .16 + Math.max(0, Math.abs(x) - 4) * .8 + smooth(x, z, 41) * 2;
      const rock = land(ground, (x, y, z, h) => y === h - 1 && noise(x, z, 2) > .55 ? 'amethyst_block' : choose(['deepslate', 'calcite', 'smooth_basalt', 'deepslate'], x, y, z));
      const spikes = []; for (let i = 0; i < 26; i++) { const x = (noise(i, 1) - .5) * 20, z = -3 - noise(i, 2) * 12, long = 1.6 + noise(i, 3) * 4.6, g = new T.Group(); for (let n = 0; n < 4; n++) { const b = new T.Mesh(shared.box ??= new T.BoxGeometry(1, 1, 1), [lilac, violet][(i + n) % 2]()); const w = (.95 - n * .24) * (.55 + long * .1); b.scale.set(w, long / 4, w); b.position.y = (n + .5) * long / 4; g.add(b); } g.position.set(x, ground(x, z) - .4, z); g.rotation.set((noise(i, 5) - .5) * .7, noise(i, 7) * 3, (noise(i, 6) - .5) * .9); spikes.push(g); }
      const rings = S.swarm(96, { colors: [0xf0a8ff, 0xd58bff], glow: true, opacity: .8, add: true }, (i, t, p) => { const n = i >> 5, a = (i & 31) / 32 * 6.283, k = loop(t * (.28 + p * .2) + n / 3, 1), r = .5 + k * 8, s = .22 * (1 - k); return [Math.cos(a) * r, 1 + Math.sin(a) * r * .55, -9, s, s, .1]; });
      const dust = S.swarm(50, { colors: [0xf6c9ff, 0xb78bff], glow: true }, (i, t) => { const s = .09 * (.5 + .5 * Math.sin(t * 1.6 + i)); return [(noise(i, 1) - .5) * 16, -3 + loop(noise(i, 2) + t * .05, 1) * 8, -2 - noise(i, 3) * 10, s, s, s]; });
      return { dome: S.dome([[0, '#2b1244'], [.35, '#6d3790'], [.55, '#3b1d60'], [1, '#150a2a']]), lights: lamps(0xe7c2ff, 0x5a3b86, .92, 0xffd2ff, .46), parts: [rock, ...spikes, rings, dust], run(t, p) { rings.run(t, p); dust.run(t); const g = .18 + .2 * (.5 + .5 * Math.sin(t * 2.6)); lilac().emissiveIntensity = g; } };
    },
    sun() {
      const rock = land((x, z) => { const a = Math.hypot(x - 6, (z + 6) * 1.1), b = Math.hypot(x + 8, z + 11), c = Math.hypot(x + 1, z + 15); return a < 4.4 ? .6 - a * .35 : b < 3 ? 2 - b * .8 : c < 2 ? -1 - c : -9; }, (x, y, z, h) => y === h - 1 ? 'grass' : choose(['stone', 'andesite', 'stone'], x, y, z), set => {
        for (const [a, b, c, n] of [[6, 1, -6, 4], [-8, 2, -11, 3], [9, 0, -8, 3]]) { for (let y = 0; y < n + 1; y++) set(a, b + y, c, 'spruce_log_'); for (let k = 0; k < n; k++) { const r = k % 2 ? 1 : 2, y = b + 1 + k; for (let x = -r; x <= r; x++) for (let z = -r; z <= r; z++) if ((x || z) && Math.abs(x) + Math.abs(z) <= r) set(a + x, y, c + z, 'spruce_leaves'); } set(a, b + n + 1, c, 'spruce_leaves'); }
      });
      const sea = S.swarm(150, { colors: [0xf3ead8, 0xf0dfc0, 0xe9cfa4] }, (i, t) => { const z = -1.5 - noise(i, 2) * 30; return [loop(noise(i, 1) * 50 + t * .35, 50) - 25, -4.6 + noise(i, 3) * 1.3 + z * .05, z, 3 + noise(i, 4) * 4, 1 + noise(i, 5), 3 + noise(i, 6) * 3]; });
      const disc = S.swarm(9, { colors: [0xfff3c4, 0xffe28a], glow: true }, i => i < 1 ? [-9, 2.6, -33, 5.4, 5.4, .3] : [-9 + Math.cos(i * .785) * 3.6, 2.6 + Math.sin(i * .785) * 3.6, -33.2, 1.4, 1.4, .2]), halo = S.halo(0xffd978, 20); halo.position.set(-9, 2.6, -31); halo.set(.4);
      const rays = S.swarm(9, { colors: [0xffe9a8], glow: true, opacity: .05, add: true }, (i, t, p) => [-9 + i * 2.2, 1, -6 - i % 4 * 2, .5 + .5 * p + .2 * Math.sin(t + i), 20, .1, .2]);
      return { dome: S.dome([[0, '#d99a55'], [.3, '#f0b868'], [.5, '#e8a860'], [.75, '#9fa9b0'], [1, '#5f95bb']]), lights: lamps(0xfff0d8, 0xb98a5a, .8, 0xffdc9a, .5), parts: [rock, sea, disc, halo, rays], run(t, p) { sea.run(t); disc.run(t); rays.run(t, p); } };
    },
  };
  const lilac = () => shared.lilac ??= new T.MeshLambertMaterial({ color: 0xa868dc, emissive: 0x8a3fd0, emissiveIntensity: .25 }), violet = () => shared.violet ??= new T.MeshLambertMaterial({ color: 0x7440b0, emissive: 0x5a2aa0, emissiveIntensity: .25 });

  // ---------------------------------------------------------------- 涌到框外的天气。承台在框前三格，台面高 .9。
  const SPILL = {
    fire() {
      const g = new T.Group(), tongues = S.swarm(110, { colors: [0xffd27a, 0xff9a3d, 0xff6a1f], glow: true }, (i, t, p) => { const k = loop(t * (.7 + noise(i) * .5) + noise(i, 2), 1), reach = .5 + p * 3.1, s = (.27 - .18 * k) * (.5 + p * .6) * (.7 + noise(i, 6) * .6); return [(noise(i, 1) - .5) * mix(4.4, 1.1, k * p), mix(1.1, 1.35, k) + Math.sin(k * 3.1) * .55 + noise(i, 4) * .5 * (1 - k), .1 + k * reach, s, s, s]; });
      const sparks = S.swarm(36, { colors: [0xffe2a0, 0xff9a3d], glow: true }, (i, t, p) => { const k = loop(t * (.35 + noise(i) * .3) + noise(i, 2), 1), s = .1 * (1 - k); return [(noise(i, 1) - .5) * 3.6 + Math.sin(t * 2 + i) * .2, 1 + k * 3.8, .6 + noise(i, 3) * 2.8 * p, s, s, s]; }), heat = S.halo(0xff8a2e, 4.6); heat.position.set(0, 1.4, 2.8); g.add(tongues, sparks, heat);
      g.run = (t, p) => { tongues.run(t, p); sparks.run(t, p); heat.set(p > .5 ? p * .6 : p * .15); }; return g;
    },
    ice() {
      const g = new T.Group(), wind = S.swarm(110, { colors: [0xffffff, 0xd8f0ff, 0xbfe6ff], glow: true }, (i, t, p) => { const k = loop(t * (.5 + noise(i) * .4) * (.5 + p * .8) + noise(i, 2), 1), s = (.07 + .07 * noise(i, 5)) * (.6 + p * .6); return [(noise(i, 1) - .5) * 4.6 + Math.sin(k * 5 + i) * .3, 1.1 + noise(i, 3) * 3.2 * (1 - k * .55), .1 + k * (1.5 + p * 4.6), s, s, s * (1 + p * 4)]; });
      const rime = S.swarm(64, { colors: [0xffffff, 0xe3f4ff] }, (i, t, p) => { const x = (i % 8) - 3.5, z = .9 + Math.floor(i / 8) * .62, far = Math.hypot(x * .8, z - .6) / 5.4, k = clamp((p * 1.5 - far) * 2); return k > .02 && noise(i, 6) > .18 ? [x * .62, .05, z, .6 * k, .06 + .05 * noise(i), .6 * k] : null; }); g.add(wind, rime);
      let frost = 0; g.run = (t, p, settled) => { frost = settled ?? p; wind.run(t, p); rime.run(t, frost); }; return g;
    },
    tide() {
      // 石坎围出浅池，潮水翻过窗台，淹过承台再退回去
      const g = new T.Group(), rim = solid(shared.rim ??= S.terrain(set => { for (let x = -4; x <= 3; x++) for (let z = 0; z <= 5; z++) if (x === -4 || x === 3 || z === 5) set(x, 0, z, 'polished_tuff'); }).geometry, 'blocks'); rim.position.set(.5, 0, .5); rim.scale.set(.86, .42, 1); g.add(rim);
      const sea = S.swell(-2.5, .5, 10, 10, .5, 0, .88), drops = S.swarm(60, { colors: [0xffffff, 0xcdeffa, 0x8fd2ea] }, (i, t, p) => { const k = clamp(g.hit * 1.5 - noise(i) * .3); if (k <= 0 || k >= 1) return null; const a = noise(i, 1) * 6.283, r = .5 + k * 2.2 * noise(i, 2), s = .15 * (1 - k); return [Math.cos(a) * r, 1.1 + k * 4.2 * (.4 + noise(i, 3)) - 5 * k * k, 3 + Math.sin(a) * r, s, s, s]; }); g.add(sea, drops);
      g.hit = 0; // surge：0 平静，0..1 一次涨落
      g.run = (t, p, surge = -1) => {
        const s = surge < 0 ? 0 : surge, front = s < .45 ? mix(.4, 5.6, ease(s / .45)) : 5.6, drop = s < .5 ? 1 : 1 - ease((s - .5) / .5), idle = .16 + .05 * Math.sin(t * 1.7);
        g.hit = surge < 0 ? 0 : clamp((s - .2) / .6);
        sea.run((x, z) => { const calm = idle + .06 * Math.sin(z * 2 + t * 3); let h = calm, w = 0; const lip = z < 1 ? 1.12 : 0; if (surge >= 0) { const d = front - z + Math.sin(x * 1.7 + 1) * .35 + Math.sin(x * 3.1) * .2, fade = 1 - ease((z - 3.6) / 2), body = d > 0 ? Math.min(1, d * .9) * drop : 0; h = calm + (body * (1.5 - z * .1) + Math.exp(-((d - .5) ** 2) * 1.7) * .95 * drop * (s < .6 ? 1 : 0)) * fade; w = clamp(Math.exp(-((d - .4) ** 2) * 1.6) * 1.2 * drop + (s > .5 ? .18 * drop : 0)); } return [Math.max(h, p > .2 || surge >= 0 ? lip * (surge >= 0 ? drop * .9 + .1 : .0) : 0), w]; }); drops.run(t);
      }; return g;
    },
    storm() {
      const g = new T.Group(), cloud = S.swarm(34, { colors: [0x574873, 0x463a60, 0x6a5a8a, 0x3a3052], cast: true }, (i, t, p) => { const z = noise(i, 2) * 4.2 * p + .1, k = clamp(p * 1.3 - noise(i) * .3); return [(noise(i, 1) - .5) * 6.4 + Math.sin(t * .5 + i) * .15, 6.9 + noise(i, 3) * 1.3 + Math.sin(t * .8 + i * 2) * .08, z, (1.1 + noise(i, 4) * 1.5) * k, (.6 + noise(i, 5) * .6) * k, (1 + noise(i, 6) * 1.1) * k]; });
      const neck = S.swarm(9, { colors: [0x574873, 0x6a5a8a] }, (i, t, p) => { const k = loop(t * .3 + noise(i), 1), s = .42 * p * Math.sin(k * 3.14), a = noise(i, 1) < .5 ? -1 : 1; return [a * (1.5 + noise(i, 3)), 4.5 + k * 2.3, .35 + Math.sin(k * 2) * .5, s * 1.4, s * .8, s]; }), flash = S.halo(0xd9c6ff, 7); flash.position.set(0, 1.2, 3); g.add(cloud, neck, flash);
      const bolts = []; g.bolt = (at, big) => { for (const dx of big ? [-.5, 0, .5] : [0]) { const b = S.lightning([dx * 2, 6.8, 2.6], [dx * .3, 1.1, 3]); g.add(b); bolts.push([b, at + Math.abs(dx) * .1]); } };
      g.run = (t, p) => { cloud.run(t, p); neck.run(t, p); let f = 0; bolts.forEach(([b, at]) => { b.strike(t, at); const k = t - at; if (k > 0 && k < .6) f = Math.max(f, 1 - k / .6); }); flash.set(f * .9); g.flash = f; }; g.flash = 0; return g;
    },
  };
  return { KINDS, build, stand, eye, SPILL, solid };
})();
