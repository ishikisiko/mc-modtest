'use strict';
// 五段演示：收雷、立塔、过铁、离岛、守大雷暴。文字、时间点和摆设都在这里。
window.PLAN = (() => {
  const S = Stage, T = S.T, F = Devices, G = window.GAME, { ease, span, mix, noise, clamp } = S;
  const put = (o, x, y, z, turn = 0) => { o.position.set(x, y, z); o.rotation.y = turn; return o; };
  const choose = (list, x, y, z) => list[Math.floor(noise(x * 1.7, y * 2.3, z * 1.3) * list.length)];
  const pulse = (t, a, up, hold, down) => ease(span(t, a, a + up)) * (1 - ease(span(t, a + up + hold, a + up + hold + down)));

  // ---------------------------------------------------------------- 人和剑
  function person(x, z, dx, dz, y = 0) { const o = S.creature('figure'); o.root.position.set(x, y, z); o.face(dx, dz); return o; }
  // 沿折线走：路点 [时间, x, y, z]，停下时站着
  function stroll(who, t, path, rest = 'idle') {
    let i = path.findIndex(p => p[0] > t); if (i < 0) i = path.length; const a = path[Math.max(0, i - 1)], b = path[Math.min(path.length - 1, i)], k = a === b ? 0 : span(t, a[0], b[0]), go = Math.hypot(b[1] - a[1], b[3] - a[3]) > .05 && k > 0 && k < 1;
    who.root.position.set(mix(a[1], b[1], k), mix(a[2], b[2], k), mix(a[3], b[3], k)); if (go) who.face(b[1] - a[1], b[3] - a[3]);
    who.pose(go ? [['walk', t * 1.25, 1]] : [[rest, t, 1]]); return go;
  }
  // 和游戏一样，剑身顺着手骨的 Y 轴，宽面在 YZ 平面
  function grip(who, name) { const hold = new T.Group(), b = S.blade(name, 2.05 / G.beasts.figure.scale); b.rotation.z = Math.PI / 2; hold.add(b); who.bones.grip_right.add(hold); hold.visible = false; hold.blade = b; return hold; }

  // ---------------------------------------------------------------- 洞天院子
  const keep = {}; // 岛只拼一次，几段演示共用
  const ground = () => { const m = keep.island ??= S.packed(G.island.faces), o = new T.Mesh(m.geometry, m.material); o.receiveShadow = true; o.userData.keep = true; return o; };
  const cherry = (x, z, turn = 0) => { const g = new T.Group(), one = keep.tree ??= S.packed(G.island.tree), m = new T.Mesh(one.geometry, one.material), f = G.island.foot; m.castShadow = m.receiveShadow = true; g.userData.keep = true; m.position.set(-f[0] - .5, -f[1], -f[2] - .5); g.add(m); return put(g, x, 0, z, turn); };
  function paving(x0, x1, z0 = -2, z1 = 6) {
    const m = S.terrain(set => { for (let x = x0; x < x1; x++) for (let z = z0; z < z1; z++) { const edge = x === x0 || x === x1 - 1 || z === z0 || z === z1 - 1; set(x, -1, z, edge ? 'polished_tuff' : noise(x, z, 3) > .84 ? 'mossy_stone_bricks' : noise(x, z, 8) > .55 ? 'polished_andesite' : 'stone_bricks'); } }); m.position.set(-.5, .04, -.5); m.castShadow = false; return m;
  }
  // 传输管：一串相邻的格子，自动接通；两头的物流接口贴着坯台或木桶
  function pipe(x0, x1, z = 3, y = 0) {
    const list = [[`interface_extract_west`, [x0, y, z]], ['interface_arm_west_east', [x0, y, z]], ['interface_store_east', [x1, y, z]], ['interface_arm_east_west', [x1, y, z]]];
    for (let x = x0 + 1; x < x1; x++) { list.push(['pipe_body', [x, y, z]]); for (const s of ['east', 'west']) list.push(['pipe_arms_' + s, [x, y, z]]); for (const s of ['up', 'down', 'north', 'south']) list.push(['pipe_caps_' + s, [x, y, z]]); } return S.models(list);
  }
  const barrels = (...at) => { const m = S.terrain(set => at.forEach(([x, y, z]) => set(x, y, z, 'barrel'))); m.position.set(-.5, 0, -.5); return m; };
  // 送货的亮点
  function parcel(color = 0xffb45e) { const g = new T.Group(), a = S.glowing(.46, .46, .46, color), h = S.halo(color, 1.7); g.add(a, h); g.go = (t, from, to, x0, x1) => { const k = span(t, from, to); g.visible = k > 0 && k < 1; g.position.set(mix(x0, x1, ease(k)), .5, 3); a.set(.9); h.set(.8); }; g.visible = false; return g; }
  const LINE = [['fire', -13], ['ice', -4], ['tide', 5], ['storm', 14]];
  // 四台设备和铺好的院子也只搭一次，后面几段直接搬过去用
  const made = kind => (keep.devices ??= {})[kind] ??= F.build(kind);
  // 第一段演示播着的时候，把院子一样一样先搭好
  const warm = [() => ground(), ...LINE.map(([k]) => () => made(k)), () => court()];
  function court() {
    return keep.court ??= (() => {
      const g = new T.Group(), devices = {}; g.userData.keep = true; g.add(ground(), paving(-19, 28, -4, 7), cherry(-8.6, -9), cherry(10, -10, 1.4), cherry(-26, 4, 2.4));
      for (const [kind, x] of LINE) { const d = devices[kind] = made(kind); put(d.root, x, .04, 0); g.add(d.root); }
      g.add(pipe(-17, -14), pipe(-12, -5), pipe(-3, 4), pipe(6, 13), pipe(15, 18), barrels([-18, 0, 3], [-18, 1, 3], [-19, 0, 3], [19, 0, 3], [20, 0, 3], [19, 0, 2]), put(F.empty(), 23.6, .04, 0)); return { g, devices };
    })();
  }
  // power 是每台的火力，more 是要对上时间点的动作（落锤、涨潮）
  function yard(w) {
    const { g, devices } = court(), sky = {}; w.add(g);
    for (const [kind, x] of LINE) { const s = sky[kind] = F.weather(kind); s.position.set(x, .04, 0); w.add(s); }
    return { devices, sky, run(t, power = {}, more = {}) { for (const [k] of LINE) { const p = power[k] ?? .32, m = more[k] ?? {}; sky[k].run(t, p, m); devices[k].run(t, p, { ...m, flash: sky[k].flash ?? 0 }); } } };
  }
  // 坯台上的坯：按阶段换模型
  function workpiece(names) {
    const g = new T.Group(), all = Object.fromEntries(names.map(n => { const b = S.blade(n, 2.5); b.position.x = -.52; b.visible = false; g.add(b); return [n, b]; })), glow = S.halo(0xff8a2e, 2.6); g.add(glow);
    g.as = (name, heat = 0, color = 0xff8a2e) => { g.visible = !!name; for (const n of names) all[n].visible = n === name; glow.material.color.set(color).convertSRGBToLinear(); glow.set(heat); }; g.all = all; return g;
  }
  const DAY = [0, 0x8fbfd8, 0xe3ead9, .78, .92];

  // ---------------------------------------------------------------- 一、去西漠收雷
  function gather(w) {
    const H = x => x < -7 ? 0 : x < -5 ? 1 : x < -3 ? 2 : x < -1 ? 3 : x < 1 ? 4 : x < 7 ? 5 : x < 9 ? 3 : 1, band = ['red_sandstone', 'terracotta', 'orange_terracotta', 'red_sandstone', 'terracotta'];
    w.add(S.terrain(set => { for (let x = -15; x < 14; x++) for (let z = -8; z < 7; z++) { const lip = Math.max(0, Math.abs(z + .5) - 3.5) * .8 + noise(x, z, 3) * .8, h = Math.max(x < -7 ? 0 : 1, Math.round(H(x) - (x > -6 ? lip : 0))); for (let y = -4; y < h; y++) set(x, y, z, y === h - 1 ? (h > 1 ? 'redstone_' : 'red_sand') : y < 0 ? 'red_sandstone' : band[y % 5]); } }));
    const far = S.terrain(set => { for (const [a, c, h, r] of [[-16, -26, 7, 4], [0, -34, 5, 6], [18, -28, 9, 5], [30, -20, 5, 4], [-32, -30, 6, 6]]) for (let x = -r; x <= r; x++) for (let z = -r; z <= r; z++) { const top = Math.abs(x) + Math.abs(z) > r * 1.5 ? h - 3 : h; for (let y = -6; y < top; y++) set(a + x, y, c + z, y === top - 1 ? 'redstone_' : band[((y % 5) + 5) % 5]); } }); far.castShadow = false; w.add(far);
    const spot = [4, 6.35, 0], man = person(-12, 1.5, 1, 0), eye = F.eye(0xc39bff, false), base = S.parts([[-7, 0, -7, 7, 2, 7, 0, 0], [-2, 2, -2, 2, 11, 2, 1, 0], [-4, 10, -3, 4, 12, 3, 4, 0], [-9, 0, -2, 9, 1.5, 2, 4, 0], [-2, 0, -9, 2, 1.5, 9, 4, 0]]); put(base, 4, 5, 0); eye.scale.setScalar(1.35); w.add(man.root, eye, base);
    // 云团收进阵眼：越靠后的云越晚动身，路上绕圈、缩小
    const clouds = S.swarm(120, { colors: [0x4d3f68, 0x3b3153, 0x5f5080, 0x2f2745], cast: false }, (i, t) => {
      const x = (noise(i, 1) - .5) * 30 + 2 + Math.sin(t * .25 + i) * .4, y = 9.9 + noise(i, 2) * 3, z = (noise(i, 3) - .5) * 26 - 7, k = ease(span(t, 12.1 + noise(i, 7) * 1.9, 14 + noise(i, 7) * 1.9)), a = k * 9 + i, r = Math.sin(k * 3.14) * 2.6, s = (1 - k) ** .8; if (s < .02) return null;
      return [mix(x, spot[0], k) + Math.cos(a) * r, mix(y, spot[1], k), mix(z, spot[2], k) + Math.sin(a) * r, (2 + noise(i, 4) * 3.6) * s, (.9 + noise(i, 5) * 1.1) * s, (1.8 + noise(i, 6) * 2.6) * s]; });
    const bolts = [[[-10, 0, 1], 1.1, .5], [[4, 5, 0], 2, 1], [[6, 5, -2], 2.7, 1], [[1, 5, -2], 7.9, 1], [[6.4, 5, 1.4], 8.7, 1], [[2.6, 5, 1.8], 9.5, 1], [spot, 10.9, 1], [[4, 6.3, 0], 11.15, 1], [[4, 6.3, 0], 11.4, 1]].map(([to, at, k]) => { const b = S.lightning([to[0] + 1, 11.4, to[2] - .6], to, k < 1 ? 0x9f92c8 : 0xc9adff); if (k < 1) b.children.forEach(s => s.children.forEach(m => m.scale.set(.5, .5, 1))); w.add(b); return [b, at, k]; });
    const chips = bolts.map(([, at], i) => { const to = [[-10, 0, 1], [4, 5, 0], [6, 5, -2], [1, 5, -2], [6.4, 5, 1.4], [2.6, 5, 1.8]][i]; if (!to) return null; const b = S.burst({ at: to, n: 26, colors: [0xd88a52, 0xb5613a, 0xffe2b0], start: at, speed: 2.6, up: 3, size: .16, floor: to[1], seed: i + 2 }); w.add(b); return b; }).filter(Boolean);
    const ward = S.swarm(30, { colors: [0x8fe6ff, 0xd8f7ff], glow: true }, (i, t, p) => { const a = t * 2.6 + i * .628, y = 5.35 + Math.floor(i / 10) * .62, s = .17 * p; return [man.root.position.x + Math.cos(a + y) * 1.05, y + Math.sin(a * 2) * .06, man.root.position.z + Math.sin(a + y) * 1.05, s, s * .6, s, -a]; }), pull = S.halo(0xc39bff, 7); pull.position.set(...spot); w.add(clouds, ward, pull);
    const flash = t => Math.max(0, ...bolts.map(([, at, k]) => t > at && t < at + .4 ? (1 - (t - at) / .4) * k : 0));
    return { air: [[0, 0x4a3d63, 0xb98a80, .62, .42], [11.8, 0x3f3558, 0xa87a78, .58, .36], [15, 0x86b9d6, 0xf3dcb8, .8, .95]], sunColor: 0xffe4c0, flash, shake: t => flash(t) * .05,
      cam: [[0, [-3.5, 4, 0], 16, 9, 41], [3, [-2, 4.2, 0], 18, 9, 37], [6.5, [2.6, 6, 0], 24, 9, 21], [11.5, [3.4, 6.6, 0], 27, 8, 20], [15, [3.6, 7, 0], 25, 8, 22], [17.5, [3.2, 6.1, 0], 27, 8, 15]],
      pins: [{ text: '平地，雷弱', at: [-10, .9, 1], from: .9, to: 3.6 }, { text: '台地顶，雷最盛', at: [4, 7.3, 0], from: 1.8, to: 4 }, { text: '阵眼', kind: 'add', at: [4, 7.4, 0], from: 6.6, to: 10.6 }, { text: '装着西漠的雷', kind: 'add', at: eye, lift: 1, from: 15.1 }],
      update(t) {
        const go = stroll(man, t, [[2.6, -12, 0, 1.5], [3.4, -7.4, 0, 1], [4.3, -4, 2, .8], [5.2, 0, 4, .6], [5.6, 1.1, 5, .5], [6.1, 2.5, 5, .3], [7.2, 2.5, 5, .3], [7.7, 1.5, 5, .9], [14.9, 1.5, 5, .9], [15.5, 2.7, 5, .4], [99, 2.7, 5, .4]], t > 7.7 && t < 14 ? 'sword_ready' : 'idle'); if (!go && t > 5) man.face(1.6, -.4);
        const up = ease(span(t, 15.6, 16.5)); eye.visible = base.visible = t > 6.15; eye.position.set(mix(spot[0], 3.35, up), spot[1] + .05 * Math.sin(t * 3) * span(t, 13, 14) - up * .1, mix(0, .75, up)); eye.rotation.y = .5 + up * .3; eye.charge(span(t, 10.9, 11.5) * .5 + span(t, 12.5, 15) * .5, t);
        clouds.run(t); bolts.forEach(([b, at]) => b.strike(t, at)); chips.forEach(c => c.update(t)); pull.set(pulse(t, 11.9, .8, 2.4, .8) * .8);
        ward.run(t, pulse(t, 7.8, .3, 3.6, .6));
      } };
  }

  // ---------------------------------------------------------------- 二、在洞天立起引雷塔
  function raise(w) {
    const d = F.build('storm'), sky = F.weather('storm'), man = person(8.6, 5, -1, -.2), hand = F.eye(0xc39bff); d.root.position.y = sky.position.y = .04;
    w.add(ground(), paving(-7, 8, -3, 10), cherry(-10, -5), cherry(10.5, -7, 1.4), d.root, sky, man.root, hand); sky.bolt(9.6); sky.bolt(10.9, true); sky.bolt(12.6);
    // 部件依次落下：[部件, 落地的时刻, 从多高落, 扬尘的高度, 扬尘的宽度]
    const order = [['base', .7, 2.4, .2, 6], ['legs', 1.35, 3, .4, 5], ['seat', 1.35, 3, 0, 0], ['body', 2.0, 3, 4.6, 2], ['0', 2.6, 3, 5.4, 4.5], ['1', 3.1, 3, 6.7, 3]];
    const falls = order.filter(o => o[4]).map(([, at, , y, wide], i) => S.burst({ at: [0, y, 3], n: 30, colors: i < 1 ? [0xa8a594, 0x8b8f86, 0xc9c4b0] : [0xffe2a0, 0xd9a441, 0xa8a594], start: at, speed: 2, up: 1.4, size: .11, spread: wide, floor: 0, life: .7, seed: i + 1 })); w.add(...falls);
    const piece = workpiece(['quenched']); put(piece, 0, 1, 3); w.add(piece);
    return { air: [DAY, [7.4, 0x8fbfd8, 0xe3ead9], [9.4, 0x6f86a8, 0xc9cfd8, .66, .7], [14, 0x6f86a8, 0xc9cfd8, .66, .7]], flash: t => sky.flash * .5,
      cam: [[0, [.4, 4, 3], 32, 9, 32], [3.6, [.4, 4.3, 3], 29, 8, 32], [5.6, [1, 3.5, 3.2], 26, 7, 24], [7.2, [.6, 4, 3], 23, 7, 28], [9.2, [.2, 5.2, 3], 20, 5, 37], [14, [.2, 5, 3], 11, 5, 35]],
      pins: [{ text: '一圈雷鼓', kind: 'add', at: [2.2, 6.3, 4.6], from: 3.3, to: 5 }, { text: '阵眼扣在塔腹的铜爪里', kind: 'add', at: [0, 4.3, 3], from: 6.5, to: 8.4 }, { text: '坯台', kind: 'add', at: [0, 1.4, 3], from: 11.6 }],
      update(t) {
        const on = span(t, 6.3, 7.6); d.heart.visible = t >= 6.3; sky.run(t, ease(span(t, 7.6, 9.2))); d.run(t, mix(.1, .9, on), { flash: sky.flash, lit: on, charge: 1 });
        order.forEach(([name, at, from]) => { const k = span(t, at - .36, at), o = d.parts[name]; o.visible = k > 0; o.position.y = (1 - k * k) * from; }); d.parts.lights.visible = t > 6.3; falls.forEach(b => b.update(t));
        stroll(man, t, [[0, 8.6, 0, 5], [3.3, 8.6, 0, 5], [4.9, 4.7, 0, 3.9], [7, 4.7, 0, 3.9], [8.4, 7, 0, 4.6], [99, 7, 0, 4.6]]); if (t <= 3.3 || (t > 4.9 && t < 7) || t >= 8.4) man.face(-1, -.25);
        const go = span(t, 5.2, 6.3), up = ease(go); hand.visible = t > 3.2 && t < 6.32; hand.scale.setScalar(mix(.8, 1.35, up)); hand.position.set(mix(man.root.position.x - .5, 0, up), mix(1.55, 3.66, up) + Math.sin(go * 3.14) * .7, mix(man.root.position.z - .5, 3, up)); hand.charge(1, t);
        piece.as(t > 8.8 ? 'quenched' : null, sky.flash * .9, 0xc39bff);
      } };
  }

  // ---------------------------------------------------------------- 三、一块铁坯过四台设备
  function forge(w) {
    const y = yard(w), piece = workpiece(['rough', 'rough_hot', 'formed_hot', 'quenched', 'jindan_zixiao']), goods = parcel(), cold = parcel(0xbfe6ff), man = person(19, 5.8, -1, -.6), sword = grip(man, 'jindan_zixiao'); w.add(piece, goods, cold, man.root); y.sky.storm.bolt(26.2); y.sky.storm.bolt(27.7); y.sky.storm.bolt(29.2, true);
    const steam = S.burst({ at: [-4, 1.2, 3], n: 60, colors: [0xffffff, 0xe7f4fb], start: 12.4, life: 1.5, stagger: .5, speed: 1.2, up: 3.4, gravity: 1, size: .22, seed: 5 }), BLOWS = [6.7, 7.2, 7.7, 8.2], rings = BLOWS.map((start, i) => S.burst({ at: [-13, 1.2, 3], n: 34, colors: [0xffd27a, 0xff9a3d, 0xffffff], start, life: .7, speed: 3.2, up: 3, size: .1, glow: true, seed: 4 + i })), last = S.burst({ at: [14, 1.2, 3], n: 60, colors: [0xe6d6ff, 0xc39bff, 0xffffff], start: 29.3, life: 1, speed: 3.4, up: 3.6, size: .11, glow: true, seed: 9 });
    // 草靶
    const target = new T.Group(), straw = S.terrain(set => { set(0, 1, 0, 'hay'); set(0, 0, 0, 'hay'); }); straw.scale.set(.8, .86, .8); straw.position.set(-.4, .25, -.4); target.add(straw, S.parts([[-2, 0, -2, 2, 34, 2, 0, 1], [-13, 20, -1.5, 13, 23, 1.5, 0, 1]])); put(target, 24.6, 0, 12, .3);
    const arc = S.swarm(18, { colors: [0xe6d6ff, 0xb9a0ff, 0x8fd8ff], glow: true, opacity: .85 }, (i, t) => { const k = span(t, 35.9, 36.3), a = -1.1 + i / 17 * 2.2; if (k <= 0 || k >= 1) return null; const r = 1.5 + k * 2.6, s = .24 * Math.sin(k * 3.14) * Math.cos(a * .8); return [21 + Math.cos(a) * r, 1.35 + a * .25, 12 + Math.sin(a) * r, s, s * 2, s]; });
    const hits = [36.3, 36.95, 37.6].map((at, i) => { const b = S.lightning([24.6 + [-2.6, 2.4, .2][i], 9.5, 11.2], [24.6, 1.9, 12]), c = S.burst({ at: [24.6, 1.2, 12], n: 40, colors: [0xd9b54a, 0xb98d2e, 0xe6d6ff], start: at, speed: 2.6, up: 2.6, size: .13, seed: i + 20 }); w.add(b, c); return [b, at, c]; }), shock = S.halo(0xd9c6ff, 6); shock.position.set(24.6, 1.6, 12); w.add(steam, ...rings, last, target, arc, shock);
    const waves = [18, 20, 22], shocks = t => Math.max(0, ...BLOWS.map(b => t > b && t < b + .18 ? 1 - (t - b) / .18 : 0));
    const hitAt = t => Math.max(0, ...hits.map(([, at]) => t > at && t < at + .45 ? 1 - (t - at) / .45 : 0));
    return { air: [DAY], flash: t => Math.max(y.sky.storm.flash * .5, hitAt(t) * .55), shake: t => hitAt(t) * .05 + shocks(t) * .05,
      cam: [[0, [1, 3.4, 1], 20, 12, 62], [2.2, [-2, 3.2, 1], 22, 12, 52], [4.4, [-13, 3, 1.6], 24, 8, 23], [8.8, [-13, 2.3, 2.2], 17, 7, 17], [10.6, [-4, 3.3, 1.2], 26, 8, 24], [15.6, [-4, 2.8, 1.8], 18, 7, 20], [17.6, [5, 3.3, 1], 27, 10, 24], [23.4, [5, 2.9, 1.6], 21, 9, 21], [25.2, [14, 5, 3], 24, 6, 36], [29.9, [14, 4.7, 3], 20, 6, 32], [31.2, [14, 2.3, 3], 16, 8, 16], [32.6, [14.2, 2, 4.4], 13, 9, 16], [35.3, [22.4, 2.5, 12], 20, 8, 17], [40, [22.6, 2.6, 12], 25, 8, 18]],
      pins: [{ text: '铁坯', at: [-18, 2.4, 3], from: .3, to: 2.6 }, { text: '传输管', at: [-8.5, 1, 3], from: 1, to: 3.2 }, ...['第一道', '第二道', '第三道'].map((text, i) => ({ text, kind: 'add', at: [24.6, 2.7, 12], from: 36.3 + i * .65, to: [36.9, 37.55, 39][i] })), { text: '下一台的位置', kind: 'add', at: [23.6, .7, .4], from: .6, to: 2.8 }, { text: '剑坯', at: [-13, 2, 3], from: 8.4, to: 9.3 }, { text: '紫霄雷宸剑（借用外形）', at: piece, lift: .9, from: 30.8, to: 33 }],
      update(t) {
        const surge = waves.map(a => span(t, a, a + 1.9)).find(k => k > 0 && k < 1) ?? -1, on = (a, b) => pulse(t, a, .7, b - a - 1.4, .7), busy = t > 17 && t < 24.4;
        y.run(t, { fire: mix(.32, 1, on(4.2, 8.9)), ice: mix(.32, 1, on(10.9, 15.8)), tide: mix(.32, 1, on(17.4, 24)), storm: mix(.45, 1, span(t, 23, 25.4)) }, { fire: t < 10 ? { blows: BLOWS } : {}, tide: busy ? { surge } : {} });
        // 坯在哪、什么样
        let x = -13, as = null, heat = 0, color = 0xff8a2e;
        if (t > 4 && t < 9) { as = t < 5.6 ? 'rough' : t < 7.7 ? 'rough_hot' : 'formed_hot'; heat = span(t, 4.6, 7) * .9; } else if (t > 10.2 && t < 16) { x = -4; as = t < 12.5 ? 'formed_hot' : 'quenched'; heat = (1 - span(t, 11, 12.6)) * .9; if (t > 12.5) { color = 0x9fe4ff; heat = .5 * (1 - span(t, 12.5, 15)); } }
        else if (t > 17.2 && t < 24) { x = 5; as = 'quenched'; color = 0x58c6e8; heat = .25 * waves.filter(a => t > a + .9).length; } else if (t > 25 && t < 33) { x = 14; as = t < 29.35 ? 'quenched' : 'jindan_zixiao'; color = 0xc39bff; heat = Math.max(y.sky.storm.flash, .22 * [26.2, 27.7, 29.2].filter(a => t > a).length); }
        const rise = ease(span(t, 30.1, 31.2)); piece.as(as, heat, color); piece.position.set(x, 1 + rise * 1.1 + (rise > 0 ? .05 * Math.sin(t * 3) : 0), 3); piece.rotation.set(rise * 1.1, rise * .35, 0);
        goods.go(t, 2, 3.9, -17.4, -13.8); if (t > 8.9) goods.go(t, 9, 10.2, -12.2, -4.8); cold.go(t, 16, 17.2, -3.2, 4.2); if (t > 20) cold.go(t, 24, 25, 5.8, 13.2);
        [steam, ...rings, last].forEach(b => b.update(t));
        // 取剑、试剑
        const got = t > 33; stroll(man, t, [[0, 19, 0, 5.8], [30.6, 19, 0, 5.8], [32.1, 14.5, 0, 6.9], [32.6, 14.3, 0, 4.9], [33.1, 14.3, 0, 4.9], [33.5, 14.6, 0, 7], [35.2, 20.9, 0, 12], [99, 20.9, 0, 12]], got ? 'sword_ready' : 'idle');
        if (t > 32.6 && t < 33.1) man.face(-.15, -1); if (t > 35.2) man.face(1, 0); if (t <= 30.6) man.face(-1, -.5); sword.visible = got; if (t > 35.7 && t < 36.5) man.pose('basic_sword_02_horizontal_cut', (t - 35.7) * .95);
        arc.run(t); hits.forEach(([b, at, c]) => { b.strike(t, at, .5); c.update(t); }); shock.set(hitAt(t)); target.rotation.z = -hitAt(t) * .16;
      } };
  }

  // ---------------------------------------------------------------- 四、你出门以后
  function away(w) {
    const y = yard(w), man = person(-2, 9, 1, 0), fly = S.blade('flying', 2.6); w.add(man.root, fly);
    const names = ['rough_hot', 'quenched'], jobs = [['fire', -13, 'formed_hot', 0xff8a2e], ['ice', -4, 'quenched', 0x9fe4ff], ['tide', 5, 'quenched', 0x58c6e8], ['storm', 14, 'jindan_zixiao', 0xc39bff]].map(([k, x, n, c]) => { const p = workpiece([n]); put(p, x, 1, 3); w.add(p); return [p, n, c, k]; });
    const parcels = [[-17.4, -13.8], [-12.2, -4.8], [-3.2, 4.2], [5.8, 13.2], [15, 18]].map(([a, b], i) => { const p = parcel(i < 2 ? 0xffb45e : 0xbfe6ff); w.add(p); return [p, a, b, i]; }); for (let a = 1; a < 20; a += 2.6) y.sky.storm.bolt(a);
    const [x0, z0, x1, z1] = G.island.flat, rope = []; for (const [a, b] of [[[x0, z0], [x1, z0]], [[x1, z0], [x1, z1]], [[x1, z1], [x0, z1]], [[x0, z1], [x0, z0]]]) { const b_ = S.beam(0x7dffd0, .5); w.add(b_); rope.push([b_, a, b]); }
    // 八州：只剩灰影子的小块地
    const gray = new T.Color(0x93a3ad), plots = ['东荒', '灵岳', '北原', '东海', '西漠', '南疆', '魔域', '中州'].map((name, i) => {
      const m = S.terrain(set => { for (let x = -7; x < 7; x++) for (let z = -7; z < 7; z++) { const d = Math.hypot(x, z); if (d > 7) continue; const h = Math.round(noise(x >> 1, z >> 1, i) * 2 + (i === 4 && Math.hypot(x + 2, z) < 3 ? 5 : 0) + (i === 2 && Math.abs(x - 1) < 2 ? 4 : 0) + (i === 1 && Math.abs(z) < 2 ? 5 : 0)); for (let y = -4 + Math.floor(d / 2); y < h; y++) set(x, y, z, 'smooth_stone'); } }); m.material = m.material.clone(); m.material.color.copy(gray); m.material.transparent = true; m.castShadow = false;
      const a = (i - 3.5) * .37, at = [Math.sin(a) * 88, 2 + Math.abs(i - 3.5) * -4, 20 - Math.cos(a) * 92]; m.position.set(...at); m.scale.setScalar(1.45); w.add(m); return { m, name, at }; });
    return { air: [DAY, [6, 0x8fbfd8, 0xe3ead9], [9.5, 0x6f9fc0, 0xd3e0e2]], flash: t => y.sky.storm.flash * .18 * (1 - span(t, 4, 8)),
      cam: [[0, [-.5, 3, 3], 14, 11, 38], [3.4, [.5, 4, 3], 16, 11, 46], [8.4, [0, -6, 14], 30, 24, 215], [11, [0, -7, 4], 6, 15, 285], [16, [0, -7, 4], -2, 14, 290]],
      pins: [{ text: '岛中央 64×72 格照常运转', at: [0, .6, 42], from: 6.6 }, ...plots.map(p => ({ text: p.name, kind: 'off', at: [p.at[0], p.at[1] + 14, p.at[2]], from: 10.4 }))],
      update(t) {
        y.run(t, { fire: .8, ice: .8, tide: .8, storm: .95 }, { tide: { surge: (() => { const k = (t % 3.4) / 1.9; return k < 1 ? k : -1; })() } }); jobs.forEach(([p, n, c], i) => p.as(n, .35 + .3 * Math.sin(t * 2 + i), c)); parcels.forEach(([p, a, b, i]) => { const c = 3.2, k = (t + i * .7) % c; p.go(k, .4, 1.9, a, b); });
        // 踏上飞剑离岛
        const up = ease(span(t, 1.3, 2.3)), go = span(t, 2.3, 6.4) ** 2, px = -2 + go * 74, py = up * 1.1 + go * 17, pz = 9 - go * 10; if (t < 1.1) stroll(man, t, [[0, -5.2, 0, 10.4], [1.05, -2.2, 0, 9], [9, -2.2, 0, 9]]); else { man.root.position.set(px - .1, py + .14, pz); man.face(1, -.15); man.pose('sword_ready', t); } fly.position.set(px - .55, py + .02, pz); fly.rotation.y = .14; fly.visible = t > .5 && t < 6.4; man.root.visible = t < 6.4;
        rope.forEach(([b, a, c], i) => { const k = ease(span(t, 5.6 + i * .25, 6.6 + i * .25)); b.set([a[0], .5, a[1]], [mix(a[0], c[0], k), .5, mix(a[1], c[1], k)], k); });
        plots.forEach(({ m }, i) => { const k = ease(span(t, 9 + i * .12, 10.2 + i * .12)); m.visible = k > .01; m.material.opacity = k * .8; });
      } };
  }

  // ---------------------------------------------------------------- 五、守一场大雷暴
  function guard(w) {
    const y = yard(w), man = person(9.8, 7.9, 1, -1), sword = grip(man, 'qi_tingyu'), bird = S.creature('windcut_vulture'), piece = workpiece(['quenched', 'jindan_zixiao']); sword.visible = true; put(piece, 14, 1, 3); w.add(man.root, bird.root, piece);
    for (const a of [3.4, 5.2, 6.6]) y.sky.storm.bolt(a); y.sky.storm.bolt(13.6, true); y.sky.storm.bolt(14.1, true); y.sky.storm.bolt(14.7, true);
    const rain = S.swarm(220, { colors: [0xb9a8e0, 0x9aa6d8], glow: true, opacity: .5 }, (i, t, p) => { const k = (t * 1.5 + noise(i)) % 1; return noise(i, 9) < p ? [2 + noise(i, 1) * 26, 13 * (1 - k), -5 + noise(i, 2) * 18, .035, .8, .035] : null; }), lid = S.swarm(90, { colors: [0x3a3052, 0x2d2542, 0x4a3e66] }, (i, t, p) => { const k = clamp(p * 1.6 - noise(i, 8) * .6); return k > .02 ? [-4 + noise(i, 1) * 36 + Math.sin(t * .3 + i) * .5, 12.5 + noise(i, 3) * 2.4, -12 + noise(i, 2) * 18, (3 + noise(i, 4) * 4) * k, (.8 + noise(i, 5)) * k, (2.5 + noise(i, 6) * 3) * k] : null; });
    const feathers = S.burst({ at: [11.9, 2.3, 7.3], n: 46, colors: [0x6a5a50, 0x8d7a68, 0xd9c9b0, 0xe6d6ff], start: 9.35, life: 1.3, speed: 3, up: 2.6, gravity: 4, size: .16, seed: 6 }), gold = S.burst({ at: [14, 1.3, 3], n: 80, colors: [0xffe9a0, 0xffc94d, 0xe6d6ff], start: 14.8, life: 1.4, speed: 3.4, up: 4, size: .11, glow: true, seed: 2 }), aura = S.halo(0xffd25a, 3.6), slash = S.swarm(16, { colors: [0xcff6ff, 0x9fe4ff], glow: true, opacity: .85 }, (i, t) => { const k = span(t, 9.2, 9.55), a = -.9 + i / 15 * 2; if (k <= 0 || k >= 1) return null; const r = 1.5 + k * .8, s = .32 * Math.sin(k * 3.14); return [10.1 + Math.cos(a) * r * .85, 1.3 + Math.sin(a) * r, 7.6 - Math.cos(a) * r * .3, s, s, s]; }); w.add(rain, lid, feathers, gold, aura, slash);
    const way = [[6.9, 15, 10.4, 1], [7.5, 17.6, 8.6, 3.4], [8.1, 19, 5.6, 7], [8.7, 16, 3.7, 9], [9.3, 11.9, 1.8, 7.3], [9.9, 13.8, 2.9, 8.8], [10.6, 18.2, 5, 7.8], [11.4, 18.4, 7.8, 4], [12, 15.4, 10.6, 0]], spot = new T.Vector3(), next = new T.Vector3(), curve = new T.CatmullRomCurve3(way.map(p => new T.Vector3(p[1], p[2], p[3])), false, 'centripetal');
    const along = (t, out) => { let i = way.findIndex(p => p[0] > t); if (i < 0) i = way.length - 1; i = Math.max(1, i); return curve.getPoint(clamp((i - 1 + span(t, way[i - 1][0], way[i][0])) / (way.length - 1)), out); };
    return { air: [DAY, [1.2, 0x8fbfd8, 0xe3ead9], [4, 0x39304f, 0x7a6b8c, .5, .3], [15.5, 0x39304f, 0x7a6b8c, .5, .3], [17.5, 0x7fa9c8, 0xe9dcc4, .76, .85]], flash: t => y.sky.storm.flash * .7, shake: t => t > 13.6 && t < 15.2 ? y.sky.storm.flash * .08 : 0,
      cam: [[0, [12.6, 4.6, 3], 25, 8, 36], [4, [13.4, 5, 3], 23, 6, 36], [6.6, [13.6, 5, 3.6], 19, 6, 34], [8.4, [13.6, 3.6, 5.6], 14, 7, 25], [11, [13.4, 3.6, 5.2], 15, 7, 26], [13.2, [13.8, 4.8, 3], 21, 6, 33], [15, [13.8, 4.2, 3], 19, 6, 30], [18, [14.8, 2.2, 3.4], 15, 8, 14]],
      pins: [{ text: '断风鹫', at: bird.root, lift: 1.7, from: 7.5, to: 11.6 }, { text: '品质高一档', kind: 'add', at: piece, lift: 1, from: 15.6 }],
      update(t) {
        const dark = ease(span(t, 1.2, 4)) * (1 - ease(span(t, 15.4, 17.5))); lid.run(t, dark); rain.run(t, dark); y.run(t, { storm: mix(.5, 1, span(t, 1, 3)) + dark * .4 });
        bird.root.visible = t > 6.9 && t < 12; if (bird.root.visible) { along(t, spot); along(Math.min(11.99, t + .05), next); bird.root.position.copy(spot); bird.face(next.x - spot.x, next.z - spot.z); const hurt = span(t, 9.35, 9.5) * (1 - span(t, 9.7, 10)); bird.pose(t > 8.5 && t < 9.35 ? [['strike', (t - 8.5) * 1.6, 1]] : hurt > 0 ? [['stagger', t - 9.35, 1]] : [['flight', t, 1]]); bird.hurt(hurt); }
        man.root.position.set(9.8, 0, 7.9); man.face(...(t < 7.4 ? [1, -1] : t < 11.6 && t > 8 ? [1, -.3] : [1, -1])); man.pose(t > 8.95 && t < 9.75 ? 'basic_sword_03_rising_cut' : 'sword_ready', t > 8.95 && t < 9.75 ? (t - 8.95) * .95 : t); slash.run(t); feathers.update(t); gold.update(t);
        const done = t > 14.8, rise = ease(span(t, 15.1, 16.2)); piece.as(done ? 'jindan_zixiao' : 'quenched', done ? .3 : Math.max(.15, y.sky.storm.flash), done ? 0xffd25a : 0xc39bff); piece.position.set(14, 1 + rise * 1.05, 3); piece.rotation.set(rise * 1.1, rise * .35, 0); aura.position.set(14, 1.2 + rise, 3); aura.set(done ? .55 + .15 * Math.sin(t * 3) : 0);
      } };
  }

  const have = (...l) => l.map(x => ['old', ...x]), add = (...l) => l.map(x => ['add', ...x]);
  const SCENES = [
    { id: 'gather', tab: '去西漠收雷', build: gather, len: 17.5, title: '去西漠收一次雷', note: '每州只要去一次。以后找到更好的地方，可以再收一回换上。',
      steps: [[0, '同样是雷，平地上弱，台地顶上最盛。先找一处好地方。'], [4, '把阵眼摆到高处，等雷暴压过来。'], [7.7, '雷会劈人。撑到最后几道落进阵眼，才算收满。'], [12, '整片雷云进了阵眼。带走它，以后不用再来西漠守着。']],
      uses: [...have(['赤砾风槽', '西漠的台地'], ['雷暴天气', '原版天气']), ...add(['阵眼', '装一州的天象', 'eye'], ['收天象', '强弱看地势'])] },
    { id: 'raise', tab: '回洞天立塔', build: raise, len: 14, title: '在洞天立起引雷塔', note: '一台设备扣一枚阵眼。八州各配一台，同一州也可以多收几枚、多立几台。',
      steps: [[0, '回到洞天，把引雷塔一件件立起来。没有阵眼时，它只是座空塔。'], [3.6, '把西漠的阵眼送上去，塔腹下的铜爪会扣住它。'], [7.4, '塔顶聚起西漠的雷云，雷鼓跟着转起来。'], [9.4, '坯子放在塔下的坯台上，雷从塔尖走下来，自己劈到坯上。']],
      uses: [...have(['洞天浮岛', '每人一座']), ...add(['引雷塔', '占地 7×7 格，高 9 格', 'tower'], ['坯台', '每台设备自带一座', 'stand'], ['阵眼', '扣在塔腹下面', 'eye'])] },
    { id: 'forge', tab: '铁坯过四台设备', build: forge, len: 40, title: '一块铁坯，走完变成剑', note: '先后换一换，出来的剑就不一样。下面可以自己排。',
      steps: [[0, '四台设备排成一线，中间接传输管。铁坯从左边的木桶进来。'], [4, '地火炉从兽口喷火，把铁坯烧透，两把落锤轮流砸出剑形。'], [10.2, '寒风轮一转，北原的霜风把剑身激硬。以后被它砍中的人，动作会变慢。'], [17.2, '东海的潮水冲动水轮，涨一回，三根捣杵就落一遍。以后出招分三波打出去。'], [24.8, '最后进引雷塔，用西漠的雷开锋。攒满五剑，下一剑会劈下落雷。'], [34.8, '试一剑。雷是最后存的，潮是中间叠的，所以落雷分三次劈下来。']],
      uses: [...have(['传输管', '搬运铁坯', 'pipe'], ['物流接口', '贴着坯台进出料'], ['木桶', '进料和收成品']), ...add(['地火炉', '烧透，落锤定形', 'fire'], ['寒风轮', '激硬剑身', 'ice'], ['潮水碓', '三根捣杵叠力道', 'tide'], ['引雷塔', '开锋存雷', 'tower'], ['先后规则', '第一台定底子，最后一台定招式'])] },
    { id: 'away', tab: '出门不停工', build: away, len: 16, title: '你出门，它接着干', note: '“离岛后继续运转”默认关着，在洞天管家那里打开。服主可以限制同时运转的岛数。',
      steps: [[0, '你出门打怪，四台设备照样一件接一件地炼。'], [5.6, '洞天早就有“离岛后继续运转”的开关，打开后岛中央这片地一直在动。'], [9.6, '八州那边不用加载。哪天打雷、几时涨潮，按游戏时间算出来。']],
      uses: [...have(['离岛后继续运转', '洞天管家里的开关'], ['岛中央平地', '64×72 格'], ['传输管', '全在一座岛上', 'pipe']), ...add(['天象时刻', '记下种类和强弱，按时间推算'])] },
    { id: 'guard', tab: '守一场大雷暴', build: guard, len: 18, title: '大天象来了，守在塔前', note: '你不在洞天时，大天象不会来，家里不会被拆。',
      steps: [[0, '平时塔上只有小雷。西漠起大雷暴那天，洞天的天色会先暗下来。'], [4.4, '这时坯台上的剑坯，能吃到平时吃不到的雷。'], [7, '妖兽会从雷云里扑下来。把它打回去，别让它撞翻坯台。'], [13, '撑过去，这一炉的品质比平时高一档。']],
      uses: [...have(['断风鹫', '西漠的妖兽'], ['装备品质', '下品到极品四档']), ...add(['大天象', '只在你在场时来'], ['妖兽过来', '各州来各州的'])] },
  ];
  return { SCENES, warm, grip };
})();
