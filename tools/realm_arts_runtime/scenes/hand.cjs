'use strict'
// 云中玉手：食指伸直按下，其余三指握起，拇指折进掌心。指尖落点在原点，指甲朝施法者（-z）。
const {PI, hash: H, clamp, range, rgb, basis, unit, cross, add, scaled, voxels} = require('./voxel.cjs')

const JADE = {moon: '#fffaf0', tone: ['#a6c4b5', '#b5d0c1', '#c5dccc', '#d9eadb'], crease: '#7fa392', nail: ['#e9dcb6', '#f5ecd0'], fold: '#a9c8b8', gold: '#f0c350', dark: '#8a5a1e'}
const plain = s => Object.assign(rgb(s), {plain: true})
const P = {moon: plain(JADE.moon), nail: JADE.nail.map(plain), gold: plain(JADE.gold), pale: plain('#ffdc7e'), dark: plain(JADE.dark), tone: JADE.tone.map(rgb), crease: rgb(JADE.crease), fold: rgb(JADE.fold)}

/** 连续的玉纹，一格 16 像素，八格一循环。 */
function vein() {
  const n = 128, out = new Float32Array(n * n)
  const g = (cx, cy, sx, sy, sd) => {
    const X = cx / sx, Y = cy / sy, i = Math.floor(X), j = Math.floor(Y), u = X - i, v = Y - j, a = u * u * (3 - 2 * u), b = v * v * (3 - 2 * v), w = n / sx, h = n / sy
    const q = (p, o) => H((i + p) % w, (j + o) % h, sd)
    return (q(0, 0) * (1 - a) + q(1, 0) * a) * (1 - b) + (q(0, 1) * (1 - a) + q(1, 1) * a) * b
  }
  for (let i = 0; i < n; i++) for (let j = 0; j < n; j++) {
    const f = g(i, j, 32, 32, 1) * .55 + g(i, j, 16, 16, 2) * .30 + g(i, j, 8, 8, 3) * .15, e = Math.abs(g(i, j, 64, 32, 5) * .6 + g(i, j, 16, 16, 6) * .4 - .5)
    let v = .86 + Math.floor(f * 7) / 7 * .17
    if (e < .022) v += .07
    v += (Math.floor(H(i, j, 8) * 3) - 1) * .010
    out[j * n + i] = Math.min(1, v)
  }
  return (p, q, c) => c.plain ? .93 + Math.floor(H(p >> 1 & 63, q >> 1 & 63, 3) * 4) / 3 * .07 : out[(q & 127) * n + (p & 127)]
}

const BONES = [[11.5, 3.75, 3.45], [9, 3.45, 3.1], [7.4, 3.2, 2.75]] // 长、半宽、半厚
// 各节朝施法者弯的角度：抬起时勾着，按下时伸直
const CURLED = [-14, 27, 62], PRESSED = [-4, 16, 40]
const KNUCKLES = [[0, 0, 3.6], [6.7, -.3, 3.5], [12.8, .9, 3.25], [18.1, 2.9, 2.75]], CX = 8.6

function loadHand(scene) {
  const V = .5, k = 8, tex = vein(), grain = (p, q, f, d, c) => tex(p, q, c)
  const tone = (x, y, z) => { const b = .5 + .28 * Math.sin(x * .42 + z * .31 + y * .2) + .22 * Math.sin(z * .55 - x * .3 + 1.7) + (H(Math.floor(x), Math.floor(y), Math.floor(z)) - .5) * .22; return P.tone[clamp(Math.floor(b * 4), 0, 3)] }
  const pr = (x, y, w, h) => Math.pow(Math.abs(x / w), 3.4) + Math.pow(Math.abs(y / h), 3.4)
  const bones = BONES.map(([len, W, T], n) => {
    const last = n === 2
    const size = s => {
      const u = clamp(s / len); let w = W * (1 - .10 * Math.sin(PI * u)), h = T * (1 - .08 * Math.sin(PI * u))
      if (last) { const e = Math.max(0, (s - len + 3.4) / 4.5), q = Math.sqrt(Math.max(0, 1 - e * e)); w *= .35 + .65 * q; h *= .30 + .70 * q }
      return [w, h]
    }
    const nail = (x, s) => last && s > len - 5.8 && s < len + .8 && Math.abs(x) < (s < len - 5.3 ? 1.1 : s < len - 4.8 ? 1.7 : 2.2)
    // 第一节上一道凸起的回纹金箍
    const band = (x, y, s, w) => {
      const r = Math.floor((s - 4.5) * 2)
      if (r < 0 || r > 8) return 0
      if (r === 0 || r === 8) return 2
      if (r === 1 || r === 7 || Math.abs(x) > w - .55) return 1
      return ['.######', '.#....#', '.#.##.#', '.#..#.#', '.####.#'][r - 2][Math.floor(Math.abs(x) * 2)] === '#' ? 2 : 1
    }
    const ends = [n > 0 ? 0 : -99, last ? -99 : len], lines = (s, at) => [-1.25, 0, 1.25].some(d => ends.some(j => Math.abs(s - j - d) < at))
    const inside = (x, y, s) => {
      const [w, h] = size(s), yy = last && y < 0 ? y / 1.16 : y
      if (n === 0 && s > 4.5 && s < 9 && band(x, y, s, w) === 2 && pr(x, yy, w + .5, h + .5) <= 1) return true
      if (s < 0) return pr(x, yy, w, h) + (s / (T * .72)) ** 2 <= 1
      if (!last && s > len) return pr(x, yy, w, h) + ((s - len) / (T * .72)) ** 2 <= 1
      if (nail(x, s)) { const top = T * (.80 - .10 * (x / 2.2) ** 2) - Math.max(0, s - len + 2) * .14; return y <= top && (y > top - .75 || pr(x, yy, w, h) <= 1) }
      if (last && s > len + .9) return false
      if (y > h * .80 && Math.abs(x) < w * .72 && lines(s, .26)) return false
      return pr(x, yy, w, h) <= 1
    }
    const paint = (x, y, s) => {
      const [w, h] = size(s)
      if (nail(x, s) && y > T * .36) return s < len - 4.3 && Math.abs(x) < 1.3 || s > len - .3 || x < -.9 && x > -1.6 && s < len - 1.5 ? P.moon : P.nail[x < .6 ? 1 : 0]
      if (last && y > T * .5 && s > len - 6.4 && Math.abs(x) < 2.8) return P.fold
      if (y > h * .56 && Math.abs(x) < w * .74 && lines(s, .26)) return P.crease
      if (n === 0 && s > 4.5 && s < 9) return band(x, y, s, w) === 2 ? H(x * 2 | 0, s * 2 | 0, y * 2 | 0) > .7 ? P.pale : P.gold : P.dark
      return tone(x, y, s)
    }
    const nx = Math.ceil(W * 2 / V) + 2, ny = Math.ceil(T * 2.4 / V) + 2, nz = Math.ceil((len + T * 2) / V)
    return scene.shape(voxels(scene.atlas, {unit: V, box: [-nx * V / 2, -ny * V / 2, -Math.ceil(T / V) * V], n: [nx, ny, nz], inside, paint, dark: 'stone', k, grain, cost: 12}))
  })

  const ell = (a, b, c, e) => Math.pow(Math.abs(a), e) + Math.pow(Math.abs(b), e) + Math.pow(Math.abs(c), e) <= 1
  const TX = z => -5.6 + Math.max(0, Math.floor((z - 8) / 2) * 2) * .30
  const thumb = (x, y, z) => ell((x - TX(z)) / 2.7, (y + 4.3) / 2.7, (z - 12) / 7.2, 3.2) ? 1 : ell((x + 2.6) / 5.7, (y + 6.6) / 2.5, (z - 6.2) / 2.5, 3.2) ? 2 : 0
  const tcut = (x, z) => x < -3.5 && [7.9, 8.9].some(c => Math.abs(z - c) < .26)
  const fan = (c, z) => CX + (c - CX) * (1 - Math.max(0, z) * .016), grooves = (x, z) => z > 1 && z < 13 && [3.4, 9.8, 15.5].some(c => Math.abs(x - fan(c, z)) < (z < 6 ? .55 : .3))
  const fist = scene.shape(voxels(scene.atlas, {
    unit: V, box: [-12, -12, -6], n: [76, 34, 58], dark: 'stone', k, grain, cost: 12,
    inside(x, y, z) {
      for (const [c, u, q] of KNUCKLES) {
        if (c === 0) continue
        if (ell((x - c) / q, (y - .1) / q, (z - u + .6) / (q * 1.05), 2.8)) return true
        if (y < 0 && y > -9 && ell((x - c) / (q * .93), 0, (z - u + .7) / (q * .86), 3.2)) return true
      }
      if (thumb(x, y, z)) return !(tcut(x, z) && !thumb(x - .5 * Math.sign(x + 5.7), y, z)) && !(tcut(x, z) && x < -8.1)
      if (z < 0) return false
      const half = x < CX ? 12.3 - Math.max(0, z - 5) * .14 : 12.2 - Math.max(0, z - 5) * .20, t = 3.4 - .5 * Math.abs((x - CX) / 12) ** 2
      const low = KNUCKLES.reduce((m, [c, u]) => m + u * Math.max(0, 1 - Math.abs(x - c) / 7), 0)
      if (y > t - 1.1 && grooves(x, z)) return false
      return z > low - .2 && Math.pow(Math.abs((x - CX) / half), 6) + Math.pow(Math.abs(y / t), 4) <= 1
    },
    paint(x, y, z) {
      if (x < -3.9 && thumb(x, y, z)) return tcut(x, z) && x < -7.4 ? P.crease : tone(x, y, z)
      for (const [c, u] of KNUCKLES) { const d = Math.abs(x - fan(c, z)); if (y > 2 && z > u + 2.2 && d < .5) return P.tone[3]; if (y > 2 && z > u + 2.2 && d < 1.3) return P.tone[2] }
      return y > 1.2 && grooves(x, z) ? P.crease : tone(x, y, z)
    },
  }))

  const ends = angles => angles.reduce((end, a, i) => add(end, scaled([0, -Math.cos(a * PI / 180), -Math.sin(a * PI / 180)], BONES[i][0])), [0, 0, 0])
  const press = ends(PRESSED), root = [0, 2.1 - press[1], 1.2 - press[2]]
  const palm = basis([1, 0, 0], unit([0, .07, -1]), unit([0, 1, .07]), root)
  const STEPS = 5
  const poses = range(STEPS).map(i => {
    let at = root
    return scene.model([...BONES.map(([len], n) => {
      const a = (CURLED[n] + (PRESSED[n] - CURLED[n]) * i / (STEPS - 1)) * PI / 180, z = [0, -Math.cos(a), -Math.sin(a)], x = [-1, 0, 0], m = basis(x, cross(z, x), z, at)
      at = add(at, scaled(z, len))
      return [bones[n], m]
    }), [fist, palm]])
  })
  return {clip: scene.clip(poses, true), last: STEPS - 1, root}
}
module.exports = {loadHand}
