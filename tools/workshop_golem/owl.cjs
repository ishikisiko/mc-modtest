"use strict";

const { Bone, mcBox, rig, drawRivet, fillCraft, pxRect, shiftRgb } = require("./parts.cjs");

// 青花瓷鸮。头、肩和背翼共用钴蓝釉料，铜轴和喙共用一套暖色。
module.exports = function owl(grade) {
  const body = new Bone();
  const head = new Bone(0, 8.28, 0);
  const arms = [], legs = [];
  const last = grade === 4;
  const high = grade >= 3;
  const blue = [[63, 94, 136], [43, 87, 153], [28, 74, 148], [23, 51, 111]][grade - 1];
  const ink = [23, 36, 63], deep = [15, 24, 43];
  const ice = [146, 195, 225], paper = [228, 238, 240], white = [255, 254, 244];
  const cobalt = [60, 123, 191], sky = [103, 174, 223];
  const brass = grade === 1 ? [174, 108, 61] : [210, 140, 54];
  const leaf = [246, 186, 85], shine = [255, 230, 158], copper = [140, 70, 36];
  const cord = [184, 45, 42], scarlet = [238, 79, 50];
  const sides = [-1, 1];

  function finish(rgb, mode, details) {
    return (ctx, w, h, face) => {
      fillCraft(ctx, w, h, rgb, {mode, grain: 5, seed: w * 73 + h});
      if (details) details(ctx, w, h, face);
    };
  }
  const glaze = rgb => finish(rgb, 'lacquer');
  const gilt = finish(brass, 'gold');
  const iron = finish(ink, 'copper');
  const dark = glaze(deep), porcelain = glaze(paper), enamel = glaze(blue);
  const red = finish(cord, 'cloth');
  const colors = {
    'k': deep, 'b': ink, 'c': cobalt, 's': sky, 'i': ice, 'p': paper, 'w': white,
    'a': copper, 'g': leaf, 'y': shine, 'r': scarlet, 'm': [228, 111, 34],
    'u': [255, 207, 60], 'l': [255, 244, 141], 'd': [50, 71, 110]
  };
  function stamp(ctx, x, y, rows, flip = false) {
    rows.forEach((line, j) => {
      for (let i = 0; i < line.length; i++) {
        const color = colors[line[i]];
        if (color) pxRect(ctx, x + (flip ? line.length - 1 - i : i), y + j, 1, 1, color);
      }
    });
  }

  // 釉下羽纹沿板边收尖；外侧留下连续的蓝釉和一道窑变浅边。
  function feather(light, trim, long = false, up = false) {
    return finish(light ? paper : blue, 'lacquer', (ctx, w, h, face) => {
      if (face === 'py' || face === 'ny' || w < 6 || h < 5) return;
      const edge = light ? cobalt : sky;
      const rim = trim ? leaf : light ? sky : ice;
      const mid = (w - 1) / 2;
      for (let x = 0; x < w; x++) {
        const t = Math.abs(x - mid) / mid;
        const y = h - 2 - Math.floor(t * Math.min(5, h * .31));
        const line = (start, size, color) => pxRect(ctx, x, up ? h-start-size : start, 1, size, color);
        line(y + 1, h-y-1, ink);
        line(y, 1, rim);
        if (t > .85) line(1, y-1, edge);
        if (t < .72 && y > 5) line(y-3, 1, edge);
        if (long && t < .16) line(2, y-6, light ? ice : cobalt);
        if (long && h >= 15 && t < .8 && t > .16) {
          const barb = Math.round(t * 4);
          for (let j = y-7; j > 3; j-=6) line(j + barb, 1, light ? ice : cobalt);
        }
      }
    });
  }

  // 眼眶与白瓷面盘共用正面像素网格。两眼的反光均落在左上。
  const mask = finish(blue, 'lacquer', (ctx, w, h) => {
    const outline = [6, 4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 4, 5, 7, 10, 14];
    for (let row = 0; row < outline.length; row++) {
      const x = outline[row], y = row + 5;
      const tone = row < 3 ? ice : row < 12 ? white : shiftRgb(paper, 14 - (row - 12) * 6);
      pxRect(ctx, x - 1, y, w - 2*x + 2, 1, row < 4 ? ink : cobalt);
      pxRect(ctx, x, y, w - 2*x, 1, tone);
    }
    const lens = [
      '...bbbbbb...', '..bkkkkkkb..', '.bkaammaakb.', 'bkammmmmmakb',
      'bkmakkkkamkb', 'bkuukkkkuukb', 'bkuukkkkuukb', 'bkulkkkklukb',
      'bkulluuullkb', '.bkullllukk.', '..bkkkkkkb..', '...dddddd...'
    ];
    for (const s of sides) {
      const left = s < 0;
      const x = left ? 5 : 23;
      stamp(ctx, x, 7, lens, !left);
      pxRect(ctx, x + 4, 11, 2, 2, white);
      pxRect(ctx, x + 4, 13, 1, 1, shine);
      pxRect(ctx, x + 8, 14, 1, 1, white);
      stamp(ctx, left ? 0 : 32, 14, ['.cs.....', '..cs....', '...css..', '....iccs', '......ic'], !left);
      stamp(ctx, left ? 3 : 17, 2, [
        '...ss...............', '...iiisss...........', 'w....wwwiiiss.......',
        'wwwwwwwwwwwwiis.....', '.pppppppppwwwwwi....', '..........pppwwwi...',
        '..............ipww..', '...............ipww.', '................ipww'
      ], !left);
    }
    stamp(ctx, 17, 0, ['..gg..', '.ggyg.', 'ggyygg', '.gyyg.', '..gg..', '..ii..']);
  });

  const backGlaze = finish(blue, 'lacquer', (ctx, w, h, face) => {
    if (face === 'ny') return;
    if (face === 'py') {
      for (let i = 0; i < grade; i++) {
        const x = Math.floor(w/2) - 3 * grade + 6 * i;
        stamp(ctx, x, 3, ['c...c', 'sc.cs', '.scs.', '..s..']);
      }
      if (grade >= 2) {
        for (const s of sides) {
          stamp(ctx, s < 0 ? 3 : w-19, h-9, [
            '..............cc', '..........ccc.cs', '....ccc..cssscs.',
            '...cscs.cs...s..', '.ccs...ss.......','cs..............'
          ], s > 0);
        }
      }
      return;
    }
    for (let x = 0; x < w; x++) {
      const drop = Math.min(x % 10, 9 - x % 10);
      pxRect(ctx, x, h - 5 + drop, 1, 5 - drop, ink);
      pxRect(ctx, x, h - 6 + drop, 1, 1, high ? leaf : sky);
      if (x > 0 && x < w - 1) pxRect(ctx, x, h - 9 + drop, 1, 1, cobalt);
    }
    if (face === 'px' || face === 'nx') {
      stamp(ctx, face === 'px' ? 1 : w-10, 2, [
        '...ccc...', '..csssc..', '.cs...sc.', 'cs.cc..s.', 's.cs...s.',
        '..s...cs.', '...cccs..', '....ss...', '...sc....', '..sc.....'
      ], face === 'nx');
    }
    if (face === 'nz') {
      if (high) {
        for (const s of sides) {
          stamp(ctx, s < 0 ? 2 : w-14, 3, [
            '...........s','...........i','....css...si','...ciiiiscip',
            '..sip..piip.', '..ip.is.pp..', '.si..ip.....', 'si....ii....',
          ], s > 0);
        }
      }
      const x = Math.floor(w/2) - 5;
      stamp(ctx, x, 3, ['....ii....','...ippi...', '..ipwwpi..', '.ipccccpi.', 'ipcsggscpi',
                        '.ipsggspi.', '..ipccpi..', '...ippi...', '....ii....', '....ss....']);
    }
  });

  mcBox(head, 0, .27, 0, 5.76, 1.1, 4.56, iron);
  mcBox(head, 0, 3.65, 0, 10, 6, 6.75, backGlaze, {pz: mask});
  mcBox(head, 0, 3.00, 3.81, 1.56, 1.16, 1.19, gilt, {
    pz: finish(brass, 'gold', (ctx,w,h) => {
      pxRect(ctx, 1, 1, w-2, 1, shine);
      pxRect(ctx, 2, 2, 2, h-2, leaf);
    })
  });
  mcBox(head, 0, 2.33, 3.99, .91, .99, .68, finish(brass,'copper'));

  // 所有转角都在局部拼好以后绕实际连接点旋转，保留方盒硬边。
  function tilt(parent, x, y, z, radians, draw) {
    const part = new Bone();
    draw(part);
    const c = Math.cos(radians), s = Math.sin(radians);
    const turn = ([u,v,t]) => [u*c-v*s, u*s+v*c, t];
    for (const face of part.toJSON().faces) {
      const corners = face.corners.map(point => {
        const [dx,dy,dz] = turn(point);
        return [x+dx, y+dy, z+dz];
      });
      parent.faces.push({...face, corners, normal: turn(face.normal)});
    }
  }

  for (const s of sides) {
    const side = s < 0 ? 'nx' : 'px';
    // 头侧的轴盖与耳羽根相接。
    mcBox(head, s*5, 4.05, -.48, .87, 2.65, 2.65, iron, {
      [side]: finish(brass, 'gold', (ctx, w, h) => {
        pxRect(ctx, 1, 1, w-2, h-2, ink);
        stamp(ctx, 2, 2, ['..ggg..','.gyyyg.','gycccyg','gyisiyg','gycccyg','.gyyyg.','..ggg..']);
      })
    });
    if (grade === 1) continue;
    const earH = [0, 0, 3.38, 4.55, 4.77][grade];
    const angle = [0, 0, .43, .91, .39][grade];
    tilt(head, s*(last ? 3.36 : 3.82), 5.45, -.28, -s*angle, part => {
      mcBox(part, 0, earH/2, 0, 2.35, earH, 2.35, enamel, {
        [side]: feather(false, high, true, true),
        pz: finish(last ? paper : blue, 'lacquer', (ctx,w,h) => {
          for (let i = 0; i < h - 2; i++) {
            const band = Math.max(1, Math.floor((h - i) * 3 / h));
            pxRect(ctx, 4 - band, i, band*2+1, 1, last ? cobalt : ice);
            pxRect(ctx, 4, i, 1, 1, high ? leaf : white);
            if (i % 5 === 1 && i > 2) {
              pxRect(ctx, 4-band, i, 1, 1, high ? leaf : white);
              pxRect(ctx, 4+band, i, 1, 1, high ? leaf : white);
            }
          }
        }),
        nz: feather(last, high)
      });
      mcBox(part, s*.43, earH + .17, 0, 1.48, .67, 1.94, high ? gilt : enamel);
      if (last) mcBox(part, s*.77, earH + .74, 0, .86, .69, 1.41, gilt);
      if (high) {
        mcBox(part, s*1.53, earH*.34, -.13, 1.18, earH*.65, 1.79, enamel,
              {pz: feather(false,true,false,true)});
      }
    });
  }

  if (high) {
    // 眉片沿面盘向外挑，眉尾露出金线。
    for (const s of sides) {
      tilt(head, s*.21, 4.56, 3.47, s*.29, part => {
        mcBox(part, s*2.32, 0, 0, 4.66, .74, .7, porcelain, {
          pz: finish(paper, 'lacquer', (ctx,w,h) => {
            pxRect(ctx, 0, 0, w, 1, last ? leaf : ice);
            pxRect(ctx, 0, h-1, w, 1, ice);
          })
        });
      });
    }
    mcBox(head, 0, 5.51, 3.54, 1.41, 1.86, .68, gilt, {
      pz: finish(brass,'gold',ctx => stamp(ctx,0,0,['..yy..','.gyyg.','gyccyg','gyssyg','gyccyg','.gyyg.','..gg..']))
    });
  }

  // 腹甲绘青花覆羽，朱绳下挂一颗开缝铜铃。
  const breast = finish(paper,'lacquer',(ctx,w,h) => {
    for (let i=0; i<w; i++) {
      const x = Math.min(i, w-1-i);
      const cut = [19,19,19,19,19,17,14,12,9,7,6,5,4,3,2,1][x];
      pxRect(ctx, i, 0, 1, cut, blue);
      if (cut < h) pxRect(ctx, i, cut, 1, 1, high ? leaf : sky);
      if (x===2 || x===3) pxRect(ctx, i, 5, 1, 11, cobalt);
      if (grade >= 2 && x < 6) {
        const y = [8,9,10,10,9,8][x];
        pxRect(ctx,i,y,1,1, high ? leaf : ice);
        pxRect(ctx,i,y+3,1,1, sky);
      }
    }
    for (const x of [8, 18]) stamp(ctx, x, 12, ['c...c','sc.cs','.scs.','..c..']);
    stamp(ctx, 13, 14, ['c...c','sc.cs','.scs.','..c..']);
  });
  mcBox(body, 0, 3.86, 0, 6.85, 1.27, 4.98, iron);
  if (last) mcBox(body, 0, 3.75, 0, 7.94, .62, 5.98, gilt, {
    pz: finish(brass,'gold',(ctx,w) => {
      pxRect(ctx,0,1,w,2,ink);
      for (let x = 3; x < w; x += 6) pxRect(ctx,x,1,2,2,leaf);
    })
  });
  mcBox(body, 0, 6.10, 0, 7.75, 4.65, 5.75, enamel, {pz: breast});
  mcBox(body, 0, 8.07, 0, 8.21, 1.24, 6.11, red, {
    pz: finish(cord, 'cloth', (ctx, w) => {
      for (let i=1; i<w-1; i+=4) stamp(ctx, i, 0, ['..r.', '.r..', 'r...']);
    })
  }, 3);
  mcBox(body, 0, 7.39, 3.13, 1.32, 1.12, .71, red);
  if (grade >= 2) for (const s of sides) {
    tilt(body, s*.41, 7.51, 3.05, s*.25, part => {
      mcBox(part, s*.9, 0, 0, 1.8, .9, .58, red, {
        pz: finish(cord,'cloth', ctx => stamp(ctx, 0, 0, ['.rrrrr.', '.r...r.', '.rrrrr.']))
      });
    });
  }
  mcBox(body, 0, 6.41, 3.27, 2.25, 1.95, 1.24, gilt, {
    pz: finish(brass, 'gold', (ctx, w, h) => {
      stamp(ctx, 0, 0, ['..yyyyy..','.yy......','.........','...bbb...','...bkb...','....b....','aaaabaaaa','....b....']);
    })
  });

  for (const s of sides) {
    const side = s < 0 ? 'nx' : 'px';
    const leg = new Bone(s*2.02, 3.55, 0);
    legs.push(leg);
    mcBox(leg, 0, -1, 0, 2.55, 2.88, 2.68, iron, {
      pz: finish(ink,'copper', ctx => {
        if (high) stamp(ctx,1,1,['g......g','gg....gg','.ggyygg.','..gggg..','...gg...']);
      })
    });
    mcBox(leg, 0, -1.7, 0, 2.99, .59, 3.1, grade === 1 ? enamel : gilt, {}, 3);
    mcBox(leg, 0, -2.55, .32, 3.3, 1.36, 3.92, enamel, {pz: feather(false, high), [side]: feather(false, high)});
    mcBox(leg, 0, -3.29, .35, 3.48, .52, 4.15, dark, {}, 3);
    for (const toe of [-1,0,1]) mcBox(leg, toe*.99, -2.82, 2.28, .85, .87, .75, gilt);

    const arm = new Bone(s*5.34, 6.69, 0);
    arms.push(arm);
    mcBox(arm, -s*.8, 0, 0, 2.16, 1.7, 2, iron);
    mcBox(arm, 0, -1.21, 0, 2.43, 4.07, 2.85, iron);
    const span = [0, 2.65, 3.12, 3.75, 4.03][grade];
    const plate = feather(grade === 2 || last, high, true);
    if (last) {
      // 肩顶金脊嵌入肩板，避开低头时的下颌。
      mcBox(arm, s*1.57, 1.13, 0, 2.4, .68, 3.46, gilt, {
        py: finish(brass,'gold',(ctx,w,h) => {
          pxRect(ctx, 1, 1, w-2, h-2, blue);
          stamp(ctx, 2, 4, ['..gg..', '.gssg.', 'gsppsg', 'gsppsg', '.gssg.', '..gg..']);
        })
      });
    }
    mcBox(arm, s*(span/2-1.36), -.27, 0, span, grade === 1 ? 2.23 : 2.91,
          grade === 1 ? 3.1 : 3.35, enamel, {pz: plate, nz: plate, [side]: plate});
    mcBox(arm, 0, -2.91, .01, 2.95, 1.58, 3.47, high ? porcelain : enamel, {
      pz: finish(high ? paper : blue, 'lacquer', (ctx,w,h) => {
        pxRect(ctx, 0, h-2, w, 1, leaf);
        drawRivet(ctx, 1, 1, brass);
        drawRivet(ctx, w-3, 1, brass);
      })
    });
    mcBox(arm, 0, -4.03, .1, 2.34, 1.22, 2.49, iron, {
      pz: finish(ink, 'copper', (ctx, w, h) => {
        for(const x of [3,6]) pxRect(ctx, x, 2, 1, h-2, deep);
      })
    });
    mcBox(arm, -s*1.08, -3.96, .91, .68, 1.05, 1.15, gilt);
  }

  // 背上两片合拢的短翅逐阶打开，所有翅板都压在中间的铜轴座里。
  mcBox(body, 0, 6, -3.16, 4.59, 3.95, 1.05, iron, {nz: feather(false,false)});
  if (grade >= 2) {
    const wingH = [0,0,4.36,7.62,10.95][grade];
    const angle = [0,0,.18,.94,.68][grade];
    for (const s of sides) {
      const wing = feather(last, high, true, high);
      tilt(body, s*1.25, grade === 2 ? 7.44 : 6.46, -4.19, -s*angle, part => {
        const up = grade !== 2;
        mcBox(part, s*1.61, (up ? 1 : -1)*wingH*.43, 0, 3.25, wingH, 1.48,
              enamel, {pz: wing,nz: wing});
        if (high) {
          mcBox(part, s*3.74, wingH*.36, .08, 1.96, wingH*.77, 1.27, enamel,
                {nz: feather(false,true,true,true), pz: feather(false,true,true,true)});
          mcBox(part, s*.83, wingH*.48, .03, 1.65, wingH*1.16, 1.19, gilt);
          mcBox(part, s*.21, wingH*.26, -.02, .87, wingH*.62, 1.66, gilt);
          if (last) {
            mcBox(part, s*5.23, wingH*.25, .04, 1.65, wingH*.52, 1.01, gilt, {
              pz: feather(false, true, true, true), nz: feather(false, true, true, true)
            });
          }
        }
      });
    }
  }
  mcBox(body, 0, 6.24, -4.44, 3.04, 3.07, 1.81, gilt, {
    nz: finish(brass,'gold', (ctx,w,h) => {
      pxRect(ctx, 1, 1, w-2, h-2, ink);
      stamp(ctx, 1, 1, ['...gggg...','..gyyyyg..','.gybbbbgg.','gybgyygbbg',
                        'gybybbgbbg','gybybbgybg','ggbggggbbg','.ggbbbbgg.','..gggggg..','...aaaa...']);
    })
  });
  return rig(body, head, arms, legs);
};
