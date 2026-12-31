"use strict";

const { Bone, mcBox, rig, drawRivet, fillCraft, pxRect, shiftRgb } = require("./parts.cjs");

const GRADE_COLORS = {
  1: { core: [78, 192, 160], hi: [218, 255, 240], low: [28, 96, 78] },
  2: { core: [68, 216, 134], hi: [218, 255, 232], low: [24, 114, 68] },
  3: { core: [66, 196, 248], hi: [224, 252, 255], low: [24, 96, 148] },
  4: { core: [250, 206, 88], hi: [255, 252, 224], low: [158, 102, 26] }
};

// 精绘青铜回字云纹条
function drawCloudBand(ctx, x, y, w, colRgb, shadowRgb) {
  for (let i = x; i < x + w - 4; i += 6) {
    pxRect(ctx, i, y, 5, 1, colRgb);
    pxRect(ctx, i + 4, y, 1, 4, colRgb);
    pxRect(ctx, i + 1, y + 3, 4, 1, colRgb);
    pxRect(ctx, i + 1, y + 1, 1, 2, colRgb);
    pxRect(ctx, i + 2, y + 2, 1, 1, colRgb);
    if (shadowRgb) pxRect(ctx, i, y + 4, 5, 1, shadowRgb);
  }
}

function drawFineEye(ctx, x, y, g, frameRgb) {
  // 机关玉目 (8x6)：精雕嵌框 + 切面玉晶目
  pxRect(ctx, x, y, 8, 6, shiftRgb(frameRgb, -24));
  pxRect(ctx, x, y, 8, 1, shiftRgb(frameRgb, 18));
  pxRect(ctx, x + 1, y + 1, 6, 4, [18, 24, 24]);
  // 内嵌玉晶渐变
  pxRect(ctx, x + 2, y + 2, 4, 3, g.low);
  pxRect(ctx, x + 2, y + 2, 4, 2, g.core);
  pxRect(ctx, x + 2, y + 2, 2, 1, g.hi);
  pxRect(ctx, x + 5, y + 3, 1, 1, g.hi);
}

// 通用：立体机关灵芯（三层叠框：暗底框 + 鎏金雕花八角感框 + 切面发光玉晶）
function addSpiritCore(parent, y, z, size, frameRgb, trimRgb, darkRgb, g, ornate = true) {
  mcBox(parent, 0, y, z, size, size, 0.55, (ctx, w, h) => {
    fillCraft(ctx, w, h, frameRgb, { mode: "copper", seed: 301 });
    pxRect(ctx, 2, 2, w - 4, h - 4, darkRgb);
    if (ornate) {
      drawRivet(ctx, 1, 1, trimRgb);
      drawRivet(ctx, w - 3, 1, trimRgb);
      drawRivet(ctx, 1, h - 3, trimRgb);
      drawRivet(ctx, w - 3, h - 3, trimRgb);
    }
  }, {}, 4);

  if (ornate) {
    // 上下两个金扣齿
    mcBox(parent, 0, y + size * 0.48, z + 0.12, size * 0.45, 0.42, 0.55, (ctx, w, h) => fillCraft(ctx, w, h, trimRgb, { mode: "gold" }), {}, 3);
    mcBox(parent, 0, y - size * 0.48, z + 0.12, size * 0.45, 0.42, 0.55, (ctx, w, h) => fillCraft(ctx, w, h, trimRgb, { mode: "gold" }), {}, 3);
  }

  mcBox(parent, 0, y, z + 0.32, size * 0.56, size * 0.56, 0.28, {
    emissive: true,
    draw: (ctx, w, h) => {
      fillCraft(ctx, w, h, g.core, { mode: "jade", seed: 309, bevel: 0 });
      pxRect(ctx, 1, 1, Math.max(2, Math.floor(w * 0.35)), Math.max(1, Math.floor(h * 0.22)), g.hi);
    }
  }, {}, 4);
}

// 通用：立体机关小手（腕箍 + 掌背 + 四指块 + 侧拇指块）
function addCraftHand(parent, x, y, z, s, palmRgb, metalRgb, trimRgb) {
  // 腕部金属护箍
  mcBox(parent, x, y + 0.7, z, 2.55, 0.85, 2.75, (ctx, w, h) => {
    fillCraft(ctx, w, h, metalRgb, { mode: "copper", seed: 401 + s });
    pxRect(ctx, 0, h - 2, w, 1, trimRgb);
  }, {}, 3);
  // 掌背主体
  mcBox(parent, x, y - 0.3, z + 0.08, 2.1, 1.35, 2.1, (ctx, w, h) => {
    fillCraft(ctx, w, h, palmRgb, { mode: "wood", seed: 404 + s, aoTop: 2 });
  }, {}, 3);
  // 四指微屈块
  mcBox(parent, x, y - 1.15, z + 0.35, 1.95, 0.75, 1.45, (ctx, w, h) => {
    fillCraft(ctx, w, h, shiftRgb(palmRgb, -14), { mode: "wood", seed: 407 + s });
    pxRect(ctx, Math.floor(w / 2), 0, 1, h, shiftRgb(palmRgb, -42));
  }, {}, 3);
  // 内侧小拇指块
  mcBox(parent, x - s * 0.95, y - 0.7, z + 0.65, 0.68, 0.85, 0.9, (ctx, w, h) => {
    fillCraft(ctx, w, h, shiftRgb(palmRgb, -8), { mode: "wood", seed: 410 + s });
  }, {}, 3);
}

// 通用：立体短靴（腿柱 + 护膝片 + 饱满鞋头 + 鞋底滚边）
function addCraftBoot(parent, s, legRgb, bootRgb, trimRgb, soleRgb, grade) {
  const mode = "bronze";
  // 腿柱上沿伸入腰座，抬身操作时鞋底仍贴地，髋部也不会露缝。
  mcBox(parent, 0, -0.9, -0.05, 2.65, 2.6, 2.85, (ctx, w, h) => {
    fillCraft(ctx, w, h, legRgb, { mode, seed: 501 + s + grade, aoTop: 2 });
  }, {}, 4);
  // 立体护膝/踝甲块（二阶起）
  if (grade >= 2) {
    mcBox(parent, 0, -0.65, 1.38, 2.0, 1.15, 0.45, (ctx, w, h) => {
      fillCraft(ctx, w, h, trimRgb, { mode: "gold", seed: 504 + s });
      pxRect(ctx, 2, 1, Math.max(2, w - 4), Math.max(1, h - 2), bootRgb);
    }, {}, 3);
  }
  // 脚踝滚边环
  mcBox(parent, 0, -2.05, 0.05, 3.05, 0.55, 3.25, (ctx, w, h) => {
    fillCraft(ctx, w, h, grade >= 2 ? trimRgb : bootRgb, { mode: grade >= 2 ? "gold" : mode, seed: 508 + s });
  }, {}, 3);
  // 饱满鞋面与微前伸鞋头
  mcBox(parent, 0, -2.75, 0.35, 3.15, 1.05, 4.05, (ctx, w, h) => {
    fillCraft(ctx, w, h, bootRgb, { mode, seed: 511 + s + grade });
    if (grade >= 3) pxRect(ctx, 2, 0, w - 4, 2, trimRgb);
  }, {}, 4);
  // 独立厚鞋底
  mcBox(parent, 0, -3.4, 0.4, 3.35, 0.55, 4.25, (ctx, w, h) => {
    fillCraft(ctx, w, h, soleRgb, { mode: "solid", seed: 515 + s });
  }, {}, 3);
}

// 青铜灵童
module.exports = function bronze(grade) {
  const g = GRADE_COLORS[grade];
  const body = new Bone();

  const PAL = {
    1: { main: [112, 102, 92], dark: [68, 62, 56], patina: [96, 116, 106], copper: [144, 96, 70], copperDark: [90, 58, 42], gold: [168, 146, 98], goldDark: [112, 96, 62], iron: [52, 56, 56] },
    2: { main: [66, 122, 110], dark: [36, 72, 66], patina: [108, 178, 152], copper: [192, 112, 68], copperDark: [118, 64, 38], gold: [224, 184, 98], goldDark: [148, 112, 50], iron: [46, 58, 58] },
    3: { main: [46, 116, 116], dark: [24, 66, 70], patina: [94, 192, 182], copper: [208, 130, 72], copperDark: [128, 72, 38], gold: [244, 204, 104], goldDark: [166, 124, 48], iron: [38, 52, 56] },
    4: { main: [34, 46, 52],   dark: [18, 26, 32], patina: [78, 138, 130], copper: [224, 164, 76], copperDark: [138, 90, 34], gold: [254, 218, 114], goldDark: [176, 130, 44], iron: [24, 30, 36] }
  }[grade];

  // --- 双腿 ---
  const legs = [];
  for (const s of [-1, 1]) {
    const leg = new Bone(s * 2.25, 3.6, 0);
    addCraftBoot(leg, s, PAL.dark, PAL.main, PAL.gold, PAL.iron, grade);
    legs.push(leg);
  }

  // --- 躯干（收腰鼎腹 + 立体铜箍 + 精雕云雷纹 + 胸口灵匣）---
  mcBox(body, 0, 4.3, 0, 6.9, 1.8, 4.9, (ctx, w, h) => {
    fillCraft(ctx, w, h, PAL.dark, { mode: "bronze", patina: PAL.patina, seed: 110 + grade, aoTop: 2 });
  }, {}, 4);
  mcBox(body, 0, 6.9, 0, grade >= 3 ? 8.3 : 8.0, 3.7, 5.6,
    (ctx, w, h) => fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, seed: 111 + grade, aoTop: 3 }),
    {
      pz: (ctx, w, h) => {
        fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, seed: 112 + grade, aoTop: 3 });
        if (grade >= 2) {
          drawCloudBand(ctx, 2, 4, w - 4, grade >= 3 ? PAL.gold : PAL.patina, PAL.dark);
          drawRivet(ctx, 2, h - 4, PAL.gold);
          drawRivet(ctx, w - 4, h - 4, PAL.gold);
        }
      },
      nz: (ctx, w, h) => {
        fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, seed: 113 + grade, aoTop: 3 });
        if (grade >= 2) drawCloudBand(ctx, 2, 4, w - 4, grade >= 3 ? PAL.gold : PAL.patina, PAL.dark);
      }
    }, 4
  );
  // 立体上下青铜鎏金腰箍
  if (grade >= 2) {
    mcBox(body, 0, 5.15, 0, (grade >= 3 ? 8.6 : 8.3), 0.55, 5.9, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold", seed: 114 }), {}, 3);
    mcBox(body, 0, 8.65, 0, (grade >= 3 ? 8.5 : 8.2), 0.5, 5.85, (ctx, w, h) => fillCraft(ctx, w, h, grade >= 3 ? PAL.gold : PAL.copper, { mode: "gold", seed: 115 }), {}, 3);
  }
  // 胸口灵匣
  addSpiritCore(body, 6.85, 2.95, grade === 1 ? 2.3 : grade === 4 ? 3.55 : 3.15, grade === 4 ? PAL.gold : PAL.copper, PAL.gold, PAL.iron, g, grade >= 2);

  // --- 背部青铜炉匣 ---
  if (grade === 2) {
    mcBox(body, 0, 6.7, -3.6, 5.2, 4.0, 2.1, (ctx, w, h, face) => {
      fillCraft(ctx, w, h, PAL.copper, { mode: "copper", seed: 118 });
      if (face === "nz") {
        pxRect(ctx, 4, 4, w - 8, h - 8, PAL.dark);
        pxRect(ctx, 6, 6, w - 12, 3, g.core); // 小玉压表
      }
    }, {}, 4);
    mcBox(body, 0, 9.2, -3.65, 1.3, 1.5, 1.3, (ctx, w, h) => fillCraft(ctx, w, h, PAL.dark, { mode: "bronze" }), {}, 3);
    mcBox(body, 0, 10.05, -3.65, 1.7, 0.4, 1.7, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
  } else if (grade >= 3) {
    const isG4 = grade === 4;
    mcBox(body, 0, 6.85, -4.1, isG4 ? 7.4 : 6.4, isG4 ? 5.2 : 4.6, isG4 ? 2.9 : 2.5, (ctx, w, h, face) => {
      fillCraft(ctx, w, h, isG4 ? PAL.main : PAL.copper, { mode: isG4 ? "bronze" : "copper", patina: PAL.patina, seed: 119 + grade, trimRgb: PAL.gold });
      if (face === "nz") {
        pxRect(ctx, 5, 4, w - 10, h - 8, PAL.iron);
        drawCloudBand(ctx, 6, 6, w - 12, PAL.gold, PAL.dark);
        pxRect(ctx, Math.floor(w / 2) - 4, h - 7, 8, 3, g.core);
      }
    }, {}, 4);
    mcBox(body, 0, isG4 ? 9.6 : 9.25, -4.1, isG4 ? 7.8 : 6.8, 0.55, isG4 ? 3.2 : 2.8, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    for (const s of [-1, 1]) {
      const px0 = isG4 ? 2.65 : 1.9;
      const pH = isG4 ? 3.2 : 2.2;
      const pY = isG4 ? 11.1 : 10.2;
      mcBox(body, s * px0, pY, -4.15, isG4 ? 1.6 : 1.35, pH, isG4 ? 1.6 : 1.35, (ctx, w, h) => fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina }), {}, 3);
      mcBox(body, s * px0, pY + pH * 0.5 + 0.2, -4.15, isG4 ? 2.05 : 1.7, 0.45, isG4 ? 2.05 : 1.7, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
      mcBox(body, s * px0, pY + pH * 0.5 + 0.9, -4.15, isG4 ? 1.25 : 0.95, 1.0, isG4 ? 1.25 : 0.95, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 3);
      if (isG4) {
        // 立体镂空感双鼎耳提梁
        mcBox(body, s * 4.55, 9.7, -4.15, 0.65, 3.2, 1.0, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
        mcBox(body, s * 3.9, 11.15, -4.15, 1.6, 0.6, 1.1, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
        mcBox(body, s * 3.9, 8.2, -4.15, 1.6, 0.6, 1.1, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
      }
    }
  }

  // --- 双臂（肩轴 + 多层夔纹护肩 + 肘环 + 锻工厚前臂 + 立体手）---
  const arms = [];
  for (const s of [-1, 1]) {
    const arm = new Bone(s * (grade >= 3 ? 5.55 : 5.3), 8.25, 0.12);
    mcBox(arm, -s * 0.85, 0, 0, 1.8, 1.5, 1.5, (ctx, w, h) => fillCraft(ctx, w, h, PAL.iron, { mode: "bronze" }), {}, 3);
    if (grade >= 2) {
      const sw = grade === 4 ? 3.8 : grade === 3 ? 3.4 : 2.95;
      mcBox(arm, s * 0.2, 0.3, 0, sw, 2.0, 3.5, (ctx, w, h) => {
        fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, seed: 130 + s + grade, trimRgb: grade >= 3 ? PAL.gold : null });
        drawRivet(ctx, 2, 2, PAL.gold);
        drawRivet(ctx, w - 4, 2, PAL.gold);
      }, {}, 4);
      mcBox(arm, s * 0.3, 1.45, 0, sw - 0.6, 0.65, 2.8, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold", seed: 132 + s }), {}, 3);
      if (grade === 4) {
        mcBox(arm, s * 1.25, 2.05, 0, 1.9, 0.68, 2.1, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
      }
    }
    mcBox(arm, s * 0.15, -1.5, 0, 2.15, 2.1, 2.35, (ctx, w, h) => fillCraft(ctx, w, h, PAL.dark, { mode: "bronze", patina: PAL.patina, seed: 133 + s, aoTop: 2 }), {}, 4);
    mcBox(arm, s * 0.15, -2.65, 0.05, 2.55, 0.75, 2.65, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold", seed: 134 + s }), {}, 3);
    mcBox(arm, s * 0.15, -3.9, 0.1, grade >= 3 ? 2.95 : 2.65, 2.1, 2.85, (ctx, w, h) => {
      fillCraft(ctx, w, h, PAL.copper, { mode: "copper", seed: 136 + s + grade });
      if (grade >= 3) drawCloudBand(ctx, 1, 2, w - 2, PAL.gold, PAL.copperDark);
    }, {}, 4);
    addCraftHand(arm, s * 0.15, -5.25, 0.1, s, PAL.main, PAL.copper, PAL.gold);
    arms.push(arm);
  }

  // --- 头部（立体额冠 + 秀气立体鼻梁 + 精绘玉目 + 兽面耳轮 + 多层礼冠）---
  const head = new Bone(0, 8.75, 0);
  mcBox(head, 0, 0.28, 0, 4.2, 0.7, 3.8, (ctx, w, h) => fillCraft(ctx, w, h, PAL.iron, { mode: "bronze" }), {}, 3);
  mcBox(head, 0, 3.45, 0, 8.8, 5.8, 6.8,
    (ctx, w, h) => {
      fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, seed: 140 + grade, aoTop: 3 });
      if (grade >= 2) drawCloudBand(ctx, 2, 2, w - 4, grade >= 3 ? PAL.gold : PAL.patina, PAL.dark);
    },
    {
      pz: {
        draw: (ctx, w, h) => {
          fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, seed: 141 + grade, aoTop: 4 });
          // 额前镶板与细腻云纹
          if (grade >= 2) {
            pxRect(ctx, 2, 2, w - 4, 4, PAL.copper);
            pxRect(ctx, 2, 6, w - 4, 2, PAL.gold);
            pxRect(ctx, 2, 8, w - 4, 1, PAL.dark);
          }
          drawFineEye(ctx, 5, 10, g, PAL.dark);
          drawFineEye(ctx, w - 13, 10, g, PAL.dark);
          if (grade >= 2) {
            pxRect(ctx, 5, h - 4, w - 10, 2, PAL.copper);
            drawRivet(ctx, 3, h - 4, PAL.gold);
            drawRivet(ctx, w - 5, h - 4, PAL.gold);
          }
        }
      },
      py: (ctx, w, h) => {
        fillCraft(ctx, w, h, PAL.patina, { mode: "bronze", seed: 142 + grade });
        pxRect(ctx, 4, 4, w - 8, h - 8, grade >= 3 ? PAL.gold : PAL.copper);
      }
    }, 4
  );
  // 立体额前鎏金眉梁（2阶起）
  if (grade >= 2) {
    mcBox(head, 0, 5.15, 3.55, 8.4, 0.72, 0.45, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold", seed: 144 }), {}, 3);
    mcBox(head, 0, 5.2, 3.82, 1.5, 1.1, 0.35, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 3);
  }
  // 赤铜小鼻梁 + 鼻底托
  mcBox(head, 0, 2.7, 3.7, 1.25, 1.9, 0.85, (ctx, w, h) => {
    fillCraft(ctx, w, h, PAL.copper, { mode: "copper", seed: 145 + grade });
    if (grade >= 2) pxRect(ctx, 0, 0, w, 1, PAL.gold);
  }, {}, 3);
  mcBox(head, 0, 1.95, 3.65, 1.75, 0.55, 0.65, (ctx, w, h) => fillCraft(ctx, w, h, PAL.copperDark, { mode: "copper" }), {}, 3);

  // 两侧双层兽面耳轮 + 3/4阶阶梯高翘金耳翅
  for (const s of [-1, 1]) {
    mcBox(head, s * 4.65, 3.2, 0.1, 0.65, 2.3, 2.3, (ctx, w, h) => fillCraft(ctx, w, h, grade >= 2 ? PAL.gold : PAL.copper, { mode: "gold", seed: 147 + s }), {}, 3);
    mcBox(head, s * 5.05, 3.2, 0.1, 0.45, 1.4, 1.4, (ctx, w, h) => fillCraft(ctx, w, h, PAL.copper, { mode: "copper", seed: 148 + s }), {}, 3);
    if (grade >= 3) {
      mcBox(head, s * 5.25, 4.9, 0.1, 0.65, 2.1, 1.45, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
      mcBox(head, s * 5.55, 6.25, 0.1, 0.6, 1.4, 1.0, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
      if (grade === 4) {
        mcBox(head, s * 5.8, 7.15, 0.1, 1.0, 1.0, 0.9, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 3);
      }
    }
  }

  // 头顶聚灵簪逐阶演进
  const finial = new Bone(0, 6.2, 0);
  if (grade === 1) {
    mcBox(finial, 0, 0.3, 0, 3.4, 0.6, 3.4, (ctx, w, h) => fillCraft(ctx, w, h, PAL.copper, { mode: "copper" }), {}, 3);
    mcBox(finial, 0, 0.72, 0, 1.8, 0.35, 1.8, (ctx, w, h) => fillCraft(ctx, w, h, PAL.dark, { mode: "bronze" }), {}, 3);
  } else if (grade === 2) {
    mcBox(finial, 0, 0.35, 0, 3.8, 0.65, 3.8, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 0.95, 0, 2.4, 0.55, 2.4, (ctx, w, h) => fillCraft(ctx, w, h, PAL.copper, { mode: "copper" }), {}, 3);
    mcBox(finial, 0, 2.0, 0, 0.85, 1.7, 0.85, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 3.3, 0, 2.0, 2.0, 2.0, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 4);
  } else if (grade === 3) {
    mcBox(finial, 0, 0.4, 0, 5.2, 0.75, 4.4, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 1.15, 0, 3.6, 0.75, 3.2, (ctx, w, h) => fillCraft(ctx, w, h, PAL.main, { mode: "bronze", patina: PAL.patina, trimRgb: PAL.gold }), {}, 3);
    mcBox(finial, 0, 1.76, 0, 2.2, 0.7, 2.2, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 2.9, 0, 0.95, 1.65, 0.95, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 4.25, 0, 2.25, 2.25, 2.25, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 4);
  } else {
    // 4阶：三珠朝天鎏金礼冠（多层莲瓣基座 + 中央玉宝 + 左右错层金柱小珠）
    mcBox(finial, 0, 0.45, 0, 6.4, 0.85, 4.8, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 1.2, 0, 4.6, 0.75, 3.4, (ctx, w, h) => fillCraft(ctx, w, h, PAL.main, { mode: "bronze", trimRgb: PAL.gold }), {}, 3);
    mcBox(finial, 0, 2.35, 0, 1.1, 1.8, 1.1, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    mcBox(finial, 0, 3.85, 0, 2.35, 2.35, 2.35, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 4);
    mcBox(finial, 0, 5.25, 0, 1.0, 0.6, 1.0, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
    for (const s of [-1, 1]) {
      mcBox(finial, s * 2.55, 1.8, 0, 0.85, 1.75, 0.85, (ctx, w, h) => fillCraft(ctx, w, h, PAL.gold, { mode: "gold" }), {}, 3);
      mcBox(finial, s * 2.55, 3.05, 0, 1.35, 1.35, 1.35, { emissive: true, draw: (ctx, w, h) => fillCraft(ctx, w, h, g.core, { mode: "jade" }) }, {}, 3);
    }
  }

  return rig(body, head, arms, legs, finial);
};
