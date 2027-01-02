'use strict';
// 八州收天象的地方，画在“去哪收”的小图里。
window.Places = (() => {
  const S = Stage, T = S.T, { ease, mix, noise, clamp } = S, shared = {};
  // ---------------------------------------------------------------- 各州收天象的地方。镜头在 z=0，景往 -z 延伸，地势往远处降，平视就能看到天。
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

  const made = {};
  function view(kind) { return made[kind] ??= (() => { const v = VIEWS[kind](), root = new T.Group(); root.add(v.dome, ...v.lights, ...v.parts); return { root, run: (t, p = .7) => v.run(t, p) }; })(); }
  return { view };
})();
