'use strict';
// 四段州界三维演示：均由时间 t 决定，支持拖动进度条与旋转视角。
window.SCENES = (() => {
  const S = window.Stage, { clamp, ease, span, mix, noise } = S;

  const tree = (set, x, y, z, log, leaf, h = 4) => {
    for (let i = 0; i < h; i++) set(x, y + i, z, log);
    for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) for (let dy = 0; dy <= 2; dy++) {
      if (Math.abs(dx) + Math.abs(dz) + dy > 3) continue;
      if (dy === 0 && dx === 0 && dz === 0) continue;
      set(x + dx, y + h - 1 + dy, z + dz, leaf);
    }
  };

  const stele = (set, x, y, z) => {
    // 州界碑亭（简略实体方块构成：石台、四柱、中碑、木檐）
    for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) set(x + dx, y, z + dz, 'stone_bricks');
    for (const dx of [-2, 2]) for (const dz of [-2, 2]) for (let dy = 1; dy <= 3; dy++) set(x + dx, y + dy, z + dz, 'dark_oak_log_');
    set(x, y + 1, z, 'chiseled_stone_bricks');
    set(x, y + 2, z, 'polished_andesite');
    set(x, y + 3, z, 'carved_tuff');
    for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) set(x + dx, y + 4, z + dz, 'dark_oak_planks');
    for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) set(x + dx, y + 5, z + dz, 'deepslate_tiles');
  };

  const road = (set, x0, x1, yFn, zMid = 0) => {
    for (let x = x0; x <= x1; x++) {
      const y = yFn(x);
      for (let dz = -2; dz <= 2; dz++) {
        const edge = Math.abs(dz) === 2;
        set(x, y, zMid + dz, edge ? 'polished_andesite' : ((x + dz) & 3 ? 'stone_bricks' : 'mossy_stone_bricks'));
        for (let k = y - 1; k >= y - 4; k--) set(x, k, zMid + dz, 'stone');
      }
    }
  };

  // ---------------------------------------------------------------- 1. 现状：开放边无地形阻隔
  const openNow = {
    id: 'open_now',
    tab: '1. 现状：开放边',
    tag: '现状观察',
    tagKind: 'old',
    title: '东荒—灵岳开放边现状',
    summary: '现行代码里 5 条外环递进边跳过山脊与海峡生成。高度在 400 格内平滑过渡，玩家沿官道或林地可直接穿过。',
    facts: [
      { kind: 'old', text: '边界类型：passable=true, gate=false，无山脊和水道。' },
      { kind: 'old', text: '官道旁会放一座州界碑亭，群系过渡带半径 32 格。' },
      { kind: 'add', text: '炼气期玩家无需任何准备，徒步就能直接走出东荒。' },
      { kind: 'add', text: '加上舆图直传默认开启，跨州几乎没有关口感。' },
    ],
    note: '这段展示的是当前游戏里的实际状态，用来对照后面三段拟加改动。',
    length: 8.5,
    beats: [
      [0, 4.2, '东荒—灵岳目前是开放边：400 格平滑坡面，路旁只有一座州界碑亭。'],
      [4.2, 8.5, '没有山脊收束也没有环境压迫，炼气修士顺着官道可以直接走进灵岳。'],
    ],
    build(world) {
      const groundY = x => x < -2 ? 1 : (x > 4 ? 3 : Math.round(mix(1, 3, (x + 2) / 6)));
      const map = S.terrain(set => {
        for (let x = -13; x <= 13; x++) for (let z = -9; z <= 9; z++) {
          const base = groundY(x) + (Math.abs(z) > 4 ? Math.round((noise(x, z, 1) - .3) * 1.4) : 0);
          for (let y = -1; y <= base; y++) {
            const top = y === base;
            const east = x < 0;
            set(x, y, z, top ? (east ? 'grass' : (Math.abs(z) > 5 && x > 5 ? 'andesite' : 'grass')) : (east ? 'dirt' : 'stone'));
          }
        }
        road(set, -13, 13, groundY, 0);
        stele(set, 0, groundY(0) + 1, -5);
        tree(set, -9, groundY(-9) + 1, -6, 'dark_oak_log_', 'dark_oak_leaves', 4);
        tree(set, -6, groundY(-6) + 1, 6, 'dark_oak_log_', 'dark_oak_leaves', 4);
        tree(set, -10, groundY(-10) + 1, 5, 'oak_log_', 'oak_leaves', 3);
        tree(set, 9, groundY(9) + 1, -6, 'spruce_log_', 'spruce_leaves', 5);
        tree(set, 8, groundY(8) + 1, 6, 'spruce_log_', 'spruce_leaves', 4);
      });
      world.add(map);

      const line = S.glowing(.16, .12, 18.5, 0x3a9d6a, .72);
      line.position.set(0, 2.2, 0);
      world.add(line);

      const hero = S.creature('figure');
      world.add(hero.root);

      return {
        cam: [
          [0, [0, 3.2, 0], 32, 25, 33],
          [8.5, [1.5, 3.5, 0], 18, 23, 31],
        ],
        air: [
          [0, 0x8bbad4, 0xe2ead8, .82, .94],
          [8.5, 0x8bbad4, 0xe2ead8, .82, .94],
        ],
        pins: [
          { text: '东荒（8阶）', at: [-8, 6.0, 0], kind: '' },
          { text: '州界碑亭（已有）', at: [0, 8.5, -5], kind: '' },
          { text: '灵岳（9阶）', at: [6.8, 7.2, -1], kind: '' },
          { text: '无山脊 / 无环境门槛', at: [0, 3.6, 4.8], kind: 'off', from: 2.2 },
        ],
        update(t) {
          const x = mix(-10.5, 10.5, ease(span(t, .4, 8)));
          hero.root.position.set(x, groundY(Math.round(x)) + 1, 0);
          hero.face(1, 0);
          hero.pose('walk', t * 1.45);
        },
      };
    },
  };

  // ---------------------------------------------------------------- 2. 拟改：山口罡风与炼气试闯
  const passWind = {
    id: 'pass_wind',
    tab: '2. 拟改：山口罡风',
    tag: '拟加机制',
    tagKind: 'add',
    title: '收束山口与周期罡风',
    summary: '在东荒—灵岳跨界处收束出山口并叠加周期性罡风。炼气九层（韧性 36）硬扛三段 15 点削韧会失衡，需等风隙、筑掩体或借大型甲兽背风推进。',
    facts: [
      { kind: 'add', text: '风来前有前兆：云色转暗、碎石滚落、风带掠过山口。' },
      { kind: 'old', text: '直接复用 poise.json：炼气九层韧性 36，筑基初期 54。' },
      { kind: 'add', text: '玩家修建的防风石墙、廊道与山体掩体都能挡住风压。' },
      { kind: 'old', text: '大型妖兽（如层瀑甲螈）伏身迎风，身后可短暂避风。' },
    ],
    note: '这套过境规则不绑定工业机器；修为到筑基后走官道可正面扛过，炼气期则靠观察与准备冒险偷渡。',
    length: 11,
    beats: [
      [0, 3.6, '云色转沉、碎石滚落，灵岳风口的周期罡风即将下来。'],
      [3.6, 6.4, '炼气九层（韧性 36）迎风硬闯，连吃三段削韧失衡退回掩体。'],
      [6.4, 11, '风势稍歇，甲兽伏身迎风走过山口；修士贴着石墙与兽背避风，险险穿过。'],
    ],
    build(world) {
      const groundY = x => x < -3 ? 1 : (x > 4 ? 3 : Math.round(mix(1, 3, (x + 3) / 7)));
      const map = S.terrain(set => {
        for (let x = -13; x <= 13; x++) for (let z = -10; z <= 8; z++) {
          const nearPass = Math.exp(-Math.pow((x - 1) / 5.5, 2));
          // 远侧（-Z）为高耸青石崖壁，近侧（+Z）切低作剖面视角，避免挡住官道、人物与甲兽
          const backCliff = z < -2 ? (-z - 2) * 1.45 * nearPass : 0;
          const frontShoulder = z > 3 ? Math.min(2.2, (z - 3) * .55) * nearPass : 0;
          const base = Math.round(groundY(x) + backCliff + frontShoulder + (z < -3 ? noise(x, z, 2) * 1.4 : 0));
          for (let y = -1; y <= base; y++) {
            const top = y === base;
            const rock = backCliff > 1.0 || frontShoulder > .8 || x > 3;
            set(x, y, z, top ? (rock ? (y > 6 ? 'tuff' : 'andesite') : 'grass') : (rock ? 'stone' : 'dirt'));
          }
        }
        road(set, -13, 13, groundY, 0);
        // 官道北侧矮防风石墙（玩家或官道砌筑的掩体）
        for (let dz = -2; dz <= 0; dz++) for (let dy = 1; dy <= 2; dy++) set(-3, groundY(-3) + dy, dz - 1, 'cobblestone');
        // 山口石柱门坊
        for (const dz of [-3, 3]) {
          for (let dy = 1; dy <= (dz < 0 ? 5 : 4); dy++) set(1, groundY(1) + dy, dz, dy >= 4 ? 'carved_tuff' : 'tuff_bricks');
        }
        tree(set, -10, groundY(-10) + 1, -5, 'dark_oak_log_', 'dark_oak_leaves', 4);
        tree(set, 10, groundY(10) + 1, -6, 'spruce_log_', 'spruce_leaves', 4);
      });
      world.add(map);

      const hero = S.creature('figure');
      world.add(hero.root);
      const beast = S.creature('cascade_armor_salamander');
      beast.root.scale.setScalar(1.2);
      world.add(beast.root);

      // 风带与滚石粒子（从 +X 吹向 -X）
      const wind = S.swarm(54, { colors: [0xdff1f6, 0x9ec9d8, 0xffffff], glow: true, opacity: .76 }, (i, t, k) => {
        const u = (t * (1.25 + noise(i, 1) * .45) + noise(i, 2)) % 1;
        const x = mix(13, -13, u);
        const y = 2.8 + noise(i, 3) * 5.8;
        const z = (noise(i, 4) - .5) * 7.5;
        return [x, y, z, 2.2 + noise(i, 5) * 2.2, .12, .12];
      });
      const pebbles = S.swarm(28, { colors: [0x7e878b, 0x5c6469, 0x9ea7ab], cast: true }, (i, t, k) => {
        const u = (t * (.85 + noise(i, 6) * .4) + noise(i, 7)) % 1;
        const x = mix(11, -11, u);
        const bounce = Math.abs(Math.sin(u * 14 + i)) * .65;
        const z = (noise(i, 8) - .5) * 4.5;
        return [x, groundY(Math.round(x)) + 1.15 + bounce, z, .24, .24, .24, t * 5 + i];
      });
      world.add(wind, pebbles);

      return {
        cam: [
          [0, [0, 3.8, -1], 24, 27, 34],
          [5.5, [0, 3.5, -.5], 14, 25, 31],
          [11, [2.5, 3.8, -.5], 20, 26, 32],
        ],
        air: [
          [0, 0x80a9c0, 0xd4dfd6, .76, .88],
          [2.5, 0x4f6d7d, 0xa8b9b8, .64, .56],
          [6.5, 0x628599, 0xc3d2cc, .74, .74],
          [11, 0x7aa4bb, 0xd4e0d8, .8, .86],
        ],
        shake(t) {
          const hit = (t > 3.6 && t < 4.9) ? Math.sin((t - 3.6) / 1.3 * Math.PI) : 0;
          return hit * .18;
        },
        pins: [
          { text: '山口石崖（拟加收束）', at: [1, 8.6, -6.5], kind: 'add' },
          { text: '防风石墙掩体', at: [-3, 4.4, -2.5], kind: 'add', from: .8, to: 8.5 },
          { text: '三段削韧失衡', at: () => [hero.root.position.x, hero.root.position.y + 2.4, hero.root.position.z], kind: 'add', from: 3.7, to: 6.1 },
          { text: '筑基甲兽迎风而行', at: () => [beast.root.position.x, beast.root.position.y + 2.3, beast.root.position.z], kind: '', from: 6.0 },
        ],
        update(t) {
          const gust = t < 2.2 ? span(t, .4, 2.2) * .45 : (t < 6.0 ? 1 : mix(1, .38, ease(span(t, 6.0, 7.6))));
          wind.run(t, gust);
          pebbles.run(t, gust > .5 ? gust : 0);

          // 甲兽在 6 秒后伏身顶风经过山口
          const bx = mix(9.5, -2.5, ease(span(t, 6.0, 10.6)));
          beast.root.visible = t >= 5.6;
          beast.root.position.set(bx, groundY(Math.round(bx)) + 1.0, .6);
          beast.face(-1, 0);
          beast.pose('walk', t * .9);

          // 炼气修士：先试闯被吹退，后贴墙与甲兽背风推进
          let hx, hz = 0;
          if (t < 3.6) {
            hx = mix(-8.5, -.8, ease(span(t, .5, 3.6)));
            hero.pose('walk', t * 1.4);
            hero.hurt(0);
          } else if (t < 6.2) {
            const p = span(t, 3.6, 5.4);
            hx = mix(-.8, -4.6, ease(p));
            hz = mix(0, -1.8, ease(span(t, 4.4, 5.8)));
            hero.pose('idle', t);
            hero.hurt(p < .75 ? Math.abs(Math.sin(p * 12)) * .85 : 0);
          } else {
            const p = ease(span(t, 6.4, 10.6));
            hx = mix(-4.6, 8.8, p);
            hz = mix(-1.8, -.4, p);
            hero.pose('walk', t * 1.5);
            hero.hurt(0);
          }
          hero.root.position.set(hx, groundY(Math.round(hx)) + 1, hz);
          hero.face(1, 0);
        },
      };
    },
  };

  // ---------------------------------------------------------------- 3. 拟改：高空风压压回飞剑
  const flightCap = {
    id: 'flight_cap',
    tab: '3. 拟改：高空压剑',
    tag: '拟加机制',
    tagKind: 'add',
    title: '封闭山脊与高空风压',
    summary: '东荒—中州封闭边已有 +95 格山脊，但筑基飞剑（18.8 格/秒）21 秒即可翻越。拟在封闭边加随高度增强的高空灵风，迫使低境飞剑降低高度退回。',
    facts: [
      { kind: 'old', text: '现行封闭山脊最高抬升 +95 格，带宽单侧 200 格。' },
      { kind: 'old', text: '玄铁飞剑催剑速度 18.8 格/秒，高空无拦则直接越界。' },
      { kind: 'add', text: '封闭边高空按海拔叠加灵风与灵力消耗，低境飞剑被迫降。' },
      { kind: 'old', text: '化神《御空诀》与正式关隘通道仍保留高阶通行权。' },
    ],
    note: '压制随高度增强，避免简单“全图禁飞”，同时堵住筑基期直接飞进中州的近路。',
    length: 9.5,
    beats: [
      [0, 3.8, '筑基修士踏玄铁飞剑拉升高度，试图直接飞越东荒—中州的封闭山脊。'],
      [3.8, 6.8, '接近山脊上空时高空灵风骤密，飞剑剧烈晃动且灵力急耗，无法继续前推。'],
      [6.8, 9.5, '飞剑被迫压低高度退回东荒侧；要进中州需走外环进度或正式关隘。'],
    ],
    build(world) {
      const ridgeY = x => Math.round(1 + 9.5 * Math.exp(-Math.pow(x / 4.8, 2)));
      const map = S.terrain(set => {
        for (let x = -13; x <= 13; x++) for (let z = -8; z <= 8; z++) {
          const h = Math.max(1, Math.round(ridgeY(x) + (noise(x, z, 5) - .45) * 1.8));
          for (let y = 0; y <= h; y++) {
            const top = y === h;
            let block = 'stone';
            if (y >= 9 && top) block = 'snow';
            else if (y >= 6) block = top ? 'tuff' : 'andesite';
            else if (top) block = x < -4 ? 'grass' : (x > 4 ? 'grass' : 'andesite');
            else block = y < 2 ? 'deepslate' : 'stone';
            set(x, y, z, block);
          }
        }
        tree(set, -10, ridgeY(-10) + 1, -4, 'dark_oak_log_', 'dark_oak_leaves', 4);
        tree(set, -9, ridgeY(-9) + 1, 5, 'oak_log_', 'oak_leaves', 3);
        tree(set, 10, ridgeY(10) + 1, 4, 'oak_log_', 'oak_leaves', 4);
      });
      world.add(map);

      const rider = new S.T.Group();
      const sword = S.blade('flying', 2.2);
      sword.rotation.set(0, 0, 0);
      const hero = S.creature('figure');
      hero.root.position.set(0, .25, 0);
      hero.pose('sword_ready', 0);
      rider.add(sword, hero.root);
      world.add(rider);

      // 高空风层（仅在山脊上方高空浓密）
      const highWind = S.swarm(72, { colors: [0xd2ecff, 0x8cc7e8, 0xffffff, 0xf2b98a], glow: true, opacity: .82 }, (i, t) => {
        const u = (t * (1.4 + noise(i, 9) * .5) + noise(i, 10)) % 1;
        const x = mix(8, -9, u);
        const y = 10.6 + noise(i, 11) * 5.0;
        const z = (noise(i, 12) - .5) * 10;
        return [x, y, z, 2.8 + noise(i, 13) * 2.2, .14, .14];
      });
      world.add(highWind);

      return {
        cam: [
          [0, [-1.5, 8.5, 0], 18, 16, 37],
          [5, [0, 10.2, 0], 8, 15, 35],
          [9.5, [-2.5, 7.8, 0], 22, 18, 36],
        ],
        air: [
          [0, 0x6f9ec2, 0xdbe5dc, .82, .92],
          [5, 0x4b7496, 0xbecfd4, .76, .84],
          [9.5, 0x6f9ec2, 0xdbe5dc, .82, .92],
        ],
        shake(t) {
          return (t > 3.8 && t < 6.4) ? Math.sin((t - 3.8) / 2.6 * Math.PI) * .16 : 0;
        },
        pins: [
          { text: '东荒—中州封闭山脊（+95格）', at: [0, 10.6, -4.5], kind: '' },
          { text: '高空灵风带（随高度增强）', at: [5.5, 14.5, 0], kind: 'add', from: 2.0 },
          { text: '玄铁飞剑被迫降退回', at: () => [rider.position.x - 1.2, rider.position.y + 2.4, rider.position.z], kind: 'add', from: 4.0, to: 8.6 },
        ],
        update(t) {
          highWind.run(t, 1);
          let rx, ry, roll = 0, pitch = 0;
          if (t < 4.2) {
            const p = ease(span(t, 0, 4.2));
            rx = mix(-10.5, -1.6, p);
            ry = mix(4.2, 12.6, p);
            pitch = .24 * (1 - p);
            hero.hurt(0);
          } else if (t < 6.4) {
            const p = span(t, 4.2, 6.4);
            rx = mix(-1.6, -3.4, ease(p)) + Math.sin(t * 28) * .18;
            ry = 12.6 - p * 1.4 + Math.cos(t * 24) * .22;
            roll = Math.sin(t * 22) * .35;
            pitch = -.15;
            hero.hurt(Math.abs(Math.sin(t * 10)) * .75);
          } else {
            const p = ease(span(t, 6.4, 9.2));
            rx = mix(-3.4, -9.8, p);
            ry = mix(11.2, 4.6, p);
            pitch = -.2 * (1 - p);
            hero.hurt(0);
          }
          rider.position.set(rx, ry, 0);
          rider.rotation.set(roll, 0, pitch);
          hero.face(t < 6.4 ? 1 : -1, 0);
        },
      };
    },
  };

  // ---------------------------------------------------------------- 4. 拟改：魔域山脊豁口实体关隘
  const moyuGate = {
    id: 'moyu_gate',
    tab: '4. 拟改：实体关隘',
    tag: '拟加建筑',
    tagKind: 'add',
    title: '魔域山脊豁口补建实体关隘',
    summary: '南疆—魔域与魔域—中州在代码里已有 gate=true 与 200 格山脊豁口，目前豁口是空的。拟在豁口正中落成实体石关与阵禁门楼。',
    facts: [
      { kind: 'old', text: '已有地形：两侧 +95 格山脊，中点留出 200 格官道豁口。' },
      { kind: 'add', text: '豁口正中补建黑石关墙、城楼与阵禁光幕。' },
      { kind: 'old', text: '衔接现有路线：元婴经此入中州买化神丹，金丹可贴外围采陨星铁。' },
      { kind: 'add', text: '初次通关后开启常通或解锁舆图，后续往返不再重复受阻。' },
    ],
    note: '两处 gate=true 豁口已为官道预留好空间，补关隘建筑不需要修改世界高度场。',
    length: 9.0,
    beats: [
      [0, 4.0, '南疆—魔域 / 魔域—中州已有山脊豁口，把实体关墙与阵禁建在官道正中。'],
      [4.0, 9.0, '修为达标或完成开启条件后阵禁收散，官道贯通进入下一州。'],
    ],
    build(world) {
      const groundY = () => 1;
      const map = S.terrain(set => {
        for (let x = -13; x <= 13; x++) for (let z = -10; z <= 8; z++) {
          const passFalloff = Math.exp(-Math.pow(x / 6.5, 2));
          // 远侧（-Z）保留深板岩绝壁与岩浆裂隙，近侧（+Z）切低，完整露出关门、阵禁与通道
          const backCliff = z < -3 ? (-z - 3) * 1.65 * passFalloff : 0;
          const frontLip = z > 4 ? Math.min(2.2, (z - 4) * .65) * passFalloff : 0;
          const h = Math.round(1 + backCliff + frontLip + (z < -4 ? noise(x, z, 8) * 1.4 : 0));
          for (let y = 0; y <= h; y++) {
            const lava = x >= -2 && x <= 2 && (z === -4 || z === 4) && y === 2;
            const top = y === h;
            let b = 'deepslate';
            if (lava) b = 'magma';
            else if (x < -5 && top && z > -6) b = 'grass';
            else if (top && backCliff > 1.8) b = 'smooth_basalt';
            else if (top) b = 'deepslate';
            set(x, y, z, b);
          }
        }
        road(set, -13, 13, groundY, 0);

        // 黑石关墙与拱门（沿 Z 方向跨住豁口）
        for (let z = -5; z <= 4; z++) {
          for (let y = 2; y <= 7; y++) {
            const inDoor = Math.abs(z) <= 2 && y <= 5;
            if (inDoor) continue;
            for (let x = -1; x <= 1; x++) {
              const edge = Math.abs(x) === 1;
              set(x, y, z, y === 7 ? 'deepslate_tiles' : (edge ? 'polished_blackstone_bricks' : 'blackstone'));
            }
          }
        }
        // 城楼垛口与魂灯
        for (let z = -5; z <= 4; z += 2) {
          set(-1, 8, z, 'polished_blackstone_bricks');
          set(1, 8, z, 'polished_blackstone_bricks');
        }
        for (const z of [-4, 3]) {
          for (let y = 8; y <= 10; y++) for (let x = -1; x <= 1; x++) set(x, y, z, y === 10 ? 'deepslate_tiles' : 'deepslate_bricks');
        }
        set(-2, 4, -3, 'soul_lantern');
        set(-2, 4, 3, 'soul_lantern');
        set(2, 4, -3, 'soul_lantern');
        set(2, 4, 3, 'soul_lantern');
      });
      world.add(map);

      const barrier = S.glowing(.28, 4.0, 5.0, 0xe89c48, .62);
      barrier.position.set(0, 4.0, 0);
      world.add(barrier);

      const embers = S.swarm(30, { colors: [0xffa94d, 0xff6b35, 0xffe08a], glow: true, add: true }, (i, t) => {
        const u = (t * (.45 + noise(i, 3) * .35) + noise(i, 4)) % 1;
        const x = (noise(i, 5) - .5) * 6;
        const z = (i % 2 ? 4.2 : -4.4) + (noise(i, 6) - .5) * 1.6;
        return [x, 2.2 + u * 6.0, z, .16, .16, .16];
      });
      world.add(embers);

      const hero = S.creature('figure');
      world.add(hero.root);

      return {
        cam: [
          [0, [-.5, 4.8, -.5], 34, 24, 34],
          [4.5, [0, 4.6, -.5], 24, 22, 31],
          [9.0, [2.5, 4.6, -.5], 18, 22, 32],
        ],
        air: [
          [0, 0x4b414c, 0xa88f84, .68, .78],
          [4.5, 0x463e4a, 0xa38b82, .68, .78],
          [9.0, 0x5c6876, 0xc8c3bc, .76, .88],
        ],
        pins: [
          { text: '已有山脊豁口（宽 200 格）', at: [0, 9.8, -6.5], kind: '' },
          { text: '拟建实体关隘与城楼', at: [0, 11.4, 3.0], kind: 'add' },
          { text: '阵禁光幕（通关开启）', at: [-2.2, 6.2, 0], kind: 'add', from: .2, to: 5.0 },
        ],
        update(t) {
          embers.run(t, 1);
          const open = ease(span(t, 3.8, 5.4));
          barrier.set(1 - open);
          barrier.scale.y = Math.max(.02, 1 - open);
          barrier.position.y = 2.0 + 2.0 * (1 - open);

          let hx;
          if (t < 3.6) {
            hx = mix(-9.5, -3.2, ease(span(t, .4, 3.6)));
            hero.pose(t < 3.4 ? 'walk' : 'idle', t * 1.4);
          } else if (t < 5.0) {
            hx = -3.2;
            hero.pose('sword_ready', t);
          } else {
            hx = mix(-3.2, 9.5, ease(span(t, 5.0, 8.8)));
            hero.pose('walk', t * 1.45);
          }
          hero.root.position.set(hx, 2, 0);
          hero.face(1, 0);
        },
      };
    },
  };

  return [openNow, passWind, flightCap, moyuGate];
})();
