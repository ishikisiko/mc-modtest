'use strict';
// 四套升降台造型（3×3 格底盘，踏面在 y=0）：现状过渡版 + 三套源仙美化方向
window.LIFTS = (() => {
  const S = Stage, K = Kit, T = S.T, { clamp, ease, mix } = S;

  // ---------------------------------------------------------------- 0. 现状过渡版（还原 SectLiftRenderer.java）
  function buildLegacy() {
    const k = K.kit();
    // 0.25 格厚扁平 3×3 方块板：外圈浅白玉石块 + 中心磨制安山岩
    for (let ix = -1; ix <= 1; ix++) for (let iz = -1; iz <= 1; iz++) {
      const mid = ix === 0 && iz === 0;
      k.box(mid ? 'slate:plain' : 'marble:plain', ix - .495, -.25, iz - .495, ix + .495, 0, iz + .495);
    }
    const car = k.done({ floor: -.25 });
    return {
      car,
      update() {},
      railMat: 'slate:plain',
      gateStyle: 'legacy',
      glowColor: 0x9db0c0,
      glowLine: 'silver',
      shaftTheme: 'stone',
    };
  }

  // ---------------------------------------------------------------- 1. 方向 A：玄铁灵辇（轿亭悬厢）
  function buildPavilion() {
    const k = K.kit();
    // 双层叠台底盘（y = -0.46 .. 0）：深玄铁回纹围边 + 四角青铜承墩
    k.box('iron:fret:gold', -1.48, -.28, -1.48, 1.48, 0, 1.48, .04, { top: 'slate:tiles' });
    k.box('bronze:edged:copper', -1.26, -.46, -1.26, 1.26, -.28, 1.26, .04);
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      k.box('bronze:studs:gold', sx * 1.32 - .22, -.38, sz * 1.32 - .22, sx * 1.32 + .22, .06, sz * 1.32 + .22, .03);
    }
    // 踏面中央发光玉青阵台（略高于踏面 0.015 防重叠闪烁）
    k.disc('slate:floor:gold:jade', 1.12, .016, 24, 2.24);

    // 三面镂空低栏（左、右、背；+Z 进门侧敞开）
    const rail = (x0, z0, x1, z1) => {
      k.box('iron:edged:gold', x0, .06, z0, x1, .64, z1, .02);
      k.box('bronze:fret:gold', x0 - .03, .64, z0 - .03, x1 + .03, .78, z1 + .03, .02);
      k.box('lacquer:plain', x0 - .04, .88, z0 - .04, x1 + .04, .98, z1 + .04, .02);
    };
    rail(-1.42, -1.16, -1.26, 1.16);
    rail(1.26, -1.16, 1.42, 1.16);
    rail(-1.16, -1.42, 1.16, -1.26);

    // 四角黑檀玄铁方柱（高 2.95 格）+ 铜箍腰节
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      const cx = sx * 1.32, cz = sz * 1.32;
      k.box('lacquer:edged:gold', cx - .14, .06, cz - .14, cx + .14, 2.95, cz + .14, .02);
      for (const cy of [.94, 2.02, 2.78]) {
        k.box('gold:plain', cx - .17, cy, cz - .17, cx + .17, cy + .12, cz + .17, .02);
      }
    }
    // 顶部四面穿枋横梁（留足净高 2.75 格）
    k.box('iron:fret:gold', -1.46, 2.74, -1.46, 1.46, 3.02, -1.22, .02);
    k.box('iron:fret:gold', -1.46, 2.74, 1.22, 1.46, 3.02, 1.46, .02);
    k.box('iron:fret:gold', -1.46, 2.74, -1.22, -1.22, 3.02, 1.22, .02);
    k.box('iron:fret:gold', 1.22, 2.74, -1.22, 1.46, 3.02, 1.22, .02);

    // 双层黛瓦四角攒尖檐顶（硬边 MC 阶梯瓦面 + 细金脊饰 + 顶心吊轴）
    k.loft('slate:tiles', [0, 0, 1.72, 1.72, 3.00], [0, 0, 1.32, 1.32, 3.26]);
    k.loft('slate:tiles', [0, 0, 1.36, 1.36, 3.24], [0, 0, .56, .56, 3.66]);
    k.box('bronze:edged:gold', -.58, 3.64, -.58, .58, 3.84, .58, .03);
    k.prism([[.36, 3.84], [.22, 4.18, 'gold:plain'], [.12, 4.55, 'iron:plain']], 8);
    // 檐心暖玉宫灯
    k.box('bronze:plain', -.18, 2.84, -.18, .18, 2.98, .18);
    k.box('sunglow:plain', -.13, 2.52, -.13, .13, 2.84, .13);
    k.box('bronze:plain', -.16, 2.46, -.16, .16, 2.52, .16);

    const car = k.done({ floor: -.46 });
    // 运行态进门侧防坠玉青光栏
    const bar1 = S.glowing(2.38, .07, .07, 0x74e8c4, .88); bar1.position.set(0, .55, 1.32);
    const bar2 = S.glowing(2.38, .07, .07, 0x74e8c4, .88); bar2.position.set(0, .92, 1.32);
    const coreHalo = S.glowing(2.2, .05, 2.2, 0x62dfba, .28); coreHalo.position.set(0, .03, 0);
    car.add(bar1, bar2, coreHalo);

    return {
      car,
      update(t, moving) {
        const g = moving ? .95 : .12;
        bar1.set(moving ? .9 : 0);
        bar2.set(moving ? .9 : 0);
        coreHalo.set(moving ? .55 + .2 * Math.sin(t * 6) : .15);
        K.shine('jade', g);
      },
      railMat: 'iron:fret:gold',
      gateStyle: 'slide',
      glowColor: 0x6ee2bc,
      glowLine: 'jade',
      shaftTheme: 'tuff',
    };
  }

  // ---------------------------------------------------------------- 2. 方向 B：青铜云台（敞口浮盘）
  function buildCloud() {
    const k = K.kit();
    // 八角青铜叠莲浮台（无顶盖，360° 观海视野）
    k.prism([
      [.45, -.78], [.92, -.54, 'bronze:edged:gold'],
      [1.34, -.32, 'teal:ruyi:gold'], [1.56, -.08, 'teal:fret:gold'],
      [1.56, 0, 'bronze:plain'], [0, 0, 'teal:plain'],
    ], 8);
    // 顶部青玉八卦灵阵
    k.disc('teal:floor:gold:jade', 1.34, .018, 24, 2.68);
    // 底部发光玉青托举环
    k.hoop(.48, .78, -.82, -.72, { n: 16, face: 'jade:plain', rim: 'jade:plain' });

    // 低矮青铜云纹栏板（仅 0.72 格高，+Z 出口敞开）
    const lowRail = (x0, z0, x1, z1) => {
      k.box('teal:ruyi:gold', x0, .04, z0, x1, .56, z1, .02);
      k.box('gold:plain', x0 - .03, .56, z0 - .03, x1 + .03, .68, z1 + .03, .02);
    };
    lowRail(-1.38, -.92, -1.24, .92);
    lowRail(1.24, -.92, 1.38, .92);
    lowRail(-.92, -1.38, .92, -1.24);

    // 四角 1.38 格高矮玉灯柱（不挡视野）
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      const cx = sx * 1.18, cz = sz * 1.18;
      k.box('bronze:edged:gold', cx - .14, .02, cz - .14, cx + .14, 1.02, cz + .14, .02);
      k.box('jade:plain', cx - .10, 1.02, cz - .10, cx + .10, 1.28, cz + .10);
      k.box('gold:plain', cx - .15, 1.28, cz - .15, cx + .15, 1.38, cz + .15, .02);
    }

    const car = k.done({ floor: -.82 });
    // 底部托举灵光柱 + 进门侧光丝
    const beam = S.glowing(1.1, 1.8, 1.1, 0x5be3be, .22); beam.position.set(0, -1.65, 0);
    const bar = S.glowing(2.1, .06, .06, 0x72ecc8, .85); bar.position.set(0, .62, 1.18);
    const sparks = S.swarm(22, { colors: [0x7ef2cf, 0xd8fff2, 0x45bfa0], opacity: .8 }, (i, t) => {
      const u = (t * .8 + i * .17) % 1;
      const a = i * 2.1 + t * 1.6, r = .7 + .5 * Math.sin(i);
      return [Math.cos(a) * r, mix(-1.4, .5, u), Math.sin(a) * r, .11, .28, .11];
    });
    car.add(beam, bar, sparks);

    return {
      car,
      update(t, moving) {
        beam.set(moving ? .32 + .1 * Math.sin(t * 7) : .12);
        bar.set(moving ? .88 : 0);
        sparks.run(t, moving ? 1 : .25);
        K.shine('jade', moving ? 1.1 : .35);
      },
      railMat: 'bronze:ticks:gold',
      gateStyle: 'drop',
      glowColor: 0x62e5c0,
      glowLine: 'jade',
      shaftTheme: 'prismarine',
    };
  }

  // ---------------------------------------------------------------- 3. 方向 C：玄枢机楼（齿链重厢）
  function buildGear() {
    const k = K.kit();
    // 厚重铆钉玄铁钢盘 + 重铜护角
    k.box('iron:studs:copper', -1.5, -.38, -1.5, 1.5, 0, 1.5, .04, { top: 'iron:edged:copper' });
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      k.box('copper:studs:gold', sx * 1.38 - .18, -.42, sz * 1.38 - .18, sx * 1.38 + .18, .14, sz * 1.38 + .18, .02);
    }
    // 踏面中央琥珀炉纹
    k.box('iron:slot:copper:ember', -.78, .005, -.78, .78, .03, .78);

    // 左右重型玄铁铜铆桁架与背栏
    for (const sx of [-1, 1]) {
      const x = sx * 1.36;
      k.box('iron:studs:copper', x - .12, .08, -1.36, x + .12, 3.12, -1.12, .02);
      k.box('iron:studs:copper', x - .12, .08, 1.12, x + .12, 3.12, 1.36, .02);
      k.box('bronze:edged:copper', x - .10, .08, -1.12, x + .10, 1.04, 1.12, .02);
      k.box('iron:plain', x - .08, 2.86, -1.24, x + .08, 3.12, 1.24);
      // 斜撑钢条
      k.at(x, 1.95, 0, m => m.box('copper:plain', -.06, -1.15, -.07, .06, 1.15, .07), { rx: .68 });
      k.at(x, 1.95, 0, m => m.box('copper:plain', -.06, -1.15, -.07, .06, 1.15, .07), { rx: -.68 });
    }
    // 背栏
    k.box('iron:studs:copper', -1.24, .08, -1.44, 1.24, 1.12, -1.26, .02);
    // 顶部粗铜滑轮横轴 + 暖琥珀吊灯
    k.box('copper:ticks:gold', -1.62, 2.94, -.22, 1.62, 3.28, .22, .03);
    k.box('iron:edged:copper', -.52, 2.86, -.36, .52, 3.38, .36, .03);
    k.box('ember:plain', -.22, 2.74, -.22, .22, 2.88, .22);

    const car = k.done({ floor: -.42 });

    // 左右两枚旋转青铜大齿轮（独立子对象，运行时真实转动）
    const makeGear = () => {
      const g = K.kit();
      g.hoop(.18, .58, -.10, .10, { n: 12, face: 'copper:edged:gold', rim: 'bronze:plain' });
      g.around(10, () => g.box('gold:plain', -.07, -.10, .54, .07, .10, .70, .01));
      const mesh = g.done({ floor: -.7 });
      mesh.rotation.z = Math.PI / 2;
      return mesh;
    };
    const gearL = makeGear(), gearR = makeGear();
    gearL.position.set(-1.66, 3.10, 0);
    gearR.position.set(1.66, 3.10, 0);
    const frontBar = S.glowing(2.36, .09, .09, 0xffa642, .85); frontBar.position.set(0, .86, 1.24);
    car.add(gearL, gearR, frontBar);

    return {
      car,
      update(t, moving, dir) {
        if (moving) {
          gearL.rotation.x += dir * .08;
          gearR.rotation.x += dir * .08;
        }
        frontBar.set(moving ? .9 : 0);
        K.shine('ember', moving ? 1.15 : .3);
      },
      railMat: 'iron:studs:copper',
      gateStyle: 'portcullis',
      glowColor: 0xffa642,
      glowLine: 'ember',
      shaftTheme: 'blackstone',
    };
  }

  // ---------------------------------------------------------------- 配套站台移门 + 玄石呼梯仪碑 + 井道背轨
  function buildStationKit(def, opts = {}) {
    const group = new T.Group();
    const buildGateLeaf = () => {
      const k = K.kit();
      if (def.gateStyle === 'legacy') {
        k.box('slate:plain', -.72, 0, -.08, .72, 1.5, .08);
      } else if (def.gateStyle === 'drop') {
        k.box('teal:ruyi:gold', -1.42, 0, -.10, 1.42, .86, .10, .02);
        k.box('gold:plain', -1.45, .86, -.12, 1.45, .96, .12, .01);
      } else if (def.gateStyle === 'portcullis') {
        k.box('iron:studs:copper', -1.44, 1.75, -.10, 1.44, 2.02, .10, .02);
        for (let x = -1.2; x <= 1.21; x += .48) k.box('iron:plain', x - .06, 0, -.07, x + .06, 1.82, .07);
        k.box('copper:plain', -1.42, .72, -.09, 1.42, .88, .09);
      } else {
        // 双扇玄铁回纹移门（单扇）
        k.box('iron:edged:gold', -.72, 0, -.10, .72, 2.25, .10, .02);
        k.box('bronze:fret:gold', -.66, .88, -.12, .66, 1.38, .12, .01);
      }
      return k.done({ floor: 0 });
    };

    let gateL, gateR, gateSingle;
    if (!opts.hideGate) {
      if (def.gateStyle === 'slide' || def.gateStyle === 'legacy') {
        gateL = buildGateLeaf(); gateR = buildGateLeaf();
        group.add(gateL, gateR);
      } else {
        gateSingle = buildGateLeaf();
        group.add(gateSingle);
      }
    }

    // 玄石呼梯仪碑（放在站台右侧 x = +2.15, z = +2.25；近景模式放轿厢右侧）
    const tk = K.kit();
    if (def.gateStyle === 'legacy') {
      tk.box('slate:plain', -.45, 0, -.45, .45, 1.0, .45);
    } else {
      const body = def.gateStyle === 'drop' ? 'teal:ticks:gold' : (def.gateStyle === 'portcullis' ? 'iron:studs:copper' : 'iron:edged:gold');
      const gem = def.gateStyle === 'portcullis' ? 'ember:plain' : 'jade:plain';
      tk.box('bronze:plain', -.42, 0, -.42, .42, .24, .42, .02);
      tk.box(body, -.32, .24, -.32, .32, 1.48, .32, .02);
      tk.box('gold:plain', -.36, 1.48, -.36, .36, 1.58, .36, .02);
      tk.box(gem, -.16, 1.58, -.16, .16, 1.88, .16, .02);
    }
    const terminal = tk.done({ floor: 0 });
    if (opts.hideGate) terminal.position.set(2.35, 0, .45);
    else terminal.position.set(2.15, 0, 2.25);
    group.add(terminal);

    function setOpen(k) {
      if (opts.hideGate) return;
      if (gateL && gateR) {
        gateL.position.set(mix(-.74, -1.96, k), 0, 1.82);
        gateR.position.set(mix(.74, 1.96, k), 0, 1.82);
      } else if (def.gateStyle === 'drop') {
        gateSingle.position.set(0, mix(0, -.92, k), 1.82);
      } else if (def.gateStyle === 'portcullis') {
        gateSingle.position.set(0, mix(0, 1.95, k), 1.82);
      }
    }
    setOpen(0);
    return { group, setOpen };
  }

  function buildShaftRails(def, h) {
    const k = K.kit();
    // 井道背壁（z = -1.78）双道竖直玄铁/青铜导轨 + 间隔灵纹标尺
    for (const x of [-1.05, 1.05]) {
      k.box(def.railMat, x - .14, -.6, -1.86, x + .14, h + 4.4, -1.62, .02);
    }
    for (let y = 0; y <= h + 3; y += 2.5) {
      k.box('bronze:plain', -1.16, y - .08, -1.88, 1.16, y + .08, -1.72);
    }
    const rails = k.done({ floor: -.6 });
    // 背壁导轨发光刻度条
    const strip = S.glowing(.16, h + 3.2, .08, def.glowColor, .68);
    strip.position.set(0, (h + 2.4) / 2, -1.74);
    rails.add(strip);
    return rails;
  }

  const CATALOG = [
    {
      id: 'legacy',
      tag: '当前游戏现状',
      tagKind: 'old',
      name: '现状过渡版（扁平砖台）',
      short: 'SectLiftRenderer 现有实现：9 块方块压扁至 0.25 格，无护栏、无导轨、无仪碑造型。',
      summary: '当前代码里只用 9 块压扁方块托住玩家，在普通宗门勉强可用，但放在州界大洞厅和跨海高塔里会显得单薄。',
      parts: [
        ['轿厢', '0.25 格厚扁平砖板，无立柱与护栏。'],
        ['门禁与终端', '简单单块方门与普通方台，缺少开合层次。'],
      ],
      fit: '仅作改版前后视觉对照基准。',
      build: buildLegacy,
    },
    {
      id: 'pavilion',
      tag: '方向 A · 推荐主推',
      tagKind: 'add',
      name: '玄铁灵辇（轿亭悬厢）',
      short: '深玄铁回纹双层叠台 + 发光玉青阵盘 + 四角攒尖黛瓦檐顶 + 双扇玄铁平推门。',
      summary: '稳重典雅的修仙轿亭，深色玄铁配细金回纹与单一玉青发光阵盘，和风鸣隧青石洞厅、各州关塔、千机阁及主城建筑语言完全统一。',
      parts: [
        ['底台与阵盘', '双层回纹玄铁叠台，正中嵌玉青阵台；运行时纹环亮起并升起进门防坠光丝。'],
        ['轿冠与立柱', '四角黑檀玄铁柱配铜箍，顶收双层黛瓦攒尖檐与暖玉宫灯，净高 2.8 格不压头。'],
        ['门禁与呼梯碑', '站台配双扇玄铁回纹平推门，侧立带玉青顶珠的玄石呼梯仪碑。'],
      ],
      fit: '最适合：五条山脊穿山隧道洞厅、主城阶楼与宗门高台。',
      build: buildPavilion,
    },
    {
      id: 'cloud',
      tag: '方向 B · 观景专配',
      tagKind: 'add',
      name: '青铜云台（敞口浮盘）',
      short: '无顶盖八角青铜叠莲浮台 + 底部玉青托举灵光 + 四角矮玉灯柱，360° 不遮海景。',
      summary: '完全去掉顶盖与高柱，用上阔下收的八角如意云纹浮台托举修士；上下 48 格跨海高塔时视线零遮挡，最出修仙飞升感。',
      parts: [
        ['八角叠莲底盘', '青铜黛绿如意云纹围边，正底透出玉青托举光环与上升流光粒子。'],
        ['低矮护栏', '三面仅 0.68 格细铜金云纹矮栏，四角 1.38 格矮玉灯柱，完全不挡海景。'],
        ['站台门禁', '停靠口采用下沉式玉青矮栏，到站平滑降入地坪。'],
      ],
      fit: '最适合：北原—东海冻港跨海高桥、洞天浮岛与高空观景台。',
      build: buildCloud,
    },
    {
      id: 'gear',
      tag: '方向 C · 重工机关',
      tagKind: 'add',
      name: '玄枢机楼（齿链重厢）',
      short: '铆钉玄铁重盘 + 两侧斜撑桁架 + 旋转青铜大齿轮 + 暖琥珀炉心纹与格栅闸门。',
      summary: '偏向修仙机关与工坊重工风格：两侧玄铁桁架配真实咬合转动的青铜齿轮和升降铁栅门，和魔域黑石重关及采掘工坊高度契合。',
      parts: [
        ['铆钉钢盘与桁架', '重铜防撞护角、左右交叉钢撑与顶部粗铜滑轮轴，结构力量感强。'],
        ['动态青铜齿轮', '轿顶两侧两枚大齿轮随升降正反转，踏面中央嵌暖琥珀炉心纹。'],
        ['格栅闸门', '站台采用铸铁竖栅升降门，到站向上收起放行。'],
      ],
      fit: '最适合：南疆—魔域镇魔关隧、魔域—中州天枢重关与大矿井。',
      build: buildGear,
    },
  ];

  return { CATALOG, buildStationKit, buildShaftRails };
})();
