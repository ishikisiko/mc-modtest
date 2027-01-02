'use strict';
// 州界 · 沉浸式自然拦阻五幕实时演示（地火烧裂方块、下界式倒水蒸发、热浪碎珠、御剑逆风与达标稳渡）
window.InterceptScene = (() => {
  const S = Stage, K = Kit, T = S.T, { clamp, ease, span, mix, noise } = S;

  const LAVA_Y = 0;
  const LEFT_Y = 18;
  const RIGHT_Y = 22;
  const key = (x, y, z) => x + ',' + y + ',' + z;

  // 飞剑模型（深玄铁剑身 + 金格护手 + 玉青剑脊，沿 +X 朝向）
  function buildFlyingSword() {
    const k = K.kit();
    k.box('iron:edged:gold', -.95, -.05, -.14, .95, .06, .14, .01);
    k.box('jade:plain', -.80, .05, -.04, 1.05, .09, .04);
    k.box('gold:plain', -.98, -.08, -.34, -.84, .10, .34, .01);
    k.box('bark:plain', -1.36, -.05, -.06, -.98, .06, .06);
    k.box('gold:plain', -1.44, -.07, -.08, -1.34, .08, .08);
    const sword = k.done({ floor: -.08 });
    const trail = S.glowing(1.5, .08, .26, 0x58e8c8, .55);
    trail.position.set(-1.55, .02, 0);
    sword.add(trail);
    sword.trail = trail;
    return sword;
  }

  // 南疆崖关双扇玄铁门（实验 5 达标后感应开启）
  function buildCliffGate() {
    const group = new T.Group();
    const frameK = K.kit();
    frameK.box('iron:studs:copper', -.45, 0, -2.5, .45, 4.4, -1.7, .02);
    frameK.box('iron:studs:copper', -.45, 0, 1.7, .45, 4.4, 2.5, .02);
    frameK.box('bronze:fret:gold', -.52, 4.0, -2.7, .52, 4.7, 2.7, .02);
    group.add(frameK.done({ floor: 0 }));

    const makeLeaf = () => {
      const k = K.kit();
      k.box('iron:edged:gold', -.12, 0, -.82, .12, 3.9, .82, .02);
      k.box('bronze:fret:gold', -.15, 1.55, -.74, .15, 2.25, .74, .01);
      return k.done({ floor: 0 });
    };
    const leafL = makeLeaf(), leafR = makeLeaf();
    const glow = S.glowing(.16, 3.6, 3.1, 0x4ee8c4, .35);
    glow.position.set(0, 1.9, 0);
    group.add(leafL, leafR, glow);
    group.setOpen = k => {
      leafL.position.set(0, 0, mix(-.84, -1.95, k));
      leafR.position.set(0, 0, mix(.84, 1.95, k));
      glow.set(k);
    };
    group.setOpen(0);
    return group;
  }

  function build(root) {
    const cells = new Map();
    const put = (x, y, z, b) => cells.set(key(x, y, z), b);

    // 1. 紧凑高细节岩浆裂隙断面（x = -24..+24, z = -14..+12）
    for (let x = -24; x <= 24; x++) {
      for (let z = -14; z <= 12; z++) {
        const ax = Math.abs(x);
        let top;
        if (ax <= 8) top = -1;
        else if (ax <= 12) {
          const k = ease((ax - 8) / 4);
          top = Math.round(mix(-1, x < 0 ? LEFT_Y : RIGHT_Y, Math.pow(k, .75)));
        } else {
          const flat = Math.abs(z) <= 5 ? 0 : 1;
          const n = (noise(x * .14, z * .14, 2) - .5) * 2.2 * flat;
          top = Math.round((x < 0 ? LEFT_Y : RIGHT_Y) + n);
        }
        const onCliff = ax >= 8 && ax <= 13;
        for (let y = -4; y <= top; y++) {
          let m;
          if (y === -4) m = 'bedrock';
          else if (y < 0 && ax <= 4) m = noise(x * .4, y * .5, z * .4) > .7 ? 'crying_obsidian' : 'obsidian';
          else if (y < 0) m = x < 0 ? 'deepslate' : 'blackstone_';
          else if (onCliff) {
            const crack = Math.sin(z * .42 + y * .30 + (x < 0 ? .8 : -1.2));
            if (y <= 12 && crack > .86 && noise(x, y, z) > .32) m = 'magma';
            else if (y <= 3 && noise(x, y, z) > .48) m = 'obsidian';
            else if (x < 0) m = y > 13 ? 'deepslate' : 'basalt';
            else m = noise(x * .3, y * .3, z * .3) > .76 ? 'crying_obsidian' : 'blackstone_';
          } else if (y === top) {
            if (x < 0) m = Math.abs(z) <= 3 && x >= -21 && x <= -12 ? 'tuff_bricks' : (noise(x * .3, z * .3, 5) > .62 ? 'moss_block' : 'grass');
            else m = Math.abs(z) <= 3 && x >= 12 && x <= 21 ? 'polished_blackstone_bricks' : (noise(x * .3, z * .3, 8) > .55 ? 'crimson_top' : 'blackstone_');
          } else if (y >= top - 2 && x < 0) m = 'dirt';
          else m = x < 0 ? 'deepslate' : 'blackstone_';
          put(x, y, z, m);
        }
        // 崖缘压边石（明确标示悬崖口）
        if (x === -12 && Math.abs(z) <= 3) put(x, LEFT_Y, z, 'polished_blackstone_bricks');
        if (x === 12 && Math.abs(z) <= 3) put(x, RIGHT_Y, z, 'polished_blackstone_bricks');
      }
    }

    // 南疆崖顶乔木与灯柱 + 魔域崖顶黑曜石尖柱
    for (const [tx, tz] of [[-21, -9], [-16, -11], [-20, 9]]) {
      for (let y = 1; y <= 4; y++) put(tx, LEFT_Y + y, tz, 'jungle_log_');
      for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) {
        if (Math.abs(dx) === 2 && Math.abs(dz) === 2) continue;
        put(tx + dx, LEFT_Y + 4, tz + dz, 'jungle_leaves');
        if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) put(tx + dx, LEFT_Y + 5, tz + dz, 'jungle_leaves');
      }
    }
    for (const sz of [-3, 3]) {
      put(-13, LEFT_Y + 1, sz, 'polished_blackstone');
      put(-13, LEFT_Y + 2, sz, 'shroomlight');
      put(13, RIGHT_Y + 1, sz, 'polished_blackstone');
      put(13, RIGHT_Y + 2, sz, 'shroomlight');
    }
    for (const [sx, sz, h] of [[18, -9, 6], [22, -6, 8], [19, 8, 5]]) {
      for (let y = 1; y <= h; y++) put(sx, RIGHT_Y + y, sz, y === h ? 'crying_obsidian' : 'obsidian');
    }

    root.add(S.voxelMesh(cells));

    // 2. 谷底流动岩浆河（齐平断面 z = -14..+13）
    const lava = S.lavaBox(18, 1.0, 27);
    lava.position.set(0, LAVA_Y + .35, -1);
    root.add(lava);

    // 3. 南疆崖关双扇玄铁门（立在崖顶后方 x = -18）
    const gate = buildCliffGate();
    gate.position.set(-18, LEFT_Y + 1, 0);
    root.add(gate);

    // 4. 修士 + 飞剑 + 道具
    const hero = S.creature('figure');
    const sword = buildFlyingSword();
    sword.visible = false;
    const bucket = S.itemPlate('bucket', .68);
    bucket.visible = false;
    const pearl = S.itemPlate('pearl', .62);
    pearl.visible = false;
    root.add(hero.root, sword, bucket, pearl);

    // 5. 实验 ①：垫出的圆石块、木板块（带真实 MC 裂纹叠加）与弹回掉落物
    const cobbleBlk = S.crackBlock('cobble');
    cobbleBlk.position.set(-10.5, LEFT_Y + .5, 0);
    const plankBlk = S.crackBlock('planks');
    plankBlk.position.set(-10.5, LEFT_Y + .5, 0);
    const dropItem = new T.Mesh(new T.BoxGeometry(.34, .34, .34), new T.MeshLambertMaterial({ color: 0x9c9c9c }));
    dropItem.visible = false;
    root.add(cobbleBlk, plankBlk, dropItem);

    // 6. 实验 ②：倾倒的水柱（触地瞬间萎缩汽化）
    const waterPour = S.waterBox(1.6, 1.2, 1.4, .82);
    waterPour.visible = false;
    root.add(waterPour);

    // 7. 实验 ④：护体青光罩（安全托回岸边时的修仙反馈）
    const shieldAura = S.glowing(1.3, 2.2, 1.3, 0x56f0cc, .38);
    shieldAura.visible = false;
    root.add(shieldAura);

    // 8. 粒子群组
    // 8a. 常驻岩浆火星
    const embers = S.swarm(110, { colors: [0xff6a1a, 0xffa62b, 0xffdc64, 0xd93814], glow: true, opacity: .88 }, (i, t) => {
      const life = ((t * (.18 + (i % 6) * .03) + noise(i, 2, 1)) % 1);
      const x = (noise(i, 1, 0) - .5) * 16 + Math.sin(t * 1.5 + i) * .6;
      const z = (noise(i, 0, 3) - .5) * 22;
      const y = LAVA_Y + 1 + life * 22;
      const sz = (.14 + (i % 3) * .05) * Math.sin(life * Math.PI);
      return [x, y, z, sz, sz * 1.6, sz, t * 2 + i];
    });
    // 8b. 方块烧裂飞溅火星与碎石烟尘
    let shatterOrigin = [-10.5, LEFT_Y + .5, 0], shatterAge = -1;
    const shatter = S.swarm(48, { colors: [0xff6b1c, 0xffbb44, 0x50494b, 0x262224], glow: true, opacity: .92 }, (i) => {
      if (shatterAge < 0 || shatterAge > 1.2) return null;
      const p = shatterAge / 1.2;
      const ang = noise(i, 7, 1) * Math.PI * 2;
      const spd = 1.4 + noise(i, 3, 9) * 3.0;
      const vx = Math.cos(ang) * spd, vz = Math.sin(ang) * spd;
      const vy = 2.4 + noise(i, 5, 2) * 3.2;
      const x = shatterOrigin[0] + vx * shatterAge;
      const z = shatterOrigin[2] + vz * shatterAge;
      const y = shatterOrigin[1] + vy * shatterAge - 4.2 * shatterAge * shatterAge;
      const sz = (.24 - p * .18) * (i % 3 === 0 ? 1.3 : .85);
      return sz > .02 ? [x, y, z, sz, sz, sz, shatterAge * 5 + i] : null;
    });
    // 8c. 下界式倒水蒸发白雾蒸汽云
    let steamAge = -1;
    const steam = S.swarm(72, { colors: [0xf7fafc, 0xdde6ec, 0xc3d0d8], glow: false, opacity: .74 }, (i) => {
      if (steamAge < 0 || steamAge > 2.8) return null;
      const delay = (i % 9) * .045;
      const age = steamAge - delay;
      if (age < 0 || age > 2.1) return null;
      const p = age / 2.1;
      const rx = (noise(i, 11, 2) - .5) * 3.0 * (.4 + p);
      const rz = (noise(i, 4, 13) - .5) * 3.0 * (.4 + p);
      const x = -10.3 + rx - p * .9;
      const y = LEFT_Y + .2 + age * (2.6 + noise(i, 2, 7) * 1.4);
      const z = rz;
      const sz = (.35 + p * .95) * (1 - p * .85);
      return sz > .04 ? [x, y, z, sz, sz, sz, age + i] : null;
    });
    // 8d. 末影珍珠半空灼毁爆裂（紫橘双色光屑）
    let pearlAge = -1;
    const pearlBurst = S.swarm(56, { colors: [0x2fd6b8, 0xb85cff, 0xff7b24, 0xffe074], glow: true, opacity: .95 }, (i) => {
      if (pearlAge < 0 || pearlAge > 1.4) return null;
      const p = pearlAge / 1.4;
      const theta = noise(i, 1, 8) * Math.PI * 2;
      const phi = (noise(i, 9, 3) - .5) * Math.PI;
      const r = (.4 + p * 4.4) * (.65 + noise(i, 6, 4) * .5);
      const x = Math.cos(theta) * Math.cos(phi) * r;
      const y = 24.4 + Math.sin(phi) * r - p * p * 1.4;
      const z = Math.sin(theta) * Math.cos(phi) * r;
      const sz = (.28 * (1 - p)) * (i % 4 === 0 ? 1.5 : 1);
      return sz > .02 ? [x, y, z, sz, sz, sz, p * 6 + i] : null;
    });
    // 8e. 焚渊狂暴热浪逆风气流线（实验 ④ 强吹，实验 ⑤ 平息）
    let windPower = 0;
    const wind = S.swarm(52, { colors: [0xff7728, 0xffaa44, 0xffd584], glow: true, opacity: .72 }, (i, t) => {
      if (windPower < .02) return null;
      const prog = ((t * (1.2 + (i % 5) * .22) + noise(i, 4, 8)) % 1);
      const x = mix(6, -15, prog);
      const y = LEFT_Y + .5 + noise(i, 2, 5) * 9.5 + Math.sin(prog * 6 + i) * .5;
      const z = (noise(i, 7, 3) - .5) * 14;
      const len = (1.8 + (i % 4) * .65) * windPower;
      const thick = .08 * windPower;
      return [x, y, z, len, thick, thick, 0];
    });
    root.add(embers, shatter, steam, pearlBurst, wind);

    // 五幕演示脚本（28 秒，每幕 5.6 秒）
    const SHOTS = [
      {
        t: 0, end: 5.6,
        title: '① 垫方块 → 地火灼裂',
        tag: '自然法则 · 焚渊蚀物',
        tagKind: '',
        name: '垫出的方块在眼前烧裂崩碎',
        summary: '允许方块短暂落位，随即在 0.4～0.8 秒内浮现原版黑色裂纹、泛红冒烟并炸成火星黑烟，掉落物顺热风弹回脚下。玩家无需文字提示就能看懂此地托不住普通砖木。',
        caption: '崖边先后搭出圆石与木板：方块刚一伸进裂谷热浪，表面迅速龟裂泛红并化灰碎裂，物品弹回岸边不吞材料。',
        facts: [
          ['', '视觉机制：原版 destroyBlockProgress 逐级裂纹 + 火焰黑烟粒子 + 岩浆爆裂音效。'],
          ['jade', '材料友好：崩碎方块直接回落岸边或背包，玩家试一次便懂规则，不会误以为吞物品。'],
          ['void', '机械与流沙同理：界外活塞推进裂谷直接取消，沙砾落入热浪半空燃尽。'],
        ],
      },
      {
        t: 5.6, end: 11.2,
        title: '② 倒水 → 下界式蒸发',
        tag: '自然法则 · 下界汽化',
        tagKind: 'sea',
        name: '水桶落地瞬间蒸腾成白雾',
        summary: '在裂谷带内倾倒水桶或放置冰块，直接复用 Minecraft 下界倒水的物理直觉：水流刚接触炽热峡谷便“呲”一声化为翻滚白雾蒸汽，无法浇出黑曜石平路。',
        caption: '手持水桶试图把谷底岩浆浇成黑曜石路：水流刚离崖口即瞬间汽化成漫天白雾，一滴水也留不下。',
        facts: [
          ['sea', 'MC 原生共识：和下界不能放水完全一致，无需生硬的权限拒绝弹窗。'],
          ['', '水体豁免协同：区块生成期裂谷带已豁免 Y=63 填海，运行时同步禁止倒水与融冰。'],
          ['jade', '放冰块同理：冰块在裂谷高温下立即化成蒸汽，无法铺冰滑行或融水搭桥。'],
        ],
      },
      {
        t: 11.2, end: 16.8,
        title: '③ 末影珍珠 → 半空碎裂',
        tag: '自然法则 · 界渊扰动',
        tagKind: 'void',
        name: '跨渊珍珠在热浪中线半空炸碎',
        summary: '向对岸抛出末影珍珠时，珍珠正常飞出并拖出紫尾；一旦穿过裂谷中线炽热上升气流，珍珠在半空中直接爆碎成橘紫光屑，玩家留在原地。',
        caption: '抛出末影珍珠直奔对岸魔域崖顶：珍珠刚越过裂谷热浪中线就在半空「啪」地灼裂炸碎。',
        facts: [
          ['void', '服务端监听珍珠实体轨迹与 EntityTeleportEvent.EnderPearl，越过中线立即截断并生成爆裂特效。'],
          ['', '比起落地后无声吞掉传送，亲眼看见珍珠在半空碎裂更有真实空间阻隔感。'],
          ['jade', '紫颂果等随机瞬移道具同理，目标落点若落在未达标高阶州则自动重选或取消。'],
        ],
      },
      {
        t: 16.8, end: 22.4,
        title: '④ 低境界御剑 → 逆风失稳',
        tag: '境界门槛 · 热浪灵压',
        tagKind: '',
        name: '渐进逆风推力 + 灵气骤降 + 护体退回',
        summary: '筑基修士（未达金丹后期）强行御剑冲入裂谷上空：迎面撞上肉眼可见的炽热逆风气流，飞剑剧烈晃动、灵气飞速消耗，护体青光闪现后顺上升气流被稳稳托回南疆岸边。',
        caption: '筑基修士御剑硬闯：热浪逆风迎面狂扫，飞剑失稳剧烈摇晃、灵气骤跌，护体灵光借风将其安全托回崖岸。',
        facts: [
          ['', '平滑物理推力：越靠近裂谷中线逆风越强，玩家能直观感受到“顶不动风”，而非生硬黑屏瞬移。'],
          ['jade', '防挫败保底：退回岸边时自动清零摔落伤害，避免把人直接吹进岩浆造成意外死亡。'],
          ['void', '崖关此时处于闭锁状态，门禁同样拦截未达标修士步入焚渊关桥。'],
        ],
      },
      {
        t: 22.4, end: 28.0,
        title: '⑤ 金丹后期 → 风平关开',
        tag: '突破质变 · 从容渡渊',
        tagKind: 'jade',
        name: '境界达标后热浪平息、崖关开启、御剑稳渡',
        summary: '突破至金丹后期再回南疆崖边：护体灵力抵御地火灵压，狂暴逆风平息、后方双扇玄铁崖关感应开启，修士既可走官方焚渊铁索桥，也能脚踏飞剑平稳掠过岩浆深渊。',
        caption: '金丹后期重临焚渊：狂暴热浪平息、后方玄铁崖关轰然滑开，修士御剑平稳横渡裂隙直抵魔域高台。',
        facts: [
          ['jade', '成长正反馈：同一道裂谷在突破前后体感截然不同，真正把境界提升转化为大世界通行权。'],
          ['', '联机防带过：达标后解除的是人物通行与飞行限制；焚渊地火烧砖、蒸发倒水作为自然法则永久保留。'],
          ['void', '其他两种州界（山脊罡风、海峡暗流）遵循同一套境界解锁逻辑。'],
        ],
      },
    ];

    const cam = [
      [0,    [-10.5, 19.8, 0],  26, 20, 22],
      [5.2,  [-10.5, 19.6, 0],  18, 18, 22],
      [5.8,  [-10.4, 19.8, 0],  28, 19, 23],
      [10.8, [-10.0, 20.5, 0],  14, 18, 24],
      [11.4, [-2.0, 21.5, 0],   16, 17, 48],
      [16.4, [0.5, 22.5, 0],    10, 15, 46],
      [17.0, [-6.5, 21.5, 0],   20, 16, 36],
      [22.0, [-9.5, 20.5, 0],   24, 18, 34],
      [22.6, [-13.5, 21.0, 0],  32, 18, 36],
      [25.2, [-1.0, 22.2, 0],   18, 16, 48],
      [28.0, [9.5, 23.5, 0],    10, 17, 42],
    ];

    const pins = [
      { text: '圆石受热泛红、逐级龟裂并崩碎', at: [-10.5, LEFT_Y + 2.0, 0], kind: '', from: .4, to: 2.3 },
      { text: '掉落物顺热风弹回岸边（不吞材料）', at: [-12.2, LEFT_Y + 1.6, 0], kind: 'jade', from: 1.8, to: 2.7 },
      { text: '木板更快烧裂化灰', at: [-10.5, LEFT_Y + 2.0, 0], kind: '', from: 2.8, to: 4.9 },
      { text: '水流触及裂谷热浪，瞬间蒸发成白雾', at: [-10.2, LEFT_Y + 3.2, 0], kind: 'sea', from: 6.4, to: 10.6 },
      { text: '末影珍珠在裂谷热浪中线半空碎裂', at: [0, 25.8, 0], kind: 'void', from: 13.1, to: 16.4 },
      { text: '筑基修士遇热浪逆风，飞剑失稳灵气骤跌', at: [-4.5, 24.4, 0], kind: '', from: 18.0, to: 20.6 },
      { text: '护体青光借上升热流安全托回崖岸', at: [-12.4, 21.8, 0], kind: 'jade', from: 20.7, to: 22.2 },
      { text: '金丹后期感应：玄铁崖关自动开启', at: [-18, LEFT_Y + 5.6, 0], kind: 'jade', from: 22.6, to: 24.3 },
      { text: '逆风平息，御剑平稳横渡焚渊', at: [2, 25.6, 0], kind: 'jade', from: 24.6, to: 28.0 },
    ];

    const hud = { realm: '筑基后期（未达金丹后期）', qi: 100, drain: false, calm: false, note: '崖边试探中', heat: 0 };

    const state = {
      SHOTS,
      TOTAL: 28,
      cam,
      pins,
      hud,
      update(t) {
        lava.scroll(t);
        embers.run(t, 1);

        // 重置瞬态道具
        cobbleBlk.visible = false;
        plankBlk.visible = false;
        dropItem.visible = false;
        bucket.visible = false;
        waterPour.visible = false;
        pearl.visible = false;
        sword.visible = false;
        shieldAura.visible = false;
        shatterAge = -1;
        steamAge = -1;
        pearlAge = -1;
        windPower = 0;
        gate.setOpen(0);
        hud.heat = 0;
        hud.drain = false;
        hud.calm = false;
        hud.qi = 100;
        hud.realm = '筑基后期（未达金丹后期）';
        hud.note = '焚渊自然物理拦阻生效中';

        let hx = -11.6, hy = LEFT_Y + 1, hz = 0, pose = 'idle', roll = 0, pitch = 0;

        if (t < 5.6) {
          // 实验 ①：圆石 & 木板垫方块烧裂崩碎 + 弹回掉落物
          hud.note = '地火炙烤：普通方块 0.5 秒内烧裂崩碎';
          if (t < 2.6) {
            const burn = span(t, .45, 1.55);
            if (t >= .45 && t < 1.55) {
              cobbleBlk.setBurn(burn);
              if (burn > .4) { shatterOrigin = [-10.5, LEFT_Y + .5, 0]; shatterAge = (burn - .4) * .4; }
            } else if (t >= 1.55) {
              shatterOrigin = [-10.5, LEFT_Y + .5, 0];
              shatterAge = t - 1.55;
              const ret = span(t, 1.55, 2.35);
              if (ret < 1) {
                dropItem.visible = true;
                dropItem.material.color.setHex(0x9a9a9a);
                dropItem.position.set(mix(-10.5, -12.3, ret), LEFT_Y + 1.2 + Math.sin(ret * Math.PI) * 1.3, 0);
                dropItem.rotation.set(ret * 6, ret * 9, 0);
              }
            }
          } else {
            const burn = span(t, 2.95, 3.85);
            if (t >= 2.95 && t < 3.85) {
              plankBlk.setBurn(burn);
              if (burn > .3) { shatterOrigin = [-10.5, LEFT_Y + .5, 0]; shatterAge = (burn - .3) * .45; }
            } else if (t >= 3.85) {
              shatterOrigin = [-10.5, LEFT_Y + .5, 0];
              shatterAge = t - 3.85;
              const ret = span(t, 3.85, 4.75);
              if (ret < 1) {
                dropItem.visible = true;
                dropItem.material.color.setHex(0xb88f54);
                dropItem.position.set(mix(-10.5, -12.3, ret), LEFT_Y + 1.2 + Math.sin(ret * Math.PI) * 1.3, 0);
                dropItem.rotation.set(ret * 6, ret * 9, 0);
              }
            }
          }
          pose = (t > .3 && t < .6) || (t > 2.8 && t < 3.1) ? 'sword_ready' : 'idle';
        } else if (t < 11.2) {
          // 实验 ②：崖边倒水瞬间蒸发成漫天白雾
          const dt = t - 5.6;
          hud.note = '下界式高温蒸发：水流落地即汽化';
          hx = -11.5;
          bucket.visible = true;
          bucket.position.set(-10.9, LEFT_Y + 2.0, .45);
          bucket.rotation.z = dt > .5 && dt < 1.3 ? -Math.PI * .35 : 0;
          if (dt >= .6 && dt < 1.55) {
            const k = span(dt, .6, 1.55);
            waterPour.visible = true;
            const sc = k < .35 ? ease(k / .35) : (1 - ease((k - .35) / .65));
            waterPour.scale.set(Math.max(.05, sc), Math.max(.05, sc * 1.2), Math.max(.05, sc));
            waterPour.position.set(-10.3, LEFT_Y + .8 - k * .6, 0);
          }
          if (dt >= .9) steamAge = dt - .9;
        } else if (t < 16.8) {
          // 实验 ③：抛末影珍珠跨渊，中线半空碎裂
          const dt = t - 11.2;
          hud.note = '热浪与魔障扰动：末影珍珠半空灼碎';
          hx = -12.2;
          pose = dt > .4 && dt < 1.0 ? 'sword_ready' : 'idle';
          if (dt >= .6 && dt < 2.25) {
            const u = span(dt, .6, 2.25);
            pearl.visible = true;
            const px = mix(-11.4, 0, u);
            const py = mix(LEFT_Y + 2.1, 24.4, u) + Math.sin(u * Math.PI) * 3.8;
            pearl.position.set(px, py, 0);
            pearl.rotation.z = dt * 10;
          } else if (dt >= 2.25) {
            pearlAge = dt - 2.25;
          }
          if (dt >= 1.8 && dt < 3.4) windPower = Math.sin(span(dt, 1.8, 3.4) * Math.PI) * .65;
        } else if (t < 22.4) {
          // 实验 ④：低境界御剑硬闯 -> 逆风狂吹、剑身剧烈摇晃、灵气暴跌、护体退回
          const dt = t - 16.8;
          sword.visible = true;
          pose = 'sword_ready';
          if (dt < 1.0) {
            const k = ease(dt);
            hx = mix(-12.5, -8.5, k);
            hy = mix(LEFT_Y + 1.4, LEFT_Y + 4.0, k);
            windPower = k * .4;
            hud.qi = Math.round(mix(100, 82, k));
            hud.note = '踏入裂谷外缘：迎面热风渐起';
          } else if (dt < 3.5) {
            const k = span(dt, 1.0, 3.5);
            hx = mix(-8.5, -2.2, Math.sin(k * Math.PI * .5)) - Math.sin(k * 16) * .45;
            hy = LEFT_Y + 4.0 + Math.sin(k * 20) * .55 + k * .6;
            roll = Math.sin(dt * 26) * .46;
            pitch = Math.cos(dt * 22) * .28;
            windPower = .5 + k * .95;
            hud.drain = true;
            hud.qi = Math.round(mix(82, 18, k));
            hud.heat = .35 + k * .65;
            hud.note = '热浪逆风剧烈掀推！飞剑失稳、灵气暴跌';
          } else {
            const k = ease(span(dt, 3.5, 5.1));
            hx = mix(-2.2, -13.2, k);
            hy = mix(LEFT_Y + 4.6, LEFT_Y + 1.1, k) + Math.sin(k * Math.PI) * 1.6;
            windPower = (1 - k) * .9;
            shieldAura.visible = k < .85;
            shieldAura.set(Math.sin(clamp(k / .85) * Math.PI));
            shieldAura.position.set(hx, hy + 1.0, 0);
            sword.visible = k < .72;
            hud.drain = true;
            hud.qi = Math.round(mix(18, 28, k));
            hud.heat = (1 - k) * .7;
            hud.note = '护体灵光借上升热流安全托回南疆岸边';
          }
        } else {
          // 实验 ⑤：突破金丹后期再临 -> 关门开启、热浪平息、御剑稳渡
          const dt = t - 22.4;
          hud.realm = '金丹后期（已达标）';
          hud.calm = true;
          hud.qi = 96;
          hud.note = '护体灵力抵御热浪：崖关开启，御剑稳渡';
          gate.setOpen(ease(span(dt, .2, 1.3)));
          sword.visible = dt >= 1.1;
          pose = dt >= 1.1 ? 'sword_ready' : 'walk';
          if (dt < 1.1) {
            const k = ease(dt / 1.1);
            hx = mix(-15.5, -12.0, k);
            hy = LEFT_Y + 1.0;
          } else {
            const k = ease(span(dt, 1.1, 5.1));
            hx = mix(-12.0, 14.5, k);
            hy = mix(LEFT_Y + 2.4, RIGHT_Y + 2.2, k) + Math.sin(k * Math.PI) * 1.8;
            if (dt > 5.1) { sword.visible = false; pose = 'idle'; hy = RIGHT_Y + 1.0; }
          }
        }

        hero.root.position.set(hx, hy, hz);
        hero.face(1, 0);
        hero.root.rotation.z = roll;
        hero.root.rotation.x = pitch;
        hero.pose(pose, t * 1.6);

        if (sword.visible) {
          sword.position.set(hx, hy - .12, hz);
          sword.rotation.set(pitch, 0, roll);
        }

        shatter.run(t, 1);
        steam.run(t, 1);
        pearlBurst.run(t, 1);
        wind.run(t, 1);
      },
    };
    return state;
  }

  return { build };
})();
