'use strict';
// 五种阶段部件的取模、定型和用处。文字、时间点和三维摆设都在这里。
window.PLAN = (() => {
  const S = Stage, T = S.T, { ease, span, mix, noise, clamp } = S, G = window.GAME;
  const Y = id => 'yuanxian:' + id, M = id => 'minecraft:' + id;

  const MARKS = {
    bonded_steel: ['.........', '#########', '.........', '.........', '#########', '.........', '.........', '#########', '.........'],
    magnetic_spine: ['....#....', '...###...', '..#.#.#..', '#...#...#', '#...#...#', '#...#...#', '#...#...#', '#...#...#', '#...#...#'],
    thunder_core: ['.....##..', '....##...', '...##....', '..######.', '.....##..', '....##...', '...##....', '..##.....', '.##......'],
    nine_light_grid: ['##.##.##.', '##.##.##.', '.........', '##.##.##.', '##.##.##.', '.........', '##.##.##.', '##.##.##.', '.........'],
    void_ring: ['..#####..', '.#.....#.', '#.......#', '#...#...#', '#..###..#', '#...#...#', '#.......#', '.#.....#.', '..#####..'],
  };
  const LOOK = {
    bonded_steel: { tile: [3, 0], glow: 0xffc46b }, magnetic_spine: { tile: [2, 0], glow: 0x8fd0ff }, thunder_core: { tile: [4, 1], glow: 0xcdb0ff },
    nine_light_grid: { tile: [2, 1], glow: 0xa6ffd6 }, void_ring: { tile: [2, 3], glow: 0xe3c4ff },
  };

  // ---------------------------------------------------------------- 新增器物
  function tablet(part) {
    const root = new T.Group(), { tile, glow } = LOOK[part];
    const plate = S.parts([[-1, -6, -6, 1, 6, 6, ...tile], [-1.4, 6, -6.4, 1.4, 7, 6.4, 4, 0], [-1.4, -7, -6.4, 1.4, -6, 6.4, 4, 0]]);
    plate.material = plate.material.clone(); root.add(plate);
    const marks = [];
    MARKS[part].forEach((row, y) => [...row].forEach((c, x) => {
      if (c !== '#') return;
      const o = S.glowing(.045, .072, .072, glow); o.position.set(.075, (4.4 - y * 1.1) / 16, (4.4 - x * 1.1) / 16); root.add(o); marks.push(o);
    }));
    root.reveal = k => marks.forEach((o, i) => o.set(span(k * 1.25, i / marks.length, i / marks.length + .25)));
    root.heat = k => plate.material.emissive.setRGB(k * .95, k * .28, k * .03);
    root.reveal(0); return root;
  }
  function rack(arm = [3, 0]) {
    return S.parts([
      [-7, 0, -9, 7, 2, 9, 0, 0], [-7.5, 0, -9.5, -4, 3, -6.5, 4, 0], [-7.5, 0, 6.5, -4, 3, 9.5, 4, 0], [4, 0, -9.5, 7.5, 3, -6.5, 4, 0], [4, 0, 6.5, 7.5, 3, 9.5, 4, 0],
      [-1.5, 2, -9, 1.5, 18, -7, ...arm], [-1.5, 2, 7, 1.5, 18, 9, ...arm], [-2, 18, -9.5, 2, 20, -6.5, 4, 0], [-2, 18, 6.5, 2, 20, 9.5, 4, 0],
      [-5, 5, -8.6, -1.5, 7, -7.4, 1, 0], [-5, 5, 7.4, -1.5, 7, 8.6, 1, 0], [-5.5, 2, -8.6, -4, 7, -7.4, 1, 0], [-5.5, 2, 7.4, -4, 7, 8.6, 1, 0],
    ]);
  }
  function stake() {
    const g = new T.Group();
    g.add(S.parts([[-6, 0, -6, 6, 2, 6, 0, 0], [-4, 2, -4, 4, 4, 4, 4, 0], [-2.5, 4, -2.5, 2.5, 22, 2.5, 1, 0], [-3.2, 9, -3.2, 3.2, 10.5, 3.2, 4, 0], [-3.2, 17, -3.2, 3.2, 18.5, 3.2, 4, 0],
      [-5, 22, -5, 5, 24, 5, 4, 0], [-5, 24, -5, -3.6, 33, -3.6, 0, 0], [3.6, 24, -5, 5, 33, -3.6, 0, 0], [-5, 24, 3.6, -3.6, 33, 5, 0, 0], [3.6, 24, 3.6, 5, 33, 5, 0, 0], [-5.6, 33, -5.6, 5.6, 35, 5.6, 4, 0], [-2, 35, -2, 2, 37, 2, 0, 0]]));
    const core = S.item(Y('thunder_core'), .52); core.position.y = 28.5 / 16; g.add(core); g.core = core; return g;
  }
  function brace() {
    return S.parts([[-24, 0, -3, -20, 43, 3, 3, 0], [20, 0, -3, 24, 43, 3, 3, 0], [-25, 0, -4, -19, 2, 4, 1, 0], [19, 0, -4, 25, 2, 4, 1, 0], [-25, 43, -3.5, 25, 48, 3.5, 3, 0],
      [-20, 37, -2, -14, 43, 2, 4, 0], [14, 37, -2, 20, 43, 2, 4, 0], [-24.6, 18, -3.5, -19.4, 20, 3.5, 4, 0], [19.4, 18, -3.5, 24.6, 20, 3.5, 4, 0]]);
  }
  function seeker() {
    const g = new T.Group();
    g.add(S.parts([[-6, 0, -6, 6, 2, 6, 0, 0], [-1.5, 2, -1.5, 1.5, 15, 1.5, 1, 0], [-7, 15, -7, 7, 16, -5, 4, 0], [-7, 15, 5, 7, 16, 7, 4, 0], [-7, 15, -5, -5, 16, 5, 4, 0], [5, 15, -5, 7, 16, 5, 4, 0], [-1, 15, -1, 1, 18, 1, 4, 0]]));
    const needle = new T.Group(); needle.add(S.parts([[0, -.8, -.9, 10, .8, .9, 1, 1], [-7, -.8, -.9, 0, .8, .9, 3, 0], [10, -.5, -.5, 12, .5, .5, 5, 3]])); needle.position.y = 18.6 / 16; g.add(needle); g.needle = needle; return g;
  }
  function grating() {
    const g = new T.Group();
    g.add(S.parts([[-6, 0, -6, 6, 2, 6, 0, 0], [-1.5, 2, -1.5, 1.5, 12, 1.5, 1, 0], [-1.5, 12, -9, 1.5, 14, 9, 4, 0], [-1.5, 30, -9, 1.5, 32, 9, 4, 0], [-1.5, 14, -9, 1.5, 30, -7, 4, 0], [-1.5, 14, 7, 1.5, 30, 9, 4, 0]]));
    const lens = S.item(Y('nine_light_grid'), .98); lens.rotation.y = Math.PI / 2; lens.position.y = 22 / 16; g.add(lens); return g;
  }
  function gate() {
    const g = new T.Group(), list = [[-6, 0, -18, 6, 3, 18, 0, 0]];
    for (const [a, b, c, d] of [[3, -12, 6, 12], [33, -12, 36, 12], [9, -18, 30, -15], [9, 15, 30, 18], [6, -15, 9, -12], [6, 12, 9, 15], [30, -15, 33, -12], [30, 12, 33, 15]]) list.push([-2, a, b, 2, c, d, 3, 3]);
    for (const z of [-15, 12]) for (const y of [6, 30]) list.push([-2.6, y, z, 2.6, y + 3, z + 3, 4, 0]);
    g.add(S.parts(list)); const veil = S.glowing(.05, 1.68, 1.68, 0xa78bff, .55); veil.position.y = 19.5 / 16; g.add(veil); g.veil = veil; return g;
  }
  const DEVICES = {
    rack: ['锻坯架', () => { const g = new T.Group(); g.add(rack()); return g; }], brace: ['夹钢支架', () => { const g = new T.Group(); g.add(brace()); return g; }],
    seeker: ['寻脉桩', () => { const g = seeker(); g.needle.rotation.y = .6; return g; }], stake: ['阵桩', stake], grating: ['光栅架', grating], gate: ['空相门', gate],
  };
  const MOLDS = { bonded_steel: '叠锻模', magnetic_spine: '定磁模', thunder_core: '叠雷模', nine_light_grid: '九孔模', void_ring: '同相模' };

  // ---------------------------------------------------------------- 摆设
  const put = (o, x, y, z, turn = 0) => { o.position.set(x, y, z); o.rotation.y = turn; return o; };
  const pick = (list, x, y, z) => list[Math.floor(noise(x * 1.7, y * 2.3, z * 1.3) * list.length)];
  // 剖开的一块地：上层按群系地块混合，下面是岩层。
  function plot(top, { x = 8, z = 4, deep = 3, under = ['stone'], extra } = {}) {
    return S.terrain(set => {
      for (let i = -x; i < x; i++) for (let k = -z; k < z; k++) for (let y = -1; y >= -deep; y--) set(i, y, k, y === -1 ? pick(top, i, y, k) : pick(under, i, y, k));
      extra?.(set);
    });
  }
  const figure = (x, z, dx, dz) => { const o = S.creature('figure'); o.root.position.set(x, 0, z); o.face(dx, dz); return o; };
  function walk(actor, t, a, b, from, to, clip = 'walk', rest = 'idle') {
    const k = span(t, a, b), w = clamp(Math.min((t - a) * 5, (b - t) * 5)), p = [mix(from[0], to[0], k), mix(from[1], to[1], k)];
    actor.root.position.x = p[0]; actor.root.position.z = p[1]; actor.pose([[clip, t, w], [rest, t, 1 - w]]);
  }
  const hover = (o, t, x, y, z, spin = .8) => { o.position.set(x, y + Math.sin(t * 2.2) * .05, z); o.rotation.y = t * spin; };
  // 取下来的模子：离开架子，升到镜头前转半圈。
  function lift(m, t, at, home, to = [.35, 1.55, .1]) {
    const k = ease(span(t, at, at + 1.4));
    m.position.set(home[0] + to[0] * k, home[1] + to[1] * k, home[2] + to[2] * k); m.rotation.y = -k * .62 + Math.sin((t - at) * 1.3) * .12 * k; m.scale.setScalar(1 + .9 * k);
  }

  // ---------------------------------------------------------------- 一、夹钢条
  function boarField(w) {
    w.add(plot(['coarse_dirt', 'coarse_dirt', 'gravel', 'terracotta', 'coarse_dirt'], { extra(set) {
      for (let i = -8; i < 8; i++) { set(i, -1, -4, null); set(i, -1, -3, i % 5 ? null : 'gravel'); set(i, -2, -4, 'gravel'); set(i, -2, -3, 'gravel'); }
      for (const [x, z] of [[6, 2], [7, 2], [7, 1], [6, 3], [7, 3], [-8, 2], [-8, 3], [-7, 3]]) set(x, 0, z, 'terracotta'); set(7, 1, 3, 'coarse_dirt'); set(-8, 1, 3, 'coarse_dirt');
    } }), S.water(-8, -4, 8, -2, -.2));
    const home = [-2.5, .7, 0], frame = put(rack(), -2.5, 0, 0), m = tablet('bonded_steel'), man = figure(-7, 2.4, 1, 0), boar = S.creature('ochre_tusk_boar');
    const strips = [S.item(Y('carbon_bar'), .8), S.item(Y('bronze_strip'), .8)], flash = S.halo(0xffd28a, 3.2);
    flash.position.set(-2.3, .8, 0); boar.face(-1, 0); w.add(frame, m, man.root, boar.root, ...strips, flash);
    const hit = 9.1, dust = S.burst({ at: [-2.1, .3, 0], n: 70, colors: [0x8a6346, 0xa67b5a, 0x6d4f3a], start: hit, speed: 3, up: 2.6, seed: 3 }), sparks = S.burst({ at: [-2.2, .85, 0], n: 36, colors: [0xffe2a0, 0xffb24a], start: hit, speed: 4, up: 3, size: .07, glow: true, seed: 8, life: .6 });
    const trail = S.burst({ at: [2, .1, 0], n: 60, colors: [0x9a7556, 0x7c5b42], start: 7.4, life: .7, stagger: 1.4, spread: 5, speed: .8, up: 1.3, seed: 5 }); w.add(dust, sparks, trail);
    return { air: ['#9dbdcb', '#e6d9c4'], sunColor: 0xffecd0, cam: [[0, [-2.2, .6, 0], 34, 20, 11], [3, [-2, .6, 0], 32, 20, 12], [5.6, [1, .6, 0], 26, 17, 20], [8.4, [-.8, .7, 0], 28, 15, 17], [10.4, [-1.8, 1, 0], 34, 17, 11], [13, [-1.8, 1.2, .2], 36, 15, 10.5]],
      pins: [{ text: '锻坯架', add: 1, at: [-2.5, 1.35, 0], from: .4, to: 3.4 }, { text: '赭背獠猪', at: boar.root, lift: 1.75, from: 4.4, to: 8.6 }, { text: '叠锻模', add: 1, at: m, lift: .95, from: 11 }],
      shake: t => t > hit && t < hit + .35 ? .05 * (1 - (t - hit) / .35) : 0,
      update(t) {
        strips.forEach((o, i) => { const k = ease(span(t, .5 + i * .6, 1.9 + i * .6)); o.visible = k < 1; o.position.set(-2.5 + (1 - k) * (i ? 1.7 : .3), .75 + (1 - k) * 1.6, (1 - k) * .3); o.rotation.y = Math.PI / 2 * k + (1 - k) * t; });
        m.visible = t > 1.85; m.scale.setScalar(1);
        const first = span(t, 1.85, 2.5); m.scale.x = mix(1.9, 1, t > hit ? 1 : .0) * (first ? 1 : .01);
        walk(man, t, 2.6, 5.2, [-7, 2.4], [-4.3, 0]); man.face(...(t < 5 ? [2.7, -2.4] : [1, 0]));
        const run = span(t, 7.4, 8.55), x = mix(5.6, -.2, run);
        boar.root.position.set(t < hit ? x - .55 * span(t, 8.9, hit) : -.75 + .55 * ease(span(t, hit, hit + .5)), 0, 0);
        if (t < 7.4) boar.pose([['idle', t, 1]]); else if (t < 8.45) boar.pose([['run', t, 1]]); else if (t < hit + .12) boar.pose('strike', (t - 8.45) * 1.12); else boar.pose([['stagger', t - hit - .1, 1 - span(t, 9.8, 10.1)], ['idle', t, span(t, 9.8, 10.1)]]);
        flash.set(t > hit ? 1 - (t - hit) * 2.6 : 0); [dust, sparks, trail].forEach(o => o.update(t));
        frame.position.x = -2.5 - (t > hit ? .16 * Math.max(0, 1 - (t - hit) * 3) : 0); m.reveal(span(t, hit, hit + .9));
        if (t < 10.4) m.position.set(frame.position.x, home[1], 0), m.rotation.y = 0; else { m.scale.x = 1; lift(m, t, 10.4, home); }
      } };
  }
  function mine(w) {
    const hole = (x, y, z) => z > -4 && x >= -1 && x <= 1 && y >= 0 && y <= 2;
    w.add(S.terrain(set => {
      for (let x = -6; x < 7; x++) for (let z = -5; z < 2; z++) for (let y = -1; y < 6; y++) {
        if (z > -1 && y > -1 && !(y > 2 && false)) { if (z > -1) continue; }
        if (hole(x, y, z)) continue; set(x, y, z, y >= 3 && y < 5 && Math.abs(x) < 4 ? 'gravel' : pick(['stone', 'stone', 'andesite', 'stone'], x, y, z));
      }
      for (const [x, y] of [[-1, 0], [0, 1], [1, 1], [0, 0], [-1, 2], [1, 0]]) set(x, y, -4, 'xuantie_ore');
      for (const [x, y, z] of [[-2, 1, -2], [2, 0, -3], [-2, 0, -3]]) set(x, y, z, 'xuantie_ore');
    }));
    const man = figure(-.1, .9, .12, -1), pickaxe = S.item(M('iron_pickaxe'), 1.5); pickaxe.position.set(0, .18, -.5); pickaxe.rotation.set(0, Math.PI / 2, -.7); man.bones.grip_right.add(pickaxe);
    const falls = [0, 1, 2, 3, 4, 5].map(i => { const b = S.block('gravel'); w.add(b); return b; }), fronts = [put(brace(), .5, 0, -.6), put(brace(), .5, 0, -2.7)], ores = [[0, 1], [0, 0], [1, 1], [-1, 0]].map(([x, y]) => { const c = put(S.block('stone'), x + .5 - .5, y, -3.5); return c; });
    const sand = S.burst({ at: [0, 2.6, -1.4], n: 60, colors: [0x8b8580, 0xa39a92], start: 2.2, life: 1, stagger: 1.2, spread: 2, speed: .8, up: .4, seed: 4 }), chips = S.burst({ at: [0, 1, -3.2], n: 50, colors: [0x5a6f96, 0x777b80], start: 9.4, life: .7, stagger: 3, spread: 1.6, speed: 1.3, up: 1.6, seed: 6 }), ingots = [0, 1, 2].map(() => S.item(Y('raw_xuantie'), .5));
    w.add(man.root, sand, chips, ...fronts, ...ingots);
    return { air: ['#59636b', '#8b9297'], sky: .72, sun: .8, cam: [[0, [.6, 1.5, -1], 20, 12, 14], [4.5, [.6, 1.4, -1], 18, 11, 12], [8, [.5, 1.3, -1.2], 14, 9, 10.5], [13, [.5, 1.2, -1.4], 10, 9, 9.5]],
      pins: [{ text: '砂砾层', at: [2.4, 3.9, -.9], from: 0, to: 4.6 }, { text: '夹钢支架', add: 1, at: [.5, 3.05, -.4], from: 6.2 }],
      update(t) {
        falls.forEach((b, i) => { const col = i % 3 - 1, a = 2.1 + i * .17, gone = span(t, 4.4, 5.2), y = Math.max(i < 3 ? 0 : 1, 3 - 9 * Math.max(0, t - a) ** 2); b.visible = t > a && gone < 1; b.position.set(col + .5, y, -1.5); b.scale.setScalar(1 - gone); });
        fronts.forEach((f, i) => { const k = ease(span(t, 5.3 + i * .8, 6.1 + i * .8)); f.visible = k > 0; f.position.y = (1 - k) * .6; f.scale.set(1, mix(.5, 1, k), 1); });
        const back = ease(span(t, 2.1, 2.7)) - ease(span(t, 7.6, 9)) * 2.1; man.root.position.z = .5 + back; const dig = (t > .4 && t < 2.1) || (t > 9.1 && t < 12.6);
        if (dig) man.pose('basic_sword_04_diagonal_cut', t * 1.1 % .85); else man.pose([['walk', t, clamp(Math.min((t - 7.6) * 5, (9 - t) * 5))], ['idle', t, .6]]);
        sand.update(t); chips.update(t);
        ingots.forEach((o, i) => { const k = span(t, 10 + i * .8, 10.9 + i * .8); o.visible = k > 0; hover(o, t + i, .5 + (i - 1) * .6, .35 + Math.sin(k * Math.PI) * .6, -2.6 + k * .9); });
      } };
  }

  // ---------------------------------------------------------------- 二、镇磁骨
  function wolfField(w) {
    const vein = [[-2, -2, 1], [-3, -2, 1], [-3, -3, 1], [-2, -3, 1], [-4, -3, 1], [-1, -3, 1], [-3, -2, 0], [-2, -2, 0], [-3, -3, 0], [-2, -4, 1], [-3, -4, 1]];
    w.add(plot(['snowy', 'snowy', 'snowy', 'snow'], { z: 3, deep: 4, under: ['stone', 'stone', 'andesite'], extra(set) {
      for (let x = -5; x < 1; x++) for (let y = -1; y >= -4; y--) set(x, y, 2, y > -4 && x > -5 && x < 0 ? null : pick(['stone'], x, y, 2)); for (const [x, y, z] of vein) set(x, y, z, 'magnetite_ore');
      for (const [x, z, h] of [[6, -3, 2], [7, -3, 2], [7, -2, 1], [5, -3, 1], [-8, -3, 2], [-7, -3, 1], [-8, -2, 1]]) for (let y = 0; y < h; y++) set(x, y, z, y === h - 1 ? 'snow' : 'stone');
    } }));
    const home = [-2.5, .7, 0], m = tablet('magnetic_spine'), wolf = S.creature('windridge_frost_wolf'), man = figure(-5, 0, 1, 0), warm = S.halo(0xff8a3a, 2.6), cold = S.halo(0xbfe6ff, 3.4), hit = 7.75;
    warm.position.set(-2.4, .8, 0); cold.position.set(-2.2, .9, 0); wolf.face(-1, 0);
    const embers = S.burst({ at: [-2.5, .35, 0], n: 46, colors: [0xffc062, 0xff7a2a], start: .6, life: .8, stagger: 5.4, spread: .9, speed: .25, up: 1.6, gravity: -1, size: .07, glow: true, seed: 2 });
    const snow = S.burst({ at: [-1.6, .4, 0], n: 130, colors: [0xffffff, 0xe3f1fb], start: hit - .1, life: 1.2, speed: 3.2, up: 3.4, gravity: 5, size: .13, seed: 7, dir: [-1.6, 0, 0] }), steam = S.burst({ at: [-2.5, .9, 0], n: 40, colors: [0xffffff], start: hit + .15, life: 1.3, stagger: .8, spread: .8, speed: .3, up: 1.6, gravity: -.6, size: .16, seed: 9 });
    const pull = [0, 1, 2].map(i => S.stream(0x7fc4ff, 8, .09)); w.add(put(rack(), -2.5, 0, 0), m, wolf.root, man.root, warm, cold, embers, snow, steam, ...pull);
    return { air: ['#8fb0cc', '#e4edf3'], sky: .88, sun: .8, cam: [[0, [-2.4, -.4, 0], 30, 14, 13], [3.4, [-2.2, -.2, 0], 30, 13, 13.5], [5.6, [-.2, .2, 0], 26, 14, 18], [7.6, [-1.2, .3, 0], 30, 13, 15], [9.6, [-2.2, .6, 0], 33, 15, 11], [13, [-1.9, 1.1, .2], 36, 14, 10.8]],
      pins: [{ text: '磁铁矿', at: [-2.6, -1.9, 2], from: .8, to: 5 }, { text: '风脊霜狼', at: wolf.root, lift: 1.9, from: 4.3, to: 7.4 }, { text: '定磁模', add: 1, at: m, lift: .95, from: 10 }],
      shake: t => t > hit && t < hit + .25 ? .03 : 0,
      update(t) {
        const hot = ease(span(t, .6, 2.6)) * (1 - ease(span(t, hit, hit + .7))); m.heat(hot); warm.set(hot * .8); man.pose('idle', t);
        const a = 6.1, trot = span(t, 4.1, a); let x = mix(7, 2.1, trot), y = 0; const leap = span(t, a + .45, hit);
        if (t > a) { x = mix(2.1, -1.2, leap); y = Math.sin(leap * Math.PI) * .85; } if (t > hit) { x = mix(-1.2, -.3, ease(span(t, hit, hit + .7))); y = 0; }
        wolf.root.position.set(x, y, 0); if (t < a) wolf.pose([['run', t, t > 4.1 ? 1 : 0], ['idle', t, t > 4.1 ? 0 : 1]]); else if (t < hit + .5) wolf.pose('strike', (t - a) * .62); else wolf.pose('idle', t);
        cold.set(t > hit ? 1.1 - (t - hit) * 1.2 : 0); [embers, snow, steam].forEach(o => o.update(t));
        pull.forEach((o, i) => o.run(u => [-2.5 + (i - 1) * .5 * (1 - u), -1.9 + 2.3 * u, 1.9 - 1.9 * u], t + i * .3, span(t, 1.2, 2.2) * (1 - span(t, hit + .6, hit + 1.6)), .45));
        m.reveal(span(t, hit + .1, hit + 1.3)); if (t < 9.7) { m.position.set(...home); m.rotation.y = 0; m.scale.setScalar(1); } else lift(m, t, 9.7, home);
      } };
  }
  function seek(w) {
    const ore = [[3, -4, 3], [4, -4, 3], [4, -3, 3], [5, -4, 3], [3, -5, 3], [4, -5, 3], [5, -3, 3], [5, -5, 2], [4, -4, 2]];
    w.add(plot(['grass', 'grass', 'grass', 'dirt'], { x: 7, deep: 7, under: ['stone', 'stone', 'andesite', 'stone'], extra(set) { for (let x = -7; x < 7; x++) for (let z = -4; z < 4; z++) set(x, -2, z, 'dirt'); for (const o of ore) set(...o, 'magnetite_ore'); } }));
    const post = put(seeker(), -2.5, 0, 2.6), man = figure(-5.6, 1, 1, 0), glow = S.halo(0x8fd0ff, 3), line = S.stream(0x9bd6ff, 22, .12), target = [4.5, -3.6, 4.05], from = [-2.5, 1.15, 2.6]; glow.position.set(...target); glow.material.depthTest = false; w.add(post, man.root, glow, line);
    return { air: ['#a7c8d6', '#dbe7df'], cam: [[0, [-2, -.6, 0], 24, 17, 13], [3.5, [-1, -1, 0], 18, 12, 14], [6, [.5, -1.9, 0], 12, 9, 21], [12, [.7, -2, 0], 8, 7, 21]],
      pins: [{ text: '寻脉桩', add: 1, at: [-2.5, 1.5, 2.6], from: 1.4 }, { text: '磁铁矿', at: [4.5, -2, 4], from: 6.4 }],
      update(t) {
        walk(man, t, .2, 1.4, [-6.6, 2.6], [-4, 2.6]); man.face(1, 0); const drop = ease(span(t, 1.2, 1.8)); post.visible = t > 1.2; post.position.y = (1 - drop) * 1.1;
        const seekTime = Math.max(0, t - 2.4), swing = Math.exp(-seekTime * .85), yaw = -.18, aim = Math.atan2(target[1] - from[1], Math.hypot(target[0] - from[0], target[2] - from[2]));
        post.needle.rotation.set(0, yaw + Math.sin(seekTime * 5.2) * 2.6 * swing * span(t, 2, 2.4), aim * ease(span(t, 4, 5.4)), 'YZX');
        const k = span(t, 5.6, 6.4); line.run(u => [mix(from[0], target[0], u), mix(from[1], target[1], u), mix(from[2] + 1.45, target[2], u)], t, k, .35); glow.set(k * (.65 + .25 * Math.sin(t * 4)));
      } };
  }

  // ---------------------------------------------------------------- 三、叠雷芯
  function shrimpField(w) {
    w.add(plot(['mud', 'sand', 'mud', 'clay', 'sand'], { extra(set) {
      for (let x = -8; x < 8; x++) for (let z = -4; z < 4; z++) if (z < -1 + Math.round(Math.sin(x * .7)) || x > 5) { set(x, -1, z, null); set(x, -2, z, pick(['sand', 'gravel', 'sand'], x, 0, z)); }
      for (const [x, z] of [[-8, 3], [-7, 3], [-8, 2]]) set(x, 0, z, 'mud');
    }, under: ['stone', 'sand'] }), S.water(-8, -4, 8, 4, -.14));
    for (const [x, z, r] of [[-5, -3, 0], [-1, -4, 1], [3, -3, 2], [6, 1, 1], [7, -2, 0], [6, 3, 2]]) w.add(put(S.model('tide_crystal_ore'), x + .5, -1, z + .5, r));
    const home = [-2.5, .7, 0], m = tablet('thunder_core'), crab = S.creature('tidal_hammer_shrimp'), man = figure(-4.6, 0, 1, 0), flash = S.halo(0xa8fff0, 3), hit = 6.95, groove = S.glowing(.03, .62, .1, 0x0b3b3c); flash.position.set(-2.2, .8, 0); crab.face(-1, 0);
    const arms = [S.item(Y('magnetic_spine'), .7), S.item(Y('tide_crystal'), .8)];
    const wet = S.burst({ at: [-2, .3, 0], n: 90, colors: [0xbfe9f2, 0x8fd2e4], start: hit, speed: 3.4, up: 3.2, size: .09, seed: 3 }), shards = S.burst({ at: [-2.3, .8, 0], n: 30, colors: [0x7ff0dc, 0x3cc7b2], start: hit, speed: 3, up: 2.4, size: .08, seed: 12 }), wade = S.burst({ at: [3.4, -.1, 0], n: 50, colors: [0xbfe9f2], start: 3.9, life: .6, stagger: 2, spread: 4, speed: .7, up: 1.4, size: .08, seed: 15 });
    w.add(put(rack([2, 0]), -2.5, 0, 0), m, groove, crab.root, man.root, flash, wet, shards, wade, ...arms);
    return { air: ['#86b7c4', '#dfe8df'], cam: [[0, [-2.2, .5, 0], 32, 19, 11.5], [3, [-1.8, .5, 0], 30, 19, 12.5], [4.6, [0, .3, 0], 28, 17, 17], [6.6, [-1.4, .5, 0], 32, 16, 11.5], [8.4, [-2.2, .7, 0], 38, 17, 8.5], [11, [-2.3, .8, 0], 42, 16, 8]],
      pins: [{ text: '潮晶模坯', add: 1, at: [-2.5, 1.35, 0], from: 2, to: 4.2 }, { text: '潮沟锤虾', at: crab.root, lift: 1.25, from: 4, to: 6.7 }, { text: '凹槽', add: 1, at: [-2.4, 1.3, 0], from: 8 }],
      shake: t => t > hit && t < hit + .3 ? .05 * (1 - (t - hit) / .3) : 0,
      update(t) {
        arms.forEach((o, i) => { const k = ease(span(t, .3 + i * .6, 1.5 + i * .6)); o.visible = k < 1; o.position.set(-2.5 + (1 - k) * (i ? 1.7 : .3), .75 + (1 - k) * 1.6, (1 - k) * .3); o.rotation.y = .5 + Math.sin(t * 1.4) * .5; }); m.visible = t > 2; m.position.set(...home); m.reveal(0);
        man.pose('idle', t); const x = mix(6.6, -.55, ease(span(t, 3.7, 6))); crab.root.position.set(t > hit ? x + .9 * ease(span(t, hit + .15, hit + .7)) : x, -.02, 0);
        if (t < 6.3) crab.pose([['walk', t * 1.6, t > 3.7 ? 1 : 0], ['idle', t, t > 3.7 ? 0 : 1]]); else if (t < 7.7) crab.pose('strike', t - 6.3); else crab.pose('idle', t);
        flash.set(t > hit ? 1.1 - (t - hit) * 2.4 : 0); [wet, shards, wade].forEach(o => o.update(t)); groove.set(span(t, hit, hit + .1)); groove.position.set(-2.415, .7, 0); groove.rotation.x = .5;
      } };
  }
  function thunderField(w) {
    const vein = [[-3, -1, 0], [-2, -1, 0], [-4, -1, 0], [-2, -1, 1], [-3, -1, 1], [-3, -2, 1], [-2, -2, 1], [-4, -2, 1], [-1, -2, 1], [-3, -3, 1], [-2, -3, 1], [-3, -2, 0], [-4, -1, -1], [-2, -1, -1]], changed = [[-3, -1, 0], [-2, -1, 1], [-3, -1, 1], [-2, -1, 0]];
    w.add(plot(['red_sand', 'red_sand', 'redstone_', 'orange_terracotta'], { z: 3, deep: 4, under: ['redstone_', 'orange_terracotta', 'redstone_', 'terracotta'], extra(set) {
      for (let x = -5; x < 1; x++) for (let y = -1; y >= -3; y--) set(x, y, 2, null); for (const o of vein) set(...o, 'thunder_sand_ore');
      for (const [x, z, h] of [[5, -3, 4], [6, -3, 5], [7, -3, 3], [6, -2, 3], [7, -2, 2], [-8, -3, 3], [-7, -3, 2], [-8, -2, 1]]) for (let y = 0; y < h; y++) set(x, y, z, pick(['redstone_', 'orange_terracotta', 'terracotta'], 0, y, 0));
    } }));
    const crystals = changed.map(([x, y, z]) => { const b = S.block('thunder_crystal_ore'); b.position.set(x + .5, y, z + .5); b.scale.setScalar(1.012); w.add(b); return b; });
    const home = [-2.5, .7, 0], m = tablet('thunder_core'), man = figure(1.6, .6, -1, 0), paper = S.item(Y('talisman_lightning'), .62), hit = 6.2, bolt = S.lightning([-2, 11, -.5], [-2.45, 1.1, 0]), flash = S.halo(0xd8caff, 7), after = S.halo(0xbda4ff, 3.2);
    flash.position.set(-2.4, 1, 0); after.position.set(-2.4, .8, 0); const sparks = S.burst({ at: [-2.4, .6, 0], n: 80, colors: [0xe9ddff, 0xa98bff, 0xfff2b0], start: hit, speed: 3.6, up: 3.4, size: .07, glow: true, seed: 4 }), arcs = S.burst({ at: [-2.4, .1, .6], n: 50, colors: [0xcdb8ff], start: hit + .2, life: .5, stagger: 1.5, spread: 2.2, speed: .6, up: 1.1, size: .06, glow: true, seed: 11 });
    w.add(put(rack([2, 0]), -2.5, 0, 0), m, man.root, paper, bolt, flash, after, sparks, arcs);
    const out = { air: ['#6d6a86', '#d9a884'], sky: .7, sun: .8, sunColor: 0xffd9b0, cam: [[0, [-2.3, -.3, 0], 30, 15, 13], [3, [-2, .2, 0], 30, 13, 14], [5.4, [-1.6, 1.6, 0], 28, 9, 18], [7.4, [-2, .4, 0], 32, 13, 13], [9.4, [-2.3, .5, .3], 34, 16, 10.5], [13, [-2.3, .9, .5], 37, 14, 9.5]],
      pins: [{ text: '雷砂矿', at: [-2.5, -1.3, 2], from: .8, to: 5.6 }, { text: '引雷符', at: paper, lift: .5, from: 3.3, to: 5.6 }, { text: '雷晶矿', at: [-1.2, -.2, 1.6], from: 7.8, to: 10 }, { text: '叠雷模', add: 1, at: m, lift: .95, from: 10.4 }],
      shake: t => t > hit && t < hit + .4 ? .08 * (1 - (t - hit) / .4) : 0,
      update(t) {
        const cast = span(t, 4.2, 5.4); man.pose(cast > 0 && cast < 1 ? [['basic_sword_02_horizontal_cut', cast * .65, 1]] : 'idle', t); paper.visible = t > 3.2 && t < 5.9; paper.position.set(mix(1.1, -2.4, ease(cast)), mix(1.5, 2.1, ease(cast)) + Math.sin(cast * Math.PI) * .8, .5 * (1 - cast)); paper.rotation.y = t * 1.2 + cast * 7;
        bolt.strike(t, hit); flash.set(t > hit ? 1 - (t - hit) * 1.8 : 0); after.set(t > hit ? (.7 + .2 * Math.sin(t * 20)) * (1 - span(t, 7, 9)) : 0); sparks.update(t); arcs.update(t); crystals.forEach((b, i) => { b.visible = t > hit + .25 + i * .16; });
        m.reveal(span(t, hit, hit + 1.1)); if (t < 10) { m.position.set(...home); m.rotation.y = 0; m.scale.setScalar(1); } else lift(m, t, 10, home);
      } }; return out;
  }
  function stakeField(w) {
    w.add(plot(['tuff', 'smooth_basalt', 'tuff', 'calcite', 'amethyst_block'], { under: ['deepslate'], extra(set) {
      for (let y = 0; y < 4; y++) for (let x = -8; x < -4; x++) for (let z = -4; z < 1 - (y > 2); z++) if (x < -5 || z < -1) set(x, y, z, pick(['deepslate', 'tuff', 'deepslate'], x, y, z)); for (const [x, y, z] of [[-6, 1, 0], [-6, 0, 0], [-7, 1, 0], [-6, 2, -1], [-7, 0, 0], [-6, 1, -1], [-5, 1, -2], [-5, 0, -2]]) set(x, y, z, 'meteoric_iron_ore');
      for (const [x, z, h] of [[5, -4, 3], [6, -4, 4], [7, -4, 2], [7, -3, 3], [6, -3, 1], [2, -4, 1], [-1, -4, 2]]) for (let y = 0; y < h; y++) set(x, y, z, 'amethyst_block');
    } }));
    const post = put(stake(), -1.6, 0, 1), beast = S.creature('amethyst_echo_beast'), man = figure(-4, 1.6, 1, 0), charge = S.halo(0xcdb0ff, 2.6), core = [-1.6, 1.78, 1], mouth = [1.5, .95, .9], shot = S.beam(0xb793ff, .24), draw = S.stream(0xd3bcff, 26, .15), blast = 7.55, free = S.burst({ at: [2, 1, .9], n: 80, colors: [0xe6d8ff, 0xa884ff, 0xffffff], start: blast, speed: 3.6, up: 2.6, size: .1, glow: true, seed: 5 });
    const waves = [0, 1, 2].map(() => { const r = new T.Mesh(new T.TorusGeometry(1, .035, 6, 36), new T.MeshBasicMaterial({ color: 0xc7a8ff, transparent: true })); r.rotation.y = Math.PI / 2; w.add(r); return r; }), chips = S.burst({ at: [-5.2, 1.3, .9], n: 50, colors: [0x6e86c9, 0x55565a], start: 9.9, life: .7, stagger: 2.6, spread: .7, speed: 1.2, up: 1.6, seed: 8 }), ores = [0, 1].map(() => S.item(Y('raw_meteoric_iron'), .55));
    charge.position.set(...core); beast.face(-1, 0); const tool = S.item(M('iron_pickaxe'), 1.5); tool.position.set(0, .18, -.5); tool.rotation.set(0, Math.PI / 2, -.7); man.bones.grip_right.add(tool); w.add(post, beast.root, man.root, charge, shot, draw, free, chips, ...ores);
    return { air: ['#4a4561', '#9c8aa6'], sky: .78, sun: .74, sunColor: 0xe9dcff, cam: [[0, [-1.5, .9, 0], 22, 15, 14], [3.4, [-.6, .9, 0], 20, 14, 16.5], [6, [-.3, 1, 0], 18, 13, 16], [8.6, [.1, 1, 0], 16, 13, 16.5], [10.4, [-3, 1, 0], 26, 14, 13.5], [13.5, [-3.6, 1, 0], 30, 14, 12]],
      pins: [{ text: '阵桩', add: 1, at: [-1.6, 2.35, 1], from: 1.2, to: 7.4 }, { text: '晶棘啸兽', at: beast.root, lift: 2, from: 2.2, to: 7.5 }, { text: '失衡', at: beast.root, lift: 2, from: 7.9, to: 10.2 }, { text: '陨星铁矿', at: [-5.6, 2.5, .8], from: 9.8 }],
      shake: t => t > blast && t < blast + .35 ? .06 : 0,
      update(t) {
        const drop = ease(span(t, .5, 1.1)); post.visible = t > .5; post.position.y = (1 - drop) * 1.2; beast.root.position.set(mix(5.4, 2.6, ease(span(t, 1.8, 3.6))) + .7 * ease(span(t, blast, blast + .4)), 0, .9);
        if (t < 3.6) beast.pose([['walk', t, t > 1.8 ? 1 : 0], ['idle', t, t > 1.8 ? 0 : 1]]); else if (t < 5.5) beast.pose('strike', t - 3.7); else if (t < blast) beast.pose('idle', t); else beast.pose([['stagger', Math.min(.42, t - blast) + Math.sin(t * 9) * .02, 1], ['idle', t, .3]]); beast.hurt(t > blast ? Math.max(0, 1 - (t - blast) * 2.4) : 0);
        waves.forEach((r, i) => { const k = span(t, 4.4 + i * .28, 5.3 + i * .28); r.visible = k > 0 && k < 1; r.position.set(mix(mouth[0], core[0], k), mix(mouth[1], core[1], k), mix(mouth[2], core[2], k)); r.scale.setScalar(mix(.25, 1, Math.sin(k * Math.PI)) * .9 + .05); r.material.opacity = 1 - k * .4; });
        draw.run(u => [mix(mouth[0], core[0], u), mix(mouth[1], core[1], u) + Math.sin(u * 9) * .2, mix(mouth[2], core[2], u)], t, span(t, 4.4, 4.7) * (1 - span(t, 5.7, 6.1)), 1.1); const full = span(t, 4.7, 6) * (1 - span(t, blast, blast + .3)); charge.set(full * (.85 + .15 * Math.sin(t * 16))); charge.scale.setScalar(2 + full * 1.2); post.core.rotation.y = t * (1 + full * 6);
        const k = span(t, blast - .05, blast + .1) * (1 - span(t, blast + .35, blast + .6)); shot.set(core, [3, 1, .9], k); free.update(t); chips.update(t);
        walk(man, t, 8.5, 9.6, [-3.6, 1.9], [-4.5, 1.5]); man.face(...(t > 8.5 ? [-1, -.25] : [1, -.1])); if (t > 9.8 && t < 12.9) man.pose('basic_sword_04_diagonal_cut', t * 1.1 % .85); ores.forEach((o, i) => { const q = span(t, 11 + i, 11.9 + i); o.visible = q > 0; hover(o, t + i, -4.6 + i * .7, .4 + Math.sin(q * Math.PI) * .6, 2.2); });
      } };
  }

  // ---------------------------------------------------------------- 四、九曜光栅
  function mantisField(w) {
    w.add(plot(['grass', 'moss_block', 'grass', 'rooted_dirt'], { under: ['dirt', 'stone', 'stone'], extra(set) {
      for (let y = 0; y < 7; y++) { set(-7, y, -3, 'log'); set(-6, y, -3, 'log'); set(-7, y, -4, 'log'); set(-6, y, -4, 'log'); } for (const [x, z, h] of [[-5, -3, 3], [-4, -3, 1], [-8, -3, 2], [-6, -2, 2], [-6, -1, 1], [-7, -2, 3]]) for (let y = 0; y < h; y++) set(x, y, z, 'log');
      for (let y = 0; y < 7; y++) set(6, y, -4, 'log'); for (const [x, z, h] of [[5, -4, 2], [7, -4, 1], [6, -3, 1]]) for (let y = 0; y < h; y++) set(x, y, z, 'log');
      for (let x = -8; x < 8; x++) for (let z = -4; z < 0; z++) for (let y = 6; y < 9; y++) if (noise(x, y, z) > .32 + (z + 4) * .16 + (Math.abs(x) < 2 ? .3 : 0)) set(x, y, z, 'jungle_leaves');
    } }));
    const home = [-2.5, .7, 0], m = tablet('nine_light_grid'), bug = S.creature('buttress_root_mantis'), man = figure(-4.6, .4, 1, 0), hit = 6.55, flash = S.halo(0xc8ffe4, 3); flash.position.set(-2.2, .8, 0); bug.face(-1, 0);
    const bits = S.burst({ at: [-2.3, .8, 0], n: 54, colors: [0x67c99a, 0x2f8f6d, 0xe9c26a], start: hit, speed: 3, up: 2.6, size: .08, seed: 3 }), leaves = S.burst({ at: [-1, 5, -1], n: 40, colors: [0x5f8f3a, 0x7cab4a], start: 1, life: 4, stagger: 6, spread: 10, speed: .3, up: -.3, gravity: .35, size: .12, seed: 7 }), feed = [S.item(Y('jade_circuit'), .8), S.item(Y('amber_glue'), .7)], rays = [0, 1, 2].map(i => S.beam(0xfff0b8, .05));
    w.add(put(rack(), -2.5, 0, 0), m, bug.root, man.root, flash, bits, leaves, ...feed, ...rays);
    return { air: ['#7fa892', '#dbe5b8'], sky: .74, sunColor: 0xfff2c8, cam: [[0, [-2.2, .7, 0], 30, 17, 11.5], [3, [-1.8, .9, 0], 28, 16, 13], [4.6, [0, .9, 0], 24, 14, 17.5], [6.4, [-1.4, .9, 0], 30, 14, 12.5], [8.6, [-1.9, 1, 0], 35, 16, 10.5], [12, [-1.7, 1.2, .2], 38, 14, 11]],
      pins: [{ text: '玉络坯板', add: 1, at: [-2.5, 1.35, 0], from: 2, to: 4 }, { text: '板根螳', at: bug.root, lift: 2.3, from: 4, to: 6.3 }, { text: '九孔模', add: 1, at: m, lift: .95, from: 9 }], shake: t => t > hit && t < hit + .2 ? .03 : 0,
      update(t) {
        feed.forEach((o, i) => { const k = ease(span(t, .3 + i * .6, 1.5 + i * .6)); o.visible = k < 1; o.position.set(-2.5 + (1 - k) * (i ? 1.7 : .3), .75 + (1 - k) * 1.6, (1 - k) * .3); o.rotation.y = .5 + Math.sin(t * 1.4) * .5; }); m.visible = t > 2; man.pose('idle', t);
        bug.root.position.set(mix(6.4, -.5, ease(span(t, 3.6, 5.7))) + .9 * ease(span(t, hit + .5, hit + 1)), 0, 0); if (t < 5.8) bug.pose([['walk', t * 1.3, t > 3.6 ? 1 : 0], ['idle', t, t > 3.6 ? 0 : 1]]); else if (t < 7.3) bug.pose('strike', t - 5.8); else bug.pose('idle', t);
        flash.set(t > hit ? 1 - (t - hit) * 2.4 : 0); bits.update(t); leaves.update(t); m.reveal(span(t, hit, hit + .8)); rays.forEach((r, i) => r.set([-2.4, .96 - i * .2, 0], [-.4, .5 - i * .22, .3 + i * .2], 0)); if (t < 8.6) { m.position.set(...home); m.rotation.y = 0; m.scale.setScalar(1); } else lift(m, t, 8.6, home);
      } };
  }
  function gridField(w) {
    w.add(plot(['polished_tuff', 'polished_tuff', 'tuff_bricks'], { x: 9, z: 5, deep: 2, under: ['stone_bricks'], extra(set) { for (let x = 4; x < 9; x++) for (let z = -1; z < 1; z++) set(x, -1, z, 'soil'); } }));
    const source = put(S.model('spirit_gathering_core'), -7, 0, 0), lens = put(grating(), -3.4, 0, 0), posts = [], lamps = [], beams = [], first = S.beam(0xbfffe2, .17), eye = [-3.4, 22 / 16, 0], origin = [-7, 1.1, 0], light = S.halo(0xc8ffe8, 2.6); light.position.set(...eye); w.add(source, lens, first, light);
    for (let i = 0; i < 9; i++) { const z = [-4, -3.2, -2.4, -.8, 0, .8, 2.4, 3.2, 4][i], p = put(S.model('forging_array_pylon'), 2.6, 0, z); p.scale.setScalar(.62); const l = S.halo(0x9dffd2, 1.3), b = S.beam([0xff9d8a, 0xffc98a, 0xfff08a, 0xb9f58a, 0x8af5c0, 0x8ae6f5, 0x8ab6f5, 0xb09af5, 0xf09af0][i], .075); l.position.set(2.6, .75, z); w.add(p, l, b); posts.push(p); lamps.push(l); beams.push([b, z]); }
    const house = new T.Group(); house.add(S.terrain(set => { for (let x = 0; x < 3; x++) for (let z = 0; z < 2; z++) for (let y = 0; y < 2; y++) set(x, y, z, 'spruce_planks'); for (let x = 0; x < 3; x++) for (let z = 0; z < 2; z++) set(x, 2, z, 'dark_oak_planks'); })); house.scale.setScalar(.52); house.position.set(5.42, 0, -3.92); w.add(house);
    const dome = new T.Mesh(new T.SphereGeometry(2.05, 20, 10, 0, 6.3, 0, 1.6), new T.MeshBasicMaterial({ color: 0xa5ffe0, transparent: true, opacity: .2, side: T.DoubleSide, depthWrite: false })), wire = new T.Mesh(dome.geometry, new T.MeshBasicMaterial({ color: 0xdafff0, wireframe: true, transparent: true, opacity: .25 })); dome.position.set(6.2, 0, -3.4); wire.position.copy(dome.position); w.add(dome, wire);
    const crops = []; for (let x = 4; x < 9; x++) for (let z = -1; z < 1; z++) { const c = new T.Group(); for (const r of [.78, -.78]) { const q = S.item(Y('spirit_leaf'), .8); q.rotation.y = r; c.add(q); } c.position.set(x + .5, 0, z + .5); crops.push(c); w.add(c); }
    const forge = new T.Group(); for (let x = 0; x < 3; x++) for (let z = 0; z < 2; z++) forge.add(put(S.model('forging_array_foundation'), x, 0, z)); forge.add(put(S.model('forging_array_hearth_lit'), 1, 1, .5)); for (const x of [0, 2]) forge.add(put(S.model('forging_array_pylon'), x, 1, .5)); forge.scale.setScalar(.72); forge.position.set(5.5, 0, 3); w.add(forge); const fire = S.halo(0xffa04a, 2.4); fire.position.set(6.2, 1.3, 3.5); w.add(fire);
    return { air: ['#8eb7bb', '#dcebe0'], cam: [[0, [-4.6, .8, 0], 20, 24, 14], [3.6, [-2, .6, 0], 14, 27, 18], [6, [.6, -.3, 0], 6, 31, 24], [12, [.9, -.5, 0], -4, 33, 24]],
      pins: [{ text: '聚灵核', at: [-7, 1.3, 0], from: .3, to: 3.4 }, { text: '光栅架', add: 1, at: [-3.4, 2.05, 0], from: .8, to: 6 }, { text: '护院阵幕', at: [6.2, 2.1, -3.4], from: 7 }, { text: '灵田', at: [8.3, .95, -.5], from: 7.8 }, { text: '炼器鼎', at: [6.2, 2.1, 3.5], from: 8.6 }],
      update(t) {
        const k = span(t, 1, 1.7); first.set(origin, [mix(origin[0], eye[0], k), mix(origin[1], eye[1], k), 0], k); light.set(span(t, 1.7, 2.3) * (.75 + .1 * Math.sin(t * 7)));
        beams.forEach(([b, z], i) => { const q = span(t, 3.8 + i * .16, 4.3 + i * .16); b.set(eye, [mix(eye[0], 2.6, q), mix(eye[1], .78, q), z * q], q); lamps[i].set(span(t, 4.3 + i * .16, 4.6 + i * .16) * .8); });
        const d = ease(span(t, 6.6, 7.4)); dome.material.opacity = d * (.18 + .03 * Math.sin(t * 3)); wire.material.opacity = d * .28; dome.scale.setScalar(Math.max(.01, d)); wire.scale.copy(dome.scale); crops.forEach((c, i) => c.scale.setScalar(.28 + .72 * ease(span(t, 7.4 + i * .08, 8.8 + i * .08)))); crops.forEach(c => { c.position.y = c.scale.x * .4 - .02; }); fire.set(span(t, 8.4, 9.2) * (.7 + .2 * Math.sin(t * 13)));
      } };
  }

  // ---------------------------------------------------------------- 五、空相环
  function twoPlots(w, left, right) {
    w.add(S.terrain(set => {
      for (let x = -9; x < -2; x++) for (let z = -3; z < 3; z++) for (let y = -1; y >= -3; y--) if (Math.hypot(x + 5.5, z + .5) < 4.1 + y * .55 + noise(x, z) * .5) set(x, y, z, pick(left, x, y, z));
      for (let x = 2; x < 9; x++) for (let z = -3; z < 3; z++) { set(x, -1, z, pick(right, x, 0, z)); set(x, -2, z, 'stone_bricks'); } left.extra?.(set); right.extra?.(set);
    }));
  }
  function ringField(w) {
    const end = ['end_stone'], floor = ['polished_deepslate', 'deepslate_tiles']; end.extra = set => { for (const [x, y, z] of [[-9, 0, -2], [-8, 0, -3], [-8, 0, -2], [-8, 1, -3]]) set(x, y, z, 'end_stone'); set(-5, 0, -3, 'purpur_block'); set(-5, 1, -3, 'purpur_block'); set(-5, 2, -3, 'purpur_block'); }; floor.extra = set => { for (let x = 2; x < 9; x++) for (let y = 0; y < 3; y++) set(x, y, -3, 'deepslate_bricks'); }; twoPlots(w, end, floor);
    const shell = S.shulker(), rings = [tablet('void_ring'), tablet('void_ring')], racks = [put(rack(), -4, 0, .6), put(rack(), 4.2, 0, .6)], hit = 5.9, homes = [[-4, .7, .6], [4.2, .7, .6]], lights = rings.map(() => S.halo(0xd9b8ff, 3)), link = S.stream(0xd9c2ff, 30, .12), bullet = new T.Group(), skin = new T.MeshBasicMaterial({ map: (() => { const t = new T.Texture(); return null; })(), color: 0xf3e9ff });
    for (const [a, b, c] of [[.5, .5, .12], [.5, .12, .5], [.12, .5, .5]]) bullet.add(new T.Mesh(new T.BoxGeometry(a, b, c), skin)); const man = figure(-2.7, -.7, -1, .35), tail = S.halo(0xffffff, 1.4); w.add(put(shell.root, -7.5, 0, .6, Math.PI / 2), ...rings, ...racks, ...lights, link, bullet, man.root, tail, put(S.model('crystal_tower_0'), 7, 0, -1.5), put(S.model('crystal_tower_1'), 7, 1, -1.5), put(S.model('crystal_tower_2'), 7, 2, -1.5), put(S.model('etching_table_0'), 5.5, 0, -1.5));
    const pop = S.burst({ at: homes[0], n: 50, colors: [0xffffff, 0xd9b8ff], start: hit, speed: 2.6, up: 2, size: .08, glow: true, seed: 2 }); w.add(pop);
    return { air: ['#3f3a57', '#8d84a3'], sky: .82, sun: .76, sunColor: 0xf2e8ff, cam: [[0, [.2, -.2, 0], 8, 18, 29], [3.4, [-3.6, .2, 0], 14, 16, 18], [5.8, [-4.2, .5, 0], 18, 15, 15], [7.6, [.2, .1, 0], 8, 15, 28], [12, [.2, .2, 0], 5, 14, 27.5]],
      pins: [...[[.2, 2.8], [7.2, 99]].flatMap(([from, to]) => [{ text: '末地外岛', at: [-7.5, 2.1, -2.5], from, to }, { text: '中州工坊', at: [6.4, 3.1, -2.5], from, to }]), { text: '潜影贝', at: [-7.5, 1.7, .6], from: 3, to: 5.6 }, { text: '同相模', add: 1, at: rings[1], lift: .95, from: 8.6 }], shake: t => t > hit && t < hit + .2 ? .03 : 0,
      update(t) {
        shell.open(ease(span(t, 3, 3.8)) * (1 - ease(span(t, 6.4, 7)))); man.pose('idle', t); const k = span(t, 4, hit); bullet.visible = k > 0 && k < 1; bullet.position.set(mix(-7, -4, k), mix(.9, .8, k) + Math.sin(k * Math.PI) * .8, .6 + Math.sin(k * 7) * .35 * (1 - k)); bullet.rotation.set(t * 5, t * 7, 0); tail.position.copy(bullet.position); tail.set(bullet.visible ? .7 : 0);
        const up = ease(span(t, hit + .2, hit + 1.8)); rings.forEach((r, i) => { r.position.set(homes[i][0], homes[i][1] + up * 1.05 + Math.sin(t * 2) * .06 * up, homes[i][2]); r.rotation.y = -up * .5 + Math.sin(t * 1.1) * .1 * up; r.scale.setScalar(1 + up * .55); r.reveal(span(t, hit + (i ? .5 : 0), hit + 1.2 + (i ? .5 : 0))); lights[i].position.copy(r.position); lights[i].set(up * .55); });
        link.run(u => [mix(-4, 4.2, u), 1.8 + Math.sin(u * Math.PI) * 1.3, .6], t, span(t, hit + .7, hit + 1.5), .3); pop.update(t);
      } };
  }
  function gateField(w) {
    const sand = ['red_sand', 'redstone_', 'red_sand', 'orange_terracotta'], floor = ['stone_bricks', 'polished_tuff']; sand.extra = set => { for (let y = 0; y < 3; y++) for (let x = -9; x < -6; x++) for (let z = -3; z < -1 + (y < 1); z++) set(x, y, z, noise(x, y, z) > .5 ? 'thunder_sand_ore' : 'redstone_'); }; floor.extra = set => { for (let x = 2; x < 9; x++) for (let y = 0; y < 3; y++) set(x, y, -3, 'spruce_planks'); }; twoPlots(w, sand, floor);
    const gates = [put(gate(), -3.6, 0, .8, -.5), put(gate(), 3.6, 0, .8, -.5)], man = figure(-6.2, 1, -1, -1), bench = put(S.model('etching_table_0'), 6.6, 0, .8, -Math.PI / 2), work = S.halo(0xffe08a, 2), goods = Array.from({ length: 7 }, () => S.item(Y('thunder_sand'), .58)), done = S.item(Y('thunder_electrode'), .7), sparks = S.burst({ at: [6.6, 1.1, .8], n: 60, colors: [0xffe9a0, 0xc7a8ff], start: 7.4, life: .5, stagger: 4, spread: .5, speed: 1.2, up: 1.4, size: .05, glow: true, seed: 3 });
    const tool = S.item(M('iron_pickaxe'), 1.5); tool.position.set(0, .18, -.5); tool.rotation.set(0, Math.PI / 2, -.7); man.bones.grip_right.add(tool); work.position.set(6.6, 1.2, .8); w.add(...gates, man.root, bench, work, ...goods, done, sparks, put(S.model('rolling_mill_0'), 4.6, 0, -1.5), put(S.model('ore_grinder_0'), 6, 0, -1.5), put(S.model('extraction_kettle_0'), 7.4, 0, -1.5), put(S.model('extraction_kettle_1'), 7.4, 1, -1.5));
    return { air: ['#8fa9bd', '#dccbb9'], cam: [[0, [.2, -.1, 0], 12, 19, 29], [3, [-4, .4, 0], 20, 17, 17], [5.6, [.2, .1, 0], 8, 17, 27], [7.6, [4.6, .4, 0], 2, 17, 17], [12, [.2, 0, 0], 6, 18, 28.5]],
      pins: [...[[.2, 2.4], [5, 6.4], [11, 99]].flatMap(([from, to]) => [{ text: '西漠矿场', at: [-7.6, 3.1, -2], from, to }, { text: '东荒工坊', at: [6.4, 3.1, -2.5], from, to }]), { text: '空相门', add: 1, at: [-3.6, 2.4, .8], from: 1, to: 5 }, { text: '雷砂', at: goods[0], lift: .45, from: 3, to: 4.4 }],
      update(t) {
        gates.forEach((g, i) => { const k = ease(span(t, .4 + i * .3, 1.2 + i * .3)); g.scale.setScalar(Math.max(.01, k)); g.veil.set(span(t, 1.4, 2.2) * (.75 + .2 * Math.sin(t * 5 + i))); }); man.pose('basic_sword_04_diagonal_cut', t * 1.1 % .85);
        goods.forEach((o, i) => { const a = 2.6 + i * 1.15, k = span(t, a, a + 1.3), q = span(t, a + 1.3, a + 2.7); o.visible = (k > 0 && k < 1) || (q > 0 && q < 1); if (k < 1) o.position.set(mix(-6.2, -3.6, k), .9 + Math.sin(k * Math.PI) * .5, mix(.2, .8, k)); else o.position.set(mix(3.6, 6.5, q), 1 + Math.sin(q * Math.PI) * .45, .8); o.rotation.y = t * 2; });
        const on = span(t, 6.6, 7.2); work.set(on * (.55 + .25 * Math.sin(t * 17))); sparks.update(t); const k = span(t, 9.2, 10.2); done.visible = k > 0; hover(done, t, 6.6, 1.3 + k * .6, .8);
      } };
  }

  // ---------------------------------------------------------------- 工坊定型（五件共用）
  const CHAIN = ['bonded_steel', 'magnetic_spine', 'thunder_core', 'nine_light_grid', 'void_ring'];
  const CAPS = [32, 64, 128, 256, 512], PEAK = [24, 48, 96, 192, 384];
  const recipeOf = part => G.recipes.find(r => r.route === 'normal' && Object.keys(r.outputs)[0] === Y(part));
  const HUES = [0xffc46b, 0x8fd0ff, 0xcdb0ff, 0xa6ffd6, 0xe3c4ff];
  function workshop(index) {
    return w => {
      const part = CHAIN[index], r = recipeOf(part), forge = r.station === 'forge', hue = HUES[index];
      w.add(S.terrain(set => { for (let x = -6; x < 7; x++) for (let z = -3; z < 4; z++) { set(x, -1, z, (x + z) & 1 ? 'polished_deepslate' : 'deepslate_tiles'); set(x, -2, z, 'deepslate_bricks'); } for (let x = -6; x < 7; x++) for (let y = 0; y < 4; y++) set(x, y, -4, y === 3 ? 'polished_deepslate' : 'deepslate_bricks'); }));
      const rest = ['ore_grinder', 'rolling_mill', 'extraction_kettle', 'plating_bath', 'etching_table', 'crystal_tower'].filter(n => n !== r.station); rest.forEach((n, i) => { const x = -5 + i * 2.4 + .5; if (n === 'crystal_tower') for (let y = 0; y < 3; y++) w.add(put(S.model('crystal_tower_' + y), x, y, -2.4)); else w.add(put(S.model(n + '_0'), x, 0, -2.4)); if (n === 'extraction_kettle') w.add(put(S.model(n + '_1'), x, 1, -2.4)); if (n === 'plating_bath') w.add(put(S.model(n + '_1'), x + 1, 0, -2.4)); });
      const main = new T.Group(); let top = 1.1; if (forge) { for (let x = -1; x < 2; x++) for (let z = -1; z < 2; z++) main.add(put(S.model('forging_array_foundation'), x, 0, z)); main.add(put(S.model('forging_array_hearth_lit'), 0, 1, 0)); for (const [x, z] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) for (let y = 1; y < 3; y++) main.add(put(S.model('forging_array_star_column'), x, y, z)); main.scale.setScalar(.82); top = 1.9; } else { main.add(S.model(r.station + '_0')); main.scale.setScalar(1.55); top = 1.62; } main.position.set(0, 0, .6); w.add(main);
      const prior = index ? Array.from({ length: 4 }, () => S.item(Y(CHAIN[index - 1]), .6)) : [], feed = Object.keys(r.inputs).filter(k => G.items[k]).map(k => S.item(k, .5)), outs = Array.from({ length: 4 }, () => S.item(Y(part), .72)), m = tablet(part), work = S.halo(hue, 3), peak = S.halo(hue, 6.5), at = [0, top, .6], rings = [0, 1].map(() => { const o = new T.Mesh(new T.TorusGeometry(1, .03, 6, 40), new T.MeshBasicMaterial({ color: hue, transparent: true })); o.rotation.x = Math.PI / 2; w.add(o); return o; });
      m.reveal(1); work.position.set(...at); peak.position.set(...at); const lines = rest.map((n, i) => S.beam(hue, .07)), sparks = S.burst({ at: [0, top, .6], n: 50, colors: [0xffe9b0, hue], start: 5.6, life: .6, stagger: 3.6, spread: .8, speed: 1.3, up: 1.8, size: .06, glow: true, seed: 4 }), ring = S.burst({ at: [0, top, .6], n: 90, colors: [0xffffff, hue], start: 10.2, life: .8, speed: 4, up: 2.6, size: .08, glow: true, seed: 6 }); w.add(...prior, ...feed, ...outs, m, work, peak, ...lines, sparks, ring);
      return { air: ['#4d5a60', '#9aa5a5'], sky: .84, sun: .78, cam: [[0, [0, .9, 0], 24, 20, 12.5], [2.6, [0, .9, .2], 22, 19, 11.5], [6, [0, 1, .3], 18, 17, 10], [9, [0, 1.1, .4], 14, 15, 9], [10.4, [0, 1.1, .4], 12, 15, 9.4], [14, [0, 1.3, .4], 20, 17, 10.5]].map(c => forge ? [c[0], c[1], c[2], c[3] + 13, c[4] + 2] : c),
        pins: [...(index ? [{ text: '供能上限 ' + CAPS[index] + ' 瓦', at: [0, top + .45, .6], from: 1.9, to: 4 }] : [{ text: '供能上限 32 瓦', at: [0, top + .45, .6], from: .6, to: 4 }]), { text: MOLDS[part], add: 1, at: m, lift: .8, from: 2.8, to: 4.4 }, { text: '定型 ' + PEAK[index] + ' 瓦', add: 1, at: [0, top + .9, .6], from: 9.2, to: 10.4 }],
        shake: t => t > 10.2 && t < 10.5 ? .04 : 0,
        update(t) {
          prior.forEach((o, i) => { const k = ease(span(t, .3 + i * .16, 1.5 + i * .16)); o.visible = k < 1; o.position.set(mix(-2.7 + i * .66, -.2, k), mix(2.1, .7, k) + Math.sin(k * Math.PI) * .4, mix(2, .7, k)); o.rotation.y = .3 + Math.sin(t * 1.5 + i * .5) * .4; o.scale.setScalar(.6 * (1 - k * .5)); });
          const s = ease(span(t, 4, 4.8)); m.visible = t > 2.4 && s < 1; m.position.set(mix(-1.7, 0, s), mix(1.7, top, s) + Math.sin(t * 2) * .04, mix(2, .6, s)); m.rotation.y = -.7 + t * .2; m.scale.setScalar(Math.max(.01, ease(span(t, 2.4, 2.9)) * 1.1 * (1 - s * .8)));
          feed.forEach((o, i) => { const k = ease(span(t, 4 + i * .13, 5.2 + i * .13)), a = ease(span(t, 2.8, 3.4)); o.visible = a > 0 && k < 1; o.position.set(mix(1.2 + i % 3 * .72, 0, k), mix(2 - Math.floor(i / 3) * .62, top, k) + Math.sin(k * Math.PI) * .4 + Math.sin(t * 2 + i) * .03, mix(1.9, .6, k)); o.rotation.y = .35 + Math.sin(t + i) * .3; o.scale.setScalar(.5 * a * (1 - k * .6) + .001); });
          const on = span(t, 5.5, 5.9) * (1 - span(t, 10.3, 10.6)), burn = span(t, 9.2, 9.5) * (1 - span(t, 10.2, 10.5)); work.set(on * (.4 + .12 * Math.sin(t * 15))); peak.set(burn * (.75 + .2 * Math.sin(t * 30))); main.position.y = on * Math.abs(Math.sin(t * 9)) * .018; sparks.update(t); ring.update(t);
          lines.forEach((b, i) => b.set([-4.5 + i * 2.4, .5, -2.2], [0, top * .6, .6], burn * (.6 + .4 * Math.sin(t * 25 + i)))); rings.forEach((o, i) => { const k = span(t, 9.2 + i * .45, 10.2 + i * .1); o.visible = k > 0 && k < 1; o.position.set(0, .1 + top * k, .6); o.scale.setScalar(2.2 - 1.5 * k); });
          outs.forEach((o, i) => { const k = ease(span(t, 10.6 + i * .14, 11.5 + i * .14)); o.visible = k > 0; hover(o, t + i, (i - 1.5) * .85 * k, top + .75 * k, .6 + .9 * k, 0); o.rotation.y = .3 + Math.sin(t * 1.1 + i * .5) * .45; });
        },
        // 右侧功率曲线用：演示里的时间换成工序内的秒数
        clock: t => t < 5.5 ? 0 : t < 9.2 ? (t - 5.5) / 3.7 * (r.seconds - 1) : Math.min(r.seconds, r.seconds - 1 + (t - 9.2)),
      };
    };
  }

  // ---------------------------------------------------------------- 章节
  const ofWorkshop = (i, lines) => ({ kind: 'work', index: i, tab: '工坊定型', place: '自己的工坊', len: 14, build: workshop(i), steps: [
    [0, lines[0]], [2.4, lines[1]], [5.5, lines[2]], [9.2, lines[3]], [10.6, lines[4]]] });
  const CHAPTERS = [
    { id: 'bonded_steel', realm: '炼气', region: '东荒', does: '承受强烈冲击', scenes: [
      { tab: '野外取模', place: '东荒，赭溪兽道', len: 13, build: boarField, need: [Y('carbon_bar'), Y('bronze_strip')], beast: '赭背獠猪', gear: ['rack', 'mold'],
        steps: [[0, '把渗碳条和锡铜带叠在一起，夹进锻坯架。'], [3.4, '站到架子后面，引赭背獠猪冲过来。'], [9, '獠猪撞上坯料，把两层金属压实，得到叠锻模。模子一直能用，以后不用再来撞。']] },
      ofWorkshop(0, ['工坊刚建好时，供能上限是 32 瓦。', '把叠锻模和一批原料放进锻轧机。', '加工时一直用 8 瓦，和现在一样。', '最后一秒定型，要 24 瓦。初始工坊供得上。', '一批出 4 个，正好够给工坊升一级。']),
      { tab: '做出来以后', place: '矿井深处', len: 13, build: mine, gear: ['brace'], now: ['工坊供能升到 64 瓦', '炼墨钢锭，打墨青巡霄'], next: ['夹钢支架，在砂砾层下开矿', '重载矿镐', '桥梁和桥墩'],
        steps: [[0, '矿脉上方压着砂砾层。直接挖，砂砾塌下来堵住矿道。'], [5.2, '在矿道里架两副夹钢支架。'], [7.6, '支架托住砂砾，矿可以一路挖到头。']] }] },
    { id: 'magnetic_spine', realm: '筑基', region: '北原', does: '控制灵力和力量的方向', scenes: [
      { tab: '野外取模', place: '北原，风脊冻原', len: 13, build: wolfField, need: [Y('jade_circuit'), Y('xuantie_ingot'), Y('magnetic_powder')], beast: '风脊霜狼', gear: ['rack', 'mold'],
        steps: [[0, '在磁铁矿正上方架好锻坯架，用火把模坯烧红。'], [4.1, '引风脊霜狼扑过来，它落地时会掀起一片雪。'], [7.7, '雪把烧红的模坯急冷，矿脉的磁向留在模子里，得到定磁模。']] },
      ofWorkshop(1, ['先把 4 个夹钢条装进工坊，供能上限从 32 瓦升到 64 瓦。', '把定磁模和一批原料放进锻轧机。', '加工时一直用 16 瓦，和现在一样。', '最后一秒定型，要 48 瓦。没装夹钢条的工坊供不上，会停在这里等。', '一批出 4 个，正好够给工坊升一级。']),
      { tab: '做出来以后', place: '任意野外', len: 12, build: seek, gear: ['seeker'], now: ['工坊供能升到 128 瓦', '炼乌曜金锭，打乌曜夜阙'], next: ['寻脉桩，指出附近的铁矿和磁铁矿', '固定阵脚，阵法被打中时不偏移', '飞剑转向更快'],
        steps: [[0, '把寻脉桩插在地上，指针会左右摆动。'], [4, '指针停下来，指向附近的磁铁矿。'], [6.4, '顺着指针的方向往下挖，不用满地打洞。']] }] },
    { id: 'thunder_core', realm: '金丹', region: '东海、西漠', does: '储存力量，再一下子放出来', scenes: [
      { tab: '取模一', place: '东海，三汊潮滩', len: 11, build: shrimpField, need: [Y('tide_crystal'), Y('magnetic_spine')], beast: '潮沟锤虾', gear: ['rack', 'mold'],
        steps: [[0, '用镇磁骨固定潮晶模坯，把架子放在潮沟边。'], [3.7, '引来潮沟锤虾。'], [6.9, '重锤砸中模坯，砸出一道凹槽。带着它去西漠。']] },
      { tab: '取模二', place: '西漠，赤砾风槽', len: 13, build: thunderField, need: [Y('thunder_sand'), Y('talisman_lightning')], beast: null, gear: ['rack', 'mold'],
        steps: [[0, '挖开雷砂矿脉的表面，把带凹槽的模坯架在矿脉上。'], [3.2, '用引雷符引一道雷下来。'], [6.2, '雷沿着凹槽穿过模坯，得到叠雷模。旁边最多四块雷砂矿照旧变成雷晶矿。']] },
      ofWorkshop(2, ['先把 4 个镇磁骨装进工坊，供能上限升到 128 瓦。', '把叠雷模和一批原料放进刻阵台。', '加工时一直用 20 瓦，和现在一样。', '最后一秒定型，要 96 瓦。只有 64 瓦的工坊会停在这里等。', '一批出 4 个，正好够给工坊升一级。']),
      { tab: '做出来以后', place: '魔域，紫晶沉沟', len: 13.5, build: stakeField, gear: ['stake'], now: ['工坊供能升到 256 瓦', '炼紫霄雷髓锭，打紫霄雷宸'], next: ['阵桩，吸收一次重击再放出去', '蓄雷符，延迟触发', '给大功率工序临时补能'],
        steps: [[0, '要挖紫晶沉沟的陨星铁，先把装了叠雷芯的阵桩插在矿前。'], [3.6, '晶棘啸兽发出共鸣，阵桩把这一下吸进去。'], [7.4, '玩家让阵桩朝它放出来，晶棘啸兽失衡。'], [9.8, '趁它动不了，去挖陨星铁。']] }] },
    { id: 'nine_light_grid', realm: '元婴', region: '南疆', does: '把一股力量分给多个目标', scenes: [
      { tab: '野外取模', place: '南疆，板根雨林', len: 12, build: mantisField, need: [Y('jade_circuit'), Y('amber_glue')], beast: '板根螳', gear: ['rack', 'mold'],
        steps: [[0, '用木珀胶把玉络片贴成坯板，架在板根旁边。'], [3.6, '引板根螳过来。'], [6.5, '它的双镰剪过坯板，开出九个一样大的孔，得到九孔模。']] },
      ofWorkshop(3, ['先把 4 个叠雷芯装进工坊，供能上限升到 256 瓦。', '把九孔模和一批原料放进刻阵台。', '加工时一直用 24 瓦，和现在一样。', '最后一秒定型，要 192 瓦。只有 128 瓦的工坊会停在这里等。', '一批出 4 个，正好够给工坊升一级。']),
      { tab: '做出来以后', place: '自己的洞府', len: 12, build: gridField, gear: ['grating'], now: ['工坊供能升到 512 瓦', '炼九曜涵光锭，打九色琉光'], next: ['光栅架，一路灵力分给九个阵脚', '护阵同时护住多名队友', '一炉同时炼几种丹药'],
        steps: [[0, '聚灵核的灵力照到光栅上。'], [3.8, '光栅把它分成九道，送到九个阵脚。'], [6.6, '九个阵脚分给三处：护院阵幕、灵田、炼器鼎，同时运转。']] }] },
    { id: 'void_ring', realm: '化神', region: '中州、末地', does: '让相隔很远的设备连起来', scenes: [
      { tab: '野外取模', place: '末地外岛和中州工坊', len: 12, build: ringField, need: [Y('star_filament'), M('shulker_shell')], beast: '潜影贝', gear: ['rack', 'mold'],
        steps: [[0, '一副模坯有两只环。一只留在中州工坊，一只带到末地外岛。'], [3, '让潜影贝的飞弹打中岛上那只环。'], [6, '两只环同时浮起来，从此互相感应，得到同相模。']] },
      ofWorkshop(4, ['先把 4 个九曜光栅装进工坊，供能上限升到 512 瓦。', '把同相模和一批原料放进镇星鼎。', '加工时一直用 32 瓦，和现在一样。', '最后一秒定型，要 384 瓦。只有 256 瓦的工坊会停在这里等。', '一批出 4 个。空相环是最后一代，拿去做空相门和化神装备。']),
      { tab: '做出来以后', place: '西漠矿场和东荒工坊', len: 12, build: gateField, gear: ['gate'], now: ['炼无相凝虚锭，打太虚无相', '整套换装、法阵快运'], next: ['空相门，矿场直接给工坊送料', '跨州共用库存', '洞天里的工坊接外面的矿'],
        steps: [[0, '矿场和工坊各立一座空相门。'], [2.6, '把西漠采的雷砂放进门里。'], [6, '东荒的工坊直接收到，刻阵台接着开工。']] }] },
  ];
  return { CHAPTERS, CHAIN, CAPS, PEAK, MOLDS, DEVICES, LOOK, tablet, recipeOf, Y, M };
})();
