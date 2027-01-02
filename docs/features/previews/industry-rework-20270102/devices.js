'use strict';
// 八台炼器设备。坯台统一在机身正面、离中心三格，台面高 .9，传输管从两边接进来。
window.Devices = (() => {
  const S = Stage, T = S.T, { ease, span, mix, noise, clamp } = S, { kit } = Kit, PI = Math.PI, TAU = PI * 2, loop = (t, n, at = 0) => ((t - at) % n + n) % n;
  const KINDS = {
    fire: { region: '东荒', name: '地火炉', color: 0xff9a3d }, ice: { region: '北原', name: '寒风轮', color: 0x9fe4ff }, tide: { region: '东海', name: '潮水碓', color: 0x58c6e8 }, storm: { region: '西漠', name: '引雷塔', color: 0xc39bff },
    wood: { region: '南疆', name: '活木笼', color: 0x8fdc6a }, fall: { region: '灵岳', name: '悬瀑磨', color: 0xbfe6e0 }, crystal: { region: '魔域', name: '鸣晶架', color: 0xe08bff }, sun: { region: '中州', name: '聚阳仪', color: 0xffe08a },
  };
  const WORK = 3; // 坯台中心离机身中心的距离

  // ---------------------------------------------------------------- 共用零件
  const keep = {};
  // 阵眼：铜圈里卡着一小块天气
  function eye(color = 0x8a97a0, charged = true) {
    const g = new T.Group(), k = kit(); k.at(0, 0, 0, () => { k.ring('copper', .25, .34, -.07, .07, { n: 12 }); k.around(4, () => k.box('gold', -.06, -.05, .3, .06, .05, .44, .02)); }, { rx: PI / 2 }); g.add(k.done());
    const core = S.glowing(.3, .3, .3, color), halo = S.halo(color, 1.3); core.rotation.set(.6, .78, 0); g.add(core, halo);
    g.charge = (k, t = 0) => { core.visible = k > .01; core.scale.setScalar(.25 + .75 * clamp(k)); core.rotation.y = t * 1.5; core.rotation.x = .6 + t; halo.set(k * .75); }; g.charge(charged ? 1 : 0); return g;
  }
  // 坯台：腰鼓形台身，两头各一只卡爪
  function seat(body, top, trim = 'copper', n = 8) {
    const k = kit(); k.lathe(body, [[.72, 0], [.72, .14], [.5, .26], [.42, .5], [.5, .7]], { n, turn: PI / n }); k.ring(trim, .3, .5, .42, .52, { n, turn: PI / n }); k.lathe(top, [[.5, .68], [.66, .76], [.66, .9], [0, .9]], { n, turn: PI / n });
    for (const s of [-1, 1]) for (const z of [-1, 1]) k.at(s * .44, .88, z * .34, () => k.tube(trim, [[0, -.08, 0], [0, .1, z * .02], [0, .2, -z * .1]], [.07, .05, .03], 5)); return k.done();
  }
  const slab = (k, mat, w, d, h, cut = .5, y = 0, edge = mat) => k.at(0, y, 0, () => k.plate(mat, [[-w + cut, -d], [w - cut, -d], [w, -d + cut], [w, d - cut], [w - cut, d], [-w + cut, d], [-w, d - cut], [-w, -d + cut]], -h, 0, edge), { rx: -PI / 2 }).at(0, 0, 0, () => 0);
  // 落锤的节奏：times 里每个时刻砸到底，给 0（抬起）到 1（砸实）
  const slam = (t, times, fall = .2, rest = .1, lift = .5) => { let v = 0; for (const b of times) { const k = t - b; if (k > -fall && k < rest + lift) v = Math.max(v, k < 0 ? (1 + k / fall) ** 2 : k < rest ? 1 : 1 - ease((k - rest) / lift)); } return v; };
  const beat = (t, every, at = 0) => { const n = Math.floor((t - at) / every); return [n * every + at, (n + 1) * every + at]; };
  const shard = (k, list, mat = 'ice') => list.forEach(([x, y, z, r, h, rz = 0, rx = 0]) => k.at(x, y, z, () => k.spike(mat, r, h, 5, x), { rz, rx }));
  const wedge = (k, mat, w, h, z) => k.plate(mat, [[-w, 0], [w, 0], [0, h]], -z, z);

  // ---------------------------------------------------------------- 造型
  const MAKE = {
    // 三足兽面炉：火从兽口吐到坯台上，两侧各一把落锤
    fire() {
      const k = kit(), Z = -.75;
      const base = kit(); base.at(0, 0, Z, () => { base.lathe('stoneTile', [[3.1, 0], [3.1, .2], [2.9, .34], [2.45, .34], [2.4, .16]], { n: 20, across: 16 }); base.lathe('ember', [[2.42, .2], [0, .2]], { n: 20 }); base.around(10, i => base.box('stone', -.2, .1, 2.3, .2, .46, 2.95, .05)); });
      k.at(0, 0, Z, () => {
        k.around(4, () => { k.tube('bronze', [[0, 2.2, 1.7], [0, 1.65, 2.3], [0, .95, 2.15], [0, .5, 2.0], [0, .34, 2.12]], [.34, .46, .3, .25, .34], 8); k.ring('gold', .2, .3, 0, 0); k.at(0, 1.72, 2.52, () => { k.lathe('goldCloud', [[0, .1], [.2, .08], [.3, 0]], { n: 10 }); }, { rx: PI / 2 }); for (const x of [-.2, 0, .2]) k.at(x, .36, 2.36, () => k.tube('gold', [[0, .1, 0], [0, .04, .16], [0, -.08, .24]], [.1, .08, .02], 5)); }, PI / 4);
        k.lathe('bronze', [[0, .95], [1.15, 1], [1.95, 1.42], [2.28, 2.02]], { n: 24 }); k.lathe('meander', [[2.34, 2.02], [2.36, 2.55]], { n: 24, across: 20 }); k.ring('gold', 2.2, 2.43, 1.96, 2.05, { n: 24 }); k.ring('gold', 2.2, 2.43, 2.53, 2.62, { n: 24 });
        k.lathe('cloud', [[2.3, 2.6], [2.15, 3.05], [1.78, 3.42]], { n: 24, across: 12 }); k.ring('copper', 1.5, 1.86, 3.4, 3.54, { n: 24 }); k.lathe('meander', [[1.52, 3.52], [1.46, 4.05]], { n: 24, across: 9 }); k.lathe('copper', [[1.46, 4.02], [1.86, 4.3], [1.9, 4.46], [1.5, 4.46]], { n: 24 });
        // 盖：三层收上去，开一圈火窗
        k.lathe('bronze', [[1.52, 4.46], [1.44, 4.82], [1.12, 5.1]], { n: 24 }); k.ring('gold', .9, 1.18, 5.08, 5.18, { n: 24 }); k.lathe('copper', [[1.05, 5.16], [.92, 5.44], [.5, 5.66], [.3, 5.68]], { n: 16 }); k.around(8, () => { k.at(0, 4.64, 1.42, () => { k.plate('ember', [[-.16, -.13], [.16, -.13], [.16, .06], [0, .2], [-.16, .06]], .06, .09); k.tube('gold', [[-.2, -.16, .08], [-.2, .08, .08], [0, .25, .08], [.2, .08, .08], [.2, -.16, .08]], .035, 4, { smooth: 1 }); }, { rx: -.22 }); }, PI / 8);
        k.lathe('gold', [[.34, 5.66], [.46, 5.84], [.2, 6], [.3, 6.14], [.2, 6.42], [0, 6.8]], { n: 8 });
        for (const s of [-1, 1]) k.at(s * 1.72, 4.3, 0, () => { k.tube('copperPlate', [[0, 0, -.44], [s * .16, 1.02, -.5], [s * .16, 1.02, .5], [0, 0, .44]], .15, 4, { smooth: 1, spin: PI / 4 }); k.ring('gold', 0, .01, 0, 0); });
        // 兽面
        k.box('ink', -1.12, .92, 1.1, 1.12, 2.32, 2.3, .14); k.plate('ember', [[-.9, 1.02], [.9, 1.02], [1, 1.5], [.72, 2.02], [0, 2.2], [-.72, 2.02], [-1, 1.5]], 2.3, 2.33);
        k.tube('copper', [[-1.02, .98, 2.34], [-1.16, 1.5, 2.4], [-.86, 2.12, 2.44], [0, 2.36, 2.5], [.86, 2.12, 2.44], [1.16, 1.5, 2.4], [1.02, .98, 2.34]], [.13, .18, .2, .22, .2, .18, .13], 7);
        for (const s of [-1, 1]) { for (const [x, l, w] of [[.74, .62, .13], [.44, .3, .09], [.16, .24, .08]]) k.at(s * x, 2.2 - x * .22, 2.44, () => wedge(k, 'marble', w, -l, .06)); k.at(s * .8, 1, 2.42, () => wedge(k, 'marble', .1, .42, .06));
          k.at(s * .66, 2.88, 2.14, () => { k.at(0, 0, 0, () => { k.lathe('gold', [[.34, 0], [.34, .1], [.22, .18], [.2, .1]], { n: 12 }); k.lathe('ember', [[.22, .12], [0, .2]], { n: 12 }); }, { rx: PI / 2 }); k.box('ink', -.035, -.16, .17, .035, .16, .23); }, { s: 1.3 });
          k.tube('copper', [[s * .08, 2.66, 2.5], [s * .34, 3.08, 2.52], [s * .9, 3.2, 2.3], [s * 1.36, 3.02, 1.98], [s * 1.62, 3.24, 1.74]], [.16, .2, .18, .12, .03], 6);
          k.tube('gold', [[s * .92, 3.2, 1.9], [s * 1.5, 3.5, 2.12], [s * 2.2, 3.66, 2.05], [s * 2.62, 4.2, 1.9], [s * 2.4, 4.8, 1.85]], [.28, .25, .19, .12, .02], 7); k.tube('copper', [[s * 1.2, 1.9, 2.24], [s * 1.62, 2.1, 2.16], [s * 1.84, 1.76, 2.02], [s * 1.58, 1.56, 2.14]], [.13, .12, .09, .03], 6); }
        k.box('copper', -.2, 2.3, 2.3, .2, 2.72, 2.72, .1); k.box('copper', -.3, 2.3, 2.3, .3, 2.48, 2.66, .08);
        k.box('ironPlate', -.66, .72, 2.1, .66, .9, 3.2, .05); k.box('copper', -.78, .72, 2.1, -.62, 1.04, 3.2, .04); k.box('copper', .62, .72, 2.1, .78, 1.04, 3.2, .04); k.box('ember', -.6, .9, 2.2, .6, .93, 3.14);
      });
      // 两侧落锤的支架，跨在传输管两边
      for (const s of [-1, 1]) { for (const z of [2.34, 3.66]) k.at(s * 2.62, 0, z, () => { k.box('stone', -.34, 0, -.2, .34, .2, .2, .05); k.plate('redPlank', [[-.24, .2], [.24, .2], [.15, 2.16], [-.15, 2.16]], -.1, .1); k.box('copper', -.22, 1.62, -.14, .22, 2.02, .14, .05); }); k.at(s * 2.62, 1.82, 3, () => k.lathe('gold', [[0, -.9], [.09, -.9], [.09, .9], [0, .9]], { n: 8 }), { rx: PI / 2 }); }
      const arms = [-1, 1].map(s => { const a = kit(); a.box('wood', -2.3, -.13, -.15, .5, .13, .15, .03); a.box('copper', -.16, -.18, -.2, .16, .18, .2, .04); a.box('iron', .3, -.24, -.24, .72, .24, .24, .06); a.at(-2.12, 0, 0, () => { a.lathe('bronzePlate', [[0, .36], [.3, .36], [.34, .28], [.34, -.42]], { n: 8, across: 3 }); a.ring('gold', .2, .39, -.12, .02, { n: 8 }); a.lathe('iron', [[.34, -.42], [.38, -.5], [.38, -.64], [0, -.64]], { n: 8 }); }); const g = a.done(); g.position.set(s * 2.62, 1.82, 3); g.scale.x = s; return g; });
      return { base: base.done(), body: k.done(), moving: arms, seat: seat('iron', 'ironPlate'), eye: [0, 3.18, Z + 2.24, 1.05],
        run(t, p, { blows } = {}) { const list = blows ?? (p > .6 ? [0, 1].map(i => beat(t, 1.8, i * .9)) : null); arms.forEach((g, i) => { const d = blows ? slam(t, blows.filter((_, n) => n % 2 === i || n === blows.length - 1)) : list ? slam(t, list[i]) : 0; g.rotation.z = (i ? -1 : 1) * mix(1.2, -.02, d); }); } };
    },
    // 寒风轮：银壳大风轮，冰叶转起来往前吹霜
    ice() {
      const Y = 3.5, Z = -.5, base = kit(), k = kit();
      base.at(0, 0, Z, () => { slab(base, 'stoneScale', 3.75, 1.45, .3, .5, .3); slab(base, 'silverCloud', 3.5, 1.2, .16, .45, .46, 'silver'); for (const s of [-1, 1]) { base.plate('indigo', [[s * .8, .46], [s * 2.72, .46], [s * 2.72, 1.3], [s * 2.4, 1.72], [s * 1.75, 1.1], [s * 1.2, .8], [s * .8, .62]], -.62, .62); base.box('gold', s * 1.76 - .98, .46, -.68, s * 1.76 + .98, .58, .68, .03); } });
      const shell = kit(); shell.at(0, Y, Z, () => shell.at(0, 0, 0, () => { shell.ring('silver', 2.46, 2.92, -.52, .44, { side: 'silverCloud', n: 32, across: 18 }); shell.ring('indigoCloud', 2.5, 2.98, -.28, .2, { n: 32, across: 18 }); shell.ring('gold', 2.4, 2.56, .42, .56, { n: 32 }); shell.ring('gold', 2.84, 2.98, .36, .48, { n: 32 }); shell.around(16, () => shell.at(0, .46, 2.7, () => shell.lathe('gold', [[.1, 0], [.07, .07], [0, .09]], { n: 6 }))); shell.ring('silver', .34, .5, -.5, -.3, { n: 12 }); shell.around(3, () => shell.box('silver', -.09, -.48, .4, .09, -.32, 2.5, .03)); }, { rx: PI / 2 }));
      k.at(0, 0, Z, () => {
        for (const s of [-1, 1]) k.at(s * 3.28, 0, 0, () => {
          k.lathe('silver', [[.56, .3], [.56, .5], [.42, .66]], { n: 8, turn: PI / 8 }); k.lathe('indigo', [[.4, .6], [.33, 4.3]], { n: 8, turn: PI / 8 }); for (const y of [1.1, 2.2, 3.3]) k.ring('gold', .3, .43, y, y + .09, { n: 8, turn: PI / 8 }); k.lathe('silverCloud', [[.34, 4.24], [.54, 4.4], [.54, 4.58], [.4, 4.66], [0, 4.66]], { n: 8, turn: PI / 8 });
          shard(k, [[0, 4.6, 0, .22, 1.25, 0], [s * .2, 4.58, .1, .15, .8, -s * .36], [-s * .2, 4.58, -.05, .14, .66, s * .34], [0, 4.58, .22, .13, .56, 0, .4]]);
          k.tube('gold', [[0, 4.05, .3], [0, 4.25, .75], [0, 4.12, 1.15], [0, 3.95, 1.1]], [.08, .07, .06, .04], 6); });
        // 壳顶一排冰棱，前缘垂冰锥
        k.at(0, Y, 0, () => { for (let i = -4; i <= 4; i++) { const a = i * .2, h = 1.35 - Math.abs(i) * .22; k.at(Math.sin(a) * 2.86, Math.cos(a) * 2.86, (i & 1) * .24 - .12, () => k.spike('ice', .24 - Math.abs(i) * .02, h, 5, i), { rz: -a * 1.15 }); }
          for (let i = -6; i <= 6; i++) { const a = i * .17; k.at(Math.sin(a) * 2.5, Math.cos(a) * 2.5, .5, () => k.spike('ice', .085, .3 + noise(i, 4) * .62, 4, i), { rz: PI }); } });
        shard(k, [[-3.05, .3, .9, .2, .8, .4], [-2.75, .3, 1.15, .14, .55, .1, .3], [3.1, .3, .95, .22, .95, -.3], [2.8, .3, 1.2, .14, .5, 0, .35], [2.5, .3, 1.1, .1, .36, .2]]);
      });
      const r = kit(); r.around(1, () => 0);
      for (let i = 0; i < 8; i++) r.at(0, 0, 0, () => r.at(0, 0, 0, () => { r.plate('ice', [[-.1, .42], [-.46, 1], [-.66, 1.6], [-.5, 2.12], [-.02, 2.34], [.3, 2.16], [.36, 1.7], [.26, 1.1], [.14, .42]], -.035, .035, 'silver'); r.tube('silver', [[0, .4, 0], [-.1, 1.1, .05], [-.12, 1.7, .05], [-.02, 2.28, .03]], [.07, .055, .04, .02], 5); }, { ry: .62 }), { rz: i / 8 * TAU });
      r.at(0, 0, 0, () => { r.ring('gold', 1.38, 1.46, -.05, .05, { n: 32 }); r.lathe('silverCloud', [[0, -.3], [.5, -.3], [.56, -.1], [.5, .3], [.38, .44], [.36, .36], [0, .36]], { n: 12, across: 4 }); r.ring('gold', .4, .6, -.06, .08, { n: 12 }); }, { rx: PI / 2 });
      const rotor = r.done(); rotor.position.set(0, Y, Z);
      const bells = [-1, 1].map(s => { const b = kit(); b.tube('copper', [[0, 0, 0], [0, -.16, 0]], .02, 4); b.lathe('goldMeander', [[.05, -.16], [.14, -.22], [.17, -.46], [.24, -.56]], { n: 8, across: 2 }); b.tube('copper', [[0, -.2, 0], [0, -.7, 0]], .018, 4); b.plate('jade', [[-.08, -.7], [.08, -.7], [.06, -1.02], [-.06, -1.02]], -.015, .015); const g = b.done(); g.position.set(s * 3.28, 3.97, Z + 1.1); return g; });
      return { base: base.done(), shell: shell.done(), body: k.done(), moving: [rotor, ...bells], seat: seat('silver', 'ice', 'gold', 6), eye: [0, Y, Z + .52, 1.08], spin: 0,
        run(t, p, { turn } = {}) { rotor.rotation.z = -(turn ?? t * 2.4); bells.forEach((b, i) => { b.rotation.x = .28 * p + .16 * Math.sin(t * 5 + i); b.rotation.z = .1 * Math.sin(t * 3.7 + i * 2); }); } };
    },
    // 潮水碓：潮水冲水轮，水轮带三根捣杵依次落下
    tide() {
      const Y = 3.3, Z = -1.15, base = kit(), k = kit();
      // 石池
      for (const [x0, z0, x1, z1] of [[-3.7, -2.7, 3.7, -2.3], [-3.7, .9, 3.7, 1.3], [-3.7, -2.3, -3.3, .9], [3.3, -2.3, 3.7, .9]]) { base.box('stoneScale', x0, 0, z0, x1, .74, z1, .05); base.box('teal', x0 - .06, .74, z0 - .06, x1 + .06, .9, z1 + .06, .04); } base.box('stone', -3.4, 0, -2.4, 3.4, .1, 1);
      for (const x of [-3.5, 3.5]) for (const z of [-2.5, 1.1]) base.at(x, .9, z, () => { base.lathe('copper', [[.24, 0], [.24, .1], [.13, .2], [.22, .34], [.16, .52], [0, .58]], { n: 8 }); });
      // 轮轴支架
      for (const z of [Z - .82, Z + .82]) { k.plate('redPlank', [[-1.72, .1], [-1.36, .1], [.14, Y + .2], [-.2, Y + .2]], z - .1, z + .1); k.plate('redPlank', [[1.72, .1], [1.36, .1], [-.14, Y + .2], [.2, Y + .2]], z - .11, z + .11); k.at(0, Y, z, () => { k.ring('copper', .16, .42, -.15, .15, { n: 10 }); k.ring('gold', .36, .46, -.17, .17, { n: 10 }); }, { rx: PI / 2 }); k.box('copper', -1.02, 1.4, z - .13, 1.02, 1.6, z + .13, .04); }
      // 左边的引水柱：潮珠在顶上，水从螭首吐出来
      k.at(-3.02, 0, Z, () => { k.box('stoneMeander', -.52, 0, -.52, .52, 1.3, .52, .08); k.box('teal', -.44, 1.3, -.44, .44, 5.4, .44, .06); for (const y of [1.3, 3.3, 5.3]) k.box('copper', -.5, y, -.5, .5, y + .16, .5, .04); k.box('tealScale', -.58, 5.46, -.58, .58, 6.1, .58, .1);
        k.box('copper', .4, 5.92, -.4, 2.2, 6.06, .4, .03); k.box('copper', .4, 6.0, -.46, 2.2, 6.34, -.34, .03); k.box('copper', .4, 6.0, .34, 2.2, 6.34, .46, .03);
        k.at(2.2, 6.1, 0, () => { k.box('jadeScale', -.3, -.22, -.5, .34, .3, .5, .12); k.box('gold', .2, .12, -.42, .78, .34, .42, .09); k.box('gold', .2, -.26, -.36, .6, -.1, .36, .06); for (const z of [-1, 1]) { k.at(.3, .36, z * .32, () => k.lathe('marble', [[.11, 0], [.08, .1], [0, .13]], { n: 8 })); k.tube('gold', [[0, .28, z * .36], [-.3, .62, z * .46], [-.72, .72, z * .5], [-.95, .98, z * .46]], [.1, .09, .06, .01], 5); k.at(.66, .1, z * .3, () => wedge(k, 'marble', .05, -.2, .03), { ry: PI / 2 }); k.plate('jade', [[-.3, -.2], [-.7, .1], [-.55, .2], [-.8, .42], [-.28, .3]], z * .5 - .03, z * .5 + .03); } });
        k.around(5, () => k.tube('jade', [[0, 6, .46], [0, 6.42, .62], [0, 6.8, .5], [0, 7.04, .3]], [.13, .11, .08, .03], 5), .3); });
      // 前面的捣架
      for (const s of [-1, 1]) { for (const z of [2.3, 3.7]) { k.box('stone', s * 1.98 - .26, 0, z - .22, s * 1.98 + .26, .22, z + .22, .05); k.plate('redPlank', [[s * 2.1, .2], [s * 1.84, .2], [s * 1.84, 3.1], [s * 2.1, 3.1]], z - .12, z + .12); k.box('copper', s * 1.97 - .18, 1.96, z - .16, s * 1.97 + .18, 2.14, z + .16, .03); } k.box('redPlank', s * 1.97 - .13, 2.96, 2.1, s * 1.97 + .13, 3.16, 3.9, .03); }
      for (const z of [2.7, 3.3]) k.box('wood', -2.2, 2.0, z - .09, 2.2, 2.18, z + .09, .03); for (const z of [2.68, 3.32]) { k.box('tealScale', -2.5, 3.1, z - .13, 2.5, 3.5, z + .13, .05); k.box('gold', -2.56, 3.48, z - .16, 2.56, 3.56, z + .16, .02); for (const s of [-1, 1]) k.tube('gold', [[s * 2.4, 3.4, z], [s * 2.78, 3.42, z], [s * 2.98, 3.66, z], [s * 2.8, 3.86, z]], [.13, .12, .08, .02], 6); }
      const w = kit(); for (const z of [-.44, .44]) { w.at(0, 0, z, () => { w.ring('copperPlate', 2.2, 2.52, -.07, .07, { n: 24, side: 'copper', across: 16 }); w.ring('wood', 1.96, 2.2, -.05, .05, { n: 24 }); w.ring('copper', .3, .56, -.09, .09, { n: 12 }); }, { rx: PI / 2 }); for (let i = 0; i < 8; i++) w.at(0, 0, z, () => w.box('wood', -.075, .4, -.045, .075, 2.1, .045, .02), { rz: i / 8 * TAU }); }
      for (let i = 0; i < 16; i++) w.at(0, 0, 0, () => w.at(0, 2.28, 0, () => w.box(i % 2 ? 'oak' : 'wood', -.34, -.04, -.43, .34, .04, .43, .02), { rz: .62 }), { rz: i / 16 * TAU });
      w.at(0, 0, 0, () => w.lathe('iron', [[0, -1.1], [.16, -1.1], [.16, 3.1], [0, 3.1]], { n: 8 }), { rx: PI / 2 }); w.at(0, 0, 3.02, () => { w.ring('gold', .16, .46, -.08, .08, { n: 12 }); w.around(10, () => w.box('gold', -.06, -.07, .42, .06, .07, .6, .01)); }, { rx: PI / 2 }); const wheel = w.done(); wheel.position.set(0, Y, Z);
      const c = kit(); c.at(0, 0, 0, () => c.lathe('iron', [[0, -1.9], [.11, -1.9], [.11, 1.9], [0, 1.9]], { n: 8 }), { rz: PI / 2 }); [-.86, 0, .86].forEach((x, i) => c.at(x, 0, 0, () => c.plate('copper', [[-.2, -.16], [.2, -.16], [.16, .2], [.06, .5], [-.1, .46], [-.18, .2]], -.1, .1), { ry: PI / 2, rx: i * TAU / 3 })); const cam = c.done(); cam.position.set(0, 2.72, 2.3);
      const rods = [-.86, 0, .86].map(x => { const r = kit(); r.box('wood', -.12, .6, -.12, .12, 2.7, .12, .02); r.box('copper', -.17, 2.52, -.17, .17, 2.74, .17, .03); r.box('copper', -.16, 1.5, -.3, .16, 1.64, .16, .03); r.lathe('jadeScale', [[0, .72], [.2, .72], [.34, .6], [.36, .18]], { n: 8, across: 3 }); r.ring('gold', .2, .4, .12, .24, { n: 8 }); r.lathe('copper', [[.34, .12], [.36, 0], [0, 0]], { n: 8 }); const g = r.done(); g.position.set(x, 1.14, 3); return g; });
      return { base: base.done(), body: k.done(), moving: [wheel, cam, ...rods], seat: seat('stoneScale', 'teal', 'copper', 8), eye: [-3.02, 6.66, Z, 1.15],
        run(t, p, { surge } = {}) { wheel.rotation.z = -t * .95; cam.rotation.x = t * 1.6; rods.forEach((r, i) => { const s = surge ?? -1, hit = surge === undefined ? (p > .6 ? slam(t, beat(t, 2.4, i * .36), .16, .08, .6) : 0) : s < 0 ? 0 : slam(s, [.34 + i * .2], .1, .05, .26); r.position.y = mix(1.72 + .03 * Math.sin(t * 2 + i), 1.14, hit); }); } };
    },
    // 引雷塔：四条弯足跨在坯台上，腰上挂一圈雷鼓，雷从塔尖走到台面
    storm() {
      const Z = WORK, base = kit(), legs = kit(), mast = kit();
      base.at(0, 0, Z, () => { base.lathe('stoneTile', [[3.35, 0], [3.35, .12], [3.2, .2], [2.2, .2], [2.14, .1]], { n: 8, turn: PI / 8, across: 24 }); base.lathe('stoneMeander', [[2.16, .1], [0, .1]], { n: 8, turn: PI / 8, across: 8 }); });
      const rib = [[2.95, .2], [3.0, .9], [2.86, 1.8], [2.5, 2.8], [1.92, 3.7], [1.2, 4.35], [1.1, 4.35], [1, 4], [1.5, 3.4], [1.98, 2.6], [2.28, 1.7], [2.4, .9], [2.36, .2]];
      legs.at(0, 0, Z, () => { legs.around(4, () => { legs.at(0, 0, 0, () => { legs.plate('cloud', rib, -.17, .17, 'bronze'); legs.plate('gold', [[3.02, .2], [3.08, .9], [2.94, 1.82], [2.57, 2.85], [1.98, 3.76], [1.2, 4.44], [1.2, 4.3], [1.9, 3.66], [2.48, 2.78], [2.84, 1.8], [2.98, .9], [2.93, .2]], -.22, .22); legs.box('copperPlate', 2.1, .2, -.42, 3.26, .56, .42, .1); legs.box('gold', 2.2, .54, -.3, 3.14, .64, .3, .03); legs.tube('gold', [[2.9, 2.0, 0], [3.3, 2.3, 0], [3.42, 2.75, 0], [3.2, 2.95, 0]], [.13, .11, .07, .02], 6); }, { ry: -PI / 2 }); }, PI / 4); legs.ring('meander', .78, 1.36, 4.3, 4.74, { n: 16, across: 10 }); legs.ring('gold', .7, 1.46, 4.72, 4.82, { n: 16 }); legs.ring('gold', .7, 1.46, 4.22, 4.32, { n: 16 }); });
      mast.at(0, 0, Z, () => { mast.lathe('bronze', [[1.1, 4.82], [.62, 5.16], [.44, 5.3]], { n: 16 }); let y = 5.24; for (let i = 0; i < 5; i++) { const r = .76 - i * .09; mast.lathe(i % 2 ? 'violet' : 'indigo', [[r * .5, y], [r, y + .06], [r, y + .15], [r * .5, y + .24]], { n: 16, across: 4 }); mast.ring('gold', .1, r * .56, y + .22, y + .31, { n: 12 }); y += .3; } mast.lathe('copper', [[.34, y], [.4, y + .12], [.2, y + .3], [.14, y + .4]], { n: 10 });
        mast.at(0, y + .26, 0, () => { mast.plate('gold', [[-.15, 0], [.15, 0], [.24, .9], [.12, 1.2], [0, 2], [-.12, 1.2], [-.24, .9]], -.07, .07); mast.plate('copper', [[-.05, .1], [.05, .1], [.05, 1.3], [0, 1.5], [-.05, 1.3]], -.1, .1); for (const s of [-1, 1]) mast.tube('gold', [[s * .08, .1, 0], [s * .5, .22, 0], [s * .66, .66, 0], [s * .5, 1.24, 0]], [.1, .09, .07, .01], 6); for (const s of [-1, 1]) mast.tube('copper', [[0, .1, s * .08], [0, .2, s * .42], [0, .52, s * .54], [0, .9, s * .44]], [.08, .07, .05, .01], 6); }, { s: .86 });
        // 腰下垂着的四只爪，攥住阵眼
        mast.around(4, () => mast.tube('copper', [[0, 4.3, .66], [0, 3.9, .74], [0, 3.5, .58], [0, 3.28, .34]], [.12, .1, .07, .02], 6)); });
      const d = kit(); d.ring('copper', 2.46, 2.62, -.08, .08, { n: 32 }); d.ring('gold', 2.6, 2.68, -.12, .12, { n: 32 }); d.around(8, () => { d.at(0, 0, 2.94, () => { d.at(0, 0, 0, () => { d.lathe('red', [[.34, -.26], [.44, -.1], [.44, .1], [.34, .26]], { n: 12, across: 3 }); for (const s of [-1, 1]) { d.ring('gold', .3, .39, Math.min(s * .22, s * .3), Math.max(s * .22, s * .3), { n: 12 }); d.at(0, s * .29, 0, () => d.at(0, 0, 0, () => { const q = .33; d.plate('ink', [[0, 0], [.001, 0], [0, .001]], 0, .001); d.face('skin', Array.from({ length: 12 }, (_, i) => [Math.sin(i / 12 * TAU) * q, s * .015, Math.cos(i / 12 * TAU) * q]), Array.from({ length: 12 }, (_, i) => [.5 + Math.sin(i / 12 * TAU) * .47, .5 + Math.cos(i / 12 * TAU) * .47])); })); } }, { rx: PI / 2 }); d.box('gold', -.05, .4, -.05, .05, .62, .05, .01); }); d.box('copper', -.06, -.06, 2.5, .06, .06, 2.66); });
      d.around(4, () => d.tube('copper', [[0, 0, 2.5], [0, -.1, 1.9], [0, .1, 1.3]], [.05, .06, .03], 5), PI / 8); const drums = d.done(); drums.position.set(0, 5.5, Z);
      const r = kit(); r.ring('goldMeander', 1.44, 1.58, -.13, .13, { n: 24, across: 20 }); r.around(6, () => r.at(0, 0, 1.5, () => r.spike('violet', .12, .44, 5), { rx: .5 })); const ring = r.done(); ring.position.set(0, 6.7, Z);
      const veins = []; const vg = new T.Group(); for (let i = 0; i < 4; i++) for (let j = 0; j < 6; j++) { const s = S.glowing(.12, .4, .06, 0xc39bff), a = PI / 4 + i * PI / 2, [ra, y] = [[1.3, 3.9], [1.72, 3.24], [2.06, 2.56], [2.24, 1.94], [2.34, 1.32], [2.36, .78]][j]; s.position.set(Math.sin(a) * ra, y, Z + Math.cos(a) * ra); s.rotation.set([.72, .62, .42, .24, .1, 0][j], a, 0, 'YXZ'); vg.add(s); veins.push([s, j]); }
      return { base: base.done(), legs: legs.done(), body: mast.done(), moving: [drums, ring], lights: vg, seat: seat('bronze', 'copperPlate', 'gold', 8), eye: [0, 3.62, Z, 1.35], parts: ['base', 'legs', 'mast', 'drums', 'ring'],
        run(t, p, { flash = 0, lit = 1 } = {}) { drums.rotation.y = t * .22; drums.rotation.z = .05 * Math.sin(t * .8); drums.position.y = 5.5 + .05 * Math.sin(t * 1.3); drums.scale.setScalar(1 + flash * .03); ring.rotation.y = -t * .7; ring.rotation.x = .16 * Math.sin(t * .9); ring.rotation.z = .16 * Math.cos(t * .9); ring.position.y = 6.7 + .09 * Math.sin(t * 1.7); veins.forEach(([s, j]) => { const on = clamp(lit * 7 - j); s.set(on * clamp(.35 + .35 * Math.sin(t * 5 - j * .9) * p + flash)); }); } };
    },
    // 活木笼：几股老藤拧成笼，伸出两条枝把兵器托住
    wood() {
      const Z = .1, base = kit(), k = kit();
      base.at(0, 0, Z, () => { base.lathe('stoneTile', [[2.95, 0], [2.95, .3], [2.75, .42], [2.55, .42], [2.5, .3]], { n: 8, turn: PI / 8, across: 20 }); base.lathe('moss', [[2.52, .3], [1.5, .5], [0, .56]], { n: 8, turn: PI / 8, across: 9 }); base.around(8, i => base.tube('bark', [[0, .9, 1.35], [0, .66, 1.9], [.2 * Math.sin(i), .46, 2.4], [.34 * Math.sin(i * 2), .3, 2.66]], [.3, .25, .18, .1], 7), PI / 8); });
      k.at(0, 0, Z, () => {
        const strand = (i, n, dir) => Array.from({ length: 9 }, (_, j) => { const h = j / 8, a = i / n * TAU + dir * h * 2.5, r = [1.42, 1.62, 1.72, 1.64, 1.38, 1, .66, .92, 1.6][j]; return [Math.sin(a) * r, .45 + h * 5, Math.cos(a) * r]; });
        for (let i = 0; i < 5; i++) k.tube('bark', strand(i, 5, 1), [.34, .3, .26, .25, .25, .26, .3, .24, .12], 7); for (let i = 0; i < 4; i++) k.tube('wood', strand(i + .5, 4, -1), [.2, .17, .15, .14, .14, .15, .18, .13, .05], 6);
        for (const [y, r] of [[1.0, 1.76], [4.12, .98]]) { k.ring('meander', r - .1, r + .12, y, y + .34, { n: 20, across: Math.round(r * 9) }); k.ring('gold', r - .1, r + .18, y - .07, y + .01, { n: 20 }); k.ring('gold', r - .1, r + .18, y + .33, y + .41, { n: 20 }); k.around(5, () => k.at(0, y + .17, r + .1, () => k.lathe('jade', [[.15, 0], [.1, .1], [0, .12]], { n: 8 }), { rx: PI / 2 })); }
        for (let i = 0; i < 8; i++) { const a = i / 8 * TAU + .2, r = 1.9 + noise(i, 7) * .5, l = .7 + noise(i, 8) * 1.5; k.tube('leaf', [[Math.sin(a) * r, 5.3, Math.cos(a) * r], [Math.sin(a) * r * 1.03, 5.3 - l / 2, Math.cos(a) * r * 1.03], [Math.sin(a) * r, 5.3 - l, Math.cos(a) * r]], [.05, .04, .02], 4); k.at(Math.sin(a) * r, 5.3 - l, Math.cos(a) * r, () => k.lathe('petal', [[0, .1], [.12, 0], [.14, -.12], [0, -.16]], { n: 6 })); }
      });
      for (const s of [-1, 1]) { k.tube('bark', [[s * 1.3, 1.9, 1], [s * 1.9, 2.3, 1.8], [s * 1.5, 2.05, 2.7], [s * .95, 1.45, 3]], [.2, .17, .12, .04], 6); k.tube('leaf', [[s * 1.7, 2.3, 1.7], [s * 1.9, 2.7, 2.2], [s * 1.5, 2.5, 2.9]], [.06, .05, .02], 4); for (const [x, y, z] of [[1.8, 2.5, 2], [1.3, 2.05, 2.8], [1.9, 2.75, 2.3]]) k.at(s * x, y, z, () => k.plate('leaf', [[0, -.05], [.2, .12], [0, .42], [-.2, .12]], -.02, .02), { ry: s * .8, rz: -s * .7 }); }
      const crown = S.terrain(set => { for (let x = -3; x < 3; x++) for (let z = -3; z < 3; z++) for (let y = 0; y < 2; y++) { const d = Math.hypot(x + .5, z + .5) + y * 1.3 + noise(x, y, z) * .9; if (d < 3.5 && !(y === 0 && Math.hypot(x + .5, z + .5) < .9)) set(x, y, z, noise(x + 3, z * 2, y) > .66 ? 'cherry_leaves' : 'oak_leaves'); } }); crown.position.set(0, 5.3, Z); crown.scale.setScalar(.9);
      return { base: base.done(), body: k.done(), crown, moving: [], seat: seat('bark', 'oak', 'jade', 7), eye: [0, 2.5, Z, 1.9], run() {} };
    },
    // 悬瀑磨：瀑布从山石上落下来，推着玉轮磨剑刃
    fall() {
      const base = kit(), k = kit(); base.at(0, 0, .3, () => slab(base, 'stoneTile', 3.5, 2.7, .24, .7, .24));
      const hill = S.terrain(set => { const pick = (x, y, z) => ['stone', 'andesite', 'stone', 'mossy_cobblestone'][Math.floor(noise(x, y, z) * 4)], top = { '-3,-2': 3, '-3,-1': 1, '-2,-2': 5, '-2,-1': 4, '-1,-2': 5, '0,-2': 5, '1,-2': 5, '1,-1': 3, '2,-2': 3, '2,-1': 1, '-1,-3': 5, '0,-3': 4, '-2,-3': 4, '1,-3': 3, '-3,0': 1, '2,0': 0 }; for (const [at, h] of Object.entries(top)) { const [x, z] = at.split(',').map(Number); for (let y = 0; y < h; y++) set(x, y, z, y === h - 1 && h !== 5 ? 'moss_block' : pick(x, y, z)); } for (const [x, y, z] of [[-2, 5, -2], [-2, 4, -1], [-3, 3, -2], [1, 5, -2], [2, 3, -2]]) set(x, y, z, 'oak_leaves'); set(-3, 1, -1, 'cherry_leaves'); }); hill.position.set(0, .24, 0);
      k.box('copper', -.95, 5.3, -1.2, .95, 5.42, 2.1, .04); for (const s of [-1, 1]) { k.box('copper', s * .91 - .08, 5.3, -1.2, s * .91 + .08, 5.7, 2.1, .04); k.tube('copper', [[s * .8, 5.3, 1.7], [s * .9, 4.6, .9], [s * .95, 3.9, .1]], [.12, .1, .12], 6); } k.box('goldCloud', -1.06, 5.22, 2.02, 1.06, 5.44, 2.2, .05); for (const z of [-.2, .9]) k.box('gold', -1.02, 5.24, z, 1.02, 5.34, z + .14, .02);
      for (const z of [2.3, 3.7]) { for (const s of [-1, 1]) { k.plate('bronze', [[s * 1.98, .1], [s * 1.72, .1], [s * .04, 3.06], [s * .28, 3.1]], z - .08, z + .08); k.box('copper', s * 1.85 - .28, .1, z - .17, s * 1.85 + .28, .32, z + .17, .05); } k.at(0, 2.86, z, () => { k.ring('gold', .2, .42, -.1, .1, { n: 12 }); }, { rx: PI / 2 }); }
      const w = kit(); w.at(0, 0, 0, () => { w.ring('jade', .5, 1.78, -.3, .3, { n: 28, side: 'jade', across: 11 }); w.ring('jadeScale', 1.0, 1.5, -.34, .34, { n: 28, across: 10 }); w.ring('gold', .92, 1.02, -.37, .37, { n: 28 }); w.ring('gold', 1.48, 1.56, -.37, .37, { n: 28 }); w.lathe('copper', [[0, -.9], [.2, -.9], [.24, -.5], [.5, -.4], [.5, .4], [.24, .5], [.2, .9], [0, .9]], { n: 12 }); }, { rx: PI / 2 }); const wheel = w.done(); wheel.position.set(0, 2.86, 3);
      return { base: base.done(), body: k.done(), hill, moving: [wheel], seat: seat('marble', 'jade', 'copper', 8), eye: [0, 4.7, 1.5, 1], run(t) { wheel.rotation.z = -t * 2.2; } };
    },
    // 鸣晶架：两排晶磬，敲一下响一圈，声浪压进坯里
    crystal() {
      const Z = .5, base = kit(), k = kit(); base.at(0, 0, Z, () => { slab(base, 'stone', 3.6, 1.35, .22, .4, .22); slab(base, 'indigoCloud', 3.35, 1.1, .2, .35, .42, 'indigo'); });
      k.at(0, 0, Z, () => {
        for (const s of [-1, 1]) k.at(s * 2.85, 0, 0, () => { k.box('bronzePlate', -.46, .4, -.66, .46, .86, .66, .12); k.lathe('ink', [[.26, .8], [.22, 5]], { n: 8 }); for (const y of [.86, 2.3, 3.62, 4.7]) k.ring('gold', .15, .33, y, y + .12, { n: 8 }); k.tube('gold', [[0, 1, .28], [0, 1.5, .55], [0, 1.9, .5], [0, 2.2, .24]], [.06, .1, .08, .03], 5); });
        k.tube('red', [[-3.75, 5.3, 0], [-3, 4.98, 0], [0, 5.16, 0], [3, 4.98, 0], [3.75, 5.3, 0]], [.16, .24, .25, .24, .16], 8); k.box('red', -2.8, 3.5, -.14, 2.8, 3.78, .14, .05); k.box('goldCloud', -2.6, 3.54, -.17, 2.6, 3.74, .17);
        for (const s of [-1, 1]) { k.at(s * 3.8, 5.34, 0, () => { k.box('gold', -.24, -.2, -.22, .24, .24, .22, .08); k.tube('gold', [[0, .2, .1], [-s * .2, .55, .14], [-s * .5, .7, .16]], [.08, .06, .01], 5); k.tube('gold', [[0, .2, -.1], [-s * .2, .55, -.14], [-s * .5, .7, -.16]], [.08, .06, .01], 5); k.box('gold', s * .2 - .16, -.14, -.14, s * .2 + .2, .06, .14, .05); k.box('ember', -.06, .06, .22, .06, .16, .24); }); }
        k.at(0, 5.3, 0, () => { k.lathe('violet', [[0, 0], [.3, .1], [.38, .4], [0, 1.1]], { n: 6 }); k.ring('gold', .2, .42, 0, .14, { n: 12 }); });
        shard(k, [[-2.2, .4, -.6, .26, 1.1, .34], [-1.7, .4, -.8, .22, .8, .1], [1.8, .4, -.8, .24, .95, -.1], [2.25, .4, -.55, .26, 1.15, -.36], [-2.3, .4, .5, .18, .62, .4], [-1.9, .4, .7, .13, .42, .1], [2.3, .4, .6, .18, .66, -.36], [0, .4, -.8, .22, .7, 0], [.34, .4, -.7, .15, .46, -.3]], 'violet');
      });
      const chimes = []; [[7, .72, 4.95, .2], [5, 1.02, 3.5, .31]].forEach(([n, gap, y, r], row) => { for (let i = 0; i < n; i++) { const c = kit(), u = (i - (n - 1) / 2), big = r * (1.16 - i * .07), h = big * (row ? 4.2 : 4.6); if (row && i === 2) continue; c.tube('gold', [[0, 0, 0], [0, -.26, 0]], .03, 4); c.lathe('gold', [[0, -.2], [big * .7, -.26], [big * .8, -.4]], { n: 6 }); c.at(0, -.36, 0, () => c.spike('violet', big, h, 6), { rz: PI }); const g = c.done(); g.position.set(u * gap, y, Z); chimes.push([g, chimes.length]); } });
      return { base: base.done(), body: k.done(), moving: chimes.map(c => c[0]), seat: seat('indigo', 'violet', 'gold', 6), eye: [0, 2.72, Z, 1.9], run(t, p) { chimes.forEach(([g, i]) => { const s = loop(t * (.8 + p * .6), 3.4, i * .28); g.rotation.x = .22 * Math.exp(-s * 1.6) * Math.sin(s * 9); g.rotation.z = .03 * Math.sin(t * 1.4 + i); }); } };
    },
    // 聚阳仪：浑天仪样的金环，正午把日光收成一束
    sun() {
      const Y = 3.55, Z = .2, base = kit(), k = kit(); base.at(0, 0, Z, () => { base.lathe('stoneTile', [[3, 0], [3, .2], [2.8, .32]], { n: 8, turn: PI / 8, across: 20 }); base.face('dial', Array.from({ length: 24 }, (_, i) => [Math.sin(i / 24 * TAU) * 2.8, .34, Math.cos(i / 24 * TAU) * 2.8]), Array.from({ length: 24 }, (_, i) => [.5 + Math.sin(i / 24 * TAU) * .5, .5 + Math.cos(i / 24 * TAU) * .5])); base.lathe('stone', [[2.86, .3], [2.6, .33]], { n: 8, turn: PI / 8 }); });
      k.at(0, 0, Z, () => { k.around(4, () => { k.tube('copper', [[0, .36, 1.1], [0, .7, 1.8], [0, 1.6, 2.02], [0, 2.4, 1.7], [0, 3.1, 1.9], [0, Y - .1, 2.5]], [.3, .27, .22, .18, .17, .2], 8); k.tube('gold', [[0, 2.6, 1.84], [0, 2.9, 2.3], [0, 2.7, 2.62]], [.1, .08, .02], 5); k.at(0, Y - .02, 2.62, () => { k.box('gold', -.2, -.16, -.2, .2, .2, .34, .08); for (const s of [-1, 1]) k.tube('gold', [[s * .1, .18, 0], [s * .2, .5, -.16], [s * .16, .7, -.4]], [.06, .05, .01], 5); }); k.at(0, .36, 1.5, () => k.box('bronze', -.3, 0, -.5, .3, .2, .6, .08)); }, PI / 4);
        k.lathe('bronze', [[.95, .33], [.8, .6], [.3, .9], [.2, 1.1]], { n: 12 }); k.at(0, Y, 0, () => { k.ring('goldMeander', 2.5, 2.78, -.09, .09, { n: 40, side: 'gold', across: 20 }); k.at(0, 0, 0, () => k.ring('copper', 2.42, 2.66, -.1, .1, { n: 40, side: 'gold', across: 20 }), { rz: PI / 2 }); }); k.at(0, Y + 2.6, 0, () => { k.lathe('gold', [[.3, 0], [.2, .14], [.26, .3], [0, .9]], { n: 8 }); }); });
      const rings = [[2.28, .12, 'gold'], [1.96, .1, 'copper'], [1.64, .09, 'gold']].map(([r, w, m]) => { const q = kit(); q.ring(m, r - .13, r, -w, w, { n: 36, side: m, across: 12 }); q.around(12, () => q.box(m === 'gold' ? 'copper' : 'gold', -.04, -w - .03, r - .15, .04, w + .03, r + .02, .01)); const g = q.done(); g.position.set(0, Y, Z); return g; });
      const l = kit(); l.at(0, 0, 0, () => { l.ring('goldCloud', .78, 1, -.1, .1, { n: 20, across: 8 }); l.around(8, () => l.plate('gold', [[-.12, .96], [.12, .96], [0, 1.34]], -.03, .03)); for (let i = 0; i < 8; i++) l.at(0, 0, 0, () => 0); }, { rx: PI / 2 }); const lens = l.done(); lens.position.set(0, Y, Z); lens.rotation.x = .75;
      return { base: base.done(), body: k.done(), moving: [...rings, lens], seat: seat('bronze', 'gold', 'gold', 8), eye: [0, Y, Z, 1.9], run(t) { rings[0].rotation.set(1.1, t * .5, 0, 'YXZ'); rings[1].rotation.set(.5, -t * .7 + 1, 0, 'YXZ'); rings[2].rotation.set(1.4, t * .9 + 2, .3, 'YXZ'); } };
    },
  };

  function build(kind, { bare = false } = {}) {
    const root = new T.Group(), m = MAKE[kind](), heart = eye(KINDS[kind].color), [x, y, z, size] = m.eye; heart.position.set(x, y, z); heart.scale.setScalar(size); heart.visible = !bare; m.seat.position.set(0, 0, WORK);
    const parts = {}; for (const [name, o] of Object.entries({ base: m.base, shell: m.shell, legs: m.legs, hill: m.hill, body: m.body, crown: m.crown, seat: m.seat, lights: m.lights, heart, ...m.moving })) if (o) { const h = parts[name] = new T.Group(); h.add(o); root.add(h); }
    const d = { root, kind, heart, parts, eye: m.eye, run(t, p = .4, more = {}) { m.run(t, p, more); heart.charge(heart.visible ? more.charge ?? 1 : 0, t); } }; d.run(0, .3); return d;
  }
  // ---------------------------------------------------------------- 设备里放出来的天气
  const WATER = [0xcfeef4, 0x9fd6e8, 0xffffff, 0x86c4de, 0x6bb4d6];
  const sheet = (x0, y0, z0, x1, y1, z1) => { const g = new T.BoxGeometry(x1 - x0, y1 - y0, z1 - z0), uv = g.attributes.uv; for (let i = 0; i < uv.count; i++) uv.setXY(i, uv.getX(i) * .9, uv.getY(i) * .9); const o = new T.Mesh(g, new T.MeshLambertMaterial({ map: S.maps.water, transparent: true, opacity: .9 })); o.position.set((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2); return o; };
  // 水淋在轮顶，贴着轮缘往右转下去，再落进池里
  const cascade = (n, { y, r, z, w, to, turn = 1.75 }) => S.swarm(n, { colors: WATER }, (i, t) => { const k = loop(t * (.42 + noise(i) * .1) + noise(i, 3), 1), d = (noise(i, 5) - .5) * w, s = .1 + noise(i, 6) * .13; if (k < .6) { const a = -.12 + k / .6 * turn, q = r + noise(i, 4) * .14; return [Math.sin(a) * q, y + Math.cos(a) * q, z + d, s * 1.5, s * 1.3, s * 1.5, 0]; } const f = (k - .6) / .4, q = r + .1; return [Math.sin(turn) * q + f * .25 + (noise(i, 8) - .5) * .2, mix(y + Math.cos(turn) * q, to, f * f), z + d, s, s * 2.4, s]; });
  const WEATHER = {
    fire() {
      const g = new T.Group(), tongues = S.swarm(120, { colors: [0xffd27a, 0xff9a3d, 0xff6a1f], glow: true }, (i, t, p) => { const k = loop(t * (.8 + noise(i) * .5) + noise(i, 2), 1), s = (.24 - .15 * k) * (.45 + p * .65) * (.7 + noise(i, 6) * .6); return [(noise(i, 1) - .5) * mix(1.5, .95 + (1 - p) * .3, k), mix(1.02, 1.2, k) + (Math.sin(k * 3.1) * .5 + noise(i, 4) * .5) * (.25 + p * .75), 1.62 + k * (.35 + p * 1.5), s, s, s]; });
      const sparks = S.swarm(46, { colors: [0xffe2a0, 0xff9a3d], glow: true }, (i, t, p) => { const k = loop(t * (.3 + noise(i) * .3) + noise(i, 2), 1), s = .1 * (1 - k), top = i % 3 === 0; return [(noise(i, 1) - .5) * (top ? 1 : 2.4) + Math.sin(t * 2 + i) * .2, (top ? 5.6 : 1) + k * (top ? 2.2 : 3.4), top ? -.75 + (noise(i, 3) - .5) : 1.8 + noise(i, 3) * 1.4, s, s, s]; }), heat = S.halo(0xff8a2e, 4.4); heat.position.set(0, 1.4, 2.7); g.add(tongues, sparks, heat);
      g.run = (t, p) => { tongues.run(t, p); sparks.run(t, Math.max(.2, p)); heat.set(p > .5 ? p * .5 : p * .2); }; return g;
    },
    ice() {
      const g = new T.Group(), wind = S.swarm(150, { colors: [0xffffff, 0xd8f0ff, 0xbfe6ff], glow: true }, (i, t, p) => { const k = loop(t * (.5 + noise(i) * .4) * (.5 + p * .8) + noise(i, 2), 1), a = noise(i, 1) * TAU + k * 2.2, r = .5 + Math.sqrt(noise(i, 3)) * 1.75, w = k < .5 ? mix(1, .3, ease(k * 2)) : mix(.3, .62, (k - .5) * 2), y = k < .5 ? mix(3.5, 1.55, ease(k * 2)) : mix(1.55, 1, (k - .5) * 2), s = (.045 + .05 * noise(i, 5)) * (.6 + p * .5); return [Math.sin(a) * r * w, y + Math.cos(a) * r * w, .1 + k * (2.4 + p * 3.8), s, s, s * (1 + p * 4)]; });
      const rime = S.swarm(70, { colors: [0xffffff, 0xe3f4ff] }, (i, t, p) => { const x = (i % 10) - 4.5, z = .95 + Math.floor(i / 10) * .6, k = clamp((p * 1.5 - Math.hypot(x * .7, z - .6) / 5.4) * 2); return k > .02 && noise(i, 6) > .2 ? [x * .62, .05, z, .6 * k, .06 + .05 * noise(i), .6 * k] : null; }), cold = S.halo(0x9fdcff, 6); cold.position.set(0, 3.5, .1); g.add(wind, rime, cold);
      g.run = (t, p) => { wind.run(t, p); rime.run(t, p); cold.set(p * .32); }; return g;
    },
    tide() {
      const g = new T.Group(), flow = cascade(150, { y: 3.3, r: 2.56, z: -1.15, w: .95, to: .7 }), pool = S.swell(-3.2, -2.3, 16, 8, .4, .1, .9);
      const spout = S.swarm(26, { colors: WATER }, (i, t) => { const k = loop(t * 1.3 + noise(i, 3), 1); return [mix(-.18, .25, k), 6.12 - k * k * .5, -1.15 + (noise(i, 5) - .5) * .5, .2, .24, .2]; }), foam = S.swarm(26, { colors: [0xffffff, 0xdff3fa] }, (i, t) => { const k = loop(t * .9 + noise(i, 2), 1), s = .22 * (1 - k); return [2.7 + (noise(i, 1) - .5) * 1.1, .72 + Math.sin(k * 3.1) * .6 * noise(i, 4), -1.15 + (noise(i, 6) - .5) * 1.5, s, s, s]; });
      const hits = [-.86, 0, .86].map((x, n) => S.swarm(30, { colors: [0xffffff, 0xcdeffa, 0x8fd2ea] }, (i, k) => { const a = noise(i, 1, n) * TAU, r = k * 1.9 * (.3 + noise(i, 2)), s = .15 * (1 - k); return [x + Math.cos(a) * r, 1.05 + k * 3.6 * (.35 + noise(i, 3)) - 4.6 * k * k, 3 + Math.sin(a) * r, s, s, s]; }));
      const over = S.swarm(90, { colors: WATER }, (i, k) => { const q = clamp(k * 1.5 - noise(i) * .5); if (q <= 0 || q >= 1) return null; const s = .26 * (1 - q * .5); return [(noise(i, 1) - .5) * 5.4, .92 + Math.sin(q * 3.1) * .55 * (.5 + noise(i, 3)) - q * q * .85, .9 + q * 1.5, s, s, s]; });
      g.add(flow, pool, spout, foam, over, ...hits, sheet(-2.6, 6.06, -1.5, -.7, 6.26, -.8));
      g.run = (t, p, { surge = -1 } = {}) => {
        flow.run(t); spout.run(t); foam.run(t); const s = surge, up = s < 0 ? 0 : Math.sin(clamp(s) * PI) ** .8, front = mix(-3, 1.6, span(s, .05, .5));
        pool.run((x, z) => { const calm = .5 + .05 * Math.sin(z * 2.4 + t * 3) + .04 * Math.sin(x * 1.9 - t * 2), crest = s < 0 ? 0 : Math.exp(-((z - front) ** 2) * 1.8) * .95 * (1 - span(s, .45, .7)); return [calm + up * .32 + crest, clamp(crest * 1.1 + (Math.hypot(x - 2.7, z + 1.15) < 1 ? .5 : 0))]; });
        over.visible = s > .36 && s < .98; if (over.visible) over.run(span(s, .36, .98)); hits.forEach((h, i) => { const k = (s - .34 - i * .2) / .3; h.visible = s >= 0 && k > 0 && k < 1; if (h.visible) h.run(k); });
      }; return g;
    },
    storm() {
      const g = new T.Group(), cloud = S.swarm(64, { colors: [0x574873, 0x463a60, 0x6a5a8a, 0x3a3052], cast: true }, (i, t, p) => { const k = clamp(p * 1.4 - noise(i) * .4), a = noise(i, 2) * TAU + t * (.22 + .1 * noise(i, 7)), r = .9 + Math.sqrt(noise(i, 1)) * 2.7 * (.5 + .5 * p); return [Math.sin(a) * r, 9.6 + (noise(i, 3) - .25) * (1.9 - r * .2) + Math.sin(t * .8 + i * 2) * .08 + r * .16, 3 + Math.cos(a) * r, (1 + noise(i, 4) * 1.3) * k, (.5 + noise(i, 5) * .55) * k, (1 + noise(i, 6) * 1.1) * k, a]; });
      const crackle = S.swarm(30, { colors: [0xe6d6ff, 0xb9a0ff], glow: true }, (i, t, p) => { const n = Math.floor(t * 9 + i * .37), on = noise(n, i) < p * .55; if (!on) return null; const a = noise(n, i, 2) * TAU, r = .3 + noise(n, i, 3) * .7; return [Math.sin(a) * r, 5.1 + noise(n, i, 4) * 2.2, 3 + Math.cos(a) * r, .05, .05 + noise(n, i, 5) * .3, .05]; }), flash = S.halo(0xd9c6ff, 7), crown = S.halo(0xd9c6ff, 7); flash.position.set(0, 1.3, 3); crown.position.set(0, 7.6, 3); g.add(cloud, crackle, flash, crown);
      const bolts = []; g.bolt = (at, big) => { const add = (a, b, d) => { const l = S.lightning(a, b); g.add(l); bolts.push([l, at + d]); }; for (const dx of big ? [-1.5, .2, 1.6] : [(bolts.length % 3 - 1) * 1.2]) add([dx, 10.4, 2.4], [0, 8.6, 3], 0); for (const dx of big ? [-.35, 0, .35] : [0]) add([dx * .3, 3.35, 3], [dx * 1.6, 1.05, 3], .07); if (big) for (let i = 0; i < 4; i++) { const a = i * PI / 2 + .4; add([Math.sin(a) * 2.8, 5.5, 3 + Math.cos(a) * 2.8], [0, 6, 3], .03); } };
      g.run = (t, p) => { cloud.run(t, p); crackle.run(t, p); let f = 0; bolts.forEach(([b, at]) => { b.strike(t, at); const k = t - at; if (k > 0 && k < .6) f = Math.max(f, 1 - k / .6); }); flash.set(f * .9); crown.set(f * .8); g.flash = f; }; g.flash = 0; return g;
    },
    wood() {
      const g = new T.Group(), motes = S.swarm(60, { colors: [0xd9ff8a, 0xa4f07a, 0xffef9a], glow: true }, (i, t) => { const k = loop(t * .22 + noise(i, 2), 1), a = noise(i, 1) * TAU + k * 4, r = (1 - k) * 1.1 + .25, s = .1 * Math.sin(k * 3.14); return [Math.sin(a) * r, mix(2.6, 1.2, k) + Math.sin(k * 3.1) * .9, mix(.3, 3, k) + Math.cos(a) * r * .4, s, s, s]; }), glow = S.halo(0xa8f07a, 3.6), petals = S.swarm(18, { colors: [0xf9d0dd, 0xefb0c6] }, (i, t) => { const k = loop(t * .12 + noise(i, 2), 1); return [(noise(i, 1) - .5) * 5 + Math.sin(t + i) * .4, 5.2 - k * 5, .2 + (noise(i, 3) - .5) * 5, .1, .03, .1, t + i]; }); glow.position.set(0, 2.5, .6); g.add(motes, glow, petals);
      g.run = (t, p) => { motes.run(t); petals.run(t); glow.set(.3 + .15 * Math.sin(t * 2) + p * .1); }; return g;
    },
    fall() {
      const g = new T.Group(), curtain = S.swarm(90, { colors: WATER }, (i, t) => { const k = loop(t * 1.1 + noise(i, 3), 1); return [(noise(i, 1) - .5) * 1.6, 5.56 - k * k * .9, 2.1 + k * .85, .2, .34, .16]; }), flow = cascade(120, { y: 2.86, r: 1.82, z: 3, w: .62, to: .3 }), mist = S.swarm(34, { colors: [0xffffff, 0xe4f6f6], opacity: .55 }, (i, t) => { const k = loop(t * .3 + noise(i, 2), 1), s = .2 + k * .5; return [1.9 + (noise(i, 1) - .5) * 1.6, .3 + k * 1.1, 3 + (noise(i, 4) - .5) * 1.6, s, s * .6, s]; }), sparks = S.swarm(30, { colors: [0xffe2a0, 0xffb04a], glow: true }, (i, t) => { const k = loop(t * 1.5 + noise(i, 2), 1), s = .07 * (1 - k); return [-.2 - k * (1 + noise(i, 1) * 1.4), 1.12 + k * (1 + noise(i, 3)) - 1.5 * k * k, 3 + (noise(i, 4) - .5) * k, s, s, s]; });
      g.add(curtain, flow, mist, sparks, sheet(-.84, 5.42, -1.2, .84, 5.6, 2.1)); g.run = t => { curtain.run(t); flow.run(t); mist.run(t); sparks.run(t); }; return g;
    },
    crystal() {
      const g = new T.Group(), rings = S.swarm(96, { colors: [0xf0a8ff, 0xd58bff], glow: true, opacity: .8, add: true }, (i, t, p) => { const n = i >> 5, a = (i & 31) / 32 * TAU, k = loop(t * (.3 + p * .25) + n / 3, 1), r = mix(.5, 1.5, k), s = .11 * (1 - k * .8); return [Math.cos(a) * r, mix(2.72, 1.3, k) + Math.sin(a) * r, mix(.7, 3.2, k), s, s, s]; }), dust = S.swarm(40, { colors: [0xf6c9ff, 0xb78bff], glow: true }, (i, t) => { const s = .08 * (.5 + .5 * Math.sin(t * 1.6 + i)); return [(noise(i, 1) - .5) * 6, .6 + loop(noise(i, 2) + t * .05, 1) * 5, .5 + (noise(i, 3) - .5) * 3, s, s, s]; }); g.add(rings, dust); g.run = (t, p) => { rings.run(t, p); dust.run(t); }; return g;
    },
    sun() {
      const g = new T.Group(), rays = [[-.5, .34], [.1, .6], [.6, .3]].map(([x, w]) => { const b = S.beam(0xffdf90, w); g.add(b); return [b, x]; }), ray = S.beam(0xffe9a8, .2), hot = S.halo(0xffe2a0, 2.6), core = S.halo(0xffe08a, 4.6), motes = S.swarm(36, { colors: [0xfff0c0, 0xffd978], glow: true }, (i, t) => { const k = loop(t * .5 + noise(i, 2), 1), a = noise(i, 1) * TAU, r = .5 * (1 - k); return [Math.cos(a) * r, mix(3.5, 1, k), mix(.3, 3, k) + Math.sin(a) * r, .06, .06, .06]; }); hot.position.set(0, 1.05, 3); core.position.set(0, 3.55, .2); g.add(ray, hot, core, motes);
      g.run = (t, p) => { rays.forEach(([b, x], i) => { b.set([x * 2 - 2.6, 9.6, -2.4], [x * .5, 3.7, .2], .16 + .06 * Math.sin(t * 2 + i)); }); ray.set([0, 3.5, .3], [0, 1, 3], .8); hot.set(.7 + .2 * Math.sin(t * 5)); core.set(.45); motes.run(t); }; return g;
    },
  };
  const weather = kind => WEATHER[kind]();
  // 小图用：设备连着它的天气
  function whole(kind) { const d = build(kind), w = weather(kind), g = new T.Group(); g.add(d.root, w); if (kind === 'storm') for (let a = .6; a < 40; a += 1.9) w.bolt(a, Math.round(a * 10) % 3 === 0); return { root: g, run(t, p) { const surge = kind === 'tide' ? loop(t, 3) / 1.9 : -1; w.run(t, p, { surge: surge < 1 ? surge : -1 }); d.run(t, p, { flash: w.flash ?? 0, ...(kind === 'tide' ? { surge: surge < 1 ? surge : -1 } : {}) }); } }; }
  // 还没装设备的空基座
  function empty() { const k = kit(); k.at(0, 0, .2, () => { k.lathe('stoneTile', [[2.7, 0], [2.7, .2], [2.5, .32]], { n: 8, turn: PI / 8, across: 18 }); k.lathe('stoneMeander', [[2.52, .32], [0, .32]], { n: 8, turn: PI / 8, across: 8 }); k.ring('copper', .5, .72, .3, .42, { n: 12 }); k.around(4, () => k.box('copper', -.07, .3, .9, .07, .38, 2.1, .02), PI / 4); }); return k.done(); }

  return { KINDS, WORK, build, weather, whole, seat, eye, empty, slam, loop };
})();
