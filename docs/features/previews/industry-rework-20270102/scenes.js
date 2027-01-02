'use strict';
// 六段演示：收雷、立塔、过铁、送货、离岛、守大雷暴。文字、时间点和摆设都在这里。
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
  // 铺地：深色镶边，里面一圈浅线，中间错缝大石板
  function paving(x0, x1, z0 = -2, z1 = 6) {
    const m = S.terrain(set => { for (let x = x0; x < x1; x++) for (let z = z0; z < z1; z++) { const e = Math.min(x - x0, x1 - 1 - x, z - z0, z1 - 1 - z); set(x, -1, z, e === 0 ? 'polished_tuff' : e === 1 ? 'smooth_stone' : e === 2 ? 'tuff_bricks' : noise(x, z, 3) > .9 ? 'mossy_stone_bricks' : (Math.floor((x + (z >> 1 & 1)) / 2) + (z >> 1)) % 2 ? 'polished_andesite' : 'stone_bricks'); } }); m.position.set(-.5, .04, -.5); m.castShadow = false; return m;
  }
  // 岛外的云海，和游戏里的云一样是扁方块
  function clouds(n = 70, near = 52, seed = 1) {
    const o = S.swarm(n, { colors: [0xffffff, 0xf3f7f8, 0xe6eef2] }, (i, t) => { const far = near + noise(i, 1, seed) * 90, x = ((noise(i, 2, seed) * 260 + t * .5) % 260) - 130; return [x, -14 + noise(i, 3, seed) * 7 - far * .05, -far, 14 + noise(i, 4, seed) * 22, 1.6 + noise(i, 5, seed) * 2.4, 8 + noise(i, 6, seed) * 10]; }); o.castShadow = o.receiveShadow = false; return o;
  }
  const LINE = [['fire', -16.5], ['ice', -5.5], ['tide', 5.5], ['storm', 16.5]], X = Object.fromEntries(LINE), HUB = [-27, 3.9, 0], RACK = [-4.7, 0, 6.1];
  // 四台设备和铺好的院子也只搭一次，后面几段直接搬过去用
  const made = kind => (keep.devices ??= {})[kind] ??= F.build(kind);
  // 第一段演示播着的时候，把院子一样一样先搭好
  const warm = [() => ground(), ...LINE.map(([k]) => () => made(k)), () => court()];
  function court() {
    return keep.court ??= (() => {
      const g = new T.Group(), devices = {}, hub = F.vault(); g.userData.keep = true; g.add(ground(), paving(-22, 30, -5, 9), cherry(-11, -9.5), cherry(0, -10.5, 2), cherry(11, -9.5, 1.4), cherry(-21, -11, .6), cherry(27, -8, 2.4), put(hub, HUB[0], .04, 0));
      for (const [kind, x] of LINE) { const d = devices[kind] = made(kind); put(d.root, x, .04, 0); g.add(d.root, put(F.rack(kind === 'tide' ? 'teal' : kind === 'fire' ? 'slate' : 'night'), x + RACK[0], .04, RACK[2])); }
      return { g, devices, hub };
    })();
  }
  // power 是每台的火力，more 是要对上时间点的动作（落印、涨潮）
  function yard(w) {
    const { g, devices, hub } = court(), sky = {}, sea = clouds(); w.add(g, sea);
    for (const [kind, x] of LINE) { const s = sky[kind] = F.weather(kind); s.position.set(x, .04, 0); w.add(s); }
    return { devices, sky, hub, run(t, power = {}, more = {}, hot = 0) { sea.run(t); hub.run(t, hot); for (const [k] of LINE) { const p = power[k] ?? .32, m = more[k] ?? {}; sky[k].run(t, p, m); devices[k].run(t, p, { ...m, flash: sky[k].flash ?? 0 }); } } };
  }
  // 剑槽上的坯：按阶段换模型
  function workpiece(names) {
    const g = new T.Group(), all = Object.fromEntries(names.map(n => { const b = n === 'ore' ? S.terrain(set => set(0, 0, 0, 'raw_iron_block')) : S.blade(n, 2.5); if (n === 'ore') { b.scale.setScalar(.62); b.position.set(-.31, -.3, -.31); } else b.position.x = -.52; b.visible = false; g.add(b); return [n, b]; })), glow = S.halo(0xff8a2e, 2.6); g.add(glow);
    g.as = (name, heat = 0, color = 0xff8a2e) => { g.visible = !!name; for (const n of names) all[n].visible = n === name; glow.material.color.set(color).convertSRGBToLinear(); glow.set(heat); }; g.all = all; return g;
  }
  const ITEMS = ['ore', 'rough', 'formed_hot', 'quenched', 'jindan_zixiao'];
  // 一只送货的纸鹤。keys 每行：[到这里的时刻, x, y, z, 接下来提着什么, 路条上盖了几个印]；y 是货的高度
  function courier(route, keys, names = ITEMS, high = 4) {
    const g = new T.Group(), c = F.crane(), item = workpiece(names), slip = F.tag(route), spot = (list, t, out) => { const i = list.findIndex(k => k[0] > t); if (i === 0 || !list.length) return null; const b = list[i < 0 ? list.length - 1 : i], a = i < 0 ? b : list[i - 1], k = ease(span(t, a[0], b[0])), l = Math.hypot(b[1] - a[1], b[3] - a[3]); out.set(mix(a[1], b[1], k), mix(a[2], b[2], k) + Math.sin(k * Math.PI) * Math.min(high, l * .24), mix(a[3], b[3], k)); return l > .4 && k > 0 && k < 1; }, dot = new T.Vector3();
    let line = keys; const tail = S.swarm(18, { colors: [0xffd27a, 0xfff3d0], glow: true, opacity: .9, cast: false }, (i, t) => { const s = .17 * (1 - i / 18) + .03; return spot(line, t - .1 - i * .085, dot) ? [dot.x, dot.y + 1.3, dot.z, s, s, s, i] : null; }); g.tail = tail; c.position.y = 1.45; slip.position.set(-.2, -.1, .22); g.add(c, item, slip); let px = 1, pz = 0;
    g.go = (t, list = keys) => {
      let i = list.findIndex(k => k[0] > t); line = list; g.visible = i !== 0 && list.length > 1; tail.run(t); if (!g.visible) return; const last = i < 0; if (last) i = list.length - 1; const a = list[i - 1], b = list[i], k = last ? 1 : ease(span(t, a[0], b[0])), l = Math.hypot(b[1] - a[1], b[3] - a[3]), hop = Math.min(high, l * .24), from = last ? b : a;
      g.position.set(mix(a[1], b[1], k), mix(a[2], b[2], k) + Math.sin(k * Math.PI) * hop + .05 * Math.sin(t * 2.3), mix(a[3], b[3], k)); if (l > .4) { px = b[1] - a[1]; pz = b[3] - a[3]; } const moving = l > .4 && k > 0 && k < 1;
      c.face(px, moving ? (b[2] - a[2]) + Math.cos(k * Math.PI) * hop * 1.6 : 0, pz); c.flap(t + list.length * .37, moving ? 1 : .55); item.as(from[4] ?? null, from[4] === 'formed_hot' ? .6 : 0); slip.visible = !!from[4] && from[4] !== 'ore'; slip.stamp(from[5] ?? 0); slip.rotation.z = moving ? -Math.sign(px) * .22 * Math.sin(k * Math.PI) : .05 * Math.sin(t * 2);
    }; g.go(-1); return g;
  }
  const at = (kind, dy = 1.0, dz = 3) => [X[kind], dy, dz], wait = (kind, dy = 3.4) => [X[kind] + RACK[0], dy, RACK[2]];
  const DAY = [0, 0x78b0d6, 0xf1ead4, .74, 1.02];

  // ---------------------------------------------------------------- 一、去西漠收雷
  function gather(w) {
    const H = x => x < -7 ? 0 : x < -5 ? 1 : x < -3 ? 2 : x < -1 ? 3 : x < 1 ? 4 : x < 7 ? 5 : x < 9 ? 3 : 1, band = ['red_sandstone', 'terracotta', 'orange_terracotta', 'red_sandstone', 'terracotta'];
    w.add(S.terrain(set => { for (let x = -15; x < 14; x++) for (let z = -8; z < 7; z++) { const lip = Math.max(0, Math.abs(z + .5) - 3.5) * .8 + noise(x, z, 3) * .8, h = Math.max(x < -7 ? 0 : 1, Math.round(H(x) - (x > -6 ? lip : 0))); for (let y = -4; y < h; y++) set(x, y, z, y === h - 1 ? (h > 1 ? 'redstone_' : 'red_sand') : y < 0 ? 'red_sandstone' : band[y % 5]); } }));
    const far = S.terrain(set => { for (const [a, c, h, r] of [[-16, -26, 7, 4], [0, -34, 5, 6], [18, -28, 9, 5], [30, -20, 5, 4], [-32, -30, 6, 6]]) for (let x = -r; x <= r; x++) for (let z = -r; z <= r; z++) { const top = Math.abs(x) + Math.abs(z) > r * 1.5 ? h - 3 : h; for (let y = -6; y < top; y++) set(a + x, y, c + z, y === top - 1 ? 'redstone_' : band[((y % 5) + 5) % 5]); } }); far.castShadow = false; w.add(far);
    const spot = [4, 6.35, 0], man = person(-12, 1.5, 1, 0), eye = F.eye(0xc39bff, false), base = (() => { const k = Kit.kit(); k.box('night', -.5, 0, -.5, .5, .16, .5, .04); k.loft('night', [0, 0, .2, .2, .16], [0, 0, .15, .15, .66], { side: 'night:bolt:gold:violetglow' }); k.box('gold', -.26, .64, -.26, .26, .74, .26, .03); for (const s of [-1, 1]) k.box('gold', s * .3 - .06, .7, -.07, s * .3 + .06, 1.02, .07, .02); return k.done(); })(); put(base, 4, 5, 0); eye.scale.setScalar(1.35); w.add(man.root, eye, base);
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
    const d = F.build('storm'), sky = F.weather('storm'), man = person(9.6, 6, -1, -.2), hand = F.eye(0xc39bff), sea = clouds(); d.root.position.y = sky.position.y = .04;
    w.add(ground(), sea, paving(-9, 10, -4, 11), cherry(-12, -5), cherry(13, -8, 1.4), d.root, sky, man.root, hand); sky.bolt(9.6); sky.bolt(10.9, true); sky.bolt(12.6);
    // 部件依次落下：[部件, 落地的时刻, 从多高落, 扬尘的高度, 扬尘的宽度]
    const order = [['base', .7, 2.4, .2, 7], ['legs', 1.5, 4, .6, 5], ['seat', 1.5, 3, 0, 0], ['body', 2.3, 4, 6.4, 3], ['0', 3.0, 4, 8, 3.6]];
    const falls = order.filter(o => o[4]).map(([, at, , y, wide], i) => S.burst({ at: [0, y, 3], n: 34, colors: i < 1 ? [0xa8a594, 0x8b8f86, 0xc9c4b0] : [0xffe2a0, 0xd9a441, 0xa8a594], start: at, speed: 2, up: 1.4, size: .11, spread: wide, floor: 0, life: .7, seed: i + 1 })); w.add(...falls);
    const piece = workpiece(['quenched']); put(piece, 0, 1, 3); w.add(piece);
    return { air: [DAY, [7.4, DAY[1], DAY[2], DAY[3], DAY[4]], [9.4, 0x667ca6, 0xcfd0de, .62, .66], [14, 0x667ca6, 0xcfd0de, .62, .66]], flash: t => sky.flash * .5,
      cam: [[0, [.4, 4.6, 3], 32, 12, 38], [3.6, [.4, 5, 3], 28, 11, 38], [5.6, [1.4, 3.4, 3.6], 24, 8, 25], [7.2, [.6, 4.8, 3], 22, 8, 34], [9.2, [.2, 6.2, 3], 20, 7, 43], [14, [.2, 6, 3], 12, 7, 41]],
      pins: [{ text: '绕着转的雷牌', kind: 'add', at: [2.1, 9, 4.4], from: 3.4, to: 5 }, { text: '阵眼扣在塔腹的铜爪里', kind: 'add', at: [0, 4.0, 3], from: 6.5, to: 8.4 }, { text: '剑槽', kind: 'add', at: [0, 1.4, 3], from: 11.6 }],
      update(t) {
        const on = span(t, 6.3, 7.6); sea.run(t); d.heart.visible = t >= 6.3; sky.run(t, ease(span(t, 7.6, 9.2))); d.run(t, mix(.1, .9, on), { flash: sky.flash, lit: .12 + .88 * on, charge: 1 });
        order.forEach(([name, at, from]) => { const k = span(t, at - .4, at), o = d.parts[name]; o.visible = k > 0; o.position.y = (1 - k * k) * from; }); falls.forEach(b => b.update(t));
        stroll(man, t, [[0, 9.6, .04, 6], [3.3, 9.6, .04, 6], [4.9, 5.2, .04, 7.4], [7, 5.2, .04, 7.4], [8.4, 8.2, .04, 6.6], [99, 8.2, .04, 6.6]]); if (t <= 3.3 || (t > 4.9 && t < 7) || t >= 8.4) man.face(-1, -.6);
        const go = span(t, 5.2, 6.3), up = ease(go); hand.visible = t > 3.2 && t < 6.32; hand.scale.setScalar(mix(.8, 1.35, up)); hand.position.set(mix(man.root.position.x - .5, 0, up), mix(1.55, 3.38, up) + Math.sin(go * 3.14) * .7, mix(man.root.position.z - .5, 3, up)); hand.charge(1, t);
        piece.as(t > 8.8 ? 'quenched' : null, sky.flash * .9, 0xc39bff);
      } };
  }

  // ---------------------------------------------------------------- 三、一块铁坯过四台设备
  function forge(w) {
    const y = yard(w), A = X.fire, B = X.ice, C = X.tide, D = X.storm, piece = workpiece(['rough', 'rough_hot', 'formed_hot', 'quenched', 'jindan_zixiao']), man = person(23, 7.6, -1, -.6), sword = grip(man, 'jindan_zixiao');
    const bird = courier(['fire', 'ice', 'tide', 'storm'], [[0, ...HUB, 'rough', 0], [1.0, ...HUB, 'rough', 0], [3.9, ...at('fire'), null, 0], [4.9, ...wait('fire', 4), null, 0], [9.0, ...wait('fire', 4), null, 0], [9.5, ...at('fire'), 'formed_hot', 1], [10.9, ...at('ice'), null, 1], [11.9, ...wait('ice'), null, 1], [15.9, ...wait('ice'), null, 1], [16.4, ...at('ice'), 'quenched', 2], [17.6, ...at('tide'), null, 2], [18.4, ...wait('tide'), null, 2], [23.5, ...wait('tide'), null, 2], [24, ...at('tide'), 'quenched', 3], [24.9, X.tide + 7, 2.4, 8, 'quenched', 3], [25.5, ...at('storm'), null, 3], [26.1, X.storm - 1, 1.5, 8.5, null, 3], [27, ...wait('storm'), null, 3], [99, ...wait('storm'), null, 3]]);
    w.add(piece, bird, bird.tail, man.root); y.sky.storm.bolt(26.6); y.sky.storm.bolt(28); y.sky.storm.bolt(29.3, true);
    const steam = S.burst({ at: [B, 1.3, 3], n: 70, colors: [0xffffff, 0xe7f4fb], start: 12.6, life: 1.5, stagger: .5, speed: 1.2, up: 3.4, gravity: 1, size: .22, seed: 5 }), BLOWS = [6.5, 7.5, 8.5], rings = BLOWS.map((start, i) => S.burst({ at: [A, 1.2, 3], n: 54, colors: [0xffd27a, 0xff9a3d, 0xffffff], start, life: .8, speed: 4.2, up: 3.2, size: .12, glow: true, seed: 4 + i })), last = S.burst({ at: [D, 1.2, 3], n: 60, colors: [0xe6d6ff, 0xc39bff, 0xffffff], start: 29.4, life: 1, speed: 3.4, up: 3.6, size: .11, glow: true, seed: 9 });
    // 草靶
    const target = new T.Group(), straw = S.terrain(set => { set(0, 1, 0, 'hay'); set(0, 0, 0, 'hay'); }), tx = 27, tz = 13; straw.scale.set(.8, .86, .8); straw.position.set(-.4, .25, -.4); target.add(straw, S.parts([[-2, 0, -2, 2, 34, 2, 0, 1], [-13, 20, -1.5, 13, 23, 1.5, 0, 1]])); put(target, tx, 0, tz, .3);
    const arc = S.swarm(18, { colors: [0xe6d6ff, 0xb9a0ff, 0x8fd8ff], glow: true, opacity: .85 }, (i, t) => { const k = span(t, 35.9, 36.3), a = -1.1 + i / 17 * 2.2; if (k <= 0 || k >= 1) return null; const r = 1.5 + k * 2.6, s = .24 * Math.sin(k * 3.14) * Math.cos(a * .8); return [tx - 3.6 + Math.cos(a) * r, 1.35 + a * .25, tz + Math.sin(a) * r, s, s * 2, s]; });
    const hits = [36.3, 36.95, 37.6].map((at, i) => { const b = S.lightning([tx + [-2.6, 2.4, .2][i], 9.5, tz - .8], [tx, 1.9, tz]), c = S.burst({ at: [tx, 1.2, tz], n: 40, colors: [0xd9b54a, 0xb98d2e, 0xe6d6ff], start: at, speed: 2.6, up: 2.6, size: .13, seed: i + 20 }); w.add(b, c); return [b, at, c]; }), shock = S.halo(0xd9c6ff, 6); shock.position.set(tx, 1.6, tz); w.add(steam, ...rings, last, target, arc, shock);
    const waves = [18.3, 21], LONG = 2.5, shocks = t => Math.max(0, ...BLOWS.map(b => t > b && t < b + .2 ? 1 - (t - b) / .2 : 0));
    const hitAt = t => Math.max(0, ...hits.map(([, at]) => t > at && t < at + .45 ? 1 - (t - at) / .45 : 0));
    return { air: [DAY], flash: t => Math.max(y.sky.storm.flash * .5, hitAt(t) * .55), shake: t => hitAt(t) * .05 + shocks(t) * .09,
      cam: [[0, [-26, 4, 1], 24, 13, 30], [1.2, [-24, 4, 1], 24, 13, 32], [4.2, [A, 3.9, 1.6], 24, 11, 28], [8.8, [A, 3.4, 2], 17, 10, 23], [11, [B, 3.7, 1.2], 26, 11, 28], [15.6, [B, 3.3, 1.8], 18, 10, 24], [17.8, [C, 3.9, 1], 27, 13, 28], [23.2, [C, 3.4, 1.6], 21, 12, 24], [25.4, [D, 5.6, 3], 24, 9, 43], [29.9, [D, 5.2, 3], 20, 8, 38], [31.2, [D, 2.1, 3], 10, 9, 13.5], [32, [D, 2.1, 3], 8, 9, 13.5], [33, [D + .4, 2, 5], 13, 10, 18], [35.3, [tx - 2.2, 2.5, tz], 20, 9, 18], [40, [tx - 2, 2.6, tz], 25, 9, 19]],
      pins: [{ text: '乾坤阵', at: [HUB[0], 5.2, 0], from: .2, to: 2.4 }, { text: '纸鹤提着铁坯', kind: 'add', at: bird, lift: 2.5, from: 1.2, to: 3.8 }, ...['第一道', '第二道', '第三道'].map((text, i) => ({ text, kind: 'add', at: [tx, 2.7, tz], from: 36.3 + i * .65, to: [36.9, 37.55, 39][i] })), { text: '剑坯', at: [A, 2, 3], from: 8.9, to: 9.4 }, { text: '紫霄雷宸剑（借用外形）', at: piece, lift: .9, from: 30.8, to: 33 }],
      update(t) {
        const surge = waves.map(a => span(t, a, a + LONG)).find(k => k > 0 && k < 1) ?? -1, on = (a, b) => pulse(t, a, .7, b - a - 1.4, .7);
        y.run(t, { fire: mix(.32, 1, on(4.2, 9.2)), ice: mix(.32, 1, on(11.2, 16)), tide: mix(.32, 1, on(17.6, 24)), storm: mix(.45, 1, span(t, 23.4, 25.8)) }, { fire: { blows: t < 10 ? BLOWS : [] }, tide: { surge } });
        // 坯在哪、什么样
        let x = A, as = null, heat = 0, color = 0xff8a2e;
        if (t > 3.9 && t < 9.5) { as = t < 5.4 ? 'rough' : t < 7.5 ? 'rough_hot' : 'formed_hot'; heat = span(t, 4.4, 6.6) * .8; } else if (t > 10.9 && t < 16.4) { x = B; as = t < 12.7 ? 'formed_hot' : 'quenched'; heat = (1 - span(t, 11.4, 12.8)) * .8; if (t > 12.7) { color = 0x9fe4ff; heat = .5 * (1 - span(t, 12.7, 15)); } }
        else if (t > 17.6 && t < 24) { x = C; as = 'quenched'; color = 0x58c6e8; heat = .3 * waves.filter(a => t > a + .9).length; } else if (t > 25.5 && t < 33) { x = D; as = t < 29.45 ? 'quenched' : 'jindan_zixiao'; color = 0xc39bff; heat = Math.max(y.sky.storm.flash, .22 * [26.6, 28, 29.3].filter(a => t > a).length); }
        const rise = ease(span(t, 30.1, 31.2)); piece.as(as, heat, color); piece.position.set(x, 1 + rise * 1.1 + (rise > 0 ? .05 * Math.sin(t * 3) : 0), 3); piece.rotation.set(rise * 1.1, rise * .35, 0); bird.go(t);
        [steam, ...rings, last].forEach(b => b.update(t));
        // 取剑、试剑
        const got = t > 33; stroll(man, t, [[0, 23, .04, 7.6], [30.6, 23, .04, 7.6], [32.1, D + .6, .04, 8], [32.6, D + .3, .54, 5.0], [33.1, D + .3, .54, 5.0], [33.6, D + 1.4, .04, 8.2], [35.2, tx - 3.7, .04, tz], [99, tx - 3.7, .04, tz]], got ? 'sword_ready' : 'idle');
        if (t > 32.6 && t < 33.1) man.face(-.15, -1); if (t > 35.2) man.face(1, 0); if (t <= 30.6) man.face(-1, -.5); sword.visible = got; if (t > 35.7 && t < 36.5) man.pose('basic_sword_02_horizontal_cut', (t - 35.7) * .95);
        arc.run(t); hits.forEach(([b, at, c]) => { b.strike(t, at, .5); c.update(t); }); shock.set(hitAt(t)); target.rotation.z = -hitAt(t) * .16;
      } };
  }

  // ---------------------------------------------------------------- 四、东西怎么送：野外寄回来、院子里派送、排队、送到手上
  const OUT = 160; // 野外那块地放在离岛很远的地方，镜头直接切过去
  function wild() {
    return keep.wild ??= (() => {
      const g = new T.Group(); g.userData.keep = true; const high = (x, z) => { const d = -z - 3 + noise(x >> 1, z >> 1, 4) * 1.6 + Math.max(0, Math.abs(x + 2) - 9) * .5; return d < 0 ? 0 : Math.min(9, Math.round(d * 1.35 + noise(x, z, 6))); };
      const land = S.terrain(set => { for (let x = -22; x < 22; x++) for (let z = -14; z < 12; z++) { if (Math.hypot(x / 1.5, z + 1) > 14.5 + noise(x, z) * 1.5) continue; const h = high(x, z); for (let y = -4; y <= h; y++) { const top = y === h; set(x, y - 1, z, top && h < 3 ? 'grass' : top && h > 5 ? 'grass' : y > h - 2 && h < 3 ? 'dirt' : noise(x, y, z) > .93 ? 'iron_ore' : choose(['stone', 'stone', 'andesite', 'stone', 'tuff'], x, y, z)); } }
        // 矿洞口：木架撑着，里面露着铁矿
        for (let x = -4; x <= -1; x++) for (let y = 0; y < 4; y++) for (let z = -8; z < 0; z++) set(x, y, z, null); for (const x of [-5, 0]) for (let y = 0; y < 4; y++) set(x, y, -4, 'spruce_log_'); for (let x = -5; x <= 0; x++) set(x, 4, -4, 'spruce_log'); for (const [x, y, z] of [[-4, 0, -8], [-3, 1, -8], [-2, 0, -8], [-1, 2, -8], [-3, 3, -8], [-5, 1, -6], [0, 2, -6], [1, 1, -3], [-6, 2, -3]]) set(x, y, z, 'iron_ore'); for (const [x, y, z] of [[2, 0, -1], [3, 0, -1], [2, 1, -1]]) set(x, y, z, 'raw_iron_block'); set(4, 0, 0, 'barrel'); set(4, 0, -1, 'barrel'); });
      const shade = S.terrain(set => { for (let x = -4; x <= -1; x++) for (let y = 0; y < 4; y++) set(x, y, -9, 'deepslate'); }); g.add(land, shade, cherry(13, -2, 1)); for (const [x, z, r] of [[-15, -3, .7], [-12, 5, 2.1]]) { const t = cherry(x, z, r); t.scale.setScalar(.9); g.add(t); } g.position.x = OUT; return g;
    })();
  }
  function carry(w) {
    const y = yard(w), field = wild(), sea = clouds(60, 46, 5), man = person(OUT + 1.4, 3.4, .4, 1), sword = grip(man, 'jindan_zixiao'); sea.position.x = OUT; w.add(field, sea, man.root);
    const H = HUB, hand = [OUT + 2.4, 1.1, 4.1], ore = courier(['fire'], [[1.5, ...hand, 'ore'], [3.0, hand[0], 1.9, hand[2], 'ore'], [6.4, OUT + 21, 5, 8, 'ore'], [6.41, -42.5, 8, 9, 'ore'], [9.1, H[0], 4.1, 0, 'ore'], [9.6, H[0], 4.1, 0, null], [11, H[0] - 2, 8, 2, null], [11.5, H[0] - 2, 8, 2, null]], ITEMS, 2);
    // 三块坯子，三张不同的路条，同时在院子里走
    const jobs = [[['fire', 'ice', 'tide', 'storm'], [[10.6, ...H, 'rough', 0], [11.4, H[0] + 1, 4.6, 5, 'rough', 0], [14.2, H[0] + 5, 4.2, 8, 'rough', 0], [16.2, ...at('fire'), null, 0], [17.2, ...wait('fire', 4), null, 0], [40, ...wait('fire', 4), null, 0]]], [['fire', 'tide', 'ice'], [[10.6, ...wait('fire', 3.6), 'formed_hot', 1], [14.4, ...wait('fire', 3.6), 'formed_hot', 1], [17.2, ...at('tide'), null, 1], [18.2, ...wait('tide'), null, 1], [40, ...wait('tide'), null, 1]]], [['fire', 'ice', 'storm'], [[10.6, X.ice, 2.8, 5.6, 'quenched', 2], [14.8, X.ice, 2.8, 5.6, 'quenched', 2], [17.6, ...wait('storm', 2.3), null, 2], [18.6, X.storm - 7, 5, 8, null, 2], [40, X.storm - 7, 5, 8, null, 2]]]].map(([r, keys]) => courier(r, keys));
    // 引雷塔的候架：竖着浮三块，到点了挨个进
    const queue = [0, 1, 2].map(i => { const p = workpiece(['quenched', 'jindan_zixiao']), slip = F.tag(['fire', i === 1 ? 'tide' : 'ice', 'storm']); slip.stamp(2); slip.position.set(-1.1, .5, .1); slip.rotation.z = -Math.PI / 2; p.add(slip); return p; }); for (const a of [22.2, 23.3, 24.6]) y.sky.storm.bolt(a);
    const gift = courier(['fire', 'ice', 'tide', 'storm'], [[26, OUT - 12, 4.6, 9, 'jindan_zixiao', 4], [29, OUT + 2.9, 2.5, 4.4, 'jindan_zixiao', 4], [30.1, OUT + 2.9, 2.5, 4.4, null, 4], [30.8, OUT + 3.4, 3.2, 5, null, 4], [33.6, OUT + 20, 11, 4, null, 4]], ITEMS, 1.4), fold = S.swarm(16, { colors: [0xffffff, 0xffe9a0], glow: true }, (i, t) => { const k = span(t, .9, 1.7), a = i / 16 * 6.28 + k * 3, r = (1 - k) * 1.3, s = .1 * Math.sin(k * 3.14); return [hand[0] + Math.cos(a) * r, 2.3 + Math.sin(a) * r * .7, hand[2], s, s, s]; }), drop = workpiece(['ore']); w.add(ore, ...jobs, ...queue, gift, fold, drop, ...[ore, ...jobs, gift].map(b => b.tail)); jobs.forEach(b => b.scale.setScalar(1.2));
    const wildCam = (t0, t1, a, b) => [[t0, ...a], [t1, ...b]];
    return { air: [DAY, [19, ...DAY.slice(1)], [21.4, 0x6d82a8, 0xd6d3da, .66, .76], [25.99, 0x6d82a8, 0xd6d3da, .66, .76], [26, 0x6fa0c6, 0xf7d9ae, .66, 1.02], [33, 0x6fa0c6, 0xf7d9ae, .66, 1.02]], flash: t => y.sky.storm.flash * .5 * (t < 26),
      cam: [...wildCam(0, 3.4, [[OUT + 1, 2.2, 1], 18, 10, 20], [[OUT + 2, 2.6, 2], 22, 9, 16]), [6.4, [OUT + 12, 6.4, 3], 24, 6, 33], [6.41, [-32, 6.4, 2], 30, 12, 42], [9.4, [H[0], 4.4, 0], 30, 14, 29], [11.6, [H[0] + 2, 5, 4], 24, 11, 25], [14, [H[0] + 5, 5, 7], 16, 8, 19], [16.6, [-6, 3.8, 3], 18, 15, 46], [18.6, [-2, 4, 3], 14, 15, 52], [20.2, [X.storm - 4, 2.9, 5.4], -14, 11, 18], [21.3, [X.storm - 3.6, 3, 5.2], -12, 11, 19], [23.4, [X.storm - 1.8, 4.8, 4], 4, 8, 34], [25.99, [X.storm - 1.4, 5, 4], 8, 8, 35], [26, [OUT - 4, 4.4, 3], -10, 7, 30], [29, [OUT + 2, 2.9, 3.6], -6, 8, 17], [33, [OUT + 2, 2.3, 3.6], 6, 9, 13]],
      pins: [{ text: '刚挖的粗铁', at: ore, lift: -.9, from: 1.9, to: 3.2 }, { text: '乾坤阵', at: [H[0], 5.4, 0], from: 7.4, to: 10.4 }, { text: '路条：先冰、再潮、后雷', kind: 'add', at: jobs[0], lift: 2.5, from: 12, to: 15 }, { text: '先潮后冰', kind: 'add', at: jobs[1], lift: 2.5, from: 15, to: 17.2 }, { text: '直接去雷', kind: 'add', at: jobs[2], lift: 2.5, from: 15.2, to: 17.6 }, { text: '候架', kind: 'add', at: [X.storm + RACK[0], 4.5, RACK[2]], from: 19.8, to: 22 }, { text: '路条盖满，原路找到你', kind: 'add', at: gift, lift: 2.5, from: 27, to: 29.6 }],
      update(t) {
        const home = t > 6.4 && t < 26, storm = span(t, 20, 21.6); sea.run(t); fold.run(t); field.visible = sea.visible = !home;
        y.run(t, { fire: .5, ice: .7, tide: .6, storm: mix(.3, 1, storm) }, { fire: { blows: [] }, tide: { surge: -1 } }, pulse(t, 9, .3, .3, .6)); ore.go(t); ore.scale.setScalar(t < 6.4 ? ease(span(t, 1.5, 2.1)) : 1); jobs.forEach(j => j.go(t)); gift.go(t);
        drop.as(t > 9.6 && t < 10.1 ? 'ore' : null); drop.position.set(H[0], mix(4.1, 3.0, span(t, 9.6, 10.1) ** 2), 0); drop.scale.setScalar(1 - .6 * span(t, 9.6, 10.1));
        // 候架上的三块：第三块是纸鹤刚送来的。落一道雷走一块，后面的补上来
        const rx = X.storm + RACK[0], rz = RACK[2], go = [21.2, 22.7, 24]; queue.forEach((p, i) => { const here = i < 2 || t > 17.6, k = ease(span(t, go[i], go[i] + .7)), done = t > go[i] + 1.15, a = i / 3 * 6.283 + t * .5, out = ease(span(t, go[i] + 1.3, go[i] + 1.9)); p.as(!here || out >= 1 ? null : done ? 'jindan_zixiao' : 'quenched', done ? .5 * (1 - out) : .32, 0xc39bff); p.position.set(mix(rx + Math.sin(a) * .5, X.storm, k), mix(2.35 + .08 * Math.sin(t * 2 + i), 1, k) + Math.sin(k * 3.14) * .8 + out * 2.2, mix(rz + Math.cos(a) * .5, 3, k)); p.rotation.set(0, (1 - k) * 1.25, (1 - k) * Math.PI / 2); p.scale.setScalar(1 - out * .6); });
        man.root.position.set(OUT + 1.4, .04, 3.4); man.face(t < 26 ? .6 : .7, 1); man.pose('idle', t); const got = t > 30.1; sword.visible = got; if (got) man.pose('sword_ready', t);
      } };
  }

  // ---------------------------------------------------------------- 五、你出门以后
  function away(w) {
    const y = yard(w), man = person(-1, 11.5, 1, 0), fly = S.blade('flying', 2.6); w.add(man.root, fly);
    const jobs = [['fire', 'formed_hot', 0xff8a2e], ['ice', 'quenched', 0x9fe4ff], ['tide', 'quenched', 0x58c6e8], ['storm', 'jindan_zixiao', 0xc39bff]].map(([k, n, c]) => { const p = workpiece([n]); put(p, X[k], 1, 3); w.add(p); return [p, n, c]; }); for (let a = 1; a < 20; a += 2.6) y.sky.storm.bolt(a);
    // 每两站之间一只鹤来回跑：去的时候提着货，回来空着飞高一点
    const ROUTE = ['fire', 'ice', 'tide', 'storm'], stops = [HUB, ...ROUTE.map(k => [X[k], 2.6, 6.4]), [HUB[0], 4.4, 1]], goods = ['rough', 'formed_hot', 'quenched', 'quenched', 'jindan_zixiao'], birds = goods.map((item, i) => { const b = courier(ROUTE, [], ['rough', 'formed_hot', 'quenched', 'jindan_zixiao']), long = i === 4 ? 6.4 : 3.1, [p, q] = [stops[i], stops[i + 1]], period = long * 2 + .8; w.add(b, b.tail); b.scale.setScalar(1.2); return [b, t => { const k = (t + i * 1.7) % period, base = t - k; return [[base - .01, ...p, item, i], [base + .4, ...p, item, i], [base + .4 + long, ...q, null, i], [base + .8 + long, ...q, null, i], [base + period + .01, ...p, item, i]]; }]; });
    const [x0, z0, x1, z1] = G.island.flat, rope = []; for (const [a, b] of [[[x0, z0], [x1, z0]], [[x1, z0], [x1, z1]], [[x1, z1], [x0, z1]], [[x0, z1], [x0, z0]]]) { const b_ = S.beam(0x7dffd0, .5); w.add(b_); rope.push([b_, a, b]); }
    // 八州：只剩灰影子的小块地
    const gray = new T.Color(0x93a3ad), plots = ['东荒', '灵岳', '北原', '东海', '西漠', '南疆', '魔域', '中州'].map((name, i) => {
      const m = S.terrain(set => { for (let x = -7; x < 7; x++) for (let z = -7; z < 7; z++) { const d = Math.hypot(x, z); if (d > 7) continue; const h = Math.round(noise(x >> 1, z >> 1, i) * 2 + (i === 4 && Math.hypot(x + 2, z) < 3 ? 5 : 0) + (i === 2 && Math.abs(x - 1) < 2 ? 4 : 0) + (i === 1 && Math.abs(z) < 2 ? 5 : 0)); for (let y = -4 + Math.floor(d / 2); y < h; y++) set(x, y, z, 'smooth_stone'); } }); m.material = m.material.clone(); m.material.color.copy(gray); m.material.transparent = true; m.castShadow = false;
      const a = (i - 3.5) * .37, at = [Math.sin(a) * 88, 2 + Math.abs(i - 3.5) * -4, 20 - Math.cos(a) * 92]; m.position.set(...at); m.scale.setScalar(1.45); w.add(m); return { m, name, at }; });
    return { air: [DAY, [6, ...DAY.slice(1)], [9.5, 0x6f9fc0, 0xd3e0e2]], flash: t => y.sky.storm.flash * .18 * (1 - span(t, 4, 8)),
      cam: [[0, [-1, 3.6, 4], 14, 14, 46], [3.4, [.5, 4.4, 3], 16, 14, 54], [8.4, [0, -6, 14], 30, 24, 215], [11, [0, -7, 4], 6, 15, 285], [16, [0, -7, 4], -2, 14, 290]],
      pins: [{ text: '岛中央 64×72 格照常运转', at: [0, .6, 42], from: 6.6 }, ...plots.map(p => ({ text: p.name, kind: 'off', at: [p.at[0], p.at[1] + 14, p.at[2]], from: 10.4 }))],
      update(t) {
        y.run(t, { fire: .8, ice: .8, tide: .8, storm: .95 }, { tide: { surge: (() => { const k = (t % 3.4) / 2.5; return k < 1 ? k : -1; })() } }); jobs.forEach(([p, n, c], i) => p.as(n, .3 + .2 * Math.sin(t * 2 + i), c)); birds.forEach(([b, keys]) => b.go(t, keys(t)));
        // 踏上飞剑离岛
        const up = ease(span(t, 1.3, 2.3)), go = span(t, 2.3, 6.4) ** 2, px = -1 + go * 74, py = up * 1.1 + go * 17, pz = 11.5 - go * 10; if (t < 1.1) stroll(man, t, [[0, -4.2, 0, 12.9], [1.05, -1.2, 0, 11.5], [9, -1.2, 0, 11.5]]); else { man.root.position.set(px - .1, py + .14, pz); man.face(1, -.15); man.pose('sword_ready', t); } fly.position.set(px - .55, py + .02, pz); fly.rotation.y = .14; fly.visible = t > .5 && t < 6.4; man.root.visible = t < 6.4;
        rope.forEach(([b, a, c], i) => { const k = ease(span(t, 5.6 + i * .25, 6.6 + i * .25)); b.set([a[0], .5, a[1]], [mix(a[0], c[0], k), .5, mix(a[1], c[1], k)], k); });
        plots.forEach(({ m }, i) => { const k = ease(span(t, 9 + i * .12, 10.2 + i * .12)); m.visible = k > .01; m.material.opacity = k * .8; });
      } };
  }

  // ---------------------------------------------------------------- 六、守一场大雷暴
  function guard(w) {
    const D = X.storm, y = yard(w), man = person(D - 4.4, 9.4, 1, -1), sword = grip(man, 'qi_tingyu'), bird = S.creature('windcut_vulture'), piece = workpiece(['quenched', 'jindan_zixiao']); sword.visible = true; put(piece, D, 1, 3); w.add(man.root, bird.root, piece);
    for (const a of [3.4, 5.2, 6.6]) y.sky.storm.bolt(a); y.sky.storm.bolt(13.6, true); y.sky.storm.bolt(14.1, true); y.sky.storm.bolt(14.7, true);
    const rain = S.swarm(220, { colors: [0xb9a8e0, 0x9aa6d8], glow: true, opacity: .5 }, (i, t, p) => { const k = (t * 1.5 + noise(i)) % 1; return noise(i, 9) < p ? [3 + noise(i, 1) * 28, 15 * (1 - k), -5 + noise(i, 2) * 20, .035, .8, .035] : null; }), lid = S.swarm(90, { colors: [0x3a3052, 0x2d2542, 0x4a3e66] }, (i, t, p) => { const k = clamp(p * 1.6 - noise(i, 8) * .6); return k > .02 ? [-3 + noise(i, 1) * 40 + Math.sin(t * .3 + i) * .5, 14.6 + noise(i, 3) * 2.4, -14 + noise(i, 2) * 20, (3 + noise(i, 4) * 4) * k, (.8 + noise(i, 5)) * k, (2.5 + noise(i, 6) * 3) * k] : null; });
    const mx = D - 4.4, mz = 9.4, hitAt = [mx + 2.1, 2.3, mz - .6], feathers = S.burst({ at: hitAt, n: 46, colors: [0x6a5a50, 0x8d7a68, 0xd9c9b0, 0xe6d6ff], start: 9.35, life: 1.3, speed: 3, up: 2.6, gravity: 4, size: .16, seed: 6 }), gold = S.burst({ at: [D, 1.3, 3], n: 80, colors: [0xffe9a0, 0xffc94d, 0xe6d6ff], start: 14.8, life: 1.4, speed: 3.4, up: 4, size: .11, glow: true, seed: 2 }), aura = S.halo(0xffd25a, 3.6), slash = S.swarm(16, { colors: [0xcff6ff, 0x9fe4ff], glow: true, opacity: .85 }, (i, t) => { const k = span(t, 9.2, 9.55), a = -.9 + i / 15 * 2; if (k <= 0 || k >= 1) return null; const r = 1.5 + k * .8, s = .32 * Math.sin(k * 3.14); return [mx + .3 + Math.cos(a) * r * .85, 1.3 + Math.sin(a) * r, mz - .3 - Math.cos(a) * r * .3, s, s, s]; }); w.add(rain, lid, feathers, gold, aura, slash);
    const way = [[6.9, D + 1, 13, 1], [7.5, D + 4.6, 10.4, 4], [8.1, D + 5.6, 6.4, 8.4], [8.7, D + 1.6, 3.9, 10.6], [9.3, hitAt[0], 1.8, hitAt[2]], [9.9, D, 3.2, 10.2], [10.6, D + 5, 5.6, 9], [11.4, D + 5.4, 9, 5], [12, D + 1.4, 13, 0]], spot = new T.Vector3(), next = new T.Vector3(), curve = new T.CatmullRomCurve3(way.map(p => new T.Vector3(p[1], p[2], p[3])), false, 'centripetal');
    const along = (t, out) => { let i = way.findIndex(p => p[0] > t); if (i < 0) i = way.length - 1; i = Math.max(1, i); return curve.getPoint(clamp((i - 1 + span(t, way[i - 1][0], way[i][0])) / (way.length - 1)), out); };
    return { air: [DAY, [1.2, ...DAY.slice(1)], [4, 0x39304f, 0x7a6b8c, .56, .36], [15.5, 0x39304f, 0x7a6b8c, .56, .36], [17.5, 0x7fa9c8, 0xe9dcc4, .74, .92]], flash: t => y.sky.storm.flash * .7, shake: t => t > 13.6 && t < 15.2 ? y.sky.storm.flash * .08 : 0,
      cam: [[0, [D - 1.2, 5.4, 3], 25, 10, 42], [4, [D - .6, 5.8, 3], 23, 8, 42], [6.6, [D - .4, 5.8, 3.8], 19, 8, 41], [8.4, [D - .8, 4, 6.4], 14, 8, 29], [11, [D - .8, 4.2, 6], 15, 8, 30], [13.2, [D - .2, 5.6, 3], 21, 7, 39], [15, [D - .2, 4.8, 3], 19, 7, 34], [17, [D + .2, 2.1, 3.4], 10, 9, 13], [18, [D + .2, 2.1, 3.4], 6, 9, 12.5]],
      pins: [{ text: '断风鹫', at: bird.root, lift: 1.7, from: 7.5, to: 11.6 }, { text: '品质高一档', kind: 'add', at: piece, lift: 1, from: 15.6 }],
      update(t) {
        const dark = ease(span(t, 1.2, 4)) * (1 - ease(span(t, 15.4, 17.5))); lid.run(t, dark); rain.run(t, dark); y.run(t, { storm: mix(.5, 1, span(t, 1, 3)) + dark * .4 }, { fire: { blows: [] } });
        bird.root.visible = t > 6.9 && t < 12; if (bird.root.visible) { along(t, spot); along(Math.min(11.99, t + .05), next); bird.root.position.copy(spot); bird.face(next.x - spot.x, next.z - spot.z); const hurt = span(t, 9.35, 9.5) * (1 - span(t, 9.7, 10)); bird.pose(t > 8.5 && t < 9.35 ? [['strike', (t - 8.5) * 1.6, 1]] : hurt > 0 ? [['stagger', t - 9.35, 1]] : [['flight', t, 1]]); bird.hurt(hurt); }
        man.root.position.set(mx, .04, mz); man.face(...(t < 7.4 ? [1, -1] : t < 11.6 && t > 8 ? [1, -.3] : [1, -1])); man.pose(t > 8.95 && t < 9.75 ? 'basic_sword_03_rising_cut' : 'sword_ready', t > 8.95 && t < 9.75 ? (t - 8.95) * .95 : t); slash.run(t); feathers.update(t); gold.update(t);
        const done = t > 14.8, rise = ease(span(t, 15.1, 16.2)); piece.as(done ? 'jindan_zixiao' : 'quenched', done ? .3 : Math.max(.15, y.sky.storm.flash), done ? 0xffd25a : 0xc39bff); piece.position.set(D, 1 + rise * 1.05, 3); piece.rotation.set(rise * 1.1, rise * .35, 0); aura.position.set(D, 1.2 + rise, 3); aura.set(done ? .55 + .15 * Math.sin(t * 3) : 0);
      } };
  }

  const have = (...l) => l.map(x => ['old', ...x]), add = (...l) => l.map(x => ['add', ...x]);
  const SCENES = [
    { id: 'gather', tab: '去西漠收雷', build: gather, len: 17.5, title: '去西漠收一次雷', note: '每州只要去一次。以后找到更好的地方，可以再收一回换上。',
      steps: [[0, '同样是雷，平地上弱，台地顶上最盛。先找一处好地方。'], [4, '把阵眼摆到高处，等雷暴压过来。'], [7.7, '雷会劈人。撑到最后几道落进阵眼，才算收满。'], [12, '整片雷云进了阵眼。带走它，以后不用再来西漠守着。']],
      uses: [...have(['赤砾风槽', '西漠的台地'], ['雷暴天气', '原版天气']), ...add(['阵眼', '装一州的天象', 'eye'], ['收天象', '强弱看地势'])] },
    { id: 'raise', tab: '回洞天立塔', build: raise, len: 14, title: '在洞天立起引雷塔', note: '一台设备扣一枚阵眼。八州各配一台，同一州也可以多收几枚、多立几台。',
      steps: [[0, '回到洞天，把引雷塔一件件立起来。没有阵眼时，它只是座空塔。'], [3.6, '把西漠的阵眼送上去，塔腹下的铜爪会扣住它。'], [7.4, '塔顶聚起西漠的雷云，石柱上的雷纹跟着亮起来。'], [9.4, '坯子放进塔下的剑槽，雷从塔尖走下来，自己劈到坯上。']],
      uses: [...have(['洞天浮岛', '每人一座']), ...add(['引雷塔', '占地 8×8 格，高 11 格', 'tower'], ['剑槽', '每台设备自带一方', 'stand'], ['阵眼', '扣在塔腹下面', 'eye'])] },
    { id: 'forge', tab: '铁坯过四台设备', build: forge, len: 40, title: '一块铁坯，走完变成剑', note: '先后换一换，出来的剑就不一样。下面可以自己排。',
      steps: [[0, '铁坯存在乾坤阵里。纸鹤照着路条，提着它去第一台。'], [4, '地火鼎把铁坯烧透，悬在半空的大印一下一下砸出剑形。'], [10.4, '寒风轮一转，北原的霜风把剑身激硬。以后被它砍中的人，动作会变慢。'], [17.5, '东海一涨潮，三只铜斗从上到下挨个翻，水分三下砸在剑上。以后出招分三波打出去。'], [24.9, '最后进引雷塔，用西漠的雷开锋。攒满五剑，下一剑会劈下落雷。'], [34.8, '试一剑。雷是最后存的，潮是中间叠的，所以落雷分三次劈下来。']],
      uses: [...have(['乾坤阵', '存料的仓库', 'vault']), ...add(['地火鼎', '烧透，大印定形', 'fire'], ['寒风轮', '激硬剑身', 'ice'], ['叠潮漏', '三只铜斗叠力道', 'tide'], ['引雷塔', '开锋存雷', 'tower'], ['先后规则', '第一台定底子，最后一台定招式'])] },
    { id: 'carry', tab: '东西怎么送', build: carry, len: 33, title: '纸鹤送货，路条认路', note: '纸鹤只是给你看的，货一直记在乾坤阵的账上。关服、卸载区块都不会掉东西。',
      steps: [[0, '在外面挖到的料，折一只纸鹤就能寄回去，不用自己跑。'], [6.4, '纸鹤飞进洞天，把料放进乾坤阵。矿、锭和坯子都存在这里。'], [10.6, '坯子系上路条，先后写在上面。纸鹤照着一台一台送，中间不用接管子。'], [19, '没到打雷的时辰，坯子先在候架上排队。雷一来，挨个进去。'], [26, '炼好的剑，纸鹤送到你手上。你在哪，它就飞到哪。']],
      uses: [...have(['乾坤阵', '仓库，能扩建', 'vault'], ['传输管', '矿和锭这类散料照旧走它', 'pipe']), ...add(['纸鹤', '在制符案上折', 'crane'], ['路条', '写先后，过一台盖一个印', 'tag'], ['候架', '每台一座，放 8 块', 'rack'])] },
    { id: 'away', tab: '出门不停工', build: away, len: 16, title: '你出门，它接着干', note: '“离岛后继续运转”默认关着，在洞天管家那里打开。服主可以限制同时运转的岛数。',
      steps: [[0, '你出门打怪，纸鹤和四台设备照样一件接一件地干。'], [5.6, '洞天早就有“离岛后继续运转”的开关，打开后岛中央这片地一直在动。'], [9.6, '八州那边不用加载。哪天打雷、几时涨潮，按游戏时间算出来。']],
      uses: [...have(['离岛后继续运转', '洞天管家里的开关'], ['岛中央平地', '64×72 格'], ['乾坤阵', '料和成品都在岛上', 'vault']), ...add(['天象时刻', '记下种类和强弱，按时间推算'])] },
    { id: 'guard', tab: '守一场大雷暴', build: guard, len: 18, title: '大天象来了，守在塔前', note: '你不在洞天时，大天象不会来，家里不会被拆。',
      steps: [[0, '平时塔上只有小雷。西漠起大雷暴那天，洞天的天色会先暗下来。'], [4.4, '这时剑槽里的剑坯，能吃到平时吃不到的雷。'], [7, '妖兽会从雷云里扑下来。把它打回去，别让它撞翻剑坯。'], [13, '撑过去，这一炉的品质比平时高一档。']],
      uses: [...have(['断风鹫', '西漠的妖兽'], ['装备品质', '下品到极品四档']), ...add(['大天象', '只在你在场时来'], ['妖兽过来', '各州来各州的'])] },
  ];
  return { SCENES, warm, grip };
})();
