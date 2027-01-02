'use strict';
// 州界 · 岩浆裂隙（南疆—魔域通行焚渊桥 / 东荒—魔域封闭裂谷）三维场景构建器
window.RiftScene = (() => {
  const S = Stage, K = Kit, T = S.T, { clamp, ease, span, mix, noise } = S;

  // 场景纵坐标基准：y = 0 对应游戏内岩浆河面 Y=16；y = 18 对应桥面 Y=54；y = 28 对应南疆崖顶 Y=74；y = 36 对应魔域崖顶 Y=86
  const LAVA_Y = 0;
  const BRIDGE_Y = 18;
  const LEFT_Y = 28;
  const RIGHT_Y = 36;
  const DEEP_Y = -11;
  const CUT_Z = 8;

  const key = (x, y, z) => x + ',' + y + ',' + z;

  // 生成方向 C：玄枢机楼（复用 kit.js 烘焙像素材质与咬合转动青铜大齿轮）
  function buildGearCar() {
    const k = K.kit();
    k.box('iron:studs:copper', -1.46, -.28, -1.46, 1.46, 0, 1.46, .03);
    k.box('iron:plain', -1.28, -.38, -1.28, 1.28, -.28, 1.28, .02);
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      k.box('copper:plain', sx * 1.48 - (sx > 0 ? .24 : .04), -.30, sz * 1.48 - (sz > 0 ? .24 : .04),
        sx * 1.48 + (sx > 0 ? .04 : .24), .06, sz * 1.48 + (sz > 0 ? .04 : .24), .01);
    }
    // 三面护板，+X/-X 两侧均可上下客，这里沿 Z 轴看清内部修士
    k.box('bronze:plain', -1.32, 0, -1.46, 1.32, .72, -1.36, .01);
    k.box('iron:studs:copper', -1.34, .72, -1.48, 1.34, .84, -1.34, .01);
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
      k.box('iron:studs:copper', sx * 1.35 - .10, 0, sz * 1.35 - .10, sx * 1.35 + .10, 2.48, sz * 1.35 + .10, .02);
    }
    for (const sz of [-1, 1]) {
      k.box('iron:plain', -1.40, 2.34, sz * 1.35 - .08, 1.40, 2.52, sz * 1.35 + .08, .01);
    }
    // 顶部粗铜主轴与中央变速箱
    k.box('bronze:fret:gold', -1.66, 2.44, -.12, 1.66, 2.66, .12, .02);
    k.box('iron:edged:gold', -.46, 2.34, -.24, .46, 2.78, .24, .02);
    const car = k.done({ floor: -.38 });

    // 底部暖琥珀炉心灯与正门运行光栏
    const core = S.glowing(.42, .16, .42, 0xf6a23e, .95);
    core.position.set(0, 2.24, 0);
    const floorCore = S.glowing(.96, .03, .96, 0xf6a23e, .88);
    floorCore.position.set(0, .02, 0);
    const bar = S.glowing(2.5, .08, .06, 0xf6a23e, .85);
    bar.position.set(0, .70, 1.34);
    car.add(core, floorCore, bar);

    // 两侧青铜大齿轮（沿用 lifts.js 已验证的 hoop + around 齿轮结构）
    const gears = [];
    for (const s of [-1, 1]) {
      const gk = K.kit();
      gk.hoop(.16, .50, -.09, .09, { n: 12, face: 'copper:edged:gold', rim: 'bronze:plain' });
      gk.around(10, () => gk.box('gold:plain', -.06, -.09, .46, .06, .09, .62, .01));
      const gm = gk.done({ floor: -.64 });
      gm.rotation.z = Math.PI / 2;
      const pivot = new T.Group();
      pivot.position.set(s * 1.62, 2.55, 0);
      pivot.add(gm);
      car.add(pivot);
      gears.push(pivot);
    }

    return {
      group: car,
      update(y, moving) {
        car.position.y = y;
        bar.set(moving ? 1 : 0);
        for (const g of gears) g.rotation.x = y * 1.35;
      },
    };
  }

  function build(root) {
    const mainCells = new Map();
    const frontCells = new Map();
    const closedFillCells = new Map();
    const passCells = new Map();

    const put = (map, x, y, z, b) => map.set(key(x, y, z), b);
    const inLiftNotch = (x, y, z) => (
      y >= BRIDGE_Y && Math.abs(z) <= 3 && ((x >= -20 && x <= -14) || (x >= 14 && x <= 20))
    );
    const putLand = (x, y, z, b) => {
      if (z <= CUT_Z && inLiftNotch(x, y, z)) { put(closedFillCells, x, y, z, b); return; }
      put(z > CUT_Z ? frontCells : mainCells, x, y, z, b);
    };

    // 1. 地形高度场：中央无水岩浆裂隙（豁免 Y=63 填海），左侧南疆青绿崖台，右侧魔域高黑石崖
    const centerOf = z => Math.abs(z) <= 5 ? 0 : Math.sin((z - Math.sign(z) * 5) * .12) * 2.6;
    const terrainTop = (x, z) => {
      const cx = centerOf(z);
      const dx = x - cx;
      const ad = Math.abs(dx);
      const n1 = (noise(x * .08, z * .08, 1) - .5) * 3.2;
      const n2 = (noise(x * .19, z * .19, 3) - .5) * 1.6;
      const rim = dx < 0 ? LEFT_Y : RIGHT_Y;
      if (ad <= 11) return -1;
      if (ad <= 19) {
        const k = ease((ad - 11) / 8);
        // 绝壁阶梯化峭壁，带少量天然岩石起伏
        const cliff = mix(-1, rim, Math.pow(k, .78)) + (Math.abs(z) <= 5 ? 0 : n2 * 1.4);
        return Math.round(cliff);
      }
      // 崖顶高原：通道 z = -5..+5 保持平整便于立关塔，其余自然起伏
      const flat = Math.abs(z) <= 5 ? 0 : 1;
      const extra = dx > 0 ? Math.max(0, (ad - 26) * .22) : Math.max(0, (ad - 28) * .14);
      return Math.round(rim + (n1 + extra) * flat);
    };

    for (let x = -42; x <= 42; x++) {
      for (let z = -22; z <= 18; z++) {
        const top = terrainTop(x, z);
        const cx = centerOf(z);
        const inCore = Math.abs(x - cx) <= 4.5;
        const onCliff = Math.abs(x - cx) > 10 && Math.abs(x - cx) <= 21;

        for (let y = DEEP_Y - 1; y <= top; y++) {
          let mat;
          if (y === DEEP_Y - 1) {
            mat = 'bedrock';
          } else if (y < 0 && inCore) {
            // 地下 10 格宽魔域硬岩核壳（破岳镐阶方可破拆）
            const v = noise(x * .4, y * .5, z * .4);
            mat = v > .84 ? 'gilded_blackstone' : (v > .64 ? 'crying_obsidian' : 'obsidian');
          } else if (y < 0) {
            mat = x < 0 ? 'deepslate' : 'blackstone_';
          } else if (onCliff) {
            // 绝壁立面：玄武岩/黑石配纵向渗出的发光岩浆裂纹
            const crack = Math.sin(z * .38 + y * .22 + (x < 0 ? 1.1 : -0.7));
            const lowHeat = y <= 14 && crack > .86 && noise(x, y, z) > .35;
            const midHeat = y <= 22 && crack > .92 && noise(x * .5, y, z) > .45;
            if (lowHeat || midHeat) mat = 'magma';
            else if (y <= 5 && noise(x, y, z) > .52) mat = 'obsidian';
            else if (x < 0) mat = y > 22 ? 'deepslate' : 'basalt';
            else mat = noise(x * .3, y * .2, z * .3) > .78 ? 'crying_obsidian' : (y % 4 === 0 ? 'basalt' : 'blackstone_');
          } else if (y === top) {
            if (x < 0) {
              mat = Math.abs(z) <= 3 && x >= -39 && x <= -20 ? 'tuff_bricks'
                : (noise(x * .3, z * .3, 7) > .62 ? 'moss_block' : 'grass');
            } else {
              mat = Math.abs(z) <= 3 && x >= 20 && x <= 39 ? 'polished_blackstone_bricks'
                : (noise(x * .25, z * .25, 9) > .58 ? 'crimson_top' : 'blackstone_');
            }
          } else if (y >= top - 2 && x < 0) {
            mat = 'dirt';
          } else {
            mat = x < 0 ? 'deepslate' : 'blackstone_';
          }
          putLand(x, y, z, mat);
        }

        // 谷底岩浆河中的黑曜石/熔岩礁石（少量大块火山礁，保持熔岩河面开阔炽烈）
        if (top === -1 && Math.abs(z) > 6 && Math.abs(x - cx) <= 8) {
          for (const [rx, rz, rr, rh] of [[-5, -14, 2.1, 3], [5, -17, 2.4, 4], [1, -9, 1.8, 2], [-4, 13, 2.0, 3], [4, 14, 1.9, 2]]) {
            const dist = Math.hypot(x - rx, z - rz);
            if (dist <= rr) {
              const h = Math.max(1, Math.round(rh * (1 - dist / (rr + .7))));
              for (let y = 0; y <= h; y++) putLand(x, y, z, y === h && dist < 1.0 ? 'magma' : 'obsidian');
            }
          }
        }
      }
    }

    // 南疆崖顶热带乔木 + 魔域崖顶黑曜石尖柱
    const jungleTree = (tx, tz) => {
      const ty = terrainTop(tx, tz);
      for (let y = 1; y <= 5; y++) putLand(tx, ty + y, tz, 'jungle_log_');
      for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) {
        if (Math.abs(dx) === 2 && Math.abs(dz) === 2) continue;
        putLand(tx + dx, ty + 5, tz + dz, 'jungle_leaves');
        if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) putLand(tx + dx, ty + 6, tz + dz, 'jungle_leaves');
      }
    };
    for (const [tx, tz] of [[-38, -14], [-31, -17], [-25, -12], [-37, 13], [-28, 12], [-33, -9]]) jungleTree(tx, tz);

    const demonSpire = (sx, sz, h) => {
      const sy = terrainTop(sx, sz);
      for (let y = 1; y <= h; y++) {
        putLand(sx, sy + y, sz, y === h ? 'crying_obsidian' : (y % 3 === 0 ? 'basalt' : 'obsidian'));
        if (y <= h - 3) {
          putLand(sx + 1, sy + y, sz, 'blackstone_');
          putLand(sx, sy + y, sz + 1, 'blackstone_');
        }
      }
    };
    for (const [sx, sz, h] of [[28, -15, 7], [37, -11, 9], [31, 13, 6], [39, 12, 8], [26, -10, 5]]) demonSpire(sx, sz, h);

    // 2. 通行裂谷结构（南疆崖关 + 双侧玄枢机楼井道 + 中层铁索石拱跨渊桥 + 魔域崖堡）
    // 2a. 南疆崖关（x = -33..-27, y = LEFT_Y）
    const buildGatehouse = (gx, gy, isDemon) => {
      const wall = isDemon ? 'polished_blackstone_bricks' : 'deepslate_bricks';
      const trim = isDemon ? 'gilded_blackstone' : 'polished_blackstone';
      const roof = isDemon ? 'blackstone_' : 'deepslate_tiles';
      for (let x = gx - 2; x <= gx + 2; x++) {
        for (let z = -5; z <= 5; z++) {
          put(passCells, x, gy, z, 'polished_blackstone_bricks');
          const pillar = Math.abs(z) >= 3;
          for (let y = 1; y <= 7; y++) {
            if (pillar && (Math.abs(x - gx) === 2 || Math.abs(z) === 5 || Math.abs(z) === 3)) {
              put(passCells, x, gy + y, z, y === 4 ? trim : wall);
            } else if (!pillar && y >= 6) {
              put(passCells, x, gy + y, z, y === 6 ? trim : wall);
            }
          }
          // 挑檐屋顶
          put(passCells, x, gy + 8, z, roof);
          if (Math.abs(x - gx) <= 1 && Math.abs(z) <= 4) put(passCells, x, gy + 9, z, roof);
          if (x === gx && Math.abs(z) <= 3) put(passCells, x, gy + 10, z, trim);
        }
      }
      // 关口暖灯
      for (const sz of [-3, 3]) {
        put(passCells, gx - 2, gy + 4, sz, 'shroomlight');
        put(passCells, gx + 2, gy + 4, sz, 'shroomlight');
      }
    };
    buildGatehouse(-30, LEFT_Y, false);
    buildGatehouse(30, RIGHT_Y, true);

    // 2b. 两侧悬崖重工电梯井道框架（x = -17 处 y = BRIDGE_Y..LEFT_Y；x = +17 处 y = BRIDGE_Y..RIGHT_Y，完整凸出于绝壁前缘）
    const buildShaftFrame = (sx, topY) => {
      for (let y = BRIDGE_Y - 1; y <= topY + 5; y++) {
        for (const dx of [-2, 2]) for (const dz of [-2, 2]) {
          // 留出桥面与崖顶进出口，前侧完全敞开便于无遮挡看清机楼与青铜大齿轮
          if (dz === 2 && y >= BRIDGE_Y + 1 && y < topY + 5) continue;
          if (y >= BRIDGE_Y + 1 && y <= BRIDGE_Y + 3 && Math.abs(dx) === 2) continue;
          if (y >= topY + 1 && y <= topY + 3 && Math.abs(dx) === 2) continue;
          put(passCells, sx + dx, y, dz, y % 4 === 0 ? 'copper_block' : 'polished_blackstone_bricks');
        }
        // 后侧竖直钢轨（z = -2）
        put(passCells, sx, y, -2, y % 3 === 0 ? 'copper_block' : 'iron_block');
      }
      // 井道支撑黑曜石崖腿，直落岩浆河床
      for (let y = -1; y <= BRIDGE_Y - 2; y++) {
        for (let dx = -1; dx <= 1; dx++) for (let dz = -2; dz <= 2; dz++) {
          put(passCells, sx + dx, y, dz, y <= 2 ? 'obsidian' : 'blackstone_');
        }
      }
      // 顶梁与绞盘机头
      for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) {
        put(passCells, sx + dx, topY + 5, dz, Math.abs(dx) === 2 || Math.abs(dz) === 2 ? 'polished_blackstone' : 'deepslate_tiles');
      }
      put(passCells, sx, topY + 6, 0, 'copper_block');
      put(passCells, sx, topY + 4, -2, 'shroomlight');
      // 井道上下站台与绝壁连接廊道
      const sideDir = sx < 0 ? -1 : 1;
      for (let step = 2; step <= 11; step++) {
        for (let dz = -2; dz <= 2; dz++) {
          put(passCells, sx + sideDir * step, topY, dz, Math.abs(dz) === 2 ? 'polished_blackstone' : 'polished_blackstone_bricks');
        }
      }
      for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) {
        put(passCells, sx + dx, BRIDGE_Y - 1, dz, 'polished_blackstone_bricks');
      }
    };
    buildShaftFrame(-17, LEFT_Y);
    buildShaftFrame(17, RIGHT_Y);

    // 2c. 焚渊铁索石拱跨渊桥（x = -14..+14, y = BRIDGE_Y）
    for (let x = -14; x <= 14; x++) {
      // 主桥面（5 格净宽 z = -2..+2，两侧黑石铜箍护栏 z = ±3）
      for (let z = -3; z <= 3; z++) {
        if (Math.abs(z) <= 2) {
          const center = z === 0 && Math.abs(x) % 2 === 0;
          put(passCells, x, BRIDGE_Y - 1, z, center ? 'gilded_blackstone' : 'polished_blackstone_bricks');
        } else {
          put(passCells, x, BRIDGE_Y - 1, z, 'polished_blackstone');
          put(passCells, x, BRIDGE_Y, z, Math.abs(x) % 4 === 0 ? 'copper_block' : 'polished_blackstone_bricks');
          if (Math.abs(x) % 7 === 0) {
            put(passCells, x, BRIDGE_Y + 1, z, 'polished_blackstone');
            put(passCells, x, BRIDGE_Y + 2, z, 'shroomlight');
          }
        }
      }
      // 桥底重黑石石拱肋（抛物线拱）
      const archY = Math.round(BRIDGE_Y - 2 - (x * x) / 26);
      for (const z of [-2, 0, 2]) {
        for (let y = Math.max(BRIDGE_Y - 10, archY); y <= BRIDGE_Y - 2; y++) {
          if (y === archY || y === archY + 1 || Math.abs(x) % 4 === 0) {
            put(passCells, x, y, z, y === archY ? 'polished_basalt' : 'blackstone_');
          }
        }
      }
    }

    // 两座直插岩浆河床的巨型黑曜石桥墩（x = ±8）
    for (const px of [-8, 8]) {
      for (let y = -1; y <= BRIDGE_Y - 2; y++) {
        const w = y <= 3 ? 2 : 1;
        for (let dx = -w; dx <= w; dx++) for (let dz = -3; dz <= 3; dz++) {
          if (Math.abs(dx) === w && Math.abs(dz) === 3 && y > 3) continue;
          const m = y <= 2 ? (Math.abs(dx) === w && y === 1 ? 'magma' : 'obsidian')
            : (y === BRIDGE_Y - 3 ? 'gilded_blackstone' : 'polished_blackstone_bricks');
          put(passCells, px + dx, y, dz, m);
        }
      }
    }

    // 构建网格
    const landMesh = S.voxelMesh(mainCells);
    const frontMesh = S.voxelMesh(frontCells);
    const closedFillMesh = S.voxelMesh(closedFillCells);
    const passMesh = S.voxelMesh(passCells);
    root.add(landMesh, frontMesh, closedFillMesh, passMesh);

    // 3. 跨渊粗铁索（悬链线弧线，从两侧悬崖机楼顶牵引至桥身两侧）
    const chainGroup = new T.Group();
    const chainMat = new T.MeshLambertMaterial({ color: 0x2a2426 });
    const copperMat = new T.MeshLambertMaterial({ color: 0xb06b3b });
    for (const zSide of [-3.2, 3.2]) {
      const pts = [];
      for (let i = 0; i <= 26; i++) {
        const u = i / 26;
        const x = mix(-17, 17, u);
        const topMix = mix(LEFT_Y + 4.5, RIGHT_Y + 4.5, u);
        const sag = Math.sin(u * Math.PI) * 14.0;
        pts.push(new T.Vector3(x, topMix - sag, zSide));
      }
      for (let i = 0; i < pts.length - 1; i++) {
        const a = pts[i], b = pts[i + 1];
        const mid = a.clone().add(b).multiplyScalar(.5);
        const len = a.distanceTo(b);
        const seg = new T.Mesh(new T.BoxGeometry(.32, .32, len + .08), i % 4 === 0 ? copperMat : chainMat);
        seg.position.copy(mid);
        seg.lookAt(b);
        chainGroup.add(seg);
        // 竖直吊索连接桥面护栏
        if (i > 3 && i < pts.length - 4 && i % 2 === 0 && mid.y > BRIDGE_Y + .5) {
          const dropH = mid.y - BRIDGE_Y;
          const rod = new T.Mesh(new T.BoxGeometry(.12, dropH, .12), chainMat);
          rod.position.set(mid.x, BRIDGE_Y + dropH / 2, zSide);
          chainGroup.add(rod);
        }
      }
    }
    root.add(chainGroup);

    // 4. 两侧方向 C：玄枢机楼轿厢实体（x = ±17，清晰外露于绝壁前缘）
    const leftLift = buildGearCar();
    leftLift.group.position.set(-17, LEFT_Y, 0);
    const rightLift = buildGearCar();
    rightLift.group.position.set(17, BRIDGE_Y, 0);
    root.add(leftLift.group, rightLift.group);

    // 修士角色（随 5 段导览走完 南疆崖关 -> 下行机楼 -> 跨渊桥 -> 魔域机楼 -> 魔域高台）
    const hero = S.creature('figure');
    root.add(hero.root);

    // 5. 谷底流动岩浆河（切分为主段与前段，剖面模式下精准齐平 z = CUT_Z + 1，不外溢悬空）
    const lavaMain = S.lavaBox(32, 1.0, 31);
    lavaMain.position.set(0, LAVA_Y + .35, -6.5);
    const lavaFront = S.lavaBox(32, 1.0, 10);
    lavaFront.position.set(0, LAVA_Y + .35, 14);
    root.add(lavaMain, lavaFront);

    // 升腾的火山火星粒子与热浪光带
    const embers = S.swarm(150, { colors: [0xff6a1a, 0xffa62b, 0xffdc64, 0xd93814], glow: true, opacity: .9 }, (i, t) => {
      const seed = i * 1.73;
      const life = ((t * (.16 + (i % 7) * .025) + noise(i, 2, 1)) % 1);
      const x = (noise(i, 1, 0) - .5) * 28 + Math.sin(t * 1.4 + seed) * .9;
      const z = (noise(i, 0, 3) - .5) * 34;
      const y = LAVA_Y + 1 + life * 24;
      const sz = (.16 + (i % 3) * .06) * Math.sin(life * Math.PI);
      return [x, y, z, sz, sz * 1.6, sz, t * 2 + seed];
    });
    root.add(embers);

    // 6. 区域规则高亮层（zones 模式显示）
    const zoneGroup = new T.Group();
    // 6a. 原版海平面线（Y=63 对应 y ≈ 22）提示：裂谷区豁免填水，以下全为干崖
    const seaLine = S.glowing(28, .25, 38, 0x3aa6d8, .38);
    seaLine.position.set(0, 22.5, -2);
    // 6b. 地下 10 格宽硬岩核壳（破岳镐阶）
    const coreZone = S.glowing(10.4, 11.2, 38, 0x9b59d6, .42);
    coreZone.position.set(0, -5.5, -2);
    // 6c. 未达境界高空灵压幕（崖顶上方高空不可御剑硬跨）
    const airZone = S.glowing(8, 16, 38, 0xe84828, .28);
    airZone.position.set(0, 38, -2);
    zoneGroup.add(seaLine, coreZone, airZone);
    zoneGroup.visible = false;
    root.add(zoneGroup);

    // 导览分镜脚本（26 秒五段）
    const SHOTS = [
      {
        t: 0, end: 5.2,
        title: '① 岩浆裂隙全景',
        tag: '新增第三类地貌：rift',
        tagKind: '',
        name: '无水火山裂隙（豁免填海）',
        summary: '沿州界下切至 Y=16 岩浆河床，宽约 52 格、崖深 58~70 格。区块生成阶段对裂谷带豁免 Y=63 原版自动填海，避免深渊被灌成普通海峡。',
        caption: '左侧南疆青绿崖台（Y=74）与右侧魔域黑石高崖（Y=86）隔渊对峙，底部 Y=16 流动岩浆河持续升腾火星。',
        facts: [
          ['', '裂谷宽度约 52 格，两岸绝壁渗出熔岩裂纹与黑曜石尖柱。'],
          ['jade', '豁免海平面灌水后，Y=63 以下仍保持干燥绝壁与炽热深渊。'],
          ['void', '可点击上方按钮切换「封闭裂谷」，对照无桥死渊形态。'],
        ],
      },
      {
        t: 5.2, end: 10.4,
        title: '② 崖关与玄枢下行',
        tag: '方向 C · 玄枢机楼',
        tagKind: '',
        name: '南疆崖关与悬崖下行机楼',
        summary: '修士在南疆崖口通过金丹后期核验后，乘挂于绝壁前缘的玄枢机楼下行 20 格至桥面层；轿顶青铜大齿轮随垂直位移咬合转动。',
        caption: '通过南疆崖关核验，乘悬崖「玄枢机楼」沿黑石井架下行，脚下直接俯瞰炽热岩浆裂隙。',
        facts: [
          ['', '未达金丹后期时崖关门禁闭锁，且崖顶高空灵压阻止御剑硬飞。'],
          ['jade', '轿厢采用已定型的方向 C（玄枢机楼），铆钉钢框与黑石绝壁完全融为一体。'],
          ['void', '井道落差大时自动切入 8 格/秒高速档，上下干脆利落。'],
        ],
      },
      {
        t: 10.4, end: 15.6,
        title: '③ 焚渊铁索石拱桥',
        tag: '中层跨渊关桥',
        tagKind: '',
        name: '悬于裂谷腹部的铁索石拱桥',
        summary: '桥面设于 Y=54（距岩浆河面 38 格、低于两岸崖顶 20~32 格），由两座直插岩浆河床的黑曜石巨墩、重黑石石拱与两岸粗铁索共同悬吊。',
        caption: '步入悬在深谷中段的焚渊铁索桥：头顶是高耸入云的两岸绝壁，脚下 38 格处熔岩翻涌。',
        facts: [
          ['', '5 格净宽桥面配黑石铜箍护栏与菌光灯柱，夜间视野清晰。'],
          ['jade', '桥面下沉进裂谷腹地，行过时能同时看到绝壁熔岩纹与深渊火星。'],
          ['void', '封闭裂谷（如东荒—魔域）不建桥与机楼，保留完整死渊。'],
        ],
      },
      {
        t: 15.6, end: 20.8,
        title: '④ 魔域绝壁攀升',
        tag: '双向 32 格高差',
        tagKind: 'void',
        name: '魔域绝壁机楼与镇魔崖堡',
        summary: '跨过深渊后步入魔域侧玄枢机楼，沿黑石与哭泣黑曜石绝壁攀升 32 格直达 Y=86 魔域高台，经镇魔崖堡进入魔域。',
        caption: '抵达魔域绝壁井底，乘第二座玄枢机楼一口气攀升 32 格，登临魔域黑石高台。',
        facts: [
          ['void', '南疆崖顶（Y=74）到魔域崖顶（Y=86）天然形成 12 格抬升势差。'],
          ['', '双机楼与现有 SectLiftPlatform 共用同一套服务端升降核心。'],
          ['jade', '双井并行可同时承接来往修士，免去漫长等梯。'],
        ],
      },
      {
        t: 20.8, end: 26.0,
        title: '⑤ 地下核壳与规则',
        tag: '四向防绕路闭环',
        tagKind: 'void',
        name: '谷底硬岩核壳与封闭裂谷对照',
        summary: '岩浆河床（Y=15）下方沿界线埋设 10 格宽魔域硬岩核壳直达基岩（Y=-64），需破岳镐阶方可破拆、防爆不可推，彻底封堵地下挖穿漏洞。',
        caption: '剖面切开地下可见直达基岩的 10 格宽硬岩核壳；切到「区域规则高亮」可直观核对填海豁免线与高空灵压幕。',
        facts: [
          ['void', '地下核壳：黑曜石与哭泣黑曜石混合带，getDestroyProgress 低于破岳镐返回 0。'],
          ['jade', '水面/低空：岩浆深渊本身具备强威慑，未达境界无法在崖边硬闯。'],
          ['', '高空：仅对未达标境界触发御剑灵压回推，达标后自动解除限制。'],
        ],
      },
    ];

    const cam = [
      [0,    [0, 15, -3],   19, 19, 144],
      [4.5,  [-2, 15, -3],  11, 18, 138],
      [5.5,  [-17, 24, 0],  18, 14, 34],
      [9.8,  [-17, 21, 0],  14, 12, 32],
      [10.8, [-3, 19, 0],   14, 14, 52],
      [15.0, [7, 19, 0],   -12, 14, 50],
      [16.0, [17, 26, 0],  -18, 13, 36],
      [20.2, [19, 34, 0],  -22, 16, 40],
      [21.2, [0, 8, -2],    14, 13, 124],
      [26.0, [0, 10, -2],   22, 15, 130],
    ];

    const pins = [
      { text: '南疆崖关（金丹后期核验）', at: [-30, LEFT_Y + 9.5, 0], kind: 'jade', from: 0, to: 10.4, kinds: ['passable'] },
      { text: '悬崖玄枢机楼（下行 20 格）', at: [-17, LEFT_Y + 5.8, 0], kind: '', from: 4.8, to: 10.6, kinds: ['passable'] },
      { text: '焚渊铁索石拱桥（Y=54）', at: [0, BRIDGE_Y + 3.5, 0], kind: '', from: 0, to: 15.8, kinds: ['passable'] },
      { text: '魔域绝壁机楼（攀升 32 格）', at: [17, RIGHT_Y + 5.8, 0], kind: 'void', from: 15.2, to: 21.0, kinds: ['passable'] },
      { text: '镇魔崖堡（魔域 Y=86）', at: [30, RIGHT_Y + 6.5, 0], kind: 'void', from: 0, to: 5.2, kinds: ['passable'] },
      { text: 'Y=16 岩浆河（豁免 Y=63 填海）', at: [0, LAVA_Y + 2.2, 2], kind: '', from: 0, to: 26 },
      { text: '地下硬岩核壳（Y=15 → -64 基岩）', at: [0, -4.5, 8], kind: 'void', from: 20.5, to: 26, modes: ['cutaway', 'zones'] },
      { text: '封闭裂谷（无桥死渊 · 东荒—魔域）', at: [0, 22, 0], kind: 'void', from: 0, to: 26, kinds: ['closed'] },
      { text: '原版海平面 Y=63（裂谷区不灌水）', at: [-8, 23.2, 4], kind: 'jade', from: 0, to: 26, modes: ['zones'] },
      { text: '低境界高空御剑灵压幕', at: [8, 44, 0], kind: '', from: 0, to: 26, modes: ['zones'] },
    ];

    const state = {
      mode: 'cutaway',
      riftKind: 'passable',
      SHOTS,
      TOTAL: 26,
      cam,
      pins,
      setMode(m) {
        state.mode = m;
        frontMesh.visible = (m === 'solid');
        lavaFront.visible = (m === 'solid');
        zoneGroup.visible = (m === 'zones');
      },
      setRiftKind(k) {
        state.riftKind = k;
        const on = (k === 'passable');
        passMesh.visible = on;
        chainGroup.visible = on;
        leftLift.group.visible = on;
        rightLift.group.visible = on;
        hero.root.visible = on;
        closedFillMesh.visible = !on;
      },
      update(t) {
        lavaMain.scroll(t);
        embers.run(t, 1);
        if (state.riftKind !== 'passable') return;

        // 导览人物与双机楼同步演进
        let hx = -30, hy = LEFT_Y + 1, hz = 0, ly = LEFT_Y, ry = BRIDGE_Y, lMov = false, rMov = false, walk = false;
        if (t < 5.2) {
          const k = ease(span(t, 0, 5.2));
          hx = mix(-35, -24, k); hy = LEFT_Y + 1; walk = true;
        } else if (t < 6.4) {
          const k = ease(span(t, 5.2, 6.4));
          hx = mix(-24, -17, k); hy = LEFT_Y + 1; walk = true;
        } else if (t < 10.2) {
          const k = ease(span(t, 6.4, 10.2));
          ly = mix(LEFT_Y, BRIDGE_Y, k); lMov = true;
          hx = -17; hy = ly + .02;
        } else if (t < 15.8) {
          const k = ease(span(t, 10.2, 15.8));
          ly = BRIDGE_Y;
          hx = mix(-17, 17, k); hy = BRIDGE_Y + .02; walk = true;
        } else if (t < 19.6) {
          const k = ease(span(t, 15.8, 19.6));
          ly = BRIDGE_Y;
          ry = mix(BRIDGE_Y, RIGHT_Y, k); rMov = true;
          hx = 17; hy = ry + .02;
        } else {
          const k = ease(span(t, 19.6, 23.5));
          ly = BRIDGE_Y; ry = RIGHT_Y;
          hx = mix(17, 32, k); hy = RIGHT_Y + 1; walk = k < .98;
        }

        leftLift.update(ly, lMov);
        rightLift.update(ry, rMov);
        hero.root.position.set(hx, hy, hz);
        hero.face(1, 0);
        hero.pose(walk ? 'walk' : 'idle', t * 1.4);
      },
    };
    state.setMode('cutaway');
    state.setRiftKind('passable');
    return state;
  }

  return { build };
})();
