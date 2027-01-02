'use strict';
// 「北原—东海 · 冻港双塔跨海高桥」真实 MC 方块模型（1:1 桥面与高塔断面比例）
window.BRIDGE_MODEL = (() => {
  const S = window.Stage, { clamp, ease, span, mix, noise } = S;

  // 坐标约定：
  // X: -36..+36（北原冻崖 -> 深海海峡 -> 东海低平海岸）
  // Y: 0（深海基底）, 2（海床）, 12（海平面）, 13（东海官道）, 16（北原冻崖官道）, 24（高桥桥面）, 33（塔顶/中跨牌坊顶）
  // Z: -10..+10（剖面模式隐藏两座塔 Z >= 3 的近侧外墙，露出塔内双井升降台）
  const X0 = -36, X1 = 36, Z0 = -10, Z1 = 10;
  const Y_SEA = 12, Y_BED = 2, Y_NORTH = 16, Y_EAST = 13, Y_DECK = 24;
  const key = (x, y, z) => x + ',' + y + ',' + z;

  function tree(set, x, y, z, log, leaf, h = 4) {
    for (let i = 0; i < h; i++) set(x, y + i, z, log);
    for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) for (let dy = 0; dy <= 2; dy++) {
      if (Math.abs(dx) + Math.abs(dz) + dy > 3) continue;
      if (dy === 0 && dx === 0 && dz === 0) continue;
      set(x + dx, y + h - 1 + dy, z + dz, leaf);
    }
  }

  function buildVoxels() {
    const main = new Map();
    const towerFront = new Map();
    const put = (map, x, y, z, name) => {
      const k = key(x, y, z);
      if (!name) map.delete(k); else map.set(k, name);
    };
    const set = (x, y, z, name) => put(main, x, y, z, name);

    // 1. 地形基底：西岸北原冻崖、中间深海海床（Y=2）、东岸东海浅岸
    for (let x = X0; x <= X1; x++) {
      for (let z = Z0; z <= Z1; z++) {
        const n = (noise(x * .22, z * .22, 4) - .45) * 1.6;
        let h;
        if (x <= -23) h = Math.round(Y_NORTH + (Math.abs(z) > 4 ? Math.max(0, n + .8) : 0));
        else if (x < -17) h = Math.round(mix(Y_NORTH, Y_BED, ease((x + 23) / 6)));
        else if (x <= 17) h = Math.round(Y_BED + Math.max(0, n));
        else if (x < 23) h = Math.round(mix(Y_BED, Y_EAST, ease((x - 17) / 6)));
        else h = Math.round(Y_EAST + (Math.abs(z) > 4 ? Math.max(0, n + .5) : 0));

        for (let y = 0; y <= h; y++) {
          const top = y === h;
          let blk = 'stone';
          if (x <= -18) {
            if (top && y >= Y_NORTH) blk = 'snow';
            else if (y >= Y_SEA && y < Y_NORTH && x > -23) blk = (y + z) % 3 === 0 ? 'blue_ice' : 'packed_ice';
            else blk = y < 6 ? 'deepslate' : 'andesite';
          } else if (x >= 18) {
            if (top && y >= Y_EAST) blk = Math.abs(z) > 5 || x < 26 ? 'sand' : 'grass';
            else if (y >= Y_SEA - 1 && x < 22) blk = 'prismarine';
            else blk = y < 6 ? 'deepslate' : 'sand';
          } else {
            blk = top ? ((x + z) & 1 ? 'gravel' : 'sand') : 'deepslate';
          }
          set(x, y, z, blk);
        }
      }
    }

    // 2. 两岸官道与植被
    for (let x = X0; x <= -24; x++) for (let z = -2; z <= 2; z++) {
      set(x, Y_NORTH, z, Math.abs(z) === 2 ? 'polished_andesite' : 'stone_bricks');
    }
    for (let x = 24; x <= X1; x++) for (let z = -2; z <= 2; z++) {
      set(x, Y_EAST, z, Math.abs(z) === 2 ? 'prismarine_bricks' : 'polished_andesite');
    }
    tree(set, -33, Y_NORTH + 1, -7, 'spruce_log_', 'spruce_leaves', 5);
    tree(set, -30, Y_NORTH + 1, 7, 'spruce_log_', 'spruce_leaves', 4);
    tree(set, 31, Y_EAST + 1, -7, 'oak_log_', 'oak_leaves', 4);
    tree(set, 33, Y_EAST + 1, 6, 'oak_log_', 'oak_leaves', 3);

    // 3. 三座深海主桥墩（X = -10, 0, +10，直插 Y=2 海床至 Y_DECK-1）
    for (const px of [-10, 0, 10]) {
      const seaSide = px >= 0;
      for (let x = px - 1; x <= px + 1; x++) {
        for (let z = -4; z <= 4; z++) {
          for (let y = 1; y < Y_DECK; y++) {
            const foot = y <= Y_SEA + 1;
            const body = Math.abs(z) <= 3 && (x === px || Math.abs(z) >= 2);
            if (!foot && !body) continue;
            const blk = foot
              ? (seaSide ? 'dark_prismarine' : 'deepslate_bricks')
              : (seaSide ? (y > 20 ? 'prismarine_bricks' : 'tuff_bricks') : 'stone_bricks');
            set(x, y, z, blk);
          }
        }
      }
      // 桥墩上方悬臂拱托（向两侧外挑支撑桥面）
      for (let dx = -4; dx <= 4; dx++) {
        const drop = Math.floor(Math.abs(dx) * 0.75);
        for (const z of [-3, 3]) {
          for (let y = Y_DECK - 4 + drop; y < Y_DECK; y++) {
            set(px + dx, y, z, seaSide ? 'prismarine_bricks' : 'tuff_bricks');
          }
        }
      }
    }

    // 4. 高位跨海长桥主体（X = -19..+19, 桥面 Y_DECK=24, 净宽 7 [Z=-3..+3]）
    for (let x = -19; x <= 19; x++) {
      const eastHalf = x > 0;
      for (let z = -4; z <= 4; z++) {
        const edge = Math.abs(z) === 4;
        const curb = Math.abs(z) === 3;
        // 桥底主梁
        if (Math.abs(z) <= 3) set(x, Y_DECK - 1, z, eastHalf ? 'dark_prismarine' : 'deepslate_bricks');
        // 桥面铺装（5 格主车道 + 两侧石缘）
        if (!edge) {
          set(x, Y_DECK, z, curb
            ? (eastHalf ? 'prismarine_bricks' : 'polished_deepslate')
            : (eastHalf ? 'polished_andesite' : 'stone_bricks'));
        }
        // 两侧护栏与灯柱（每 6 格一柱）
        if (edge) {
          const post = Math.abs(x) % 6 === 0;
          set(x, Y_DECK, z, eastHalf ? 'dark_prismarine' : 'tuff_bricks');
          set(x, Y_DECK + 1, z, post ? 'carved_tuff' : (eastHalf ? 'prismarine_bricks' : 'stone_bricks'));
          if (post) {
            set(x, Y_DECK + 2, z, 'tuff_bricks');
            set(x, Y_DECK + 3, z, eastHalf ? 'sea_lantern' : 'froglight');
          }
        }
      }
    }

    // 5. 海峡正中线州界牌坊（X = -1..+1, Y = Y_DECK..32）
    for (const z of [-4, 4]) {
      for (let y = Y_DECK + 1; y <= Y_DECK + 6; y++) {
        set(0, y, z, y === Y_DECK + 6 ? 'carved_tuff' : 'dark_oak_log_');
      }
    }
    for (let z = -5; z <= 5; z++) {
      set(0, Y_DECK + 6, z, 'stripped_dark_oak_log_');
      set(-1, Y_DECK + 7, z, 'deepslate_tiles');
      set(0, Y_DECK + 7, z, 'dark_oak_planks');
      set(1, Y_DECK + 7, z, 'deepslate_tiles');
      if (Math.abs(z) <= 4) set(0, Y_DECK + 8, z, 'polished_deepslate');
    }
    set(0, Y_DECK + 6, 0, 'gilded_blackstone');

    // 6. 两岸冻港桥头高塔（西塔 X=-25..-19，东塔 X=+19..+25；Z=-5..+5）
    // 近侧墙体 Z >= 3 放入 towerFront 层，剖面视角隐藏以看清塔内双井升降台
    const buildTower = (tx0, tx1, baseY, eastStyle) => {
      const wall = eastStyle ? 'prismarine_bricks' : 'stone_bricks';
      const trim = eastStyle ? 'dark_prismarine' : 'carved_tuff';
      const roof = eastStyle ? 'dark_prismarine' : 'deepslate_tiles';
      const outFaceX = eastStyle ? tx1 : tx0;
      const deckFaceX = eastStyle ? tx0 : tx1;

      const tset = (x, y, z, blk) => {
        if (z >= 3) put(towerFront, x, y, z, blk);
        else put(main, x, y, z, blk);
      };

      // 实心台基直抵海底/冻崖
      for (let x = tx0; x <= tx1; x++) for (let z = -5; z <= 5; z++) {
        for (let y = 1; y <= baseY; y++) set(x, y, z, y === baseY ? 'polished_andesite' : (eastStyle ? 'dark_prismarine' : 'deepslate_bricks'));
      }

      // 塔身外墙 + 门洞（底层外侧关门 + 上层桥面门洞）
      for (let x = tx0; x <= tx1; x++) {
        for (let z = -5; z <= 5; z++) {
          const perim = x === tx0 || x === tx1 || Math.abs(z) === 5;
          for (let y = baseY + 1; y <= Y_DECK + 6; y++) {
            const groundDoor = x === outFaceX && Math.abs(z) <= 2 && y <= baseY + 4;
            const deckDoor = x === deckFaceX && Math.abs(z) <= 2 && y >= Y_DECK + 1 && y <= Y_DECK + 4;
            if (groundDoor || deckDoor) { tset(x, y, z, null); continue; }
            if (perim) {
              const corner = (x === tx0 || x === tx1) && Math.abs(z) === 5;
              const belt = y === Y_DECK || y === Y_DECK + 5;
              tset(x, y, z, corner || belt ? trim : wall);
            }
          }
        }
      }

      // 上层桥面停靠楼板（留出两个 3×3 升降井道：Z=-3..-1 和 Z=+1..+3 的中区）
      const midX = (tx0 + tx1) / 2;
      for (let x = tx0 + 1; x <= tx1 - 1; x++) {
        for (let z = -4; z <= 4; z++) {
          const shaftA = Math.abs(x - midX) <= 1 && z >= -3 && z <= -1;
          const shaftB = Math.abs(x - midX) <= 1 && z >= 1 && z <= 3;
          if (shaftA || shaftB) continue;
          tset(x, Y_DECK, z, 'polished_andesite');
        }
      }
      // 井道木石立柱与照明灯
      for (const px of [midX - 2, midX + 2]) for (const pz of [-4, 0, 4]) {
        for (let y = baseY + 1; y <= Y_DECK + 5; y++) tset(px, y, pz, 'dark_oak_log_');
      }
      tset(midX, Y_DECK + 5, -4, eastStyle ? 'sea_lantern' : 'froglight');
      tset(midX, baseY + 4, -4, eastStyle ? 'sea_lantern' : 'froglight');

      // 塔顶出檐与楼脊
      for (let x = tx0 - 1; x <= tx1 + 1; x++) for (let z = -6; z <= 6; z++) {
        tset(x, Y_DECK + 6, z, 'dark_oak_planks');
        if (x >= tx0 && x <= tx1 && Math.abs(z) <= 5) tset(x, Y_DECK + 7, z, roof);
        if (Math.abs(x - midX) <= 1 && Math.abs(z) <= 4) tset(x, Y_DECK + 8, z, trim);
      }
      // 外侧门额州界匾额
      const signX = outFaceX + (eastStyle ? 1 : -1);
      for (let z = -2; z <= 2; z++) set(signX, baseY + 5, z, 'dark_oak_planks');
      set(signX, baseY + 5, 0, 'gilded_blackstone');
      set(signX, baseY + 4, -3, eastStyle ? 'sea_lantern' : 'froglight');
      set(signX, baseY + 4, 3, eastStyle ? 'sea_lantern' : 'froglight');
    };

    buildTower(-25, -19, Y_NORTH, false);
    buildTower(19, 25, Y_EAST, true);

    return { main, towerFront };
  }

  function liftDeckMesh() {
    const cells = new Map();
    for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) {
      cells.set(key(dx, 0, dz), Math.abs(dx) === 1 && Math.abs(dz) === 1 ? 'carved_tuff' : 'dark_oak_planks');
    }
    return S.voxelMesh(cells);
  }

  const BEATS = [
    {
      tab: '总览全貌',
      tag: '北原—东海海峡',
      tagKind: '',
      title: '冻港双塔跨海高桥全貌',
      summary: '完整保留 Y=36 深海海峡不抬浅海底，两岸由冻港高塔升至海面之上 50 格走跨海长桥，彻底避开传统官道桥深限制。',
      facts: [
        { kind: 'sea', text: '深海海峡总宽 400 格，海床压至 Y=36，每隔 48 格落深海主墩。' },
        { kind: 'add', text: '金丹初期放行；未达境界时关塔封闭，水面与高空灵压推返。' },
        { kind: '', text: '顺应北原高（93）、东海低（65）的地貌落差，分别由两岸双塔换层。' },
      ],
      from: 0, to: 5.2,
      caption: '北原冻崖与东海低岸之间保留完整深海海峡，双塔高桥一跨而过。',
    },
    {
      tab: '① 北原关塔',
      tag: '关口检查点',
      tagKind: 'add',
      title: '北原冻崖桥头关塔',
      summary: '西岸桥头高塔立于北原冻崖，底层三孔关门检验金丹初期修为后收散阵禁，普通生存舆图直传关闭后，此处为必经首探入口。',
      facts: [
        { kind: 'add', text: '金丹初期抵达北原关塔自动开禁并记为已通关。' },
        { kind: '', text: '塔楼与高桥本体受保护，防止撬墙钻进升降井。' },
        { kind: 'sea', text: '北原冻崖高出海面，塔内只需短升约 20 格即达高桥桥面。' },
      ],
      from: 5.2, to: 9.8,
      caption: '① 金丹修士沿北原官道抵达冻崖桥头关塔，阵禁光幕检验通过后放行入塔。',
    },
    {
      tab: '② 登塔升桥',
      tag: '双井高速升降',
      tagKind: 'old',
      title: '北原塔双井高速升降台',
      summary: '塔内并列两座 3×3 升降井（一上一下错峰运行，8 格/秒），北原侧升约 20 格仅需 2.5 秒即达桥面，外侧保留备梯。',
      facts: [
        { kind: '', text: '直接复用 SectLiftPlatform，跨州提速至 8 格/秒。' },
        { kind: 'add', text: '双井对向运行，多人同时过海不会互卡空厢。' },
      ],
      from: 9.8, to: 13.6,
      caption: '② 踏上北原塔内高速升降台，几秒直抵海面之上 50 格的高桥桥面。',
    },
    {
      tab: '③ 跨海长桥',
      tag: '深海主墩 · 中跨牌坊',
      tagKind: '',
      title: '高位跨海长桥与州界牌坊',
      summary: '桥面净宽 7 格（5 格主车道 + 两侧石缘护栏与海晶灯），中跨设州界牌坊标示北原—东海中线；桥下深海主墩直插海床。',
      facts: [
        { kind: 'sea', text: '桥面铺装在中跨牌坊处从北原寒青石平滑切换为东海海青石。' },
        { kind: 'add', text: '高桥本体内通行受护持；离开桥面划船或低境飞越海峡会触发推返。' },
      ],
      from: 13.6, to: 19.2,
      caption: '③ 沿 7 格宽跨海高桥穿过中跨州界牌坊，俯瞰桥下深海海峡与直插海床的主桥墩。',
    },
    {
      tab: '④ 东海落岸',
      tag: '48 格降落出关',
      tagKind: 'old',
      title: '东海桥头高塔降落出关',
      summary: '东海海岸低平贴近海面，抵达东海高塔后乘双井升降台直降约 48 格（约 6 秒）落至海岸官道，步入东海。',
      facts: [
        { kind: 'sea', text: '东海塔以暗海晶石与海晶灯收边，与北原青石冻崖形成鲜明地貌反差。' },
        { kind: '', text: '出关后接入东海主干官道，可继续激活东海州城 Waystones 传送亭。' },
      ],
      from: 19.2, to: 25.0,
      caption: '④ 进入东海高塔乘升降台直降落岸，走出关门即抵东海低平海岸官道。',
    },
  ];

  function build(root) {
    const vox = buildVoxels();
    const mMain = S.voxelMesh(vox.main);
    const mTowerFront = S.voxelMesh(vox.towerFront);
    root.add(mMain, mTowerFront);

    // 深海海峡水体（X=-21..+21, Y=2..12.5, Z=-10..+10）
    const sea = S.waterBox(42, 10.4, 20.8, .66);
    sea.position.set(0.5, 7.2, 0.5);
    root.add(sea);

    // 北原关门阵禁光幕（X=-25, Y=17..21, Z=-2..+2）
    const barrier = S.glowing(.28, 4.2, 5, 0xf0a248, .64);
    barrier.position.set(-25.1, 19.0, 0.5);
    root.add(barrier);

    // 境界防绕过带（水面推返带 + 高空压剑带，切到 zones 模式可见）
    const waterZone = S.glowing(9, 4.5, 20.6, 0x3ba5d8, .34);
    waterZone.position.set(0.5, 14.5, 0.5);
    const airZone = S.glowing(18, 9, 20.6, 0xe87b35, .24);
    airZone.position.set(0.5, 34.0, 0.5);
    waterZone.visible = false;
    airZone.visible = false;
    root.add(waterZone, airZone);

    // 海浪白沫与海风粒子
    const spray = S.swarm(48, { colors: [0xe6f7ff, 0xa8dbf0, 0xffffff], glow: true, opacity: .75 }, (i, t) => {
      if (i < 28) {
        // 桥墩周边海面浪沫
        const pier = [-10, 0, 10][i % 3];
        const a = (t * 1.1 + i * 1.7) % 6.283;
        const r = 2.6 + ((t * 1.5 + i * .3) % 2.4);
        return [pier + Math.cos(a) * r, Y_SEA + .55, Math.sin(a) * r * 1.5, .55, .14, .55];
      }
      // 高空海风线
      const u = (t * (.8 + noise(i, 1) * .4) + noise(i, 2)) % 1;
      return [mix(22, -22, u), 26 + noise(i, 3) * 8, (noise(i, 4) - .5) * 14, 2.4, .12, .12];
    });
    root.add(spray);

    // 四部升降轿厢（西塔 A/B，东塔 A/B）
    const wLiftA = liftDeckMesh(), wLiftB = liftDeckMesh();
    const eLiftA = liftDeckMesh(), eLiftB = liftDeckMesh();
    root.add(wLiftA, wLiftB, eLiftA, eLiftB);

    const hero = S.creature('figure');
    root.add(hero.root);

    const state = {
      mode: 'cutaway',
      setMode(mode) {
        state.mode = mode;
        mTowerFront.visible = mode !== 'cutaway';
        waterZone.visible = mode === 'zones';
        airZone.visible = mode === 'zones';
      },
      cam: [
        [0, [0, 18, 0], 14, 19, 108],        // 总览全貌
        [5.2, [-24, 19.5, 0], -24, 17, 38],  // ① 北原冻崖关塔
        [9.8, [-22, 21.5, 0], 14, 16, 36],   // ② 北原塔双井升降
        [13.6, [0, 23, 0], 18, 17, 56],      // ③ 跨海高桥与中跨牌坊
        [19.2, [22, 20, 0], 20, 16, 40],     // ④ 东海塔降落出关
        [25.0, [2, 18, 0], 14, 19, 104],     // 回到全局
      ],
      pins: [
        { text: '① 北原冻港关塔（金丹放行）', at: [-22, 34, 0], kind: 'add', from: 0, to: 10.5 },
        { text: '中跨州界牌坊', at: [0, 34, 0], kind: 'sea', from: 0, to: 5.1 },
        { text: '中跨州界牌坊（北原↔东海）', at: [0, 34, 0], kind: 'sea', from: 13.5, to: 19.0 },
        { text: '深海主桥墩（直插海床 Y=36）', at: [-10, 10, 4], kind: 'sea', from: 0, to: 5.1 },
        { text: '东海高塔（降 48 格落岸）', at: [22, 34, 0], kind: '', from: 0, to: 5.1 },
        { text: '② 北原双井升降台', at: [-22, 29, -2], kind: 'add', from: 9.8, to: 13.6 },
        { text: '④ 东海双井升降台（降落落岸）', at: [22, 29, -2], kind: '', from: 19.2, to: 25.0 },
        { text: '未达金丹：水面寒浪推返', at: [0, 16.5, 4], kind: 'sea', modes: ['zones'] },
        { text: '未达金丹：高空灵风压剑', at: [7.5, 34.0, 0], kind: 'add', modes: ['zones'] },
      ],
      update(t) {
        spray.run(t, 1);

        // 北原关门阵禁：6.2s–7.4s 打开
        const openK = ease(span(t, 6.2, 7.4));
        barrier.set(1 - openK);
        barrier.scale.y = Math.max(.02, 1 - openK);
        barrier.position.y = 17.0 + 2.0 * (1 - openK);

        // 西塔升降（10.4s -> 12.8s 载人升上桥面）
        const wUp = ease(span(t, 10.4, 12.8));
        const wyA = mix(Y_NORTH, Y_DECK, wUp);
        const wyB = mix(Y_DECK, Y_NORTH, (t * .22) % 1);
        wLiftA.position.set(-22, wyA, -2);
        wLiftB.position.set(-22, wyB, 2);

        // 东塔升降（20.2s -> 22.6s 载人降落东海海岸）
        const eDn = ease(span(t, 20.2, 22.6));
        const eyA = mix(Y_DECK, Y_EAST, eDn);
        const eyB = mix(Y_EAST, Y_DECK, (t * .2) % 1);
        eLiftA.position.set(22, eyA, -2);
        eLiftB.position.set(22, eyB, 2);

        // 修士过海路径
        let hx, hy = Y_NORTH + 1, hz = 0, walk = true;
        if (t < 6.4) {
          hx = mix(-34.5, -27.2, ease(span(t, .4, 6.0)));
          walk = t < 5.9;
        } else if (t < 10.2) {
          const p = ease(span(t, 7.2, 10.1));
          hx = mix(-27.2, -22, p);
          hz = mix(0, -2, p);
        } else if (t < 13.0) {
          hx = -22; hz = -2; hy = wyA + 1; walk = false;
        } else if (t < 20.0) {
          const p = ease(span(t, 13.0, 19.9));
          hx = mix(-22, 22, p);
          hz = p < .12 ? mix(-2, 0, p / .12) : (p > .88 ? mix(0, -2, (p - .88) / .12) : 0);
          hy = Y_DECK + 1;
        } else if (t < 22.8) {
          hx = 22; hz = -2; hy = eyA + 1; walk = false;
        } else {
          const p = ease(span(t, 22.8, 24.8));
          hx = mix(22, 34, p);
          hz = mix(-2, 0, ease(span(t, 22.8, 23.6)));
          hy = Y_EAST + 1;
        }
        hero.root.position.set(hx, hy, hz);
        hero.face(1, 0);
        hero.pose(walk ? 'walk' : (t > 5.8 && t < 7.2 ? 'sword_ready' : 'idle'), t * 1.45);
      },
    };
    state.setMode('cutaway');
    return state;
  }

  return { BEATS, LENGTH: 25.0, build };
})();
