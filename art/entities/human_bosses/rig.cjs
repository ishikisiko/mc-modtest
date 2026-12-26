// Approved human-boss cuboids, pixel paint and articulated joints. +Y up, +Z forward.
// Only the authoring pass runs this file. The game consumes beastgen's atlas and bone clips.
const rad = Math.PI / 180,
  sin = Math.sin,
  cos = Math.cos;
const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(x, b));
const mix = (a, b, t) => a + (b - a) * t;
function smooth(a, b, t) {
  const v = clamp((t - a) / (b - a));
  return v * v * (3 - 2 * v);
}
function hold(t, a, b, c, d) {
  return smooth(a, b, t) * (1 - smooth(c, d, t));
}
const plus = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
const minus = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const times = (a, s) => a.map((v) => v * s);
const norm = (a) => times(a, 1 / (Math.hypot(...a) || 1));
const basis = [
  [1, 0, 0],
  [0, 1, 0],
  [0, 0, 1],
];
const sides = [-1, 1];
function root() {
  return { axes: basis, pos: [0, 0, 0], tree: [], bone: -1 };
}
function direction(p, x, y, z) {
  const [a, b, c] = p.axes;
  return [a[0] * x + b[0] * y + c[0] * z, a[1] * x + b[1] * y + c[1] * z, a[2] * x + b[2] * y + c[2] * z];
}
function point(p, x, y, z) {
  return plus(p.pos, direction(p, x, y, z));
}
function joint(p, x = 0, y = 0, z = 0, rx = 0, ry = 0, rz = 0) {
  const pos = point(p, x, y, z);
  const tree = p.tree;
  const bone = tree.length;
  tree.push({ parent: p.bone, position: [x, y, z], rotation: [rx, ry, rz] });
  if (!rx && !ry && !rz) return { axes: p.axes, pos, tree, bone };
  const u = cos(rx * rad),
    v = sin(rx * rad),
    a = cos(ry * rad),
    b = sin(ry * rad),
    c = cos(rz * rad),
    d = sin(rz * rad);
  const axes = [
    direction(p, a * c, a * d, -b),
    direction(p, c * b * v - d * u, d * b * v + c * u, a * v),
    direction(p, c * b * u + d * v, d * b * u - c * v, a * u),
  ];
  return { axes, pos, tree, bone };
}
function block(p, mat, x, y, z, w, h, d, rx = 0, ry = 0, rz = 0) {
  if (w < 0.01 || h < 0.01 || d < 0.01) return;
  const f = joint(p, x, y, z, rx, ry, rz);
  Object.assign(f.tree[f.bone], { size: [w, h, d], mat });
  return f;
}
function beam(p, mat, a, b, w, d = w, overlap = 0.16) {
  const [x, y, z] = minus(b, a);
  const len = Math.hypot(x, y, z);
  if (len < 0.02) return;
  const h = Math.hypot(x, y);
  const az = h > 0.001 ? Math.atan2(-x, y) / rad : 0;
  block(
    p,
    mat,
    (a[0] + b[0]) / 2,
    (a[1] + b[1]) / 2,
    (a[2] + b[2]) / 2,
    w,
    len + overlap,
    d,
    Math.atan2(z, h) / rad,
    0,
    az,
  );
}
function hanging(p, x, y, z, s, len, cord = 'twine', thread = 'scarlet', tip = 'gold') {
  const f = joint(p, x, y, z, 0, 0, s);
  block(f, cord, 0, -len * 0.2, 0, 0.48, len * 0.41, 0.48);
  block(f, tip, 0, -len * 0.4, 0, 1.55, 1.55, 1.55, 0, 45);
  block(f, thread, 0, -len * 0.65, 0, 1.2, len * 0.38, 1.3);
  block(f, thread, 0.27, -len * 0.9, 0, 0.65, len * 0.2, 0.78);
  block(f, 'goldDark', 0, -len * 0.54, 0, 1.38, 0.55, 1.44);
}
const pigments = Object.create(null);
function material(name, hex, kind = 'cloth', emission = 0, draw = null) {
  const n = Number.parseInt(hex.replace('#', ''), 16);
  pigments[name] = { name, rgb: [n >> 16, (n >> 8) & 255, n & 255], kind, emission, draw };
}
function colors(kind, swatches) {
  for (const [key, val] of Object.entries(swatches)) material(key, val, kind);
}
colors('metal', { brass: 'b37734', gold: 'e9ac4f', goldDark: '825025' });
colors('cloth', { black: '10121c', scarlet: 'db3d29', twine: '81282b' });

function grain(x, y, s) {
  let v = Math.imul(x + 67, 374761393) + Math.imul(y + 53, 668265263) + Math.imul(s, 97755331);
  v = Math.imul(v ^ (v >>> 13), 1274126177);
  return ((v ^ (v >>> 16)) >>> 0) / 4294967296;
}

function textureFor(mat, w, h, face, seed) {
  const s = mat.kind === 'wire' ? 1 : 1.22;
  const width = Math.max(1, Math.round(w * s)),
    height = Math.max(1, Math.round(h * s));

  const pixels = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      let base = mat;
      if (mat.draw) base = pigments[mat.draw(x, y, width, height, face, seed)] || mat;
      const [r, g, b] = base.rgb;
      const q = grain(x, y, seed) - 0.5,
        clump = grain(x >> 1, y >> 1, seed + 3) - 0.5;
      const u = (x + 0.5) / width,
        v = (y + 0.5) / height;
      let shade = 1 + q * 0.105 + clump * 0.085 + (v - 0.5) * 0.06;
      const side = x === 0 || x === width - 1,
        edge = y === 0 || y === height - 1;
      const kind = base.kind;
      if (kind === 'fur' || kind === 'feather') {
        const locks = grain(x, Math.floor((y + (x % 2)) / 3), seed + 5) - 0.5;
        shade += locks * 0.095 + clump * 0.045 + (v - 0.5) * 0.08;
        if (q < -0.36 && locks < 0) shade -= 0.035;
        if (kind === 'feather' && Math.abs(u - 0.5) < 0.5 / width) shade += 0.05;
      } else if (kind === 'metal') {
        shade += clump * 0.14 + (v - 0.5) * 0.14;
        if (side || edge) shade += y === height - 1 || x === 0 ? 0.15 : -0.075;
        if (width > 4 && height > 4 && Math.abs(u + 0.18 * v - 0.36) < 0.09) shade += 0.11;
        if (q > 0.43) shade += 0.065;
      } else if (kind === 'bone' || kind === 'stone') {
        shade += clump * 0.06 + (v - 0.5) * 0.055;
        if (kind === 'stone') shade += q * 0.06;
      } else if (kind === 'silk') {
        shade += 0.07 * cos(Math.floor(x / 2) * 2.1 + seed) + 0.14 * (v - 0.5);
      }
      if (height >= 4 && y === 0) shade -= 0.072;
      if (height >= 5 && y === height - 1) shade += 0.06;
      if (kind === 'light') shade = 1 + q * 0.045;
      const i = 4 * (y * width + x);
      pixels[i] = r * shade;
      pixels[i + 1] = g * shade;
      pixels[i + 2] = b * shade;
      pixels[i + 3] = base.emission * 255;
    }
  }
  return { width, height, rgba: Buffer.from(pixels).toString('base64') };
}

function named(frame, name) {
  frame.tree[frame.bone].label = name;
}
material('vermilionGem', 'd42b27', 'metal');
// Study grid matches npcgen's half pixel: 32 units per block, hip 29, shoulder 44, head top 60.
const unit = 32;

colors('cloth', {
  paperWhite: 'eee8d5',
  wrap: 'c4b99e',
  nightBlue: '152338',
  coolGray: 'a8bdc6',
  oxblood: '72191a',
  wineBlack: '341722',
  pineDark: '1b3d3b',
  herb: '316a5a',
  herbLight: '6d9480',
  petalPink: 'db8087',
  lotus: '993f57',
  berry: '812f49',
  ashOchre: 'b9682d',
  medicBrown: '643a27',
  reed: 'c59758',
  leather: '583025',
});
colors('silk', {
  porcelainBlue: 'c9dae5',
  skyWhite: 'edf2f5',
  inkSilk: '192940',
  capeBlue: '456789',
  sealRed: 'c53124',
  sealLow: '7c1e24',
  saffron: 'd87924',
  apricot: 'f0ac52',
  cloudMint: 'd6eee0',
  willow: '3f957d',
  greenShade: '17493f',
  paleTea: 'abc9ae',
});
colors('bone', {
  skinLu: 'f0c29e',
  skinLuLow: 'd49473',
  skinHan: 'be7651',
  skinHanLow: '925338',
  skinWen: 'f6c9b3',
  skinWenLow: 'e6a087',
  ivoryLight: 'fff5e1',
  hairBlue: '1b2232',
  hairStorm: '303c51',
  blackInk: '100f19',
  hairWalnut: '40232a',
  hairChestnut: '643636',
  umberBlack: '241721',
  mauve: 'ad5c55',
  mouthHan: '613331',
  pupil: '16151f',
  eyeWhite: 'ffedd9',
  eyeLu: '397b91',
  eyeHan: '8b491d',
  eyeWen: '55967b',
  jadePorcelain: '9bdbbc',
});
colors('metal', {
  blade: 'd9ecf4',
  bladeBlue: '8ebed4',
  backSteel: '5c8398',
  blueGold: 'b48845',
  oldGold: 'ad793e',
  trimGold: 'dbb368',
  ringCopper: 'ba6d2e',
  ringShadow: '673928',
  burnish: 'eeab4a',
  jadeStone: '2da98a',
});
material('pulseGold', 'ffe191', 'light', 0.94);
material('pineInk', '12564d', 'metal');
const figures = [
  {
    skin: 'skinLu',
    shade: 'skinLuLow',
    hair: 'hairBlue',
    lock: 'hairStorm',
    brow: 'blackInk',
    eye: 'eyeLu',
    cloth: 'inkSilk',
    dark: 'nightBlue',
    light: 'skyWhite',
    sash: 'sealRed',
    hem: 'luBrocade',
    leather: 'black',
  },
  {
    skin: 'skinHan',
    shade: 'skinHanLow',
    hair: 'umberBlack',
    lock: 'hairWalnut',
    brow: 'umberBlack',
    eye: 'eyeHan',
    cloth: 'saffron',
    dark: 'wineBlack',
    light: 'apricot',
    sash: 'oxblood',
    hem: 'hanBrocade',
    leather: 'leather',
  },
  {
    skin: 'skinWen',
    shade: 'skinWenLow',
    hair: 'umberBlack',
    lock: 'hairWalnut',
    brow: 'hairWalnut',
    eye: 'eyeWen',
    cloth: 'willow',
    dark: 'greenShade',
    light: 'cloudMint',
    sash: 'lotus',
    hem: 'wenBrocade',
    leather: 'pineDark',
  },
];
function fabric(name, base, shadow, mark, pattern) {
  material(name, base, 'silk', 0, (x, y, w, h, f, seed) => {
    if (Math.abs(f) !== 3 && Math.abs(f) !== 1) return shadow;
    if (y === 0) return shadow;
    if (y === 1) return mark;
    if (y === 2) return shadow;
    const dx = Math.abs(((x + 3 * Math.floor(y / 10) + seed) % 9) - 4);
    const dy = Math.abs(((y + 1) % 10) - 5);
    if (pattern === 0 && dx < 3 && dy === dx) return 'capeBlue';
    if (pattern === 1 && dx + dy === 3) return 'ashOchre';
    if (pattern === 2) {
      if (dx + dy === 2) return (x + y) % 2 === 0 ? 'paleTea' : 'herbLight';
      if (dx + dy === 0) return 'trimGold';
    }
  });
}
fabric('luBrocade', '29425e', 'nightBlue', 'trimGold', 0);
fabric('hanBrocade', '954123', 'leather', 'burnish', 1);
fabric('wenBrocade', '337f6e', 'greenShade', 'trimGold', 2);

const faces = [
  [
    'HHHHHHHHHHHHHHHH',
    'HHhHHHHHHHHHhHHH',
    'HHhHHh..HHHHhHHH',
    'HHHhH...HH.HHHHH',
    'HH.H....H...HHHH',
    'H............HHH',
    'H.BBBB....BBBB.H',
    'H...BB....BB...H',
    'H.KKKK....KKKK.H',
    'H.WKPK....KPKW.H',
    'H..WLW....WLW..H',
    'H......s.......H',
    'H......s.......H',
    'Hs....mm......sH',
    'Hs...........ssH',
  ],
  [
    'HHHHHHHHHHHHHHHH',
    'HHHHHHHHHHHHHHHH',
    'HHHHHHHHHHHHHHHH',
    'HHs....s....s.HH',
    'Hs...........s.H',
    'H.BBB......BBB.H',
    'H.BBBB....BBBB.H',
    'H....BB..BB....H',
    'H.WKKK....KKKW.H',
    'H.WKPK....KPKW.H',
    'Hs...s....s...sH',
    'H......s.......H',
    'h...shhhhhhs...h',
    'hh..h.mmmm.h..hh',
    'shhhhhhhhhhhhhhs',
  ],
  [
    'HHHHHHHHHHHHHHHH',
    'HHHHHHHHHhHHHHHH',
    'HHHHHHhHHhHHHHHH',
    'HHHHHh.HH..HHHHH',
    'HHHHh..H....HHHH',
    'HHhH...r.....HHH',
    'HH.BBB....BBB.HH',
    'H..............H',
    'H.KKKK....KKKK.H',
    'H.WKPK....KPKW.H',
    'H.WWLW....WLWW.H',
    'H.rr...s....rr.H',
    'H.......s......H',
    'Hs.....mm.....sH',
    'Hs...........ssH',
  ],
];
for (let j = 0; j < figures.length; j++) {
  const f = figures[j];
  const pal = {
    H: f.hair,
    h: f.lock,
    '.': f.skin,
    s: f.shade,
    B: f.brow,
    K: 'pupil',
    W: 'eyeWhite',
    P: f.eye,
    L: j === 2 ? 'jadePorcelain' : 'ivoryLight',
    m: j === 2 ? 'lotus' : j === 1 ? 'mouthHan' : 'mauve',
    r: j === 2 ? 'skinWenLow' : f.shade,
  };
  material('face' + j, 'efc1a4', 'bone', 0, (x, y, w, h, dir) => {
    if (dir !== 3) return dir === -2 ? f.shade : f.skin;
    return pal[faces[j][14 - Math.floor((15 * y) / h)][Math.floor((16 * x) / w)]] || f.skin;
  });
}
function knot(p, x, y, z, mat, border, wide = 3, rot = 45) {
  block(p, border, x, y, z, wide, wide, 1.55, 0, 0, rot);
  block(p, mat, x, y, z + 0.71, wide * 0.65, wide * 0.65, 1.16, 0, 0, rot);
}
function banded(p, a, b, mat, w, height, where) {
  const axis = norm(minus(b, a));
  const f = plus(a, times(minus(b, a), where));
  beam(p, mat, plus(f, times(axis, -height * 0.5)), plus(f, times(axis, height * 0.5)), w, w + 0.19, 0.06);
}
function stem(p, x, y, z, size, turn) {
  const c = joint(p, x, y, z, 0, 0, turn);
  for (let n = 0; n < 5; n++) {
    const f = joint(c, 0, 0, 0, 0, 0, n * 72);
    block(f, 'berry', 0, size * 0.71, 0.1, size * 0.97, size * 0.94, size * 0.7);
    block(f, 'petalPink', 0, size * 0.76, 0.62, size * 0.79, size * 0.77, size * 0.6);
  }
  knot(c, 0, 0, 0.97, 'pulseGold', 'trimGold', size * 0.85);
}
function hairAndFace(h, i, wind) {
  const f = figures[i];
  block(h, 'face' + i, 0, 6, 0, 13, 12, 13);
  block(h, f.hair, 0, 6.59, -5.65, 14.73, 12.36, 3.54);
  block(h, f.lock, 0, 12.22, -0.45, 14.21, 1.98, 13.87);
  block(h, f.hair, 0, 12.8, -1, 12.85, 1.39, 11.12);
  block(h, f.hair, 0, 11.51, 5.51, 14.51, 2.52, 3.91);
  for (const s of sides) {
    block(h, f.hair, s * 6.68, 7.49, -0.41, 1.61, 10.59, 12.41);
    block(h, f.lock, s * 6.9, 7.27, 4.74, 1.44, 10.71, 4.25);
    block(h, f.skin, s * 6.68, 3.56, -0.12, 1.77, 3.16, 2.16);
    block(h, f.shade, s * 7.57, 3.32, -0.12, 0.45, 1.89, 1.43);
    block(h, f.hair, s * 5.84, 9.55, 6.33, 2.35, 5.07, 1.53, 0, 0, -s * 5);
    if (i !== 1) block(h, f.hair, s * 6.43, 4.79, 5.63, 1.49, 9.62, 2.17, 0, 0, 2.25 * s);
  }
  if (i === 0) {
    block(h, 'hairBlue', 0, 13.44, -2.67, 6.61, 4.31, 7.07);
    block(h, 'hairStorm', 0, 15.7, -3.41, 5.41, 2.97, 6);
    block(h, 'sealLow', 0, 14.33, -2.89, 7.69, 2.41, 7.59);
    block(h, 'sealRed', 0, 14.78, -2.89, 7.76, 0.81, 7.72);
    block(h, 'trimGold', 0.1, 15.2, -2.71, 12.73, 0.72, 0.8, 0, 0, 5);
    block(h, 'oldGold', 6.14, 15.71, -2.65, 1.63, 1.61, 1.57, 0, 0, 45);
    block(h, 'hairStorm', 3.81, 10.48, 6.34, 4.64, 3.9, 2.36, 0, 0, 10);
    block(h, 'hairBlue', 2.16, 10.16, 6.99, 1.83, 5.1, 1.81, 0, 0, -16);
    block(h, 'hairStorm', -4.75, 10.35, 6.64, 2.94, 5.16, 1.62, 0, 0, -8);
    block(h, 'hairBlue', -3.47, 9.01, 6.89, 1.57, 5.97, 1.49, 0, 0, 7);
    for (const s of sides) {
      const l = joint(h, s * 6.94, 5.67, 5.36, -5 - s * 3, 0, s * 3.37);
      block(l, 'hairBlue', 0, -4.12, 0, 1.58, 10.69, 1.56);
      block(l, 'hairStorm', s * 0.34, -8.38, -0.05, 0.85, 5.22, 1.65, 4);
    }
    const tie = joint(h, 0, 14.45, -5.82, 1 + 7 * wind, 0, 0);
    for (const s of sides) {
      const rope = joint(tie, s * 0.77, 0, 0, -17 + s * 7, 12 + s * 9);
      block(rope, 'sealRed', 0, 0, -4.86, 2.63, 0.91, 10.31);
      block(rope, s > 0 ? 'sealRed' : 'sealLow', 0, -1.31, -12.42, 2.24, 0.85, 6.2, -27 - s * 3 + wind * 12);
      block(rope, 'trimGold', 0, -2.61, -14.86, 2.29, 0.96, 0.96, -7);
    }
    block(h, 'hairBlue', 0, 11.99, -6.41, 6.63, 7.12, 5.68, -11);
  } else if (i === 1) {
    block(h, 'umberBlack', 0.25, 14.37, -2.46, 7.7, 4.19, 6.87);
    block(h, 'hairChestnut', 0, 15.97, -4.07, 5.15, 2.37, 5.83, 18);
    block(h, 'brass', 0, 14.02, -2.91, 7.96, 1.32, 7.94);
    block(h, 'sealLow', 0, 10.12, -0.23, 15.46, 2.59, 15.15);
    block(h, 'sealRed', 0, 10.67, -0.23, 15.56, 1.07, 15.23);
    knot(h, 0, 10.04, 7.06, 'goldDark', 'trimGold', 2.33);
    for (const s of sides) {
      block(h, 'hairWalnut', s * 6.71, 1.42, 3.04, 1.49, 4.18, 5.31, 0, 0, -s * 8);
      block(h, 'umberBlack', s * 3.42, 0.28, 6.14, 5.6, 2.07, 1.4, 0, 0, s * 14);
      block(h, 'hairWalnut', s * 2.07, 2.66, 6.61, 3.44, 0.73, 0.82, 0, 0, -s * 21);
      block(h, 'oldGold', s * 7.23, 1.85, 0.31, 1.41, 1.56, 1.4);
      block(h, s > 0 ? 'sealLow' : 'sealRed', s * 1.22, 7.14, -10, 2.16, 2.27, 9.74, -33 + wind * 11, s * 11);
    }
    block(h, 'hairWalnut', 0, -0.6, 5.13, 5.87, 2.13, 2.94);
    block(h, 'umberBlack', 0, -1.83, 5.07, 3.72, 2.11, 2.44, 9);
    block(h, 'skinHanLow', 4.48, 4.3, 6.57, 0.6, 2.85, 0.39, 0, 0, -31);
  } else if (i === 2) {
    for (const s of sides) {
      block(h, 'hairWalnut', s * 5.16, 11.73, 0.61, 5.81, 5.83, 9.91, 0, 0, -s * 11);
      block(h, 'umberBlack', s * 5.44, 10.77, 5.55, 4.27, 3.83, 3.83, 0, 0, -s * 22);
      block(h, 'hairWalnut', s * 6.94, 3.15, 4.19, 2, 10.48, 2.98, 0, 0, s * 3);
      block(h, 'umberBlack', s * 6.19, -3.28, 4.19, 1.41, 7.23, 2.19, -6, 0, -s * 8);
      block(h, 'hairChestnut', s * 6.73, -5.88, 4.62, 0.97, 3.52, 1.21, 8, 0, s * 1);
      block(h, 'gold', s * 7.71, 1.03, 1.17, 0.67, 3.01, 0.76);
      block(h, 'jadeStone', s * 7.76, -0.87, 1.17, 1.22, 2.13, 1.55, 0, 0, 32);
      block(h, 'hairWalnut', s * 5.13, 12.52, -2.98, 5.29, 6.41, 6.09, 0, 0, s * 17);
      block(h, 'berry', s * 6.02, 13.43, -3.02, 4.68, 1.23, 6.51, 0, 0, s * 17);
    }
    block(h, 'jadeStone', 0.74, 12, -2, 19.71, 1.03, 1.12, 0, 0, 11);
    block(h, 'gold', 10.06, 13.8, -2.02, 1.62, 1.71, 1.71, 0, 0, 45);
    block(h, 'gold', 9.82, 10.34, -2, 0.48, 6.02, 0.61);
    block(h, 'berry', 9.81, 5.43, -2, 1.03, 4.88, 1.04);
    block(h, 'jadeStone', 9.82, 7.17, -2, 1.73, 1.69, 1.76, 0, 0, 45);
    block(h, 'gold', 0, 11.13, 6.83, 10.52, 0.79, 0.79, 0, 0, -3);
    block(h, 'hairWalnut', 2, 10.19, 6.82, 1.9, 4.33, 1.49, 0, 0, -13);
    block(h, 'hairWalnut', -3.36, 10.67, 6.78, 3.62, 3.62, 1.66, 0, 0, -16);
    stem(h, 6.87, 11.4, 5.26, 2.43, -16);
    stem(h, 4.43, 13.4, 3.7, 1.46, 21);
    block(h, 'lotus', 0, 6.71, 6.62, 0.86, 1.33, 0.51, 0, 0, 45);
  }
}
function clothes(c, i, pose) {
  const f = figures[i],
    han = i === 1,
    lu = i === 0,
    wen = i === 2;
  block(c, f.skin, 0, 47.43, 0.06, 6.64, 4.42, 6.57);
  block(c, f.dark, 0, 37.36, 0.04, 15.29, 17.78, 9.52);
  block(c, han ? 'skinHan' : f.cloth, 0, 40.48, 0.36, 15.7, 12.72, 10.16);
  if (han) {
    block(c, 'skinHanLow', 0, 39.17, 5.44, 0.89, 5.83, 0.61);
    block(c, 'leather', -3.96, 40.46, 5.59, 5.18, 17.39, 2.18, 0, 0, 27);
    block(c, 'saffron', -3.38, 40.63, 6.67, 3.93, 18.76, 1.46, 0, 0, 27);
    block(c, 'hanBrocade', 3.88, 37.28, 5.57, 8.57, 7.53, 1.89, 0, 0, -14);
    block(c, 'hanBrocade', -6.59, 42.35, 0, 6.5, 10.48, 12.8, 0, 0, 11);
    block(c, 'saffron', -8.01, 45.18, -0.86, 6.57, 5.66, 12.68, 0, 0, 12);
    for (let j = -4; j <= 4; j++) {
      const y = 40.56 + 5.52 * (1 - cos(j * 0.34));
      block(
        c,
        j === 0 ? 'trimGold' : j % 2 ? 'leather' : 'hairWalnut',
        7.89 * sin(j * 0.34),
        y,
        7.76 * cos(j * 0.24),
        2.41,
        2.51,
        2.57,
        0,
        28 * j,
        j * 17,
      );
    }
    knot(c, 0, 38.91, 7.58, 'sealRed', 'trimGold', 3.63);
    block(c, 'wineBlack', 0, 34.56, 0.34, 16.41, 3.45, 11.41);
    block(c, 'hanBrocade', 0, 40.23, -5.37, 15.71, 12.66, 2.15);
    block(c, 'leather', 0, 41.24, -6.57, 4.03, 18.03, 1.51, 0, 0, -41);
  } else {
    for (const s of sides) {
      block(c, lu ? 'porcelainBlue' : f.light, s * 5.72, 40.32, 0.23, 5.43, 12.51, 11.53, 0, 0, -s * 6);
      block(c, f.cloth, s * 5.97, 40.06, 5.51, 3.43, 13.22, 2.27, 0, 0, -s * 10);
      block(c, f.light, s * 3.83, 41.86, 5.28, 4.83, 13, 2.13, 0, 0, -s * 29);
      block(c, wen ? 'pineInk' : f.dark, s * 4.09, 41.53, 6.48, 2.56, 14.74, 1.21, 0, 0, -s * 27);
      block(c, 'trimGold', s * 5.58, 41.39, 6.86, 0.83, 13.07, 0.83, 0, 0, -s * 17);
      block(c, wen ? 'paleTea' : f.cloth, s * 9.62, 45.55, 0.22, 6.89, 3.73, 10, -4, 0, -s * 16);
      block(c, 'trimGold', s * 9.6, 44.73, 0.23, 7.13, 0.85, 10.24, -4, 0, -s * 16);
    }
    block(c, f.dark, 0, 46.51, 2.18, 9.82, 3.04, 6.06);
    block(c, f.light, 0, 47.68, 2.07, 9.46, 0.83, 6.27);
    block(c, lu ? 'porcelainBlue' : f.light, 0, 39.92, -5.37, 15.89, 13.79, 2.22);
    block(c, f.hem, 0, 39.32, -6.31, 9.26, 14.09, 1.61);
    if (lu) {
      block(c, 'skyWhite', 3.87, 40.31, 7.1, 3.65, 16.83, 2.16, 0, 0, -26);
      block(c, 'trimGold', 2.43, 40.67, 8.13, 0.63, 16, 1.1, 0, 0, -26);
      knot(c, 6.01, 41.34, 8.17, 'sealRed', 'trimGold', 3.11);
      block(c, 'porcelainBlue', 0, 46.17, -3.39, 19.83, 4.89, 8.92, 5);
      block(c, 'skyWhite', 0, 47.79, -2.34, 19.46, 2.35, 9.48);
      const cape = joint(c, -6.52, 45, -5.17, 11 + pose.wind * 17, 0, -9);
      block(cape, 'porcelainBlue', 0, -13.42, -2.71, 9.1, 28.58, 2.69, 6);
      block(cape, 'skyWhite', -2.43, -18.27, -2.98, 4.41, 35.55, 2.13, 9);
      block(cape, 'trimGold', -2.43, -34.81, -5.59, 4.46, 1.21, 2.32, 9);
      block(cape, 'luBrocade', 1.01, -14.27, -4.58, 5.21, 22.95, 1.68, 6);
    }
  }
  block(c, f.leather, 0, 31.61, 0.12, 17.98, 5.41, 12.17);
  block(c, han ? 'vermilionGem' : f.sash, 0, 32.02, 0.06, 18.48, 2.47, 12.82);
  for (const s of sides) block(c, 'trimGold', s * 5.96, 31.69, 6.65, 1.01, 4.32, 1.03, 0, 0, s * 8);
  knot(c, 0, 31.87, 6.47, han ? 'leather' : wen ? 'berry' : 'jadeStone', 'trimGold', 4.35);
  const ribbon = joint(c, 4.32, 31.43, 6.12, -9 + pose.wind * 7, 0, 11 + pose.wind * 11);
  block(ribbon, f.sash, 0, -7, 0, 2.39, 14.33, 1.86);
  block(ribbon, 'trimGold', 0, -13.2, 0.21, 2.62, 1.03, 2.37);
  block(ribbon, f.dark, -2.21, -4.87, 0.18, 1.43, 10, 1.45, 0, 0, 5);
  if (wen) {
    block(c, 'berry', 4.12, 34.58, 6.27, 4.67, 4.16, 2.41, 0, 0, 22);
    stem(c, 5.14, 34.51, 7.52, 1.99, 21);
    hanging(c, -5.57, 31.38, 7.13, -4, 14.6, 'brass', 'herb', 'jadeStone');
    const g = joint(c, 10.61, 28.57, -7.58, 11, 0, 24 + pose.wind * 6);
    block(g, 'medicBrown', 0, -5, 0, 8, 8.27, 8);
    block(g, 'reed', 0, -4.61, 0, 8.59, 6.87, 8.54);
    block(g, 'oldGold', 0, -8.11, 0, 6.95, 2.13, 6.87);
    block(g, 'herb', 0, -0.39, 0, 5.41, 2.81, 5.55);
    block(g, 'paleTea', 0, 2.14, 0, 6.12, 4.41, 6.32);
    block(g, 'oldGold', 0, 4.49, 0, 3.13, 1.94, 3.16);
    block(g, 'berry', 0, 5.63, 0, 3.96, 1.3, 4.12);
    block(g, 'medicBrown', 0, -4.23, -3.92, 4.64, 4.64, 1.14, 0, 0, 45);
    block(g, 'paleTea', 0, -4.23, -4.42, 3.26, 3.26, 1.04, 0, 0, 45);
    block(g, 'goldDark', 0, -4.23, -5.11, 2.61, 0.89, 0.94);
    block(g, 'goldDark', 0, -4.23, -5.11, 0.89, 2.61, 0.94);
    for (const s of sides) {
      block(g, 'medicBrown', s * 4.11, -4.3, 0.56, 0.77, 5.06, 4.71, 45);
      block(g, 'paleTea', s * 4.55, -4.3, 0.56, 0.72, 3.3, 3.3, 45);
    }
    for (let n = 0; n < 2; n++) {
      const x = -5.68 + n * 3.79;
      block(c, 'medicBrown', x, 29.6, 7.08, 3.35, 4.16, 2.84);
      block(c, 'oldGold', x, 31.94, 7.06, 2.05, 1.1, 2.23);
      named(block(c, 'pulseGold', x, 29.99, 8.59, 2.01, 2.29, 0.83), 'dose_' + n);
    }
  }
}

function lower(p, i, s, pose) {
  const f = figures[i],
    han = i === 1,
    wen = i === 2;
  const w = han ? 6.89 : 6.41;
  const x = s * (3.92 + pose.width),
    z = s * pose.stride;
  const boot = joint(p, x, pose.lift * Math.max(0, s * pose.step), z, 0, s * (8 + 1.4 * pose.width));
  named(boot, s < 0 ? 'boot_r' : 'boot_l');
  block(boot, 'black', 0, 0.79, 0.59, w + 0.1, 1.49, 9.83);
  block(boot, f.leather, 0, 3.11, 0.41, w, 3.34, 9.3);
  block(boot, f.dark, 0, 6.24, -0.22, w - 0.19, 6.23, 7.82);
  block(boot, han ? 'ringCopper' : 'trimGold', 0, 7.96, -0.16, w + 0.04, 0.93, 8.02);
  block(boot, f.sash, 0, 6.25, 3.86, w - 0.46, 1.24, 0.59, 0, 0, s * 13);
  const hip = [s * 3.73, 29 - pose.drop, 0],
    knee = [x * 0.84, 15.4 - pose.drop * 0.52, z * 0.56 + pose.drop * 0.72 + 1.97];
  const ankle = [x, 6.4 + pose.lift * Math.max(0, s * pose.step), z];
  beam(p, han ? 'leather' : f.dark, knee, ankle, w - 0.43, w + 0.67, 2.38);
  beam(p, f.dark, knee, hip, w + 0.17, w + 1.67, 2.04);
  if (han) {
    for (const q of [0.12, 0.31, 0.52])
      banded(p, knee, ankle, q === 0.31 ? 'wrap' : 'paperWhite', w + 0.45, 1.7, q);
    block(p, 'leather', ...knee, 7.81, 3.97, 8.29);
    block(p, 'oldGold', knee[0], knee[1], knee[2] + 4.14, 3.69, 3.22, 1.22, 0, 0, 45);
  }
  const angle = -Math.atan2(z * 0.76 + 2.77 + pose.wind * 1.66, 15) / rad;
  const panel = joint(p, s * 4.01, 30.05 - pose.drop, 0.42, angle, s * 4, s * (5 + pose.width * 2));
  const len = wen ? 22.84 : han ? 11.36 : i === 0 ? 18.54 : 14.42;
  block(panel, han ? 'wineBlack' : f.light, 0, -len * 0.48, 0, 8.62, len, 10.54);
  block(panel, f.hem, s * 1.22, -len * 0.53, 4.97, 6.52, len, 1.76, 0, 0, s * 3);
  block(panel, f.dark, s * 4.17, -len * 0.42, -0.25, 1.49, len * 0.89, 11, 0, 0, s * 3);
  block(panel, f.hem, 0.41 * s, -len * 0.53, -5.26, 8.61, len * 1.04, 1.55, 0, 0, s * 3);
  {
    block(panel, han ? 'saffron' : wen ? 'paleTea' : 'coolGray', s * 4.27, -len * 0.66, 0, 1.77, len * 0.43, 9.46);
    block(panel, 'trimGold', s * 4.33, -len * 0.81, 0, 1.88, 0.72, 9.63);
    const banner = joint(p, s * 4.18, 30.72 - pose.drop, -5.21, 16 + pose.wind * 18, 0, s * (9 + pose.width));
    block(banner, han ? 'hanBrocade' : wen ? 'cloudMint' : 'inkSilk', 0, -len * 0.59, 0, 8.92, len * 1.19, 1.93);
    block(banner, 'trimGold', 0, -len * 1.13, 0, 9.01, 1.06, 2.12);
    block(banner, f.sash, s * 2.52, -len * 0.67, -1.11, 1.43, len * 0.94, 1.07);
  }
}
function hands(p, i, s, tip, pose) {
  const f = figures[i],
    han = i === 1,
    wen = i === 2;
  const shoulder = [s * 10.63, 44.36, 0],
    axis = minus(tip, shoulder);
  const stretch = Math.min(23, Math.hypot(...axis));
  const along = norm(axis);
  const bend = [0.55 * s, -0.84, -0.58];
  const plane = norm(minus(bend, times(along, dot(along, bend))));
  const elbow = plus(
    plus(shoulder, times(axis, 0.467)),
    times(plane, Math.sqrt(Math.max(0, 11.6 ** 2 - stretch ** 2 / 4)) * 0.78),
  );
  const fore = plus(elbow, times(minus(tip, elbow), 0.82));
  beam(p, han ? f.skin : i === 0 ? f.light : f.cloth, shoulder, elbow, han ? 7.05 : 6.64, han ? 7.23 : 6.94, 2.64);
  block(p, han ? f.skin : i === 0 ? f.light : f.cloth, ...elbow, 6.96, 6.67, 7.01);
  if (han) {
    banded(p, shoulder, elbow, 'oxblood', 7.69, 3.4, 0.37);
    banded(p, shoulder, elbow, 'trimGold', 7.84, 1.04, 0.28);
    beam(p, 'wrap', elbow, fore, 7.31, 7.42, 1.78);
    for (let j = 0; j < 3; j++) {
      const q = 0.085 + j * 0.294 + pose.coil * (0.27 - j * 0.144);
      banded(p, elbow, tip, 'ringShadow', 8.25, 2.44, q);
      banded(p, elbow, tip, 'ringCopper', 8.57, 1.36, q);
      banded(p, elbow, tip, 'trimGold', 8.68, 0.53, q + 0.035);
    }
    block(p, 'leather', ...tip, 6.25, 6.18, 6.63);
    block(p, 'oxblood', tip[0], tip[1] - 0.73, tip[2], 6.38, 2.88, 6.76);
    block(p, 'wrap', tip[0], tip[1] + 1.24, tip[2] + 1.22, 6.27, 2.19, 4.92);
    block(p, f.skin, tip[0] - s * 2.77, tip[1] - 0.14, tip[2] + 0.64, 1.94, 3.14, 3.4);
  } else {
    const w = wen ? 8.51 : 7.03;
    beam(p, i === 0 ? 'porcelainBlue' : wen ? 'cloudMint' : f.cloth, elbow, fore, w, w + 0.22, 1.07);
    banded(p, elbow, tip, f.dark, w + 0.45, 3.77, 0.66);
    banded(p, elbow, tip, 'trimGold', w + 0.9, 0.96, 0.55);
    banded(p, elbow, tip, f.sash, w + 0.71, 1.13, 0.73);
    beam(p, f.shade, fore, tip, 4.64, 4.28, 1.71);
    block(p, f.skin, ...tip, 4.76, 5.14, 4.86);
    block(p, f.shade, tip[0] - s * 2.25, tip[1] + 0.36, tip[2] + 0.43, 1.29, 2.61, 2.46);
    if (wen) {
      const cuff = joint(p, ...elbow, 9 + pose.wind * 14, 0, s * 8);
      block(cuff, 'paleTea', 0, -4.86, -1, 7.37, 10.16, 6.8);
      block(cuff, 'wenBrocade', 0, -8.71, -1, 7.5, 4.61, 7.17);
    }
  }
}
function sword(p, tip, directionUnit) {
  const along = norm(directionUnit);
  const at = (len) => plus(tip, times(along, len));
  const length = 33;
  beam(p, 'sealLow', at(-8.23), at(5.12), 2.25, 2.21);
  for (const k of [-7.04, -3, 3.42]) banded(p, at(-8.23), at(5.12), 'trimGold', 2.61, 1.09, (8.23 + k) / 13.35);
  beam(p, 'oldGold', at(4.19), at(6.52), 8.19, 3.22);
  beam(p, 'trimGold', at(4.12), at(5.16), 9.27, 3.46);
  beam(p, 'bladeBlue', at(6.13), at(length), 3.04, 1.62);
  beam(p, 'blade', at(6.9), at(length + 1.47), 1.85, 1.83);
  beam(p, 'backSteel', at(7.83), at(length - 2.71), 0.72, 2.03);
  beam(p, 'ivoryLight', at(length + 0.36), at(length + 2.99), 1, 1.01);
  block(p, 'oldGold', ...at(-8.72), 3.09, 3.1, 3.1, 0, 0, 45);
  {
    block(p, 'jadeStone', ...at(-8.72), 3.25, 2.4, 3.28, 0, 0, 45);
    const pend = at(-9.46);
    hanging(p, ...pend, -7, 8.5, 'goldDark', 'sealRed', 'gold');
  }
  named(joint(p, ...at(length + 3)), 'blade_tip');
}
const rest = [
  {
    twist: -13,
    turn: 14,
    pitch: 3,
    lean: -3,
    drop: 1.16,
    stride: 4.87,
    width: 0.6,
    right: [-12, 27.94, 7.86],
    left: [10.4, 35.12, 10.65],
    blade: [-0.27, -0.44, 0.92],
  },
  {
    twist: -15,
    turn: 15,
    pitch: 6,
    drop: 2.03,
    stride: 6,
    width: 1.6,
    right: [-12, 34.13, 12.52],
    left: [8.9, 44.17, 17.8],
  },
  {
    twist: 11,
    turn: -12,
    pitch: 0,
    drop: 0.79,
    stride: 2.43,
    width: 0.28,
    right: [-12, 34.16, 14.28],
    left: [12.06, 26.42, 6.77],
  },
];
function fighter(p, i, options = {}) {
  const pose = { turn: 0, tilt: 0, lean: 0, wind: 0, coil: 0, lift: 0, step: 0, ...rest[i], ...options };
  const at = pose.at || [0, 0, 0];
  const base = joint(p, ...at, pose.fall || 0, pose.yaw || 0, 0);
  named(base, 'stance');
  const body = joint(base, 0, 29 - pose.drop, 0, pose.pitch, pose.twist, pose.lean);
  named(body, 'body');
  const c = joint(body, 0, -29, 0);
  for (const s of sides) lower(base, i, s, pose);
  clothes(c, i, pose);
  const head = joint(c, 0, 48, 0, pose.tilt - pose.pitch * 0.67, pose.turn, -pose.lean * 0.55);
  named(head, 'head');
  hairAndFace(head, i, pose.wind);
  if (i !== 1) {
    const hair = joint(c, 0, 51.64, -6.38, 8 + pose.wind * 29, -3, 2);
    const len = i === 2 ? 26.6 : i === 0 ? 21 : 14;
    block(hair, figures[i].hair, 0, -len * 0.46, -1.33, 10.41, len, 3.32);
    for (const s of sides) {
      block(hair, figures[i].lock, s * 4.36, -len * 0.43, -1.87, 2.03, len, 2.8, 0, 0, 4 * s);
      block(hair, figures[i].hair, s * 2.78, -len * 0.94, -2.53, 3.53, len * 0.42, 2.74, 0, 0, 6 * s);
    }
    if (i === 2) {
      block(hair, 'berry', 0, -15.12, -1.91, 11.54, 2.38, 4.06);
      knot(joint(hair, 0, -14.61, -4.11, 0, 180), 0, 0, 0, 'jadeStone', 'trimGold', 3.67);
    }
  }
  named(joint(c, ...pose.right), 'grip_r');
  named(joint(c, ...pose.left), 'grip_l');
  hands(c, i, -1, pose.right, pose);
  hands(c, i, 1, pose.left, pose);
  if (i === 0) {
    const carried = joint(c, 0, 0, 0);
    named(carried, 'carried_sword');
    sword(carried, pose.right, pose.blade);
    {
      const stock = joint(c, 10.79, 29.53, 1.44, 65, -4, 0);
      block(stock, 'inkSilk', 0, -9, 0, 3.35, 32.6, 3.17);
      block(stock, 'blueGold', 0, 6.65, 0, 3.83, 2.03, 3.69);
      block(stock, 'oldGold', 0, -24.58, 0, 3.62, 1.89, 3.59);
      block(stock, 'sealLow', 0, -1.83, 0, 3.68, 2.9, 3.6);
    }
  }
}

function skeleton(index, pose, paint = false) {
  const r = root();
  fighter(r, index, pose);
  if (paint) {
    let seed = 0;
    for (const node of r.tree) {
      if (!node.size) continue;
      const material = pigments[node.mat];
      if (!material) throw Error('Unpainted ' + node.mat);
      node.faces = [];
      for (let axis = 0; axis < 3; axis++) {
        const w = node.size[axis === 0 ? 2 : 0],
          h = node.size[axis === 1 ? 2 : 1];
        for (const sign of sides) node.faces.push(textureFor(material, w, h, (axis + 1) * sign, seed % 7));
      }
      seed++;
    }
  }
  return r.tree;
}
module.exports = {
  skeleton,
  root,
  joint,
  point,
  rest,
  rad,
  sin,
  cos,
  mix,
  clamp,
  smooth,
  hold,
  norm,
  dot,
  minus,
  unit,
};
