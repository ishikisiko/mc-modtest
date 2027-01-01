'use strict'
// 方块云、半空炸开的云环、贴地的尘团。
const {hash: H, range, mix, voxels} = require('./voxel.cjs')

/** 一团平底云，由几个扁球拼成，方块边长一格。 */
function bank(scene, seed, {wide = 9, deep = 7, tall = 3.4, puffs = 5} = {}) {
  const list = range(puffs).map(i => { const a = i * 2.4 + seed, r = i ? .55 + H(seed, i) * .3 : 0; return [Math.sin(a) * r * wide, H(seed, i, 2) * 1.2 - .4, Math.cos(a) * r * deep, mix(.42, .66, H(seed, i, 3)) * wide, mix(.6, 1, H(seed, i, 4)) * tall, mix(.42, .66, H(seed, i, 5)) * deep] })
  const nx = Math.ceil(wide * 1.5), nz = Math.ceil(deep * 1.5)
  return scene.still(scene.shape(voxels(scene.atlas, {
    unit: 1, box: [-nx, -2, -nz], n: [nx * 2, 9, nz * 2], kind: 'soft', light: 'sky', k: 2, cost: 9,
    inside: (x, y, z) => y > -1.2 && list.some(([a, b, c, r, h, d]) => ((x - a) / r) ** 2 + ((y - b) / h) ** 2 + ((z - c) / d) ** 2 <= 1),
    paint: () => '#ffffff',
  })))
}

/** 小团，方块边长 U。tones 从暗到亮，越靠上越亮。 */
function puff(scene, seed, tones, r = 1.7, U = .5) {
  const list = range(6).map(i => { const a = i * 2.4 + seed, d = i ? r * mix(.45, .75, H(seed, i, 4)) : 0; return [Math.sin(a) * d, i ? H(seed, i) * r * .7 - r * .1 : r * .2, Math.cos(a) * d, r * mix(.34, .62, H(seed, i, 2))] })
  const n = Math.ceil(r * 1.6 / U) * 2
  return scene.still(scene.shape(voxels(scene.atlas, {
    unit: U, box: [-n * U / 2, -r, -n * U / 2], n: [n, Math.ceil(r * 2.6 / U), n], kind: 'soft', light: 'sky', k: 2, cost: 8,
    inside: (x, y, z) => list.some(([a, b, c, q]) => (x - a) ** 2 + (y - b) ** 2 + (z - c) ** 2 <= q * q),
    paint: (x, y, z) => tones[Math.max(0, Math.min(tones.length - 1, Math.floor(((y / r + .6) / 1.7 + (H(Math.floor(x / U), Math.floor(y / U), Math.floor(z / U) + seed) - .5) * .5) * tones.length)))],
  })))
}
module.exports = {bank, puff}
