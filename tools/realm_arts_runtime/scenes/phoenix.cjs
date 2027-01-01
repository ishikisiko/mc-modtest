'use strict'
// 火鸟。头朝 +z，翅根在原点附近。翅膀按抬起的幅度存九个姿势，播放时在相邻姿势之间过渡。
const {PI, hash: H, mix, clamp, range, rgb, IDENTITY, add, scaled, unit, along, chain, size, voxels} = require('./voxel.cjs')

const FLAPS = range(9).map(i => -.18 + i * .12)

function loadPhoenix(scene) {
  const made = new Map()
  /** 一片羽毛，厚一格体素。同样长短配色的只做一次。 */
  const feather = (len, wide, pal, V = .25, eye = false) => {
    len = Math.round(len * 4) / 4
    const key = [len, wide.toFixed(2), pal, V, eye].join('|')
    if (made.has(key)) return made.get(key)
    const colors = pal.map(rgb), n = Math.ceil(len / V), w = Math.ceil(wide / V / 2) + 1
    const s = scene.shape(voxels(scene.atlas, {
      unit: V, box: [-w * V, -V / 2, 0], n: [w * 2, 1, n], kind: 'bright', light: 'glow', cost: 16,
      inside(x, y, z) {
        const s = z / len, a = Math.abs(x) / (wide / 2)
        if (s > 1) return false
        const k = s < .12 ? .35 + s * 4 : s < .70 ? .88 + .12 * Math.sin(s * 4) : Math.pow(Math.max(0, 1 - ((s - .70) / .30) ** 2), .62)
        return a < k + .02 && !(a > .66 && s > .25 && Math.floor(z / V + Math.abs(x) / V) % 6 === 0)
      },
      paint(x, y, z) {
        const s = z / len, a = Math.abs(x) / (wide / 2)
        if (eye) { const d = Math.hypot(x / (wide * .5), (z - len * .70) / (wide * .66)); if (d < .34) return '#6d0f1c'; if (d < .60) return '#ffe894'; if (d < .90) return '#d8401f' }
        const q = s * (colors.length - 1) * 1.04 + (a > .62 ? .55 : 0) - (a < V / wide * 1.05 ? 1.15 : 0), c = colors[clamp(Math.floor(q + .1), 0, colors.length - 1)]
        return c.map(v => v * (x < 0 ? 1 : .90) * (Math.floor(z / V + Math.abs(x) / V) % 3 === 0 ? .95 : 1))
      },
    }))
    made.set(key, s)
    return s
  }
  const block = o => scene.shape(voxels(scene.atlas, {kind: 'bright', light: 'glow', cost: 16, ...o}))

  const A = ['#ffe07a', '#ffb848', '#fb8a2c', '#ea5a1e', '#c5321d', '#8c1f20'], B = ['#ffe894', '#ffc549', '#ff9c34', '#f4711f', '#dd4a1c'], D = ['#fff0b0', '#ffd768', '#ffb040', '#fb8a2c'], E = ['#fffbe2', '#fff0b0', '#ffd768', '#ffb848']
  const ROWS = [[17, .04, 1, 5.2, 8.8, 1.55, -.40, A], [15, .03, .97, 3.5, 4.9, 1.45, .00, B], [15, .02, .95, 2.0, 2.7, 1.25, .32, D], [17, .02, .97, 1.1, 1.4, .95, .58, E]]
  const arms = [[.62, .50, 3.9], [.50, .38, 4.9], [.38, .12, 5.6]].map(([r0, r1, len]) => [len, block({
    unit: .25, box: [-1, -1, 0], n: [8, 8, Math.ceil(len / .25) + 1],
    inside: (x, y, z) => { const q = mix(r0, r1, clamp(z / len)); return Math.abs(x) ** 2.4 + Math.abs(y) ** 2.4 <= q ** 2.4 },
    paint: (x, y, z) => y < -.1 ? '#ffc44c' : Math.floor(z / .25 + Math.abs(x) * 4) % 4 === 0 ? '#ffe07a' : '#fff6cf',
  })])
  const wings = flap => [-1, 1].flatMap(s => {
    const bone = [[1.1, .9, 1.5], [4.6, 1.7 + flap * 2, 2.5], [8.8, 2.4 + flap * 5, 2.4], [13.2, 2.6 + flap * 7.6, .7]]
    const at = f => { const x = f * 3, i = Math.min(2, Math.floor(x)), u = x - i; return [0, 1, 2].map(k => mix(bone[i][k], bone[i + 1][k], u)) }
    const quills = ROWS.flatMap(([n, lo, hi, a, b, w, lift, pal], row) => range(n).map(i => {
      const f = mix(lo, hi, i / (n - 1)), q = at(f), sp = Math.pow(clamp((f - .34) / .66), 1.2) * [1.36, 1.12, .98, .9][row], len = mix(a, b, row ? f : Math.sin(clamp(f * 1.06) * PI * .60))
      return [feather(len, w, pal), along([q[0] * s, q[1] + lift + (i % 2) * .10 + i * .008, q[2]], [Math.sin(sp) * s, -.10 + flap * .5 * Math.sin(sp), -Math.cos(sp)], [-flap * .5 * s, 1, 0])]
    }))
    const limbs = arms.map(([len, shape], i) => {
      const a = [bone[i][0] * s, bone[i][1] + .30, bone[i][2] + .1], b = [bone[i + 1][0] * s, bone[i + 1][1] + .30, bone[i + 1][2] + .1], d = add(b, scaled(a, -1))
      return [shape, chain(along(a, d, [0, 1, 0]), size(1, 1, Math.hypot(...d) / len))]
    })
    return [...quills, ...limbs]
  })

  const body = []
  const part = (shape, m = IDENTITY) => body.push([shape, m])
  // 身体：覆羽一排压一排
  const bd = [[-3.8, .35, .45], [-2, .95, .95], [0, 1.5, 1.45], [1.7, 1.45, 1.45], [2.9, 1.10, 1.15], [3.6, .9, .9]]
  const girth = z => { for (let i = 1; i < bd.length; i++) if (z <= bd[i][0]) { const u = (z - bd[i - 1][0]) / (bd[i][0] - bd[i - 1][0]); return [mix(bd[i - 1][1], bd[i][1], u), mix(bd[i - 1][2], bd[i][2], u)] } return [.01, .01] }
  part(block({
    unit: .25, box: [-2, -2, -4], n: [16, 16, 32],
    inside: (x, y, z) => { const [a, b] = girth(z); return z > -3.8 && z < 3.6 && Math.pow(Math.abs(x / a), 2.4) + Math.pow(Math.abs(y / b), 2.4) <= 1 },
    paint: (x, y, z) => ['#ffe894', '#ffcf5c', '#ffae3e', '#fb8a2c', '#ea5a1e'][clamp((y > .9 ? 3 : y > .2 ? 2 : y > -.6 ? 1 : 0) + ((Math.round(z / .25) + Math.round(Math.abs(x) / .25) * 2) % 5 < 1 && (Math.round(z / .25) + Math.round(Math.abs(x) / .25) * 2) % 5 > -1 ? 1 : 0), 0, 4)],
  }))
  // 颈：弯起来再朝前
  const nk = [[0, .1, 2.3, 1.12], [0, .75, 3.2, .90], [0, 1.75, 3.75, .70], [0, 2.75, 4.0, .60], [0, 3.45, 4.45, .62], [0, 3.75, 5.2, .70]]
  const near = (x, y, z) => { let m = 9, t = 0; for (let i = 0; i < nk.length - 1; i++) { const a = nk[i], b = nk[i + 1], d = [0, 1, 2].map(k => b[k] - a[k]), u = clamp(((x - a[0]) * d[0] + (y - a[1]) * d[1] + (z - a[2]) * d[2]) / (d[0] ** 2 + d[1] ** 2 + d[2] ** 2)), q = Math.hypot(x - a[0] - d[0] * u, y - a[1] - d[1] * u, z - a[2] - d[2] * u) / mix(a[3], b[3], u); if (q < m) { m = q; t = i + u } } return [m, t] }
  const K = .1875
  part(block({
    unit: K, box: [-1.5, -1.1, 1.6], n: [16, 30, 24], inside: (x, y, z) => near(x, y, z)[0] <= 1,
    paint(x, y, z) {
      const t = near(x, y, z)[1], a = nk[Math.min(4, Math.floor(t))], c = t - Math.floor(t), b = nk[Math.min(5, Math.floor(t) + 1)], k = (y - mix(a[1], b[1], c)) * .5 - (z - mix(a[2], b[2], c)) - (t - 2.5) * .05
      const tick = (Math.round(y / K) + Math.abs(Math.round(x / K - .5) + .5) * 2 + Math.round(z / K)) % 6 < 1 ? 1 : 0
      return ['#ffe894', '#ffd35c', '#ffb840', '#ff9c34', '#f4781f', '#dd4a1c'][clamp((k > .42 ? 4 : k > .15 ? 3 : k > -.15 ? 2 : k > -.48 ? 1 : 0) + tick, 0, 5)]
    },
  }))
  // 头：额前隆起，眼窝一圈深红，眼尾上挑，喙带钩
  const hy = 3.95, hz = 5.45
  part(block({
    unit: .125, box: [-.875, hy - 1.25, hz - 1.5], n: [14, 20, 24],
    inside: (x, y, z) => { const u = (z - hz) / 1.15, v = (y - hy - .06 * u) / (.80 - .16 * Math.max(0, u)), w = x / (.72 - .20 * Math.max(0, u)); return Math.pow(Math.abs(u), 2.4) + Math.pow(Math.abs(v), 2.4) + Math.pow(Math.abs(w), 2.4) <= 1 },
    paint(x, y, z) {
      const e = z - (hz + .28), g = y - (hy + .08) + e * .34
      if (Math.abs(x) > .38) {
        const d = (Math.abs(e) / .50) ** 1.4 + (Math.abs(g) / .27) ** 1.4
        if (d < .42) return '#2a0a10'
        if (d < .95) return g > -.02 ? '#fff6cf' : '#ffc549'
        if (d < 1.5 || e < -.3 && e > -1.05 && Math.abs(g - .05) < .07) return '#6d0f1c'
      }
      return z > hz + .85 ? '#f2b23c' : y > hy + .50 ? '#f0611f' : y > hy + .34 ? '#ff9c34' : y < hy - .3 ? '#ffe894' : '#ffd35c'
    },
  }))
  const beak = (z, s = (z - hz - .85) / 1.45) => [s, hy - .02 - .62 * s * s * s - .10 * s]
  part(block({
    unit: .125, box: [-.5, hy - 1.4, hz + .75], n: [8, 18, 14],
    inside: (x, y, z) => { const [s, c] = beak(z); return s >= 0 && s <= 1 && Math.abs(x) < .34 * (1 - s * .85) && Math.abs(y - c) < .36 * (1 - s * .80) },
    paint: (x, y, z) => { const [s, c] = beak(z); return Math.abs(y - c + .08) < .07 && s < .75 ? '#7a3f12' : y > c + .1 ? '#f6c04a' : '#c9851f' },
  }))
  const quill = (at, dir, up, len, wide, pal, V, eye) => part(feather(len, wide, pal, V, eye), along(at, dir, up))
  for (const l of [-2, -1, 0, 1, 2]) quill([l * .16, hy + .62, hz - .35], [l * .24, 1 - .10 * Math.abs(l), -.62 - .12 * Math.abs(l)], [0, .6, 1], 3.3 - Math.abs(l) * .45, .80, ['#fff6cf', '#ffd35c', '#ff9c34', '#e0431c', '#b32a1e'], .1875)
  for (const k of range(4)) for (const m of [-1, 0, 1]) { const q = nk[4 - k]; quill([m * .34, q[1] + .1, q[2] - q[3] * .75], [m * .30, -.35 + k * .05, -1], [0, 1, -.3], 1.5 + k * .25, .80, ['#fffbe2', '#ffe07a', '#ffae3e', '#f0611f'], .1875) }
  for (const i of range(9)) { const l = (i - 4) / 4; quill([l * .5, .35 - .1 * Math.abs(l), -2.9], [l * .75, -.08, -1], [0, 1, 0], 3.8 - Math.abs(l) * .7, 1.1, B) }
  // 长尾，末端带眼纹
  const tails = phase => range(7).flatMap(i => {
    const l = i - 3, seg = i % 2 ? [4.4, 4.6] : [4.6, 5.0, 5.6]; let q = [l * .24, .2 + (3 - Math.abs(l)) * .07, -3.1]
    return seg.map((n, k) => {
      const sway = Math.sin(phase * PI * 2 - k * 1.1 + i * .7) * (.04 + k * .05)
      const d = unit([l * (.06 + .045 * k) + Math.sin(i * 1.9 + k * 1.5) * .09 + sway, [-.16, -.24, .02][k] + Math.sin(i * 1.3 + k * 1.7) * .10 - Math.abs(l) * .03 + sway * .6, -1]), last = k === seg.length - 1
      const out = [feather(n + .5, [1.1, 1.4, 2.6][k], k === 0 ? ['#fff0b0', '#ffd35c', '#ffb040'] : k === 1 ? ['#ffe07a', '#ffae3e', '#f4781f'] : ['#ffb040', '#f0611f', '#c5321d'], .25, last), along(q, d, [0, 1, 0])]
      q = add(q, scaled(d, n))
      return out
    })
  })
  const clip = scene.clip(FLAPS.map((flap, i) => scene.model([...wings(flap), ...body, ...tails(i / (FLAPS.length - 1))])), true)
  /** 翅膀抬到 flap 时对应的帧。 */
  return {clip, frame: flap => clamp((flap - FLAPS[0]) / (FLAPS.at(-1) - FLAPS[0])) * (FLAPS.length - 1)}
}
module.exports = {loadPhoenix}
