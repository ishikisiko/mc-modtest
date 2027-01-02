'use strict';
// 八台炼器设备，加上仓库阵、候架和纸鹤。每台都站在自己的阵台上，剑槽在正面、离中心三格，台面高 .9。
window.Devices = (() => {
  const S = Stage, T = S.T, { ease, span, mix, noise, clamp } = S, { kit } = Kit, PI = Math.PI, TAU = PI * 2, loop = (t, n, at = 0) => ((t - at) % n + n) % n;
  const KINDS = {
    fire: { region: '东荒', name: '地火鼎', color: 0xff9a3d }, ice: { region: '北原', name: '寒风轮', color: 0x9fe4ff }, tide: { region: '东海', name: '叠潮漏', color: 0x58c6e8 }, storm: { region: '西漠', name: '引雷塔', color: 0xc39bff },
    wood: { region: '南疆', name: '养剑木', color: 0xffc46a }, fall: { region: '灵岳', name: '悬瀑璧', color: 0xa8ead2 }, crystal: { region: '魔域', name: '鸣晶钟', color: 0xd58bff }, sun: { region: '中州', name: '聚阳仪', color: 0xffd060 },
  };
  const WORK = 3, TOP = .5; // 剑槽中心离机身中心的距离；阵台高

  // ---------------------------------------------------------------- 共用零件
  const box = (k, m, x, y, z, w, h, d, cut = 0, skins) => k.box(m, x - w / 2, y, z - d / 2, x + w / 2, y + h, z + d / 2, cut, skins); // 底面中心定位
  // 阵眼：铜圈里卡着一小块天气
  function eye(color = 0x8a97a0, charged = true) {
    const g = new T.Group(), k = kit(); k.at(0, 0, 0, () => { k.hoop(.25, .36, -.09, .09, { n: 8, face: 'gold', rim: 'bronze' }); k.around(4, () => box(k, 'gold', 0, -.07, .37, .14, .14, .12, .03)); }, { rx: PI / 2 }); g.add(k.done({ floor: -9 }));
    const core = S.glowing(.3, .3, .3, color), halo = S.halo(color, 1.5); core.rotation.set(.6, .78, 0); g.add(core, halo);
    g.charge = (k, t = 0) => { core.visible = k > .01; core.scale.setScalar(.25 + .75 * clamp(k)); core.rotation.y = t * 1.5; core.rotation.x = .6 + t; halo.set(k * .6); }; g.charge(charged ? 1 : 0); return g;
  }
  // 剑槽：矮石案，案面一道发光的槽
  function seat(pal, line, trim = 'gold') {
    const k = kit(); box(k, pal, 0, TOP, 0, 3.1, .14, 1.5, .04); k.loft(pal, [0, 0, 1.28, .5, TOP + .14], [0, 0, 1.4, .58, TOP + .26], { side: `${pal}:fret:${trim}` }); box(k, pal, 0, TOP + .26, 0, 3, .14, 1.3, .035, { top: `${pal}:slot:${trim}:${line}` });
    for (const s of [-1, 1]) box(k, trim, s * 1.42, TOP + .3, 0, .12, .18, .5, .03); return k.done();
  }
  // 阵台：两级石台，四角望柱，台面一圈阵图
  function terrace(k, pal, line, { trim = 'gold', posts = true, top = pal } = {}) {
    k.box(pal, -3.8, 0, -3.3, 3.8, .24, 4.5, .05, { side: pal + ':tiles' }); k.box(pal, -3.52, .24, -3.02, 3.52, TOP, 4.22, .04, { side: `${pal}:fret:${trim}`, top: `${top}:floor:${trim}:${line}` });
    if (posts) for (const x of [-3.3, 3.3]) for (const z of [-2.8, 4]) { box(k, pal, x, TOP, z, .4, .5, .4, .05); box(k, trim, x, TOP + .5, z, .46, .07, .46, .02); k.at(x, TOP + .57, z, () => k.prism([[.15, 0], [.2, .12, pal], [0, .3, pal]], 4)); } return k;
  }
  // 一圈方框：四根料围出来，中间空着
  const tray = (k, m, x0, z0, x1, z1, y0, y1, t, skins) => { k.box(m, x0, y0, z1 - t, x1, y1, z1, .04, skins); k.box(m, x0, y0, z0, x1, y1, z0 + t, .04, skins); k.box(m, x0, y0, z0 + t, x0 + t, y1, z1 - t, .04, skins); return k.box(m, x1 - t, y0, z0 + t, x1, y1, z1 - t, .04, skins); };
  const shard = (k, list, mat = 'ice:facet') => list.forEach(([x, y, z, r, h, rz = 0, rx = 0]) => k.at(x, y, z, () => k.spike(mat, r, h, 5, x), { rz, rx }));
  // 落锤的节奏：times 里每个时刻砸到底，给 0（抬起）到 1（砸实）
  const slam = (t, times, fall = .2, rest = .1, lift = .5) => { let v = 0; for (const b of times) { const k = t - b; if (k > -fall && k < rest + lift) v = Math.max(v, k < 0 ? (1 + k / fall) ** 2 : k < rest ? 1 : 1 - ease((k - rest) / lift)); } return v; };
  const beat = (t, every, at = 0) => { const n = Math.floor((t - at) / every); return [n * every + at, (n + 1) * every + at]; };

  // ---------------------------------------------------------------- 造型
  const MAKE = {
    // 地火鼎：四足大方鼎坐在火塘上，火顺着地槽流到剑槽底下。一方大印悬在半空，自己砸下来
    fire() {
      const base = kit(), k = kit(), Z = -1; terrace(base, 'slate', 'ember'); base.box('ember', -2.3, TOP, Z - 1.6, 2.3, TOP + .05, Z + 1.7); base.box('ember', -.5, TOP, Z + 1.6, .5, TOP + .04, 2.4); tray(base, 'bronze', -2.55, Z - 1.85, 2.55, Z + 1.95, TOP, TOP + .2, .26); for (const s of [-1, 1]) base.box('bronze', s * .62 - .12, TOP, Z + 1.9, s * .62 + .12, TOP + .16, 2.3, .03);
      const lo = [0, Z, 2.05, 1.42, 1.9], hi = [0, Z, 2.34, 1.66, 4.2];
      for (const x of [-1, 1]) for (const z of [-1, 1]) k.at(x * 1.62, 0, Z + z * 1.02, () => { k.loft('bronze', [0, 0, .3, .3, TOP], [0, 0, .42, .42, 2.0], { side: 'bronze:fret:gold' }); box(k, 'gold', 0, TOP + .02, 0, .82, .16, .82, .04); box(k, 'bronze', 0, 1.5, 0, .98, .2, .98, .04); });
      k.loft('bronze', [0, Z, 1.7, 1.1, 1.66], lo); k.loft('bronze', lo, hi, { front: 'bronze:beast:gold', back: 'bronze:beast:gold', left: 'bronze:beast:gold', right: 'bronze:beast:gold', top: null });
      // 扉棱：四角和侧棱一节节凸起的短脊
      for (let i = 0; i < 6; i++) { const y = 1.96 + i * .37, f = i / 5.6, w = mix(2.05, 2.34, f), d = mix(1.42, 1.66, f); for (const x of [-1, 1]) for (const z of [-1, 1]) k.at(x * w, y, Z + z * d, () => box(k, 'gold', 0, 0, 0, .2, .27, .34, .04), { ry: x * z * PI / 4 }); }
      tray(k, 'bronze', -2.6, Z - 1.92, 2.6, Z + 1.92, 4.2, 4.56, .36, { side: 'bronze:fret:gold' }); tray(k, 'gold', -2.66, Z - 1.98, 2.66, Z + 1.98, 4.54, 4.64, .2); k.box('ember', -2.3, 4.24, Z - 1.6, 2.3, 4.3, Z + 1.6);
      for (const s of [-1, 1]) { for (const x of [1.3, 2.2]) k.box('bronze', s * x - .16, 4.6, Z - .2, s * x + .16, 5.5, Z + .2, .05); k.box('bronze', s * 1.75 - .66, 5.5, Z - .24, s * 1.75 + .66, 5.84, Z + .24, .06, { side: 'bronze:fret:gold' }); k.box('gold', s * 1.75 - .7, 5.82, Z - .28, s * 1.75 + .7, 5.9, Z + .28, .02); }
      // 大印：四面回纹，印钮是一只伏着的兽，印面发光
      const a = kit(); a.loft('bronze', [0, 0, 1.16, .72, .16], [0, 0, 1.06, .64, 1.0], { side: 'bronze:bolt:gold:ember' }); a.box('gold', -1.24, 0, -.8, 1.24, .18, .8, .04, { bottom: 'ember:fret:gold' }); a.box('gold', -1.12, .98, -.7, 1.12, 1.1, .7, .03); a.box('bronze', -.84, 1.1, -.5, .84, 1.24, .5, .04);
      a.box('bronze', -.62, 1.22, -.34, .4, 1.72, .34, .09); a.box('bronze', .2, 1.36, -.3, .82, 1.96, .3, .09); a.box('gold', .74, 1.44, -.2, .94, 1.62, .2, .03); for (const z of [-1, 1]) { a.box('gold', .3, 1.94, z * .2 - .07, .48, 2.24, z * .2 + .07, .02); a.box('gold', .06, 2.16, z * .2 - .06, .36, 2.28, z * .2 + .06, .02); a.box('ember', .6, 1.68, z * .3 - .03, .74, 1.8, z * .3 + .03); a.box('gold', -.5, 1.22, z * .4 - .1, -.1, 1.4, z * .4 + .1, .03); a.box('gold', .3, 1.22, z * .4 - .1, .7, 1.4, z * .4 + .1, .03); } a.box('gold', -.84, 1.5, -.1, -.58, 1.98, .1, .04);
      const seal = a.done({ floor: -9 }); seal.position.set(0, 5.3, WORK);
      return { base: base.done(), body: k.done(), moving: [seal], seat: seat('iron', 'ember'), eye: [0, 4.38, Z + 2.05, 1.05], lines: ['ember'],
        run(t, p, { blows } = {}) { const d = slam(t, blows ?? (p > .6 ? beat(t, 1.5) : []), .22, .12, .7); seal.position.y = mix(5.3 + .06 * Math.sin(t * 1.6), 1.14, d); seal.rotation.y = .04 * Math.sin(t * .9) * (1 - d); } };
    },
    // 寒风轮：玄石月洞门，六片冰叶在门里转，冰从一侧爬上来
    ice() {
      const Y = 3.95, Z = -.7, base = kit(), k = kit(), shell = kit(); terrace(base, 'night', 'silver', { trim: 'silver' });
      shell.at(0, Y, Z, () => { shell.hoop(2.28, 3.02, -.56, .56, { n: 16, turn: PI / 16, face: 'night:crack:silver', rim: 'night:fret:silver', hole: 'night' }); for (const [a, b, y] of [[2.2, 2.36, .5], [2.94, 3.1, .44]]) shell.hoop(a, b, y, y + .14, { n: 16, turn: PI / 16, face: 'silver' }); for (let i = 0; i < 8; i++) shell.at(0, 0, 0, () => shell.box('silver', -.17, .48, 2.42, .17, .68, 2.9, .05), { ry: i / 8 * TAU }); }, { rx: PI / 2 });
      for (const s of [-1, 1]) for (const [a, b, y0, y1] of [[.5, 2.35, TOP, 1.12], [1.5, 2.95, 1.08, 1.8], [2.2, 3.35, 1.76, 2.55]]) { k.box('night', Math.min(s * a, s * b), y0, Z - .82, Math.max(s * a, s * b), y1, Z + .82, .07, { side: 'night:edged:silver' }); k.box('marble', Math.min(s * (b - .66), s * (b + .04)), y1 - .02, Z - .86, Math.max(s * (b - .66), s * (b + .04)), y1 + .1, Z + .86, .04); }
      // 冰：左下一丛往上爬，右肩一小丛
      shard(k, [[-3.15, .5, .5, .36, 2.5, .16, .05], [-2.65, .5, .95, .27, 1.55, .06, .2], [-3.45, .5, 1.05, .22, 1.2, .36, .1], [-2.2, .5, 1.2, .17, .8, -.2, .2], [-3.3, 2.5, -.2, .3, 1.9, .38], [-2.9, 3.9, .1, .22, 1.35, .62], [-2.5, 5.3, 0, .16, .85, .5], [-3.0, .5, 1.6, .13, .5, .2, .3], [2.35, 5.85, 0, .26, 1.3, -.56], [1.85, 6.35, .1, .18, .9, -.3], [2.75, 5.1, .2, .15, .7, -.95], [3.1, .5, .9, .24, 1.1, -.3, .16], [2.7, .5, 1.3, .15, .6, -.1, .2]]);
      for (let i = -5; i <= 5; i++) { const a = i * .19; k.at(Math.sin(a) * 2.24, Y + Math.cos(a) * 2.24, Z + .2, () => k.spike('ice:facet', .09, .28 + noise(i, 4) * .5, 4, i), { rz: PI }); }
      for (let i = -2; i <= 2; i++) k.at(0, Y, Z, () => { k.box('marble', -.56, 2.98, -.6 + (i & 1) * .16, .5, 3.1 + .07 * (2 - Math.abs(i)), .6, .05); k.box('marble', -.3 + i * .05, 2.66, .52, .1 + i * .05, 3.1, .68, .04); }, { rz: -i * TAU / 16 });
      const r = kit(); for (let i = 0; i < 6; i++) r.at(0, 0, 0, () => r.at(0, 0, 0, () => { r.plate('ice:facet', [[-.14, .5], [-.62, 1.15], [-.74, 1.75], [-.42, 2.12], [.16, 2.16], [.44, 1.8], [.4, 1.1], [.18, .5]], -.05, .05, 'silver'); r.box('silver', -.07, .4, -.1, .07, 1.95, .1, .03); }, { ry: .6 }), { rz: i / 6 * TAU });
      r.at(0, 0, 0, () => { r.prism([[0, -.34], [.5, -.34, 'night'], [.62, -.1, 'silver'], [.62, .2, 'night:fret:silver'], [.46, .4, 'silver'], [0, .4, 'night']], 8); }, { rx: PI / 2 }); const rotor = r.done({ floor: -9 }); rotor.position.set(0, Y, Z);
      const q = kit(); for (let i = 0; i < 9; i++) { const a = i / 9 * TAU; q.at(Math.sin(a) * 3.62, Math.cos(a) * 3.62, 0, () => q.spike('ice:facet', .1 + .05 * (i % 2), .4 + .22 * (i % 3), 4, i), { rz: -a - PI / 2 }); } const orbit = q.done({ floor: -9 }); orbit.position.set(0, Y, Z);
      return { base: base.done(), shell: shell.done(), body: k.done(), moving: [rotor, orbit], seat: seat('night', 'silver', 'silver'), eye: [0, Y, Z + .52, 1.15], run(t, p, { turn } = {}) { rotor.rotation.z = -(turn ?? t * 2.4); orbit.rotation.z = -(turn ?? t * 2.4) * .18; } };
    },
    // 叠潮漏：三级石阶放三只铜斗，涨一回潮，从上到下挨个翻一遍，水砸在剑坯上
    tide() {
      const base = kit(), k = kit(); terrace(base, 'teal', 'jade', { trim: 'silver' });
      const steps = [[2.5, .28, 1.7, 1.45], [2.15, -1.0, .32, 2.9], [1.8, -2.5, -.96, 4.35]];
      for (const [w, z0, z1, h] of steps) { k.box('teal', -w, TOP, z0, w, h, z1, .06, { front: 'teal:wave:marble', side: 'teal:tiles' }); k.box('marble', -w - .08, h - .02, z0, w + .08, h + .12, z1 + .08, .04); }
      // 两边的护墙一级级跟着落下来
      for (const s of [-1, 1]) for (const [x, z0, z1, h] of [[2.75, .3, 1.5, 1.0], [2.5, -1, .3, 2.2], [2.15, -2.5, -1, 3.6]]) { k.box('teal', s * x - .2, TOP, z0, s * x + .2, h, z1, .05, { side: 'teal:edged:silver' }); k.box('marble', s * x - .25, h - .02, z0 - .03, s * x + .25, h + .1, z1 + .03, .03); }
      // 顶上一道石雕的浪，卷住潮珠
      const plate = (m, pts, z0, z1, edge = m) => k.at(0, 4.4, 0, () => k.plate(m, pts, z0, z1, edge)), C = [.15, 1.45], grow = (pts, q) => pts.map(([x, y]) => [C[0] + (x - C[0]) * q, Math.max(0, C[1] + (y - C[1]) * q)]);
      const back = [[-2.05, 0], [-2.32, .8], [-2.25, 1.7], [-1.9, 2.5], [-1.25, 3.05], [-.45, 3.27], [.4, 3.12], [1.02, 2.72], [1.34, 2.15], [1.32, 1.62]], crest = [...back, [1.08, 1.98], [.6, 2.28], [.02, 2.3], [-.5, 2.0], [-.78, 1.45], [-.72, .8], [-.32, .3], [.5, 0]];
      plate('marble', [...grow(back, 1.06), [1.0, 1.4], [0, 1.2], [.6, 0]], -2.36, -1.96); plate('teal', crest, -2.3, -1.72); for (const [a, b, m] of [[.93, .88, 'marble'], [.83, .79, 'jade'], [.74, .71, 'jade']]) plate(m, [...grow(back, a), ...grow(back, b).reverse()], -1.74, -1.66);
      plate('marble', [[.5, 0], [1.0, .5], [1.5, .66], [2.0, .46], [2.25, 0]], -2.2, -1.86); plate('teal', [[.5, 0], [1.02, .4], [1.5, .55], [1.92, .36], [2.12, 0]], -2.12, -1.72);
      for (const [x, y, q, z] of [[1.34, 1.56, .3, -1.9], [1.52, 1.78, .2, -1.8], [1.16, 1.42, .2, -1.78], [1.3, 1.22, .15, -1.9], [1.5, 2.1, .24, -1.95], [1.66, 1.98, .12, -1.8], [1.36, 2.5, .2, -1.8], [1.12, 2.86, .22, -1.95], [.72, 3.16, .2, -1.85], [.3, 3.36, .16, -1.95], [1.52, 1.42, .12, -1.75], [1.0, 1.66, .13, -1.74], [-.2, 3.44, .12, -1.9]]) k.box('marble', x - q / 2, 4.4 + y - q / 2, z - q / 2, x + q / 2, 4.4 + y + q / 2, z + q / 2, .03);
      // 铜斗：挂在两根短柱上，前沿一只吐水的兽头
      const buckets = steps.map(([w, z0, z1, h], i) => { const b = kit(), a = w * .74, d = .5, y = h + .86, z = (z0 + z1) / 2 + .12; b.loft('bronze', [0, 0, a * .78, d * .72, -.52], [0, 0, a, d, .26], { side: 'bronze:fret:gold', top: null }); tray(b, 'gold', -a - .05, -d - .05, a + .05, d + .05, .22, .34, .12); b.box('water', -a + .1, .12, -d + .08, a - .1, .2, d - .08); b.box('bronze', -.26, -.16, d - .04, .26, .26, d + .34, .06); b.box('gold', -.2, .08, d + .28, .2, .2, d + .44, .03); for (const s of [-1, 1]) { b.box('gold', s * .2 - .05, .24, d + .02, s * .2 + .05, .46, d + .14, .02); b.at(s * (a + .16), 0, 0, () => b.prism([[0, -.16], [.16, -.16, 'gold'], [.16, .16, 'gold'], [0, .16, 'gold']], 8), { rz: PI / 2 }); }
        for (const s of [-1, 1]) { k.box('bronze', s * (a + .26) - .11, h + .1, z - .16, s * (a + .26) + .11, y + .22, z + .16, .04); k.box('gold', s * (a + .26) - .14, y + .2, z - .19, s * (a + .26) + .14, y + .28, z + .19, .02); } const g = b.done({ floor: -9 }); g.position.set(0, y, z); return g; });
      return { base: base.done(), body: k.done(), moving: buckets, seat: seat('teal', 'jade', 'silver'), eye: [.22, 6.06, -1.86, 1.3], lips: steps.map(([w, z0, z1, h]) => [h + .86 + .1, (z0 + z1) / 2 + .12 + .9]),
        run(t, p, { surge } = {}) { buckets.forEach((b, i) => { const n = 2 - i, s = surge ?? (p > .6 ? loop(t, 3) / 1.9 : -1), at = .1 + n * .2; b.rotation.x = s < 0 || s > 1 ? .03 * Math.sin(t * 1.3 + i * 2) : .98 * ease(span(s, at, at + .09)) * (1 - ease(span(s, at + .2, at + .34))); }); } };
    },
    // 引雷塔：四根雷纹石柱架起一座鼓台，相轮立在上头，一圈雷牌绕着转
    storm() {
      const Z = WORK, base = kit(), legs = kit(), mast = kit();
      base.at(0, 0, Z, () => { base.prism([[4.1, 0], [4.1, .24, 'night:tiles'], [3.84, .24, 'night'], [3.84, TOP, 'night:fret:gold'], [3.4, TOP, 'night']], 8); base.disc('night:floor:gold:violetglow', 3.46, TOP + .005, 8 * 4, 6.92); });
      legs.at(0, 0, Z, () => { legs.around(4, () => legs.at(0, 0, 3.02, () => { box(legs, 'night', 0, TOP, 0, 1.3, .3, 1.3, .07); box(legs, 'gold', 0, TOP + .28, 0, 1.12, .1, 1.12, .03); legs.loft('night', [0, 0, .46, .46, TOP + .36], [0, -1.16, .36, .36, 4.5], { side: 'night:bolt:gold:violetglow' }); for (const [y, w] of [[2.3, .98], [3.9, .84]]) box(legs, 'gold', 0, y, -1.16 * (y - .8) / 3.64, w, .12, w, .03); }), PI / 4);
        // 鼓台：下收上放三层线脚，四面各嵌一面雷鼓
        box(legs, 'gold', 0, 4.38, 0, 3.5, .1, 3.5, .03); legs.loft('night', [0, 0, 1.68, 1.68, 4.46], [0, 0, 2.0, 2.0, 4.8], {}); box(legs, 'night', 0, 4.8, 0, 4.1, 1.2, 4.1, .06, { side: 'night:bolt:gold:violetglow' }); box(legs, 'gold', 0, 5.98, 0, 4.36, .1, 4.36, .03); box(legs, 'night', 0, 6.06, 0, 4.7, .24, 4.7, .06, { side: 'night:fret:gold' });
        legs.around(4, () => legs.at(0, 5.4, 2.05, () => { legs.prism([[.66, 0], [.74, 0, 'gold'], [.74, .22, 'bronze:studs'], [.62, .3, 'gold']], 16); legs.disc('skin:drum', .64, .3, 16); }, { rx: PI / 2 })); legs.around(4, () => legs.at(0, 6.3, 3.05, () => { legs.box('gold', -.13, -.1, -.3, .13, .2, .2, .04); legs.box('gold', -.1, .14, .04, .1, .52, .2, .04); }), PI / 4); });
      mast.at(0, 0, Z, () => { box(mast, 'night', 0, 6.28, 0, 2.5, .5, 2.5, .06, { side: 'night:edged:gold' }); box(mast, 'gold', 0, 6.76, 0, 2.66, .09, 2.66, .02); mast.prism([[1.0, 6.84], [.72, 7.16, 'night'], [.36, 7.3, 'gold']], 8); let y = 7.26; for (let i = 0; i < 6; i++) { const r = .86 - i * .1; mast.prism([[r * .42, y], [r, y + .07, 'night'], [r, y + .17, 'gold'], [r * .42, y + .24, 'night'], [r * .42, y + .36, 'bronze']], 8); y += .34; } mast.prism([[.2, y - .06], [.32, y + .12, 'gold'], [.16, y + .32, 'gold'], [.1, y + .5, 'gold']], 8);
        for (const q of [0, PI / 2]) mast.at(0, y + .3, 0, () => mast.plate('gold', [[-.1, 0], [-.42, .2], [-.5, .62], [-.3, .42], [-.14, .5], [-.1, 1.0], [0, 1.7], [.1, 1.0], [.14, .5], [.3, .42], [.5, .62], [.42, .2], [.1, 0]], -.06, .06), { ry: q });
        mast.around(4, () => { mast.box('gold', -.1, 3.76, .5, .1, 4.44, .7, .04); mast.box('gold', -.08, 3.5, .34, .08, 3.84, .58, .04); mast.box('gold', -.06, 3.3, .22, .06, 3.56, .42, .03); }, PI / 4); });
      const r = kit(); r.around(8, i => r.at(0, 0, 2.0, () => { r.box('night', -.3, -.56, -.07, .3, .56, .07, .03, { front: 'night:bolt:gold:violetglow', back: 'night:bolt:gold:violetglow' }); r.box('gold', -.34, .52, -.1, .34, .64, .1, .02); r.box('gold', -.34, -.64, -.1, .34, -.52, .1, .02); }, { rx: -.1 })); const ring = r.done({ floor: -9 }); ring.position.set(0, 8.1, Z);
      return { base: base.done(), legs: legs.done(), body: mast.done(), moving: [ring], seat: seat('night', 'violetglow'), eye: [0, 3.34, Z, 1.35], lines: ['violetglow', 'bolt'],
        run(t, p, { flash = 0, lit = 1 } = {}) { ring.rotation.y = -t * (.35 + p * .5); ring.position.y = 8.1 + .08 * Math.sin(t * 1.3); ring.children.forEach(() => 0); Kit.shine('violetglow', lit * clamp(.28 + .2 * p + .12 * Math.sin(t * 4) + flash * 1.4, 0, 2)); } };
    },
    // 养剑木：老树腹里养着一团暖光，两条根把剑坯托住
    wood() {
      const base = kit(), k = kit(), Z = -.5; terrace(base, 'mossy', 'sunglow', { posts: false });
      const tree = S.terrain(set => {
        const trunk = (x, y, z) => set(x, y, z, 'jungle_log'); for (let y = 0; y < 6; y++) for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) if (!(z === 1 && x === 0 && y > 0 && y < 3) && !(y === 5 && Math.abs(x) + Math.abs(z) === 2)) trunk(x, y, z);
        for (const [x, z, h] of [[-2, 0, 2], [2, 0, 1], [0, -2, 2], [-2, 1, 1], [2, -1, 2], [-1, 2, 1], [1, 2, 1], [-3, 0, 1], [3, -1, 1], [0, -3, 1]]) for (let y = 0; y < h; y++) trunk(x, y, z);
        for (const [x, y, z] of [[-2, 5, 0], [-3, 6, 0], [2, 5, 0], [3, 6, 1], [0, 5, 2], [0, 6, -2]]) trunk(x, y, z);
        for (let x = -5; x <= 5; x++) for (let z = -4; z <= 4; z++) for (let y = 6; y < 11; y++) { const d = Math.hypot(x / 1.15, z * 1.05, (y - 7.1) * (y > 7 ? 1.22 : 2.4)) + noise(x, y, z) * .9; if (d < 4.3) set(x, y, z, noise(x * 2 + 3, z, y) > .84 ? 'cherry_leaves' : y > 7 || noise(x, z, y + 4) > .6 ? 'oak_leaves' : 'jungle_leaves'); }
        for (const [x, z, l] of [[-4, 1, 1], [-3, 2, 2], [3, 2, 1], [4, 0, 2], [-4, -1, 1], [3, -2, 1]]) for (let y = 0; y < l; y++) set(x, 6 - y, z, 'jungle_leaves');
      }); tree.scale.setScalar(.8); tree.position.set(-.4, TOP, Z - .4);
      // 树腹的铜箍和玉牌
      tray(k, 'bronze', -1.34, Z - 1.34, 1.34, Z + 1.34, 3.05, 3.4, .16, { side: 'bronze:fret:gold' }); k.box('gold', -.42, 2.98, Z + 1.3, .42, 3.56, Z + 1.44, .05); k.box('jade', -.28, 3.08, Z + 1.4, .28, 3.46, Z + 1.5, .05);
      for (const s of [-1, 1]) { for (const [a, b, m] of [[[1.25, .5, .9], [1.75, 1.0, 1.5], .2], [[1.75, 1.0, 1.5], [1.95, 1.35, 2.3], .17], [[1.95, 1.35, 2.3], [1.55, 1.18, 3.0], .13]]) limb(k, 'bark:bark', [s * a[0], a[1], a[2]], [s * b[0], b[1], b[2]], m); for (const [x, y, z, r] of [[1.9, 1.5, 2.0, .3], [1.98, 1.5, 2.5, -.5]]) k.at(s * x, y, z, () => k.plate('jade', [[0, 0], [.16, .16], [.1, .42], [0, .54], [-.1, .42], [-.16, .16]], -.03, .03), { ry: s * .9, rz: -s * (.5 + r) }); }
      const a = kit(); a.prism([[1.34, TOP], [1.3, .78, 'bark:bark'], [1.34, .9, 'bark:bark']], 10); a.disc('sand:dial:bark', 1.34, .9, 10); a.at(0, 0, 0, () => 0); const stump = a.done(); stump.scale.set(1.12, 1, .62);
      return { base: base.done(), tree, body: k.done(), moving: [], seat: stump, eye: [0, 2.05, Z + .62, 1.7], run() {} };
    },
    // 悬瀑璧：一面青玉大璧从崖里伸出来，瀑布推着它转，璧缘正好磨到剑刃
    fall() {
      const base = kit(), k = kit(); terrace(base, 'slate', 'jade', { posts: false });
      const hill = S.terrain(set => { const pick = (x, y, z) => ['stone', 'andesite', 'stone', 'mossy_cobblestone', 'tuff'][Math.floor(noise(x, y, z) * 5)], top = ['.3554320', '24666652', '35677664', '24667753', '13555432'].map(r => [...r].map(c => +c || 0)); top.forEach((row, i) => row.forEach((h, j) => { const x = j - 4, z = i - 3; for (let y = 0; y < h; y++) if (!(z === 1 && Math.abs(x) < 2 && y > 3)) set(x, y, z, y === h - 1 ? (h > 5 ? 'grass' : 'moss_block') : pick(x, y, z)); })); for (const [x, y, z, n] of [[-2, 5, -2, 2], [2, 6, -2, 1]]) { for (let i = 0; i <= n; i++) set(x, y + i, z, 'oak_log_'); for (let a = -2; a <= 2; a++) for (let b = -2; b <= 2; b++) for (let c = 0; c < 3; c++) if (Math.hypot(a, b, (c - .6) * 1.5) + noise(a + x, b, c) * .8 < 2.1) set(x + a, y + n + c, z + b, n > 1 ? 'oak_leaves' : 'cherry_leaves'); } for (const [x, y, z] of [[-4, 2, 1], [3, 3, 1], [-3, 3, 1], [3, 4, 0], [2, 5, 0], [-3, 5, -1]]) set(x, y, z, 'oak_leaves'); }); hill.scale.setScalar(.84); hill.position.set(0, TOP, -.2);
      const w = kit(), Y = 2.95; w.at(0, 0, 0, () => { w.prism([[.52, -.34], [1.94, -.34, null], [2.02, -.24, 'jade'], [2.02, .24, 'jade:fret:jade'], [1.94, .34, 'jade']], 28); w.disc('jade:bi', 1.94, .34, 28); w.at(0, 0, 0, () => w.disc('jade:bi', 1.94, .34, 28), { rx: PI }); w.hoop(.4, .7, .32, .44, { n: 8, face: 'gold' }); w.prism([[0, -1.6], [.3, -1.6, 'bronze'], [.3, .5, 'bronze'], [.18, .64, 'gold'], [0, .64, 'gold']], 8); }, { rx: PI / 2 }); const wheel = w.done({ floor: -9 }); wheel.position.set(0, Y, WORK);
      // 崖壁上的铜座，咬住璧轴
      k.at(0, Y, 1.5, () => { k.prism([[.5, -.5], [.95, -.5, 'bronze'], [.95, .1, 'bronze:fret:gold'], [.62, .34, 'gold'], [0, .34, 'bronze']], 8); }, { rx: PI / 2 }); k.box('bronze', -.95, 5.16, .2, .95, 5.3, 2.5, .04); for (const s of [-1, 1]) k.box('bronze', s * .95 - .1, 5.16, .2, s * .95 + .1, 5.62, 2.5, .04, { side: 'bronze:fret:gold' }); k.box('gold', -1.1, 5.1, 2.42, 1.1, 5.34, 2.58, .03);
      return { base: base.done(), body: k.done(), hill, moving: [wheel], seat: seat('slate', 'jade'), eye: [0, Y, WORK + .56, 1], run(t) { wheel.rotation.z = -t * 1.5; } };
    },
    // 鸣晶钟：黑漆钟架，上排七枚小晶钟，下排四口大的；撞木敲当中那面磬
    crystal() {
      const base = kit(), k = kit(), Z = .1; terrace(base, 'lacquer', 'violetglow');
      for (const s of [-1, 1]) { box(k, 'lacquer', s * 2.85, TOP, Z, 1.1, .36, 1.7, .07, { side: 'lacquer:edged:gold' }); box(k, 'gold', s * 2.85, TOP + .34, Z, .94, .1, 1.4, .03); k.loft('lacquer', [s * 2.85, Z, .3, .34, TOP + .42], [s * 2.85, Z, .24, .28, 5.9], { side: 'lacquer:bolt:gold:violetglow' }); for (const y of [3.3, 5.5]) box(k, 'gold', s * 2.85, y, Z, .78, .12, .86, .03); }
      for (const [y, w, h] of [[5.72, 3.5, .56], [3.5, 2.75, .46]]) { k.box('lacquer', -w, y, Z - .26, w, y + h, Z + .26, .05, { side: 'lacquer:ruyi:gold' }); } for (const s of [-1, 1]) { k.box('gold', s * 3.66 - .28, 5.64, Z - .34, s * 3.66 + .28, 6.36, Z + .34, .08); k.box('gold', s * 3.9 - .2, 6.3, Z - .14, s * 3.9 + .2, 6.72, Z + .14, .06); k.box('gold', s * 4.06 - .14, 6.66, Z - .1, s * 4.06 + .1, 6.98, Z + .1, .04); } k.box('gold', -2.3, 6.28, Z - .16, 2.3, 6.38, Z + .16, .03); k.at(0, 6.36, Z, () => { shard(k, [[0, 0, 0, .3, 1.15], [-.34, 0, 0, .2, .7, .3], [.34, 0, 0, .2, .7, -.3], [0, 0, .2, .14, .5, 0, .35]], 'violet:facet'); });
      shard(k, [[-3.2, .5, 1.5, .34, 1.5, .24, .1], [-2.75, .5, 1.9, .24, .95, .04, .24], [-3.45, .5, 2.1, .2, .7, .4, .2], [3.25, .5, 1.3, .38, 1.8, -.22, .08], [2.8, .5, 1.8, .26, 1.05, -.05, .24], [3.5, .5, 1.95, .18, .66, -.42, .2], [-1.9, .5, -1.6, .3, 1.5, .1], [1.7, .5, -1.7, .34, 1.9, -.12]], 'violet:facet');
      const chimes = [], bell = (x, y, r, h, n) => { const c = kit(); c.box('gold', -.05, -.3, -.05, .05, 0, .05, .01); c.at(0, -.3, 0, () => { c.prism([[r * .74, -.1], [r * .7, 0, 'gold'], [0, 0, 'gold']], 8); c.prism([[r * 1.08, -h], [r * .76, -.1, 'violet:studs:violet']], 8); c.prism([[r * .9, -h + .02], [r * 1.14, -h - .04, 'gold'], [r * 1.1, -h + .1, 'gold']], 8); }, { s: [1, 1, .74] }); const g = c.done({ floor: -99 }); g.position.set(x, y, Z); const light = S.halo(0xc77bff, r * 3.4); light.position.y = -h - .3; g.add(light); g.light = light; chimes.push(g); };
      for (let i = 0; i < 7; i++) bell((i - 3) * .74, 5.72, .25 - i * .013, .78 - i * .05, i); for (const x of [-2.0, -1.22, 1.22, 2.0]) bell(x, 3.5, x < 0 ? .36 : .31, x < 0 ? 1.25 : 1.05);
      const g = kit(); g.at(0, 0, 0, () => { g.hoop(.5, .66, -.1, .1, { n: 12, face: 'gold', rim: 'lacquer:fret:gold' }); }, { rx: PI / 2 }); g.box('gold', -.05, .62, -.05, .05, .95, .05, .01); const gong = g.done({ floor: -9 }); gong.position.set(0, 2.56, Z); chimes.push(gong);
      return { base: base.done(), body: k.done(), moving: chimes, seat: seat('lacquer', 'violetglow'), eye: [0, 2.56, Z, 1.35], lines: ['violetglow'], run(t, p) { chimes.forEach((g, i) => { const s = loop(t * (.8 + p * .6), 3.4, i * .28), a = Math.exp(-s * 1.5); g.rotation.x = .24 * a * Math.sin(s * 9); g.light?.set(a * .8 * (.4 + p * .6)); }); Kit.shine('violetglow', .75); } };
    },
    // 聚阳仪：汉白玉须弥座上一架浑仪，三道环转着，当中悬着一轮小日头
    sun() {
      const Y = 4.15, Z = -.3, base = kit(), k = kit(); terrace(base, 'marble', 'sunglow');
      k.at(0, 0, Z, () => { k.prism([[2.0, TOP], [2.0, .7, 'marble'], [1.8, .78, 'gold'], [1.66, .98, 'marble:fret:gold'], [1.8, 1.16, 'marble'], [1.9, 1.3, 'marble'], [0, 1.3, 'marble']], 8); k.disc('marble:dial:gold', 1.72, 1.31, 24); k.prism([[.6, 1.3], [.34, 1.5, 'bronze'], [.3, 1.72, 'gold'], [.16, 1.86, 'bronze'], [0, 1.9, 'bronze']], 8);
        k.around(4, () => { box(k, 'marble', 0, TOP, 2.5, .8, .34, .8, .06); box(k, 'gold', 0, .82, 2.5, .66, .08, .66, .02); k.loft('bronze', [0, 2.5, .24, .24, .88], [0, 2.5, .19, .19, Y - .24], { side: 'bronze:ruyi:gold' }); box(k, 'gold', 0, Y - .34, 2.5, .56, .2, .56, .05); k.box('gold', -.16, Y + .1, 2.5, .16, Y + .42, 2.96, .06); k.box('gold', -.09, Y + .36, 2.62, .09, Y + .7, 2.78, .04); }, PI / 4);
        k.at(0, Y, 0, () => { k.hoop(2.3, 2.78, -.13, .13, { n: 32, face: 'bronze:ticks:gold', rim: 'bronze:ticks:gold' }); k.at(0, 0, 0, () => k.hoop(2.28, 2.5, -.14, .14, { n: 32, face: 'bronze', rim: 'bronze:ticks:gold' }), { rx: PI / 2 }); k.at(0, 0, 0, () => k.hoop(2.3, 2.48, -.11, .11, { n: 32, face: 'bronze', rim: 'bronze:ticks:gold' }), { rz: PI / 2 }); k.box('gold', -.2, 2.44, -.2, .2, 2.72, .2, .05); k.prism([[.1, 2.7], [.18, 2.84, 'gold'], [0, 3.4, 'gold']], 4); }); });
      const rings = [[2.12, .12], [1.78, .1], [1.44, .09]].map(([r, w], i) => { const q = kit(); q.hoop(r - .17, r, -w, w, { n: 28, face: i === 1 ? 'bronze' : 'gold', rim: i === 1 ? 'bronze:ticks:gold' : 'gold' }); for (let a = 0; a < 2; a++) q.at(0, 0, 0, () => q.box('gold', -.1, -w - .05, r - .22, .1, w + .05, r + .06, .03), { ry: a * PI }); const g = q.done({ floor: -9 }); g.position.set(0, Y, Z); return g; });
      const orb = new T.Group(), core = S.swarm(60, { colors: [0xffe9a8, 0xffcf57, 0xffb02e, 0xfff6d8], glow: true }, (i, t) => { const y = 1 - 2 * (i + .5) / 60, r = Math.sqrt(1 - y * y), a = i * 2.39996 + t * .5, s = .2 + .06 * Math.sin(t * 3 + i * 1.7); return [Math.cos(a) * r * .46, y * .46, Math.sin(a) * r * .46, s, s, s]; }); orb.add(core); orb.position.set(0, Y, Z);
      return { base: base.done(), body: k.done(), moving: [...rings, orb], seat: seat('marble', 'sunglow'), eye: [0, 1.9, Z, .01], lines: ['sunglow'], hideEye: true, run(t) { core.run(t); rings[0].rotation.set(1.1, t * .5, 0, 'YXZ'); rings[1].rotation.set(.5, -t * .7 + 1, 0, 'YXZ'); rings[2].rotation.set(1.4, t * .9 + 2, .3, 'YXZ'); } };
    },
  };
  // 两点之间一截方枝
  const P = new T.Vector3(), Q = new T.Vector3(), M = new T.Matrix4(), E = new T.Euler();
  function limb(k, m, a, b, r) { P.fromArray(a); Q.fromArray(b); const l = P.distanceTo(Q); M.lookAt(Q, P, new T.Vector3(0, 1, 0)); E.setFromRotationMatrix(M, 'YXZ'); k.at(...a, () => k.box(m, -r, -r, -.05, r, r, l + .05, .05), { rx: E.x, ry: E.y, rz: E.z }); }

  function build(kind, { bare = false } = {}) {
    const root = new T.Group(), m = MAKE[kind](), heart = eye(KINDS[kind].color), [x, y, z, size] = m.eye; heart.position.set(x, y, z); heart.scale.setScalar(size); heart.visible = !bare; m.seat.position.set(0, 0, WORK);
    const parts = {}; for (const [name, o] of Object.entries({ base: m.base, shell: m.shell, legs: m.legs, hill: m.hill, tree: m.tree, body: m.body, seat: m.seat, heart, ...m.moving })) if (o) { const h = parts[name] = new T.Group(); h.add(o); root.add(h); }
    const d = { root, kind, heart, parts, eye: m.eye, lips: m.lips, run(t, p = .4, more = {}) { m.run(t, p, more); heart.charge(heart.visible && !m.hideEye ? more.charge ?? 1 : 0, t); } }; d.run(0, .3); return d;
  }

  // ---------------------------------------------------------------- 水、火、云
  const WATER = [0xcfeef4, 0x9fd6e8, 0xffffff, 0x86c4de, 0x6bb4d6];
  // 水帘：顺着路线铺一条带子，水纹往下流，两边和落点起白沫
  function ribbon(path, width, { speed = 1.6, foam = .22 } = {}) {
    const curve = new T.CatmullRomCurve3(path.map(p => new T.Vector3(...p)), false, 'centripetal'), n = Math.max(8, path.length * 5), cols = [-.5, -.5 + foam * .5, 0, .5 - foam * .5, .5], p = [], u = [], c = [], index = [], pts = Array.from({ length: n + 1 }, (_, i) => curve.getPoint(i / n)); let run = 0;
    pts.forEach((q, i) => { if (i) run += q.distanceTo(pts[i - 1]); const w = Array.isArray(width) ? mix(width[0], width[1], i / n) : width; cols.forEach((k, j) => { p.push(q.x + k * w, q.y, q.z + (Math.abs(k) < .3 ? .05 : 0)); u.push(k * w, -run); const l = j === 0 || j === 4 ? 2.4 : j === 2 ? 1.15 : 1.35; const e = i / n > .86 ? mix(l, 2.6, (i / n - .86) / .14) : l; c.push(e, e, e); }); if (i) for (let j = 0; j < 4; j++) { const a = (i - 1) * 5 + j; index.push(a, a + 5, a + 1, a + 1, a + 5, a + 6); } });
    const g = new T.BufferGeometry(); g.setAttribute('position', new T.Float32BufferAttribute(p, 3)); g.setAttribute('uv', new T.Float32BufferAttribute(u, 2)); g.setAttribute('color', new T.Float32BufferAttribute(c, 3)); g.setIndex(index); g.computeVertexNormals(); const map = S.maps.water.clone(); map.needsUpdate = map.own = true;
    const o = new T.Mesh(g, new T.MeshLambertMaterial({ map, vertexColors: true, transparent: true, opacity: .9, side: T.DoubleSide, emissive: 0x2b5f7c, emissiveIntensity: .35 })); o.frustumCulled = false;
    o.run = (t, a = 0, b = 1) => { map.offset.y = Math.floor(t * speed * 16) / 16 % 1; const s = Math.floor(clamp(a) * n), e = Math.ceil(clamp(b) * n); o.visible = e > s; g.setDrawRange(s * 24, (e - s) * 24); }; return o;
  }
  // 火：一根根方柱，根白、腰黄、梢红，高低自己跳
  function flames(n, spot, { h = 1.2, w = .24 } = {}) {
    return S.swarm(n * 4, { colors: [0xfff0b8, 0xffc54a, 0xff8a24, 0xd93c10], glow: true }, (i, t, p) => { const c = i >> 2, l = i & 3, [x, y, z, k = 1] = spot(c), tall = h * k * (.35 + .65 * p) * (.5 + .5 * Math.abs(Math.sin(t * (3 + noise(c, 1) * 3) + c * 2.1)) * (.6 + noise(c, 3) * .6)), s = w * (1 - l * .2) * (.8 + noise(c, 4) * .5), q = tall / 4; return [x + Math.sin(t * 4 + c) * .03 * l, y + q * (l + .5), z, s, q * 1.04, s]; });
  }
  const bits = (n, colors, glow, place) => S.swarm(n, { colors, glow }, place);

  const WEATHER = {
    fire() {
      const g = new T.Group(), Z = -1, top = flames(70, c => [(noise(c, 1) - .5) * 4.2, 4.3, Z + (noise(c, 2) - .5) * 2.7, 1.25 - Math.abs(noise(c, 1) - .5) * 1.3], { h: 1.55, w: .34 }), pit = flames(44, c => [(noise(c, 5) - .5) * 4, .55, Z + (noise(c, 6) - .5) * 2.8, 1], { h: 1.0, w: .28 }), groove = flames(40, c => { const s = c % 2 ? 1 : -1; return c < 14 ? [(noise(c, 7) - .5) * .8, .55, mix(.8, 2.3, noise(c, 8)), .8] : [s * mix(.2, 1.5, noise(c, 7)), .55, 3 + (noise(c, 9) > .5 ? .74 : -.74), 1.1]; }, { h: .8, w: .16 });
      const sparks = bits(50, [0xffe2a0, 0xff9a3d, 0xff6a1f], true, (i, t, p) => { const k = loop(t * (.25 + noise(i) * .3) + noise(i, 2), 1), s = .1 * (1 - k); return [(noise(i, 1) - .5) * 4.4 + Math.sin(t * 2 + i) * .25, 4.6 + k * 3.6, Z + (noise(i, 3) - .5) * 2.6, s, s, s]; }), heat = S.halo(0xff8a2e, 5); heat.position.set(0, 1.3, 2.4); g.add(top, pit, groove, sparks, heat);
      g.run = (t, p) => { top.run(t, p); pit.run(t, p); groove.run(t, Math.max(.02, (p - .3) * 1.4)); sparks.run(t, Math.max(.2, p)); heat.set(p * .32); }; return g;
    },
    ice() {
      const g = new T.Group(), Y = 3.95, wind = bits(150, [0xffffff, 0xd8f0ff, 0xbfe6ff], true, (i, t, p) => { const k = loop(t * (.45 + noise(i) * .35) * (.5 + p * .8) + noise(i, 2), 1), a = noise(i, 1) * TAU + k * 2.4, r = .5 + Math.sqrt(noise(i, 3)) * 1.6, w = k < .5 ? mix(1, .32, ease(k * 2)) : mix(.32, .7, (k - .5) * 2), y = k < .5 ? mix(Y, 1.6, ease(k * 2)) : mix(1.6, 1, (k - .5) * 2), s = (.035 + .045 * noise(i, 5)) * (.6 + p * .5); return [Math.sin(a) * r * w, y + Math.cos(a) * r * w, k * (2.4 + p * 3.8), s, s, s * (1 + p * 2.6)]; });
      const rime = S.swarm(130, { colors: [0xffffff, 0xe3f4ff, 0xc9e8fb] }, (i, t, p) => { const x = (noise(i, 1) - .5) * 6.6, z = .4 + noise(i, 2) * 3.7, k = clamp((p * 1.5 - Math.hypot(x * .7, z - 1.4) / 5) * 2), s = (.1 + .26 * noise(i, 3) ** 2) * k; return s > .02 && (Math.abs(x) > 1.7 || z < 2.1) ? [x, .5 + s * .1, z, s, s * .3, s] : null; }), cold = S.halo(0x9fdcff, 5.5); cold.position.set(0, Y, .2); g.add(wind, rime, cold);
      g.run = (t, p) => { wind.run(t, p); rime.run(t, p); cold.set(p * .26); }; return g;
    },
    tide() {
      // 三只斗各有一道水：平时细细一线，翻下来时整片砸出去
      const g = new T.Group(), lips = [[2.41, 1.9], [3.86, .69], [5.31, -.7]], land = [[1.1, 2.9], [2.2, 1.4], [3.65, .2]], thin = [], big = [];
      [0, 1, 2].forEach(i => { const [y, z] = lips[i], [b, e] = land[i], a = ribbon([[0, y, z], [0, y - .18, z + .16], [0, mix(y, b, .55), mix(z, e, .7)], [0, b, e]], [.3, .36]), c = ribbon(i ? [[0, y + .5, z - .5], [0, y + .32, z + .1], [0, mix(y, b, .5), mix(z, e, .8)], [0, b, e + .1]] : [[0, y + .5, z - .5], [0, y + .34, z + .1], [0, 1.9, 2.75], [0, 1.0, 3.0]], i === 0 ? [2.2, 2.7] : [1.9 - i * .2, 2.2 - i * .2], { speed: 3 }); thin.push(a); big.push(c); g.add(a, c); });
      const splash = [0, 1, 2].map(n => bits(54, [0xffffff, 0xcdeffa, 0x8fd2ea], false, (i, k) => { const a = noise(i, 1, n) * TAU, r = k * 2.2 * (.3 + noise(i, 2)), s = .2 * (1 - k) * (.6 + noise(i, 5)); return [(noise(i, 6) - .5) * 2.4 + Math.cos(a) * r, 1 + k * 4.2 * (.3 + noise(i, 3)) - 5 * k * k, 3 + Math.sin(a) * r, s, s, s]; })), wet = bits(90, [0x9fd6e8, 0xcfeef4, 0x7cc2dd], false, (i, t, p) => { const a = noise(i, 1) * TAU, q = 1 + noise(i, 2) * 1.1, x = Math.cos(a) * q * 1.55, z = 3 + Math.sin(a) * q * .82, s = .24 * p * noise(i, 3); return z > 4.1 ? null : [x, .51, z, s, .03, s]; }), mist = bits(24, [0xffffff], false, (i, t) => { const k = loop(t * .4 + noise(i, 2), 1), s = .16 * Math.sin(k * 3.1); return [(noise(i, 1) - .5) * .9, 1 + k * .5, 2.9 + (noise(i, 4) - .5) * .7, s, s, s]; }); g.add(...splash, wet, mist);
      g.run = (t, p, { surge = -1 } = {}) => { const s = surge; thin.forEach(r => r.run(t)); mist.run(t); big.forEach((r, i) => { const n = 2 - i, at = .1 + n * .2, a = span(s, at + .17, at + .33), b = span(s, at + .05, at + .15); r.run(t, s < 0 ? 0 : a, s < 0 ? 0 : b); }); splash.forEach((h, n) => { const k = (s - .18 - n * .2) / .34; h.visible = s >= 0 && k > 0 && k < 1; if (h.visible) h.run(k); }); wet.run(t, clamp(p * 1.2 - .3)); }; return g;
    },
    storm() {
      const g = new T.Group(), cloud = S.swarm(84, { colors: [0x5d4e7c, 0x4a3e68, 0x756596, 0x3b3156, 0x8d7cae], cast: true }, (i, t, p) => { const k = clamp(p * 1.4 - noise(i) * .4), a = noise(i, 2) * TAU + t * (.16 + .08 * noise(i, 7)), r = Math.sqrt(noise(i, 1)) * 4.2 * (.5 + .5 * p), low = Math.round((noise(i, 3) * 2.2 - r * .1) * 2) / 2; return [Math.sin(a) * r, 11.8 + low + r * .12, 3 + Math.cos(a) * r, (1.4 + noise(i, 4) * 1.8) * k, (.5 + noise(i, 5) * .5) * k, (1.4 + noise(i, 6) * 1.6) * k, 0]; });
      const crackle = bits(30, [0xe6d6ff, 0xb9a0ff], true, (i, t, p) => { const n = Math.floor(t * 9 + i * .37); if (noise(n, i) >= p * .55) return null; const a = noise(n, i, 2) * TAU, r = .4 + noise(n, i, 3) * 1.5; return [Math.sin(a) * r, 6.8 + noise(n, i, 4) * 2.6, 3 + Math.cos(a) * r, .05, .06 + noise(n, i, 5) * .36, .05]; }), flash = S.halo(0xd9c6ff, 6.5), crown = S.halo(0xd9c6ff, 6.5); flash.position.set(0, 1.3, 3); crown.position.set(0, 10.6, 3); g.add(cloud, crackle, flash, crown);
      const bolts = []; g.bolt = (at, big) => { const add = (a, b, d) => { const l = S.lightning(a, b); g.add(l); bolts.push([l, at + d]); }; for (const dx of big ? [-1.5, .2, 1.6] : [(bolts.length % 3 - 1) * 1.2]) add([dx, 12.4, 2.4], [0, 11.1, 3], 0); for (const dx of big ? [-.35, 0, .35] : [0]) add([dx * .3, 3.1, 3], [dx * 1.6, 1.05, 3], .07); if (big) for (let i = 0; i < 4; i++) { const a = i * PI / 2 + .78; add([Math.sin(a) * 3.0, 6.8, 3 + Math.cos(a) * 3.0], [0, 9.2, 3], .03); } };
      g.run = (t, p) => { cloud.run(t, p); crackle.run(t, p); let f = 0; bolts.forEach(([b, at]) => { b.strike(t, at); const k = t - at; if (k > 0 && k < .6) f = Math.max(f, 1 - k / .6); }); flash.set(f * .9); crown.set(f * .7); g.flash = f; }; g.flash = 0; return g;
    },
    wood() {
      const g = new T.Group(), motes = bits(60, [0xffe9a0, 0xffc45a, 0xd9ff8a], true, (i, t) => { const k = loop(t * .2 + noise(i, 2), 1), a = noise(i, 1) * TAU + k * 4, r = (1 - k) * 1.0 + .25, s = .1 * Math.sin(k * 3.14); return [Math.sin(a) * r, mix(2.1, 1.1, k) + Math.sin(k * 3.1) * .9, mix(.3, 3, k) + Math.cos(a) * r * .4, s, s, s]; }), glow = S.halo(0xffc46a, 3.8), petals = bits(26, [0xf9d0dd, 0xefb0c6], false, (i, t) => { const k = loop(t * .1 + noise(i, 2), 1); return [(noise(i, 1) - .5) * 7 + Math.sin(t + i) * .5, 5.4 - k * 5, -.2 + (noise(i, 3) - .5) * 6, .12, .03, .12, t + i]; }); glow.position.set(0, 2.05, .6); g.add(motes, glow, petals);
      g.run = (t, p) => { motes.run(t); petals.run(t); glow.set(.5 + .14 * Math.sin(t * 2) + p * .12); }; return g;
    },
    fall() {
      const g = new T.Group(), up = ribbon([[0, 5.9, -.9], [0, 5.5, .1], [0, 5.42, 1.4], [0, 5.3, 2.6], [.3, 5.05, 2.95]], 1.7), R = 2.1, rim = [.1, .45, .8, 1.15, 1.5].map(a => [Math.sin(a) * R + .05, 2.95 + Math.cos(a) * R, 3]), down = ribbon([...rim, [2.3, 2.2, 3], [2.35, 1.2, 3], [2.38, .55, 3]], [.9, 1.0]); down.rotation.set(0, 0, 0);
      // 贴着璧缘下去的水要立着铺，单独算一条侧着的带子
      const p = down.geometry.attributes.position; for (let i = 0; i < p.count; i++) { const k = (i % 5 - 2) / 2, q = Math.floor(i / 5) * 5 + 2; if (i % 5 !== 2) { p.setXYZ(i, p.getX(q), p.getY(q), 3 + k * .48); } } p.needsUpdate = true; down.geometry.computeVertexNormals();
      const mist = S.swarm(40, { colors: [0xffffff, 0xe4f6f6], opacity: .6 }, (i, t) => { const k = loop(t * .3 + noise(i, 2), 1), s = (.14 + k * .36) * Math.sin(k * 3.1); return [2.3 + (noise(i, 1) - .5) * 1.6, .5 + k * 1.1, 3 + (noise(i, 4) - .5) * 1.8, s, s * .6, s]; }), sparks = bits(34, [0xfff0c0, 0xffc45a], true, (i, t) => { const k = loop(t * 1.5 + noise(i, 2), 1), s = .07 * (1 - k); return [-.3 - k * (1 + noise(i, 1) * 1.4), 1.12 + k * (1 + noise(i, 3)) - 1.5 * k * k, 3 + (noise(i, 4) - .5) * k, s, s, s]; });
      g.add(up, down, mist, sparks); g.run = t => { up.run(t); down.run(t); mist.run(t); sparks.run(t); }; return g;
    },
    crystal() {
      const g = new T.Group(), rings = S.swarm(96, { colors: [0xf0a8ff, 0xd58bff], glow: true, opacity: .8, add: true }, (i, t, p) => { const n = i >> 5, a = (i & 31) / 32 * TAU, k = loop(t * (.3 + p * .25) + n / 3, 1), r = mix(.6, 1.5, k), s = .1 * (1 - k * .8); return [Math.cos(a) * r, mix(2.56, 1.3, k) + Math.sin(a) * r, mix(.3, 3.2, k), s, s, s]; }), dust = bits(40, [0xf6c9ff, 0xb78bff], true, (i, t) => { const s = .08 * (.5 + .5 * Math.sin(t * 1.6 + i)); return [(noise(i, 1) - .5) * 6.6, .6 + loop(noise(i, 2) + t * .05, 1) * 6, .4 + (noise(i, 3) - .5) * 4, s, s, s]; }); g.add(rings, dust); g.run = (t, p) => { rings.run(t, p); dust.run(t); }; return g;
    },
    sun() {
      const g = new T.Group(), Y = 4.15, rays = [[-.5, .3], [.1, .5], [.6, .26]].map(([x, w]) => { const b = S.beam(0xffdf90, w); g.add(b); return [b, x]; }), ray = S.beam(0xffe9a8, .16), hot = S.halo(0xffe2a0, 2.4), core = S.halo(0xffc94d, 4.6), motes = bits(36, [0xfff0c0, 0xffd978], true, (i, t) => { const k = loop(t * .5 + noise(i, 2), 1), a = noise(i, 1) * TAU, r = .5 * (1 - k); return [Math.cos(a) * r, mix(Y, 1, k), mix(-.3, 3, k) + Math.sin(a) * r, .06, .06, .06]; }); hot.position.set(0, 1.05, 3); core.position.set(0, Y, -.3); g.add(ray, hot, core, motes);
      g.run = (t, p) => { rays.forEach(([b, x], i) => { b.set([x * 2 - 2.6, 10.4, -3], [x * .4, Y + .2, -.3], .1 + .04 * Math.sin(t * 2 + i)); }); ray.set([0, Y, -.2], [0, 1, 3], .6 + p * .2); hot.set(.6 + .2 * Math.sin(t * 5)); core.set(.62); motes.run(t); }; return g;
    },
  };
  const weather = kind => WEATHER[kind]();
  // 小图用：设备连着它的天气
  function whole(kind) { const d = build(kind), w = weather(kind), g = new T.Group(); g.add(d.root, w); if (kind === 'storm') for (let a = .6; a < 40; a += 1.9) w.bolt(a, Math.round(a * 10) % 3 === 0); return { root: g, run(t, p) { const surge = kind === 'tide' ? loop(t, 3) / 1.9 : -1; w.run(t, p, { surge: surge < 1 ? surge : -1 }); d.run(t, p, { flash: w.flash ?? 0, ...(kind === 'tide' ? { surge: surge < 1 ? surge : -1 } : {}) }); } }; }
  // 还没装设备的空阵台
  function empty() { const k = kit(); terrace(k, 'slate', 'silver', { trim: 'silver' }); return k.done(); }

  // ---------------------------------------------------------------- 物流用的三样
  // 乾坤阵：照游戏里成型的样子，四根玉顶石柱、一圈横梁、当中悬着收货的斗
  function vault() {
    const k = kit(); k.box('slate', -4, 0, -4, 4, .2, 4, .05, { side: 'slate:tiles' }); k.box('slate', -3.7, .2, -3.7, 3.7, .42, 3.7, .04, { side: 'slate:fret:jade', top: 'slate:floor:jade:jade' });
    for (const x of [-3, 3]) for (const z of [-3, 3]) k.at(x, 0, z, () => { box(k, 'marble', 0, .4, 0, 1.24, .3, 1.24, .06); k.prism([[.5, .7], [.5, 1.1, 'jade'], [.42, 1.16, 'gold'], [.4, 3.9, 'slate:edged:copper'], [.5, 3.98, 'copper'], [.52, 4.3, 'jade'], [.42, 4.5, 'jade'], [.3, 4.72, 'jade'], [0, 4.86, 'jade']], 8); for (const y of [2.0, 2.9]) k.prism([[.4, y], [.47, y, 'jade'], [.47, y + .14, 'jade'], [.4, y + .14, 'jade']], 8); });
    for (const r of [[-3, -3, 3, -3], [-3, 3, 3, 3], [-3, -3, -3, 3], [3, -3, 3, 3]]) { const h = r[1] === r[3]; k.box('jade', Math.min(r[0], r[2]) - (h ? -.4 : .16), 3.96, Math.min(r[1], r[3]) - (h ? .16 : -.4), Math.max(r[0], r[2]) + (h ? -.4 : .16), 4.2, Math.max(r[1], r[3]) + (h ? .16 : -.4), .05); k.box('copper', Math.min(r[0], r[2]) - (h ? -.4 : .1), 4.18, Math.min(r[1], r[3]) - (h ? .1 : -.4), Math.max(r[0], r[2]) + (h ? -.4 : .1), 4.28, Math.max(r[1], r[3]) + (h ? .1 : -.4), .03); }
    for (const [x, z] of [[-1.9, -1.9], [1.9, -1.9], [-1.9, 1.9], [1.9, 1.9]]) { box(k, 'slate', x, .42, z, 1, .8, 1, .05, { side: 'slate:edged:jade' }); box(k, 'jade', x, 1.2, z, .84, .1, .84, .03); } const b = kit(); b.prism([[.3, -.5], [.46, -.34, 'copper'], [.9, .1, 'jade'], [.98, .1, 'copper'], [.98, .26, 'copper'], [.8, .26, 'copper'], [.4, -.2, 'jade'], [0, -.24, 'jade']], 8); const bowl = b.done({ floor: -9 }), g = new T.Group(), light = S.halo(0x8ff0c8, 2.6); g.add(k.done(), bowl, light); light.position.y = 3.1;
    g.run = (t, hot = 0) => { bowl.position.y = 3.0 + .06 * Math.sin(t * 1.4); bowl.rotation.y = t * .3; light.set(.28 + hot * .6); }; g.run(0); return g;
  }
  // 候架：一方矮石墩，等着的坯子竖着浮在上头
  function rack(pal = 'slate') { const k = kit(); box(k, pal, 0, 0, 0, 1.3, .2, 1.3, .05); k.loft(pal, [0, 0, .44, .44, .2], [0, 0, .5, .5, .62], { side: pal + ':edged:gold' }); box(k, 'gold', 0, .6, 0, 1.12, .08, 1.12, .02); box(k, pal, 0, .66, 0, 1.0, .1, 1.0, .03, { top: pal + ':dial:jade' }); return k.done(); }
  // 路条：一条黄纸，按先后画几格颜色；走过一台，那格就盖上印
  function tag(route) {
    const c = document.createElement('canvas'), n = route.length; c.width = 12; c.height = 6 + n * 9; const x = c.getContext('2d'), g = new T.Group(), map = new T.CanvasTexture(c); map.magFilter = map.minFilter = T.NearestFilter; map.generateMipmaps = false; map.encoding = T.sRGBEncoding; let shown = -1;
    const paper = new T.Mesh(new T.PlaneGeometry(.42, .42 * c.height / 12), new T.MeshBasicMaterial({ map, side: T.DoubleSide })); paper.position.y = -.21 * c.height / 12; g.add(paper);
    g.stamp = done => { if (done === shown) return; shown = done; x.fillStyle = '#e9c65c'; x.fillRect(0, 0, 12, c.height); x.fillStyle = '#c99a2e'; x.fillRect(0, 0, 12, 1); x.fillRect(0, c.height - 1, 12, 1); x.fillRect(0, 0, 1, c.height); x.fillRect(11, 0, 1, c.height); route.forEach((k, i) => { const y = 3 + i * 9; x.fillStyle = '#' + KINDS[k].color.toString(16).padStart(6, '0'); x.fillRect(3, y, 6, 7); x.strokeStyle = '#4a2410'; x.lineWidth = 1; x.strokeRect(2.5, y - .5, 7, 8); if (i < done) { x.fillStyle = '#a3201a'; for (let q = 0; q < 6; q++) { x.fillRect(3 + q, y + q, 1, 1); x.fillRect(8 - q, y + q, 1, 1); x.fillRect(3 + q, y + q + 1, 1, 1); x.fillRect(8 - q, y + q + 1, 1, 1); } } }); map.needsUpdate = true; }; g.stamp(0); return g;
  }
  // 纸鹤：几张折起来的白纸，翅根有朱砂符纹，翅膀折两节
  let paper; // 纸鹤共用一张纸面
  function crane() {
    const g = new T.Group(), skin = paper ??= (() => { const p = Kit.pix(32, 32, 'paper', { seed: 9, grain: .03, lv: 3 }), q = p.pen(); q.line([[4, 6], [26, 6]]).line([[4, 10], [20, 10]]); p.ink(q, 'red', { v: 2, raise: false }); for (let y = 0; y < 32; y++) p.add(31, y, -1); return Kit.texture(p.canvas()); })(), white = new T.MeshLambertMaterial({ map: skin, side: T.DoubleSide, emissive: 0xffffff, emissiveMap: skin, emissiveIntensity: .24 }), red = new T.MeshLambertMaterial({ color: 0xb3261c, side: T.DoubleSide, emissive: 0x5a0c08 });
    const sheet = (m, ...faces) => { const p = [], u = [], n = new T.BufferGeometry(); for (const f of faces) for (let i = 2; i < f.length; i++) for (const q of [f[0], f[i - 1], f[i]]) { p.push(q[0], q[1], q[2]); u.push(clamp(q[3] ?? (q[0] + q[2]) * .5 + .5), clamp(q[4] ?? q[1] * .6 + .3)); } n.setAttribute('position', new T.Float32BufferAttribute(p, 3)); n.setAttribute('uv', new T.Float32BufferAttribute(u, 2)); n.computeVertexNormals(); const o = new T.Mesh(n, m); o.castShadow = true; return o; };
    // 头朝 -Z
    const body = new T.Group(); body.add(sheet(white, [[0, .3, 0], [.26, 0, -.1], [0, -.18, -.62]], [[0, .3, 0], [-.26, 0, -.1], [0, -.18, -.62]], [[0, .3, 0], [.26, 0, -.1], [0, -.12, .6]], [[0, .3, 0], [-.26, 0, -.1], [0, -.12, .6]], [[.26, 0, -.1], [0, -.18, -.62], [0, -.34, 0]], [[-.26, 0, -.1], [0, -.18, -.62], [0, -.34, 0]], [[.26, 0, -.1], [0, -.34, 0], [0, -.12, .6]], [[-.26, 0, -.1], [0, -.34, 0], [0, -.12, .6]]), sheet(white, [[.05, -.12, -.5], [-.05, -.12, -.5], [0, .52, -1.1]], [[.07, -.16, -.42], [0, .52, -1.1], [0, .1, -.56]], [[-.07, -.16, -.42], [0, .52, -1.1], [0, .1, -.56]], [[.06, -.06, .46], [-.06, -.06, .46], [0, .62, 1.12]], [[.06, -.06, .46], [0, .62, 1.12], [0, .16, .5]], [[-.06, -.06, .46], [0, .62, 1.12], [0, .16, .5]], [[0, .52, -1.1], [.05, .42, -1.02], [0, .36, -1.46]], [[0, .52, -1.1], [-.05, .42, -1.02], [0, .36, -1.46]]), sheet(red, [[0, .56, -1.12], [.055, .46, -1.05], [0, .44, -1.24]], [[0, .56, -1.12], [-.055, .46, -1.05], [0, .44, -1.24]])); g.add(body);
    const wings = [-1, 1].map(s => { const a = new T.Group(), b = new T.Group(); a.add(sheet(white, [[0, .2, -.42, 0, 1], [0, .2, .42, 1, 1], [s * .82, .2, .34, 1, .2], [s * .82, .2, -.46, 0, .2]])); b.add(sheet(white, [[0, 0, -.46, 0, 1], [0, 0, .34, 1, 1], [s * .95, 0, -.3, .2, .1]])); b.position.set(s * .82, .2, 0); a.add(b); g.add(a); return [a, b, s]; }), glow = S.halo(0xffffff, 1.6); g.add(glow);
    const inner = g, out = new T.Group(); out.add(inner); inner.scale.setScalar(.95);
    out.flap = (t, fast = 1) => { const w = Math.sin(t * 9 * fast); wings.forEach(([a, b, s]) => { a.rotation.z = s * (.28 + .42 * w); b.rotation.z = s * (.18 + .5 * Math.sin(t * 9 * fast - .8)); }); body.position.y = -.06 * w; glow.set(.14); }; out.flap(0);
    // 头朝 -Z，face 让它看向飞的方向
    out.face = (dx, dy, dz) => { inner.rotation.set(Math.atan2(dy, Math.hypot(dx, dz)) * .6, Math.atan2(-dx, -dz), 0, 'YXZ'); }; return out;
  }

  return { KINDS, WORK, build, weather, whole, seat, eye, empty, vault, rack, tag, crane, ribbon, flames, slam, loop };
})();
