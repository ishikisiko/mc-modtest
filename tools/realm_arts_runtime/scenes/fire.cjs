'use strict'
// 火：一丛火舌烧八帧一循环。火帘按一段弧合成一个模型，方块边长四分之一格。
const {PI, TAU, hash: H, mix, clamp, range, rgb, voxels} = require('./voxel.cjs')

const RAMP = ['#fff8d8', '#ffe98a', '#ffcb4d', '#ffa436', '#fb7d24', '#ec541d', '#cc331c', '#98221f'].map(rgb)
const FRAMES = 8, V = .25, tri = v => Math.abs(((v % 1) + 1) % 1 - .5) * 2, loop = v => ((v % 1) + 1) % 1

/** 一根火舌。x0、z0 为根部，angle 为朝外的方向。返回判定与上色函数，phase 取 0 到 1。 */
function tongue(x0, z0, angle, tall0, wide, shift, seed, phase) {
  const ph = H(seed) * TAU, tw = H(seed, 5) > .5 ? 1 : -1, c = Math.cos(angle), s0 = Math.sin(angle), turn = phase * TAU
  const tall = tall0 * (1 + .06 * Math.sin(turn + ph))
  const bx = s => (Math.sin(s * 3.6 + ph - turn) * .55 * s + tw * .75 * s * s * s) * (.5 + wide * .42), bz = s => Math.cos(s * 3.1 + ph * 1.7 - turn) * .35 * s * (.5 + wide * .3)
  const pr = s => s < 0 ? .80 : s > 1 ? 0 : s < .16 ? .80 + s * 1.25 : Math.pow(1 - (s - .16) / .84, 1.05)
  // 两侧的小火苗从根部往上窜，窜到头就缩没
  const limbs = [[-1, 6], [1, 8]].map(([e, k]) => { const life = loop(phase + H(seed, k)); return [e, .10 + life * .50, (.26 + H(seed, k + 1) * .14) * Math.sin(Math.max(.08, life) * PI)] })
  const spark = loop(phase + H(seed, 11)), lift = 1.03 + spark * .26
  const local = (x, z) => { x -= x0; z -= z0; return [x * c - z * s0, x * s0 + z * c] }
  return {
    tall,
    solid(X, y, Z) {
      const [x, z] = local(X, Z)
      if (Math.abs(x) > wide * 2.6 + 1 || Math.abs(z) > wide * 1.6 + 1) return false
      const s = y / tall
      if (s <= 1) { const w = wide * pr(s), dx = Math.abs(x - bx(Math.max(0, s))), dz = Math.abs(z - bz(Math.max(0, s))); if (Math.pow(dx / w, 1.5) + Math.pow(dz / (w * .78), 1.5) <= 1) return true }
      for (const [e, a, l] of limbs) { const u = (s - a) / l; if (u < 0 || u > 1) continue; const m = bx(a) + e * wide * (.62 + .55 * Math.sin(u * 1.7)), w = wide * .40 * Math.pow(1 - u, .9); if (Math.abs(x - m) / w + Math.abs(z - bz(s)) / (w * .9) < 1) return true }
      const q = s - lift, r = .075 * (1 - spark * .7)
      if (tall0 > 4 && q > 0 && q < r) { const w = wide * .15 * (1 - spark * .6) * (1 - Math.abs(q / r - .35) / .65); return Math.abs(x - bx(1) - tw * spark * .4) + Math.abs(z - bz(1)) < w }
      return false
    },
    color(X, y, Z) {
      const [x, z] = local(X, Z), s = y / tall
      if (s > 1.02) return s > lift + .05 ? RAMP[6] : RAMP[4]
      const at = clamp(s), d = (x - bx(at)) / wide + (z - bz(at)) / wide * .6, l = tri(d * 1.15 + ph) * .17 + tri(d * 2.6 + ph * 2 + s * .8 - phase) * .035
      return RAMP[clamp(Math.floor((s * 1.02 + l - .10 + shift) * 7.6), 0, 7)]
    },
  }
}

/** 一段弧上的火：rows 为 [半径, 根数, 最矮, 最高, 半宽, 色偏]，half 为半张角。模型以圆心为原点、朝 +z。 */
function arc(scene, {rows, half, seed, far}) {
  const list = rows.flatMap(([r, n, lo, hi, w, shift], k) => range(n).map(i => {
    const id = seed * 31 + k * 9 + i, a = mix(-half, half, (i + .5 + (H(id, 1) - .5) * .5) / n), d = r + (H(id, 3) - .5) * .8
    return [Math.sin(a) * d, Math.cos(a) * d, a, mix(lo, hi, H(id, 7)), w * (.85 + H(id, 2) * .4), shift, id]
  }))
  return burn(scene, list, far)
}

function burn(scene, list) {
  const pad = Math.max(...list.map(t => t[4])) * 1.5 + 1
  const lo = [Math.min(...list.map(t => t[0])) - pad, Math.min(...list.map(t => t[1])) - pad], hi = [Math.max(...list.map(t => t[0])) + pad, Math.max(...list.map(t => t[1])) + pad], top = Math.max(...list.map(t => t[3])) * 1.42
  const snap = v => Math.floor(v / V) * V
  return scene.clip(range(FRAMES).map(f => {
    const tongues = list.map(t => tongue(...t, f / FRAMES))
    // 根部埋进地面一格多，坡地上不会悬空
    return scene.model([[scene.shape(voxels(scene.atlas, {
      unit: V, box: [snap(lo[0]), -1.25, snap(lo[1])], n: [Math.ceil((hi[0] - lo[0]) / V) + 1, Math.ceil((top + 1.25) / V), Math.ceil((hi[1] - lo[1]) / V) + 1],
      inside: (x, y, z) => tongues.some(t => t.solid(x, y, z)),
      paint: (x, y, z) => tongues.find(t => t.solid(x, y, z)).color(x, Math.max(0, y), z),
      kind: 'bright', light: 'glow', cost: 34, skip: [3],
    }))]])
  }))
}

module.exports = {burn, arc, RAMP, FRAMES}
