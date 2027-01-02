'use strict';
// 「东荒—灵岳 · 风鸣隧」真实 MC 方块纵切剖面模型（1:1 断面比例）
window.TUNNEL_MODEL = (() => {
  const S = window.Stage, { T, clamp, ease, span, mix, noise } = S;

  // 坐标约定：
  // X: -35 .. +35（东荒山脚 -> 灵岳高位出关）
  // Y: 0（基岩）.. 35（山脊最高顶）
  // Z: -11 .. +11（纵切剖面隐藏 Z >= 2 的近侧山体，完整露出中轴官道、拱廊、洞厅、双井升降台与硬岩芯）
  const X0 = -35, X1 = 35, Z0 = -11, Z1 = 11;
  const Y_LOW = 4;    // 东荒洞口与前廊路面标高
  const Y_HIGH = 20;  // 灵岳高廊与出关路面标高（高差 16 格 = 实装 32 格的 1/2，断面 1:1）
  const CUT_Z = 2;

  const key = (x, y, z) => x + ',' + y + ',' + z;

  function ridgeHeight(x, z) {
    // 两侧山脚自然高度：东荒侧 ~4，灵岳侧 ~20；中间山脊抬升至 ~33
    const base = mix(Y_LOW, Y_HIGH, ease(span(x, -26, 24)));
    const ridge = 23 * Math.exp(-Math.pow((x + 1) / 14.5, 2));
    const n = (noise(x * 0.25, z * 0.25, 3) - 0.45) * 2.2;
    return Math.round(clamp(base + ridge + n, Y_LOW, 34));
  }

  function tree(set, x, y, z, log, leaf, h = 4) {
    for (let i = 0; i < h; i++) set(x, y + i, z, log);
    for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) for (let dy = 0; dy <= 2; dy++) {
      if (Math.abs(dx) + Math.abs(dz) + dy > 3) continue;
      if (dy === 0 && dx === 0 && dz === 0) continue;
      set(x + dx, y + h - 1 + dy, z + dz, leaf);
    }
  }

  function buildVoxels() {
    const all = new Map();
    const coreFlag = new Set();
    const set = (x, y, z, name, isCore = false) => {
      const k = key(x, y, z);
      if (!name) { all.delete(k); coreFlag.delete(k); return; }
      all.set(k, name);
      if (isCore) coreFlag.add(k); else coreFlag.delete(k);
    };

    // 1. 生成整座连续山脊 + 基岩底板 + 山脊中轴立面硬岩芯（X = -3..+3，顶至基岩）
    for (let x = X0; x <= X1; x++) {
      for (let z = Z0; z <= Z1; z++) {
        set(x, 0, z, 'bedrock');
        const h = ridgeHeight(x, z);
        const inCore = x >= -3 && x <= 3;
        for (let y = 1; y <= h; y++) {
          if (inCore) {
            const top = y === h;
            const vein = ((x * 7 + y * 11 + z * 5) & 15) === 0;
            const blk = top ? 'polished_blackstone' : (vein ? 'gilded_blackstone' : ((y + z) % 3 === 0 ? 'polished_blackstone_bricks' : 'blackstone'));
            set(x, y, z, blk, true);
            continue;
          }
          const top = y === h;
          let blk = 'stone';
          if (y >= 30 && top) blk = 'snow';
          else if (y >= 22) blk = top ? 'andesite' : (y > 26 ? 'tuff' : 'stone');
          else if (x < -20) blk = top ? 'grass' : (y >= h - 2 ? 'dirt' : 'stone');
          else if (x > 22) blk = top ? (Math.abs(z) > 4 ? 'andesite' : 'grass') : 'stone';
          else blk = top ? (y > 16 ? 'andesite' : 'grass') : (y < 4 ? 'deepslate' : 'stone');
          set(x, y, z, blk);
        }
      }
    }

    // 2. 东荒侧与灵岳侧露天官道平台与树木
    for (let x = X0; x <= -26; x++) {
      for (let z = -3; z <= 3; z++) {
        for (let y = Y_LOW + 1; y <= 16; y++) set(x, y, z, null);
        set(x, Y_LOW, z, Math.abs(z) === 3 ? 'polished_andesite' : ((x + z) & 3 ? 'stone_bricks' : 'mossy_stone_bricks'));
      }
    }
    for (let x = 23; x <= X1; x++) {
      for (let z = -3; z <= 3; z++) {
        for (let y = Y_HIGH + 1; y <= 34; y++) set(x, y, z, null);
        for (let y = Y_HIGH - 4; y < Y_HIGH; y++) set(x, y, z, 'stone');
        set(x, Y_HIGH, z, Math.abs(z) === 3 ? 'polished_deepslate' : 'polished_andesite');
      }
    }
    tree(set, -32, Y_LOW + 1, -7, 'dark_oak_log_', 'dark_oak_leaves', 4);
    tree(set, -30, Y_LOW + 1, 7, 'dark_oak_log_', 'dark_oak_leaves', 4);
    tree(set, 30, Y_HIGH + 1, -7, 'spruce_log_', 'spruce_leaves', 5);
    tree(set, 31, Y_HIGH + 1, 7, 'spruce_log_', 'spruce_leaves', 4);

    // 3. 雕出前段拱券石廊（X = -26..-9, 地面 Y_LOW=4, 净宽 7 [Z=-3..+3], 净高 6 [Y=5..10]）
    const carveGallery = (x0, x1, floorY, cool) => {
      const wallMat = cool ? 'deepslate_bricks' : 'tuff_bricks';
      const ribMat = cool ? 'polished_deepslate' : 'chiseled_tuff_bricks';
      const roadMat = cool ? 'polished_andesite' : 'stone_bricks';
      const curbMat = cool ? 'polished_deepslate' : 'polished_andesite';
      for (let x = x0; x <= x1; x++) {
        const isRib = (x - x0) % 6 === 0;
        const isLamp = (x - x0) % 6 === 3;
        for (let z = -4; z <= 4; z++) {
          for (let y = floorY - 1; y <= floorY + 8; y++) {
            const shell = Math.abs(z) === 4 || y === floorY - 1 || y === floorY + 8;
            const inside = Math.abs(z) <= 3 && y >= floorY + 1 && y <= floorY + 6;
            const archCorner = Math.abs(z) === 3 && y === floorY + 6;
            if (shell) {
              set(x, y, z, 'deepslate_bricks'); // 外包 1 格防渗防拆石壳
            } else if (y === floorY) {
              set(x, y, z, Math.abs(z) === 3 ? curbMat : roadMat);
            } else if (y === floorY + 7) {
              if (isLamp && z === 0) set(x, y, z, 'froglight');
              else set(x, y, z, wallMat);
            } else if (inside) {
              if (archCorner) set(x, y, z, isRib ? ribMat : wallMat);
              else if (isRib && (Math.abs(z) === 3 || y === floorY + 6)) set(x, y, z, ribMat);
              else set(x, y, z, null);
            }
          }
        }
      }
    };
    carveGallery(-26, -9, Y_LOW, false);
    carveGallery(9, 23, Y_HIGH, true);

    // 4. 中段山腹大洞厅（X = -8..+8, Z = -8..+8, 地面 Y_LOW=4 .. 洞顶 Y=28）
    for (let x = -8; x <= 8; x++) {
      for (let z = -8; z <= 8; z++) {
        for (let y = Y_LOW; y <= 29; y++) {
          const edge = Math.abs(x) === 8 || Math.abs(z) === 8 || y === 29;
          // 保留前后廊道接入口不封堵
          const eastPortal = x === -8 && Math.abs(z) <= 3 && y >= Y_LOW + 1 && y <= Y_LOW + 6;
          const westPortal = x === 8 && Math.abs(z) <= 3 && y >= Y_HIGH + 1 && y <= Y_HIGH + 6;
          if (eastPortal || westPortal) { set(x, y, z, null); continue; }
          if (y === Y_LOW) {
            const pool = x >= -6 && x <= -1 && z >= -7 && z <= -4;
            set(x, y, z, pool ? 'mossy_cobblestone' : (Math.abs(z) <= 2 ? 'stone_bricks' : 'polished_andesite'));
          } else if (edge) {
            // 保持硬岩芯穿过洞厅外壳处的深色硬岩属性
            const isCore = x >= -3 && x <= 3;
            set(x, y, z, isCore ? 'polished_blackstone_bricks' : 'tuff_bricks', isCore);
          } else {
            // 穹顶四角略作收分
            const roofChamfer = y >= 27 && (Math.abs(x) >= 6 || Math.abs(z) >= 6);
            set(x, y, z, roofChamfer ? 'tuff_bricks' : null);
          }
        }
      }
    }

    // 洞厅顶部山脊裂隙天窗（X = -4..+1, Z = -2..+1 直通山顶地表！）
    for (let x = -4; x <= 1; x++) {
      for (let z = -2; z <= 1; z++) {
        for (let y = 26; y <= 35; y++) set(x, y, z, null);
      }
    }

    // 洞厅北壁岩瀑石台与照明壁灯
    for (let x = -6; x <= -2; x++) {
      set(x, 24, -7, 'mossy_stone_bricks');
      set(x, 15, -7, 'mossy_cobblestone');
    }
    for (const [lx, ly, lz] of [[-7, 9, -4], [-7, 9, 4], [2, 9, -7], [7, 25, -4], [-7, 24, -4]]) {
      set(lx, ly, lz, 'froglight');
    }

    // 5. 洞厅东侧高差平台（Y_HIGH=20）+ 双井垂直升降框架（X = +4..+7）+ 贴壁折返石阶（Z = -7）
    // 上层出厅平台（X = +3..+7, Z = -6..+4, Y = Y_HIGH）
    for (let x = 3; x <= 7; x++) {
      for (let z = -6; z <= 4; z++) {
        const shaftA = x >= 4 && x <= 6 && z >= -4 && z <= -2;
        const shaftB = x >= 4 && x <= 6 && z >= 0 && z <= 2;
        if (shaftA || shaftB) continue;
        set(x, Y_HIGH, z, 'polished_andesite');
        if (x === 3) set(x, Y_HIGH + 1, z, 'tuff_bricks'); // 上层平台护栏矮墙
      }
    }
    // 升降井立柱与木石框架（两部 3×3 井道并列）
    for (const px of [3, 7]) for (const pz of [-5, -1, 3]) {
      for (let y = Y_LOW + 1; y <= Y_HIGH + 5; y++) {
        set(px, y, pz, y % 4 === 0 ? 'carved_tuff' : 'dark_oak_log_');
      }
    }
    // 井道横枋
    for (const by of [Y_LOW + 6, Y_LOW + 12, Y_HIGH + 4]) {
      for (let x = 3; x <= 7; x++) for (const pz of [-5, -1, 3]) set(x, by, pz, 'stripped_dark_oak_log_');
    }
    // 贴北壁（Z = -7）备用盘壁石阶（从 Y_LOW+1 逐级升至 Y_HIGH）
    for (let s = 0; s < 16; s++) {
      const sx = -2 + Math.floor(s * 0.62);
      const sy = Y_LOW + 1 + s;
      set(sx, sy, -7, 'stone_bricks');
      set(sx, sy, -6, 'polished_andesite');
    }

    // 6. 东荒崖壁三孔关门（X = -28..-25, Z = -6..+6, Y = Y_LOW..Y_LOW+13）
    const buildGate = (gx, gy, cool) => {
      const body = cool ? 'deepslate_bricks' : 'stone_bricks';
      const trim = cool ? 'polished_deepslate' : 'carved_tuff';
      for (let x = gx - 1; x <= gx + 1; x++) {
        for (let z = -6; z <= 6; z++) {
          for (let y = gy + 1; y <= gy + 11; y++) {
            const centerDoor = Math.abs(z) <= 2 && y <= gy + 5;
            const sideDoor = Math.abs(z) === 4 && y <= gy + 3;
            if (centerDoor || sideDoor) { set(x, y, z, null); continue; }
            const pillar = Math.abs(z) === 3 || Math.abs(z) === 6;
            set(x, y, z, y === gy + 9 ? 'dark_oak_log_' : (pillar ? trim : body));
          }
        }
      }
      // 屋檐与匾额梁
      for (let x = gx - 2; x <= gx + 2; x++) {
        for (let z = -7; z <= 7; z++) {
          set(x, gy + 11, z, 'dark_oak_planks');
          if (Math.abs(x - gx) <= 1 && Math.abs(z) <= 6) set(x, gy + 12, z, 'deepslate_tiles');
          if (x === gx && Math.abs(z) <= 5) set(x, gy + 13, z, 'polished_deepslate');
        }
      }
      // 匾额与门灯
      for (let z = -2; z <= 2; z++) set(gx + (cool ? 2 : -2), gy + 7, z, 'dark_oak_planks');
      set(gx + (cool ? 2 : -2), gy + 7, 0, 'gilded_blackstone');
      set(gx + (cool ? 2 : -2), gy + 5, -3, 'froglight');
      set(gx + (cool ? 2 : -2), gy + 5, 3, 'froglight');
    };
    buildGate(-27, Y_LOW, false);
    buildGate(24, Y_HIGH, true);

    // 拆分为三层，实现零延迟纵切/完整/透视切换
    const backNormal = new Map(), frontNormal = new Map();
    const backCore = new Map(), frontCore = new Map();
    for (const [k, v] of all) {
      const z = Number(k.split(',')[2]);
      const isCore = coreFlag.has(k);
      if (z < CUT_Z) (isCore ? backCore : backNormal).set(k, v);
      else (isCore ? frontCore : frontNormal).set(k, v);
    }
    return { all, backNormal, frontNormal, backCore, frontCore };
  }

  // 升降轿厢（3×3 实心台面 + 四角立柱，复用 SectLiftPlatform 形象）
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
      tag: '五段纵切剖面',
      tagKind: 'add',
      title: '东荒—灵岳 · 风鸣隧全貌',
      summary: '完整连续山脊不挖平地豁口，由东荒山脚三孔崖壁关门进山，经中段天窗大洞厅与双井升降台一次升上灵岳高廊。',
      facts: [
        { kind: '', text: '前后官道净宽 5 格，隧道净宽 7 × 净高 6 格，外包 1 格防拆防渗壳。' },
        { kind: 'add', text: '未达筑基境正门不开放，避免低境沿官道直接跨州。' },
        { kind: 'dark', text: '山脊中轴宽 8～12 格硬岩芯直达基岩 Y=-64，需下界合金级以上镐具才可破开。' },
      ],
      from: 0, to: 5.5,
      caption: '整座山脊纵切透视：东荒山脚进关 → 前段石廊 → 山腹天窗洞厅换层 → 灵岳高廊出关。',
    },
    {
      tab: '① 崖壁关门',
      tag: '关口检查点',
      tagKind: 'add',
      title: '东荒崖壁三孔关门',
      summary: '关楼直接嵌进山脚岩壁，门额挂双面州界匾额替代路边孤碑。中门内设阵禁光幕，校验筑基修为后自动放行。',
      facts: [
        { kind: 'add', text: '中门净宽 5 × 净高 5 格直通官道，两侧窄门宽 2 格。' },
        { kind: 'add', text: '筑基修士抵达关口自动开禁并记为已通关，此后常开。' },
        { kind: '', text: '关门本体受地块保护，无法直接撬砖钻过检查点。' },
      ],
      from: 5.5, to: 10.0,
      caption: '① 筑基修士沿东荒青石官道抵达崖壁三孔关门，阵禁光幕检验通过后收散放行。',
    },
    {
      tab: '② 拱券石廊',
      tag: '复用 GALLERY',
      tagKind: 'old',
      title: '拱券石廊与防渗石壳',
      summary: '墙面保持连续凝灰岩砖主材，每 12 格（预览每 6 格）设一道内收石拱肋与顶心蛙明灯，外包 1 格深板岩壳隔绝洞穴渗水。',
      facts: [
        { kind: '', text: '在洞穴雕刻阶段之后按区块写入，避免原版溶洞破坏隧道壁。' },
        { kind: '', text: '全段照明覆盖，稳定高于刷怪亮度，骑马与疾行畅通。' },
        { kind: 'add', text: '中线已通关玩家可享轻度疾行，缩短 360 格通行时间。' },
      ],
      from: 10.0, to: 14.0,
      caption: '② 进入 7×6 净空拱券石廊：连续主材、等距石拱肋、顶心蛙明灯与外包防渗石壳。',
    },
    {
      tab: '③ 洞厅与双井升降',
      tag: '空间高潮节点',
      tagKind: 'add',
      title: '山腹天窗洞厅与双井升降台',
      summary: '在山脊正腹放开大洞厅，顶部留山脊裂隙天窗透下天光与山风，北壁落地下岩瀑；后壁设双井高速升降台一次补齐两州高差。',
      facts: [
        { kind: '', text: '复用 SectLiftPlatform，实装跨州速度提至 8 格/秒（32 格仅 4 秒）。' },
        { kind: 'add', text: '双井一上一下错峰运行，北侧贴壁保留折返备梯，多人不卡等。' },
        { kind: 'dark', text: '中轴硬岩芯紧贴洞厅外壳上下贯通，绕洞平行挖掘会被彻底截停。' },
      ],
      from: 14.0, to: 19.5,
      caption: '③ 步入中段天窗洞厅，北壁悬瀑落潭；踏上双井高速升降台，几秒直升灵岳高廊。',
    },
    {
      tab: '④ 出关与硬岩芯',
      tag: '灵岳出关 · 防绕挖',
      tagKind: 'add',
      title: '灵岳高位出关与中轴硬岩芯',
      summary: '上层石廊铺装切换为灵岳冷青石，出洞即见高位崖台与群峰；切换到「透视中轴硬岩芯」可看清直达基岩的防绕挖结构。',
      facts: [
        { kind: 'add', text: '出关即解锁对岸州城舆图传送（若采用探索解锁方案）。' },
        { kind: 'dark', text: '东荒—灵岳硬岩芯需下界合金级（筑基三阶乌曜夜阙镐起）方可破开。' },
        { kind: '', text: '山坡外皮仍保持自然草木与山石，只在山脊棱线微露深色坚岩。' },
      ],
      from: 19.5, to: 25.0,
      caption: '④ 穿过灵岳冷青石高廊走出洞门，豁然见高位山台；底部深黑岩芯自山顶直通基岩。',
    },
  ];

  function build(root) {
    const vox = buildVoxels();

    // 纵切可见组（back 层各自对自身剔面，保证切口处保留完整立体实心面！）
    const mBackNormal = S.voxelMesh(vox.backNormal);
    const mBackCore = S.voxelMesh(vox.backCore);
    // 前半山体（完整模式实心，透视模式半透明）
    const mFrontNormal = S.voxelMesh(vox.frontNormal);
    const mFrontCore = S.voxelMesh(vox.frontCore);
    // 透视模式下给普通岩体使用的半透明版本（仅前/后普通岩半透，硬岩芯实体高亮！）
    const mBackNormalXray = S.voxelMesh(vox.backNormal, { transparent: true, opacity: .24, depthWrite: false });
    const mFrontNormalXray = S.voxelMesh(vox.frontNormal, { transparent: true, opacity: .14, depthWrite: false });
    mBackNormalXray.visible = false;
    mFrontNormalXray.visible = false;

    // 透视硬岩芯时的琥珀色描边高亮罩（X = -3..+4, Y = 0..34, Z = -11..+12）
    const coreGlow = S.glowing(7.1, 34, 22.8, 0xf0a248, .22);
    coreGlow.position.set(0.5, 17, 0.5);
    coreGlow.visible = false;

    root.add(mBackNormal, mBackCore, mFrontNormal, mFrontCore, mBackNormalXray, mFrontNormalXray, coreGlow);

    // 东荒关门阵禁光幕（X = -27, Y = 5..10, Z = -2..+2）
    const barrier = S.glowing(.28, 5, 5, 0xf0a248, .62);
    barrier.position.set(-26.5, 7.5, 0.5);
    root.add(barrier);

    // 洞厅地下岩瀑水帘 + 深潭水面
    const fall = S.waterSheet(3.2, 20.5, .45, .82);
    fall.position.set(-3.5, 14.5, -6.2);
    const pool = S.waterSheet(6.0, .35, 3.8, .82);
    pool.position.set(-3.0, 4.7, -5.2);
    root.add(fall, pool);

    // 天窗斜风与瀑布水雾粒子
    const mist = S.swarm(42, { colors: [0xdcf3ff, 0x9fd2ea, 0xffffff], glow: true, opacity: .75 }, (i, t) => {
      if (i < 24) {
        // 天窗灌风斜线
        const u = (t * (.65 + noise(i, 1) * .35) + noise(i, 2)) % 1;
        const x = mix(1.5, -4.5, u) + (noise(i, 3) - .5) * 2.5;
        const y = mix(33, 12, u);
        const z = (noise(i, 4) - .5) * 3.5;
        return [x, y, z, .14, 1.8, .14];
      }
      // 瀑潭飞沫
      const u = (t * (1.2 + noise(i, 5) * .5) + noise(i, 6)) % 1;
      return [-3.5 + (noise(i, 7) - .5) * 4.5, 5.0 + Math.sin(u * Math.PI) * 2.2, -5.5 + (noise(i, 8) - .5) * 2.8, .22, .22, .22];
    });
    root.add(mist);

    // 双井升降台（轿厢 A 在北井 Z=-3 载人上升，轿厢 B 在南井 Z=+1 同步下行）
    const liftA = liftDeckMesh();
    const liftB = liftDeckMesh();
    root.add(liftA, liftB);

    // 修士角色（贯穿全片 25 秒）
    const hero = S.creature('figure');
    root.add(hero.root);

    const state = {
      mode: 'cutaway',
      setMode(mode) {
        state.mode = mode;
        const isSolid = mode === 'solid';
        const isCore = mode === 'core';
        mBackNormal.visible = !isCore;
        mFrontNormal.visible = isSolid;
        mBackCore.visible = true;
        mFrontCore.visible = isSolid || isCore;
        mBackNormalXray.visible = isCore;
        mFrontNormalXray.visible = isCore;
        coreGlow.visible = isCore;
      },
      cam: [
        [0, [0, 15.5, 0], 10, 18, 108],     // 总览全貌（完整囊括山顶天窗与两端关门）
        [5.5, [-26, 9, 0], -22, 16, 36],    // ① 东荒崖壁关门
        [10.0, [-17, 7.5, 0], 12, 14, 32],  // ② 前段拱券石廊
        [14.0, [0, 14.5, -1], 14, 15, 45],  // ③ 山腹天窗洞厅与双井升降台
        [19.5, [21, 22, 0], 18, 17, 42],    // ④ 灵岳高位出关
        [25.0, [1, 15.5, 0], 12, 20, 104],  // 回到全局收尾
      ],
      pins: [
        { text: '① 东荒崖壁关门（筑基放行）', at: [-26.5, 17.8, 0], kind: 'add', from: 0, to: 10.5 },
        { text: '② 7×6 拱券石廊 + 外包石壳', at: [-17, 13.0, 0], kind: '', from: 0, to: 14.0 },
        { text: '山脊裂隙天窗', at: [-1.5, 31.5, 0], kind: 'sea', from: 0, to: 5.4 },
        { text: '中轴硬岩芯（顶至基岩 Y=-64）', at: [0.5, 5.2, 0], kind: 'dark', from: 0, to: 5.4 },
        { text: '③ 双井高速升降台（32 格换层）', at: [5.5, 22.5, -2], kind: 'add', from: 13.5, to: 19.6 },
        { text: '地下岩瀑与深潭', at: [-4, 10.5, -5.5], kind: 'sea', from: 13.5, to: 19.5 },
        { text: '④ 灵岳高位出关台', at: [25, 31.5, 0], kind: '', from: 0, to: 5.4 },
        { text: '④ 灵岳冷青石高廊出关', at: [24, 30.0, 0], kind: '', from: 19.5, to: 25 },
      ],
      update(t) {
        mist.run(t, 1);

        // 东荒关门阵禁：6.2s–7.4s 收散开启
        const openK = ease(span(t, 6.2, 7.4));
        barrier.set(1 - openK);
        barrier.scale.y = Math.max(.02, 1 - openK);
        barrier.position.y = 5.0 + 2.5 * (1 - openK);

        // 升降台 A（载修士：15.4s -> 18.4s 从 Y=4 升到 Y=20）与 B（对向运行）
        const rideK = ease(span(t, 15.4, 18.4));
        const yA = mix(Y_LOW, Y_HIGH, rideK);
        const yB = mix(Y_HIGH, Y_LOW, (t * .18) % 1);
        liftA.position.set(5, yA, -3);
        liftB.position.set(5, yB, 1);

        // 修士完整过境路径
        let hx, hy = Y_LOW + 1, hz = 0, walk = true;
        if (t < 6.4) {
          hx = mix(-33.5, -29.0, ease(span(t, .4, 6.0)));
          walk = t < 5.9;
        } else if (t < 15.0) {
          const p = ease(span(t, 7.2, 14.8));
          hx = mix(-29.0, 5.0, p);
          hz = mix(0, -3.0, ease(span(t, 12.2, 14.8)));
        } else if (t < 18.8) {
          hx = 5.0; hz = -3.0; hy = yA + 1; walk = false;
        } else {
          const p = ease(span(t, 18.8, 24.4));
          hx = mix(5.0, 32.5, p);
          hz = mix(-3.0, 0, ease(span(t, 18.8, 20.5)));
          hy = Y_HIGH + 1;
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
