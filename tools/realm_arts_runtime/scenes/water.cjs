'use strict'
// 天河、剑坠出处带下的水柱、外圈的浪，还有开场的金丹。
const {TAU, hash: H, range, clamp, rgb, voxels} = require('./voxel.cjs')

const WIDE = 8.6, V = .25, LOOP = 32, W = TAU / LOOP
const PATH = z => Math.sin((z - 17) * .095) * 8.0 - .5, TOP = z => 19.4 + Math.sin(z * .26) * .7

/** 天河切成一格长的段，三十二段一循环。各段沿河道移动，水纹就顺着流向走。 */
function river(scene) {
  const edge = (x, z) => 1 + .035 * Math.sin(z * 7 * W) + .03 * Math.sin(z * 15 * W + (x > 0 ? 1 : 0))
  const inside = (x, y, z) => {
    const d = x / WIDE, a = Math.abs(d), h = a > .84 ? .5 - Math.abs(a - .93) * 3 : 0
    return a < edge(x, z) && y < h && y > h - 1.9 + a * a * 1.1 + .25 * Math.sin(d * 9 + Math.sin(z * W) * 1.3)
  }
  const paint = (x, y, z) => {
    const d = x / WIDE, a = Math.abs(d), rim = .90 - .05 * Math.sin(z * 5 * W) - .04 * Math.sin(z * 11 * W + (x > 0 ? 2 : 0))
    const f = Math.sin(d * 9 + Math.sin(z * W) * 1.3) * .9 + Math.sin(d * 21 - z * W + 1.3 * Math.sin(z * W + d * 3)) * .62 + Math.sin(d * 37 + z * W) * .30
    if (a > rim) return a > rim + .045 ? '#f4faff' : '#cfe6fb'
    if (H(Math.floor(x / V), Math.floor(z / V), 4) > .9935) return '#ffffff'
    return f > 1.35 ? '#e6f3ff' : f > .95 ? '#a9d2f7' : f > .35 ? '#6fabec' : f > -.45 ? '#4584d8' : f > -1.05 ? '#2f66bd' : '#24509c'
  }
  return range(LOOP).map(i => {
    const shape = voxels(scene.atlas, {
      unit: V, box: [-9.5, -2.5, 0], n: [76, 13, 4], kind: 'bright', light: 'sky', cost: 18,
      inside: (x, y, z) => inside(x, y, z + i), paint: (x, y, z) => paint(x, y, z + i),
    })
    // 段与段相接的整片断面看不到，只留露出台阶的那些
    shape.quads = shape.quads.filter(q => q.f < 4 || q.d !== (q.f === 4 ? 4 : 0))
    return scene.still(scene.shape(shape))
  })
}

/** 剑从河底坠出处带下的水柱，顶在原点，向下收尖。 */
function spout(scene, seed) {
  const l = 4.6, r = y => 1.15 * (1 - y / l) ** 1.5 + .16
  return scene.still(scene.shape(voxels(scene.atlas, {
    unit: V, box: [-1.5, -l, -1.5], n: [12, Math.ceil(l / V), 12], kind: 'bright', light: 'sky', cost: 14, skip: [2],
    inside: (x, y, z) => x * x + z * z < (r(-y) * (.88 + .24 * H(Math.floor(x / V), Math.floor(z / V), seed))) ** 2,
    paint: (x, y, z) => -y / l > .75 ? '#eef7ff' : H(Math.floor(x / V), Math.floor(z / V), seed) > .5 ? '#a9d2f7' : '#6fabec',
  })))
}

/** 一段卷起的浪，朝 +z 翻。 */
function crest(scene, seed) {
  const wide = 2.1, tall = 2.5
  return scene.still(scene.shape(voxels(scene.atlas, {
    unit: V, box: [-wide - .25, -.75, -2], n: [18, 15, 16], kind: 'soft', light: 'sky', cost: 14, skip: [3],
    inside(x, y, z) {
      const a = Math.abs(x) / wide, top = tall * (1 - a * a * .55) * (.9 + .1 * Math.sin(x * 3 + seed)), s = y / top
      if (s > 1 || a > 1) return false
      const lean = s * s * 1.5 - .6
      return Math.abs(z - lean) < (1 - Math.max(0, s)) * .9 + .28 || s > .72 && z > lean && z < lean + .9 && s < .98 - (z - lean) * .18
    },
    paint(x, y, z) {
      const s = y / tall
      return s > .76 ? H(Math.floor(x / V), Math.floor(z / V), seed) > .25 ? '#f4faff' : '#cfe6fb' : z > 0 && s > .5 ? '#a9d2f7' : Math.floor((y + x * .5 + z * .4) * 3) % 3 === 0 ? '#6fabec' : s > .35 ? '#4584d8' : '#2f66bd'
    },
  })))
}

/** 金丹：外壳两道云纹，芯子发亮。 */
function pill(scene) {
  const U = .0625, r = .36
  return scene.still(scene.shape(voxels(scene.atlas, {
    unit: U, box: [-.5, -.5, -.5], n: [16, 16, 16], kind: 'bright', light: 'glow', cost: 8,
    inside: (x, y, z) => x * x + y * y + z * z < r * r,
    paint(x, y, z) { const a = Math.atan2(x, z) / TAU, s = ((a * 2 + y * 2.1) % 1 + 1) % 1; return s < .16 ? '#fff8d8' : s < .30 ? '#ffe28a' : s < .42 ? '#b4741c' : y > .1 ? '#f8c64c' : '#e2a233' },
  })))
}

/** 下坠时拖在剑后的几道亮线。 */
function streaks(scene) {
  const patch = scene.atlas.put(1, 8, Uint8Array.from(range(8).flatMap(i => [214, 234, 255, Math.round(170 * (1 - i / 8))])))
  const quads = range(7).flatMap(i => {
    const x = (H(i, 1) - .5) * 1.3, z = (H(i, 2) - .5) * 1.3, y = 7 + H(i, 5) * 2.4, l = 2 + H(i, 3) * 3.4, w = .035
    return [[w, 0], [0, w]].map(([a, b]) => ({p: [[x - a, y, z - b], [x + a, y, z + b], [x + a, y + l, z + b], [x - a, y + l, z - b]], uv: [[0, 0], [1, 0], [1, 8], [0, 8]]}))
  })
  return scene.still(scene.shape({kind: 'glow', patch, double: true, quads}))
}

module.exports = {river, spout, crest, pill, streaks, PATH, TOP, WIDE, LOOP}
