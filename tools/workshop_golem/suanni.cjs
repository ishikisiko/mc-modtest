"use strict";

const { Bone, mcBox, rig, drawRivet, mixRgb, mulberry32, pxRect, shiftRgb } = require("./parts.cjs");

// 吞火狻猊。鼻梁、卷耳和下颌是独立构件；面具的眉眼和釉纹直接画在胎体上。
module.exports = function suanni(grade) {
  const body = new Bone();
  const head = new Bone(0, 8.85, 0);
  const jaw = new Bone(0, 0.92, 3.42);
  const sides = [-1, 1];
  const ink = [30, 26, 40], coal = [54, 45, 56], plum = [95, 34, 41];
  const red = [188, 39, 38], cinnabar = [234, 68, 39];
  const milk = [248, 231, 196], pearl = [255, 250, 230];
  const honey = [244, 174, 61], gold = [224, 140, 41], gleam = [255, 221, 121];
  const [shell, shade, rim, enamel, mane] = [
    [[207, 111, 47], [113, 56, 39], [183, 98, 43], [138, 38, 33], [242, 194, 121]],
    [[186, 34, 31], [97, 26, 42], [214, 126, 35], [36, 31, 45], [250, 222, 164]],
    [[43, 90, 165], [24, 39, 86], [209, 132, 46], [79, 179, 212], [220, 236, 239]],
    [[228, 212, 181], [149, 60, 38], [229, 146, 36], [191, 32, 34], [255, 175, 44]]
  ][grade - 1];

  // 小面积反光按像素成簇画，金属的暗面偏红，瓷釉的暗面偏蓝。
  function paint(color, detail) {
    return (ctx, w, h) => {
      const metal = color === rim || color === gold || color === honey;
      const shadow = metal ? [128, 55, 26] : [42, 35, 65];
      const shine = metal ? [255, 239, 142] : pearl;
      const random = mulberry32(320 + w * 17 + h);
      for (let y = 0; y < h; y++) {
        for (let x = 0; x < w; x++) {
          const band = Math.floor(((x + 0.5) / w + 0.55 * y / h) * 12);
          const light = band === 4 || band === 5 ? 0.24 : band === 3 || band === 12 ? 0.1 : 0;
          const edge = y === 0 ? 0.22 : x === 0 ? 0.1 : 0;
          const dim = y === h - 1 ? 0.46 : x === w - 1 ? 0.28 : y / h * 0.16;
          const c = mixRgb(mixRgb(color, shadow, dim), shine, edge + light * (metal ? 1.5 : 0.38));
          pxRect(ctx, x, y, 1, 1, shiftRgb(c, (random() - 0.5) * 9));
        }
      }
      if (detail) detail(ctx, w, h);
    };
  }

  function stamp(ctx, x, y, pattern, palette, flip = false) {
    for (const [dy, row] of pattern.entries()) {
      for (let dx = 0; dx < row.length; dx++) {
        const color = palette[row[dx]];
        if (color) pxRect(ctx, x + (flip ? row.length - 1 - dx : dx), y + dy, 1, 1, color);
      }
    }
  }

  const casing = paint(shell), brass = paint(rim), dark = paint(ink), joint = paint(coal);
  const ivory = paint(milk), lock = paint(shade), curl = paint(mane);
  const mask = paint(shell, (ctx, w) => {
    const pigments = {
      x: ink, m: plum, h: gleam, w: pearl, i: grade === 4 ? cinnabar : milk, c: shade,
      t: grade === 4 ? red : honey, a: grade === 3 ? enamel : gold
    };
    for (const s of sides) {
      const right = s === 1;
      const mirror = (x, y, lines) => stamp(ctx, right ? w - x - lines[0].length : x, y, lines, pigments, right);
      mirror(0, 2, [
        ".....ccccc......", "...cciiiiiicc...", "..ciwwwwwwiiic..", ".ciwiiiiiwwwwic.",
        ".ciwi.ccciiiwwic", "..cii....ccciiic", "...cc.......ccc."
      ]);
      mirror(0, 16, ["cc.........", "iic........", "wiicc...cc.", "iwwiiiiiii.", ".iiwwwwwwwi", "...iiiiiiii"]);
      mirror(0, 12, ["cc...", "ttcc.", "tttcc", ".hhtt"]);
      // 两颗瞳仁的反光同向。
      stamp(ctx, right ? 23 : 4, 8, [
        "...xxxxxxx...", "..xxxxxxxxx..", ".xxmmmmmmmxx.", "xxmwwxxxxxmxx",
        "xxmwwxxxxxxmx", "xxaxxxxxxxxax", "xxaxxxxxxwaax", "xxaaxxxxxhaax",
        ".xxahhhhhhax.", "..xxaaaaaxx..", "...xxxxxxx..."
      ], pigments);
      mirror(1, 21, ["..ccccc.", "ccctttcc", "ctthhc.c", "chhc...."]);
    }
    stamp(ctx, 16, 0, [
      "..cccc..", "..cttc..", "c.cttc.c", "tcthhtct", "tthhhhtt", ".tthhtt.",
      "..cttc..", "...cc...", "...cc..."
    ], pigments);
  });

  const sideGlaze = paint(shell, (ctx, w, h) => {
    for (let i = 0; i < 3; i++) {
      const x = 5 + i * 9;
      const length = i === 1 ? 12 : 8;
      pxRect(ctx, x, 0, 5, length - 4, shade);
      pxRect(ctx, x + 1, length - 4, 3, 3, shade);
      pxRect(ctx, x + 2, length - 1, 1, 1, rim);
    }
    pxRect(ctx, 0, h - 5, w, 3, shade);
    pxRect(ctx, 0, h - 5, w, 1, rim);
  });
  const nape = paint(shell, (ctx, w, h) => {
    for (const s of sides) {
      const right = s === 1;
      stamp(ctx, right ? w - 15 : 0, 0, [
        "....ccccccc....", "....ccccccc....", ".....ccccc.....", "......ccc......",
        "......ccc......", ".......c......."
      ], {c: shade}, right);
      stamp(ctx, right ? w - 16 : 0, 10, [
        "........cccc....", "......ccggggcc..", ".....cggccccggc.", "....cggc....cggc",
        "....cggc.cc..cgc", "....cggc.ggc.cgc", ".....cggccgc.cgc", "......cgggc.cggc",
        "gccccccccc.cggc.", "cggggggggggggc..", ".cccccccccccc..."
      ], {c: shade, g: grade === 1 ? mane : honey}, right);
    }
    pxRect(ctx, 0, h - 5, w, 3, shade);
    pxRect(ctx, 0, h - 5, w, 1, rim);
    pxRect(ctx, 18, 0, 4, h, shade);
    pxRect(ctx, 19, 0, 2, h, rim);
    drawRivet(ctx, 19, 5, gleam);
    drawRivet(ctx, 19, h - 5, gleam);
  });
  const crown = paint(shell, (ctx, w, h) => {
    pxRect(ctx, 18, 0, 4, h - 5, shade);
    pxRect(ctx, 19, 0, 2, h - 6, rim);
    for (const s of sides) {
      for (let i = 0; i < 3; i++) {
        const z = 4 + 9 * i;
        pxRect(ctx, s < 0 ? 0 : w - 5, z, 5, 5, shade);
        pxRect(ctx, s < 0 ? 5 : w - 8, z + 1, 3, 3, shade);
      }
    }
  });
  mcBox(head, 0, 3.45, 0, 10, 6.5, 7.5, casing, {
    pz: mask, nz: nape, px: sideGlaze, nx: sideGlaze, py: crown
  });

  // 下颌随工作节拍轻轻开合，转轴藏在两腮内。
  mcBox(jaw, 0, -0.16, 0.72, 4.8, 0.95, 1.78, lock, {pz: paint(plum, (ctx, w) => {
    pxRect(ctx, 1, 0, w - 2, 2, ink);
    pxRect(ctx, 6, 1, w - 12, 1, cinnabar);
    pxRect(ctx, 1, 2, w - 2, 2, milk);
    pxRect(ctx, 4, 2, w - 8, 1, red);
    for (const x of [2, w - 4]) pxRect(ctx, x, 0, 2, 1, pearl);
  })});
  mcBox(head, 0, 1.86, 4.18, 5.6, 1.54, 1.65, ivory, {pz: paint(milk, (ctx, w, h) => {
    for (const s of sides) {
      const x = s < 0 ? 2 : w - 6;
      pxRect(ctx, x, 2, 1, 1, shade);
      pxRect(ctx, x + 3, 2, 1, 1, shade);
      pxRect(ctx, x + 1, 4, 2, 1, shade);
    }
    pxRect(ctx, w / 2 - 1, 0, 2, h - 1, ink);
    pxRect(ctx, w / 2 - 3, h - 2, 6, 1, ink);
  })});
  mcBox(head, 0, 2.58, 5.02, 2.1, 0.95, 0.78, dark, {pz: paint(ink, ctx => {
    pxRect(ctx, 1, 0, 4, 1, [126, 102, 91]);
    pxRect(ctx, 1, 2, 1, 1, [10, 8, 17]);
    pxRect(ctx, 6, 2, 1, 1, [10, 8, 17]);
  })});

  // 耳轴逐阶加长。二阶起，轴端的卷纹盖扣住侧面的鬃片。
  const scroll = paint(rim, (ctx, w, h) => {
    stamp(ctx, (w - 10) / 2, (h - 10) / 2, [
      "..cccccc..", ".chhhhhhc.", "chhccccggc", "chcc...cgc", "chc.hh.cgc",
      "chc.cg.cgc", "chc..ggcgc", "cggccccggc", ".cggggggc.", "..cccccc.."
    ], {c: shade, h: gleam, g: honey});
  });
  const ear = paint(shell, (ctx, w, h) => {
    pxRect(ctx, 1, 1, w - 2, h - 2, shade);
    pxRect(ctx, 2, 2, w - 4, h - 4, grade === 2 ? milk : cinnabar);
    pxRect(ctx, 3, 3, w - 6, 1, honey);
  });
  for (const s of sides) {
    const outside = s > 0 ? "px" : "nx";
    if (grade === 1) {
      mcBox(head, s * 3.85, 6.85, -0.1, 2.65, 2.25, 2.15, casing, {pz: ear});
      mcBox(head, s * 3.85, 8.12, -0.1, 1.65, 0.47, 1.75, lock);
      mcBox(head, s * 5, 2.85, 0, 0.7, 2.15, 2.15, brass, {[outside]: scroll}, 5);
      continue;
    }
    const center = grade === 2 ? 5.27 : 5.34;
    mcBox(head, s * center, 6.24, -0.68, 3.05, 2.78, 2.55, casing, {pz: ear});
    mcBox(head, s * (center + 0.24), 7.85, -0.68, 2.26, 0.66, 2.1, grade === 2 ? curl : brass);
    if (grade === 2) {
      mcBox(head, s * 6.46, 6.58, -0.82, 1.1, 2.46, 2.08, curl);
      mcBox(head, s * 6.19, 8.23, -0.68, 1.12, 0.83, 1.7, casing);
    }
    mcBox(head, s * 5.25, 3.95, -0.72, 1.65, 3.5, 3.5, lock, {[outside]: scroll});
    mcBox(head, s * 5.03, 2.08, 1.81, 1.4, 2.96, 3.68, curl, {
      pz: paint(mane, (ctx, w, h) => {
        pxRect(ctx, 2, 2, w - 3, 1, shell);
        pxRect(ctx, 1, h - 4, w - 2, 1, rim);
      }),
      [outside]: paint(mane, ctx => stamp(ctx, 1, 1, [
        "....hhhh.....", "..hhgggghh...", ".hgg....ggg..", ".gg..gg..gg..", ".gg.ggg..gg..",
        ".gg..g..ggg..", "..gg...ggg..g", "...gggggg..gg", ".....hhhh.gg.", ".......gggg.."
      ], {h: pearl, g: grade === 3 ? enamel : rim}, s < 0))
    });
    if (grade >= 3) {
      mcBox(head, s * 5.48, 2.05, -1.5, 1.56, 2.45, 3.48, curl);
      mcBox(head, s * 5.73, 2.96, -3.16, 1.25, 1.7, 1.56, brass);
      mcBox(head, s * 4.74, 1.08, 1.15, 1.18, 1.56, 2.35, lock);
    }
  }
  if (grade === 3) {
    mcBox(head, 0, 6.68, 1.27, 2.58, 0.87, 2.8, lock);
    mcBox(head, 0, 7.6, 1.19, 1.98, 1.42, 2.02, brass);
    mcBox(head, 0, 8.71, 0.64, 1.28, 1.2, 1.55, ivory);
    mcBox(head, 0, 9.33, -0.06, 0.83, 0.68, 1.13, brass);
  }
  if (grade === 4) {
    for (const s of sides) {
      mcBox(head, s * 2.84, 6.8, 0.72, 2.05, 0.83, 2.44, paint(red));
      mcBox(head, s * 2.84, 7.83, 0.72, 1.45, 1.9, 1.64, brass);
      mcBox(head, s * 3.84, 8.77, -0.02, 2.9, 1.13, 2.03, brass);
      mcBox(head, s * 4.9, 9.69, -0.74, 1.14, 1.49, 1.72, paint(honey));
      mcBox(head, s * 2.77, 9.52, 0.61, 0.86, 1.02, 1.12, paint(honey));
    }
  }

  // 炉身与炉门。
  mcBox(body, 0, 5.91, 0, 7.46, 5.26, 5.85, casing);
  mcBox(body, 0, 8.34, 0, 6.14, 1.83, 4.66, joint);
  mcBox(body, 0, 8.28, 0, 7.91, 1.33, 6.28, grade === 2 ? dark : paint(red));
  mcBox(body, 0, 3.64, 0, 7.66, 0.94, 6.08, lock);
  const grille = paint(rim, (ctx, w, h) => {
    pxRect(ctx, 1, 1, w - 2, h - 2, shade);
    pxRect(ctx, 2, 2, w - 4, h - 4, ink);
    const flame = {r: red, o: cinnabar, g: honey, w: pearl};
    if (grade === 4) {
      stamp(ctx, w / 2 - 9, h - 14, [
        "........r.........", "........rr........", ".......ror....r...", "...r..roorr..rr...",
        "...rr.roogr.roor..", "..roorrogorrogor..", ".roggrooggroogor..", ".rogggoowgooggorr.",
        ".rroggggwwgggggor.", "..rogwgwwwwgwwgor.", "...ogwwwwwwwwwgo..", "....ogggggggggo..."
      ], flame);
      return;
    }
    stamp(ctx, w / 2 - 5, h - 13, [
      ".....r....", "....rr....", "....rrr...", "...roor.r.", ".r.roorrr.",
      ".rrrogoor.", "rroogggoo.", "rooggwggor", ".ogwwwwgo.", "..ggwwgg.."
    ], flame);
    if (grade === 2) {
      for (const x of [4, w - 6]) pxRect(ctx, x, 1, 2, h - 2, honey);
    }
    if (grade === 3) {
      for (const x of [3, w - 7]) {
        pxRect(ctx, x, 4, 4, 2, rim);
        pxRect(ctx, x, 7, 4, 2, enamel);
        pxRect(ctx, x, 10, 4, 2, rim);
      }
    }
  });
  const doorWidth = [3.55, 4.45, 6, 6.5][grade - 1];
  mcBox(body, 0, 5.9, 3.04, doorWidth, grade === 4 ? 4.06 : 3.86, 0.83, brass, {pz: grille});
  if (grade === 4) {
    mcBox(body, 0, 7.73, 3.2, 6.74, 0.55, 1.12, brass);
    mcBox(body, 0, 3.95, 3.18, 5.44, 0.57, 1.18, paint(red));
    for (const s of sides) {
      mcBox(body, s * 2.57, 6.81, 3.47, 0.78, 1.52, 0.64, ivory);
      mcBox(body, s * 2.59, 4.85, 3.47, 1.24, 1.41, 0.71, brass);
    }
  } else if (grade === 3) {
    mcBox(body, 0, 7.71, 3.14, doorWidth - 1.48, 0.56, 1.07, brass);
    mcBox(body, 0, 4.05, 3.16, doorWidth - 1.48, 0.52, 1.1, brass);
  }

  // 背部：发条匙、绞盘、双轮和金盖。
  if (grade === 1) {
    mcBox(body, 0, 5.83, -3.35, 1.45, 1.45, 1.68, lock);
    mcBox(body, 0, 5.83, -4.2, 4.1, 1.16, 0.72, brass);
    for (const s of sides) mcBox(body, s * 1.71, 5.83, -4.26, 1.66, 2.3, 0.86, brass, {
      nz: paint(rim, (ctx, w, h) => pxRect(ctx, 2, 2, w - 4, h - 4, shade))
    });
  } else {
    const size = grade === 2 ? 4.36 : 3.32;
    for (const x of grade === 2 ? [0] : [-1.89, 1.89]) {
      mcBox(body, x, 5.9, -3.17, size, size, 1.05, lock, {nz: paint(shade, (ctx, w, h) => {
        const mid = (w - 1) / 2;
        for (let y = 0; y < h; y++) {
          for (let x = 0; x < w; x++) {
            const dx = x - mid, dy = y - mid;
            const distance = Math.hypot(dx, dy) / mid;
            const tooth = Math.cos(8 * Math.atan2(dy, dx)) > 0;
            if (distance < 0.74 || (distance <= 1 && tooth)) {
              pxRect(ctx, x, y, 1, 1, distance < 0.46 ? ink : dy < 0 ? honey : rim);
            }
          }
        }
      })});
      mcBox(body, x, 5.9, -3.8, 1.16, 1.16, 0.53, brass);
    }
    if (grade === 4) {
      mcBox(body, 0, 7.78, -3.55, 7.28, 0.64, 1.64, brass);
      mcBox(body, 0, 5.7, -3.76, 1.04, 3.85, 0.96, paint(red));
      mcBox(body, 0, 4, -3.55, 7.28, 0.64, 1.64, brass);
      mcBox(body, 0, 5.88, -4.12, 1.47, 1.47, 0.55, brass);
    }
  }

  const toes = paint(mane, (ctx, w, h) => {
    for (const x of [Math.floor(w / 3), Math.floor(2 * w / 3)]) {
      pxRect(ctx, x, h - 4, 1, 4, shade);
    }
  });
  const cuff = paint(shell, (ctx, w, h) => {
    pxRect(ctx, 0, h - 3, w, 3, shade);
    pxRect(ctx, 0, h - 3, w, 1, honey);
    if (grade >= 2) {
      pxRect(ctx, 0, 1, w, 1, rim);
      stamp(ctx, w / 2 - 3, 3, ["..hh..", ".hrrh.", "hr..rh", ".hrrh.", "..hh.."], {h: gleam, r: rim});
    }
  });
  const arms = sides.map(s => {
    const arm = new Bone(s * 5.22, 7.19, 0.06);
    const width = 3.02 + grade * 0.15;
    mcBox(arm, -s * 0.4, -0.18, 0, 4, 1.76, 2.18, lock, {
      [s > 0 ? "px" : "nx"]: paint(rim, (ctx, w, h) => {
        pxRect(ctx, 2, 1, w - 4, h - 2, ink);
        drawRivet(ctx, 3, 2, honey);
      })
    });
    mcBox(arm, 0, -0.89, 0, 2.61, 3.78, 3.09, joint);
    mcBox(arm, 0, -2.82, 0.14, width, 2.94, width + 0.43, casing, {pz: cuff, px: cuff, nx: cuff, nz: cuff});
    mcBox(arm, 0, -4.86, 0.39, 2.84, 1.54, 3.05, curl, {pz: toes, ny: paint(mane, (ctx, w) => {
      for (const x of [1, 4, 7]) pxRect(ctx, x, 1, 2, 2, shade);
      pxRect(ctx, 2, 5, w - 4, 4, shade);
      pxRect(ctx, 3, 5, w - 6, 1, rim);
    })});
    mcBox(arm, -s * 1.22, -4.52, 0.94, 0.76, 1.11, 1.57, lock);
    return arm;
  });
  const legs = sides.map(s => {
    const leg = new Bone(s * 2.04, 3.65, 0);
    mcBox(leg, 0, -0.56, 0, 2.95, 2.45, 3.2, joint);
    mcBox(leg, 0, -1.7, 0, 3.38, 0.86, 3.73, grade === 1 ? lock : brass);
    mcBox(leg, 0, -2.71, 0.48, 3.55, 1.62, 4.85, casing, {pz: toes});
    mcBox(leg, 0, -3.4, 0.49, 3.62, 0.5, 4.96, dark);
    return leg;
  });
  return rig(body, head, arms, legs, jaw);
};
