'use strict'
// 铺在地面上的纹样：剑阵、剑孔、指痕、焦土。一格 8 或 16 像素，图的上边朝前方。
const {PI, TAU, hash: H, mix, clamp, range, rgb} = require('./voxel.cjs')

/** 逐像素作画。paint(x, y) 返回 [r,g,b,a]、颜色字符串或空。 */
function sheet(atlas, w, h, paint) {
  const px = new Uint8Array(w * h * 4)
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
    const c = paint(i, j)
    if (c) px.set((typeof c === 'string' ? [...rgb(c), 255] : c).map(v => Math.round(v)), (j * w + i) * 4)
  }
  return atlas.put(w, h, px)
}

/** 剑阵：外圈回纹，中圈先天八卦，内里星图，北斗居中。分三圈输出，供由内向外点亮；lines 只含亮纹。 */
function swordSeal(atlas) {
  const P = 1 / 8, N = 198, C = new Array(N * N).fill(null)
  const put = (i, j, c, a = 255) => { if (i >= 0 && j >= 0 && i < N && j < N) C[j * N + i] = [...rgb(c), a] }
  const gua = [[1, 1, 1], [0, 1, 1], [0, 1, 0], [0, 0, 1], [0, 0, 0], [1, 0, 0], [1, 0, 1], [1, 1, 0]], KEY = ['#######.', '#.....#.', '#.###.#.', '#.#...#.', '#.#####.', '#.......'], W = '#eaf4ff', B = '#8dbcf5', M = '#4f7fc9'
  for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
    const u = (i + .5 - N / 2) * P, v = (j + .5 - N / 2) * P, r = Math.hypot(u, v)
    if (r > 12.25) continue
    const th = Math.atan2(u, -v), n = H(i >> 2, j >> 2, 7)
    put(i, j, r < 7.5 ? n > .6 ? '#182c58' : '#142650' : r < 10.95 ? n > .6 ? '#1d3566' : '#1a305e' : '#15284f', r > 12.1 ? 150 : 222)
    const ring = (q, w, c) => { if (Math.abs(r - q) < w) put(i, j, c) }
    ring(12.06, .125, W); ring(10.86, .10, B); ring(7.86, .07, B); ring(7.62, .125, W); ring(7.4, .05, M)
    if (r > 10.99 && r < 11.89) { const q = Math.floor((11.89 - r) / .15), c = Math.floor(((th / TAU + 1) % 1) * 44 * 8) % 8; if (KEY[Math.min(5, q)][c] === '#') put(i, j, B) }
    if (r > 7.9 && r < 10.72) {
      const k = Math.round(th / TAU * 8), a = th - k * TAU / 8, t = Math.sin(a) * r, y = (Math.cos(a) * r - 8.25) / .76, b = Math.floor(y), f = y - b
      if (b >= 0 && b < 3 && f < .62 && Math.abs(t) < 1.42 && (gua[(k + 8) % 8][b] || Math.abs(t) > .24)) put(i, j, f < .14 ? M : f > .46 ? W : '#cfe4ff')
      const a2 = th - (Math.floor(th / TAU * 8) + .5) * TAU / 8, t2 = Math.abs(Math.sin(a2) * r), d2 = Math.abs(Math.cos(a2) * r - 9.3)
      if (t2 * d2 < .022 && t2 + d2 < .62) put(i, j, t2 + d2 < .2 ? W : B)
    }
  }
  const spot = ([a, b]) => [Math.round(a / P + N / 2), Math.round(b / P + N / 2)]
  const line = (p, q, c) => { const a = spot(p), b = spot(q), n = Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])); for (let k = 0; k <= n; k++) put(Math.round(mix(a[0], b[0], k / n)), Math.round(mix(a[1], b[1], k / n)), c) }
  const star = (p, s) => { const [i, j] = spot(p); for (let x = -s; x <= s; x++) for (let y = -s; y <= s; y++) { const d = Math.abs(x) + Math.abs(y); if (Math.abs(x * y) <= (s > 2 ? 1 : 0) && d <= s) put(i + x, j + y, d <= s * .5 ? '#ffffff' : B) } }
  for (const k of range(110)) { const a = H(k) * TAU, r = Math.sqrt(H(k, 3)) * 7.2, [i, j] = spot([Math.sin(a) * r, Math.cos(a) * r]); put(i, j, H(k, 5) > .6 ? '#cfe4ff' : '#5f8fd6') }
  const dipper = [[-3.5, -1.5], [-2.1, -2.0], [-.9, -1.4], [.3, -.8], [.5, .8], [2.5, 1.0], [2.8, -.6]]
  for (let k = 1; k < 7; k++) line(dipper[k - 1], dipper[k], B)
  line(dipper[6], dipper[3], B); dipper.forEach((s, k) => star(s, k === 3 ? 3 : 4))
  for (const s of [[[-1.9, -5.9], [-.6, -4.9], [.9, -5.5], [2.2, -4.6], [3.5, -5.2]], [[5.2, -3.3], [6.1, -1.7], [5.3, -.2], [6.3, 1.4], [5.2, 2.9]], [[2.6, 5.5], [1.1, 4.5], [-.3, 5.6], [-1.8, 4.6], [1.1, 4.5]], [[-5.2, 2.9], [-6.2, 1.3], [-4.9, .3], [-6.1, -1.2], [-5.0, -2.9]]]) {
    for (let k = 1; k < s.length; k++) line(s[k - 1], s[k], M)
    s.forEach(p => star(p, 2))
  }
  const cut = (lo, hi, bright) => sheet(atlas, N, N, (i, j) => { const r = Math.hypot(i + .5 - N / 2, j + .5 - N / 2) * P, c = C[j * N + i]; return r >= lo && r < hi && c && (!bright || c[2] > 190) ? c : null })
  return {span: N * P, rings: [cut(0, 7.78), cut(7.78, 10.9), cut(10.9, 13)], lines: cut(0, 13, true)}
}

/** 剑孔：窄缝，口沿一圈冷光，四周几道细裂。 */
const swordHole = (atlas, seed) => sheet(atlas, 40, 40, (i, j) => {
  const x = (i + .5 - 20) / 16, y = (j + .5 - 20) / 16, a = Math.atan2(x, y), r = Math.hypot(x, y), slit = Math.hypot(x / .30, y / .115)
  if (slit < .62) return '#04070f'
  if (slit < 1) return '#dff2ff'
  if (slit < 1.45) return [95, 160, 232, 235]
  for (const k of range(6)) { const q = H(seed, k) * TAU, bend = Math.sin(r * 9 + k) * .10, d = Math.abs(Math.sin(a - q - bend)) * r; if (Math.cos(a - q) > 0 && r < .55 + H(seed, k, 1) * .6 && d < .035) return r < .6 ? [150, 205, 255, 230] : [18, 24, 44, 215] }
  return r < .5 + H(i >> 1, j >> 1, seed) * .22 ? [20, 27, 48, 130] : null
})

/** 指痕：一条压实的沟，两侧翻起碎土，底下横着指节的纹。宽八格长四十七格。 */
function fingerMark(atlas, seed) {
  const k = 8, w = 11 * k, h = 47 * k
  return sheet(atlas, w, h, (i, j) => {
    const x = (i + .5) / k - 5.5, y = 47 - (j + .5) / k, e = Math.min(y, 47 - y), n = H(i >> 1, j >> 1, seed), rough = Math.sin(y * 1.7 + seed) * .22 + Math.sin(y * 4.1 + x) * .14 + (n - .5) * .5
    const half = 3.15 * Math.sqrt(clamp(e / 2.6)) + rough * .55, a = Math.abs(x)
    if (a < half - .75) { const fold = Math.abs(((y + seed * 2.3) % 7.5) - 3.7 - x * x * .03); return fold < .16 ? [16, 11, 9, 240] : fold < .42 ? [124, 92, 62, 225] : a > half - 1.25 ? [34, 24, 18, 232] : n > .72 ? [62, 44, 31, 220] : n > .35 ? [50, 36, 26, 220] : [43, 31, 22, 220] }
    if (a < half) return [22, 15, 12, 240]
    if (a < half + .55 && n > .22) return n > .6 ? [134, 98, 68, 235] : [106, 76, 52, 235]
    for (const m of range(26)) { const s = m % 2 ? 1 : -1, yy = 1.5 + m * 1.75 + H(seed, m), len = half + .8 + H(seed, m, 2) * 1.7, u = x * s - half; if (u > 0 && u < len - half && Math.abs(y - yy - Math.sin(u * 3 + m) * .35 - u * (H(seed, m, 3) - .5)) < .10) return [24, 17, 13, 225] }
    return null
  })
}

/** 焦土，alpha 随噪声断开。test(x, z) 返回 0 到 1 的烧焦程度，x 朝施法者右手。 */
const scorch = (atlas, span, test, seed) => sheet(atlas, span * 8, span * 8, (i, j) => {
  const b = test((i + .5) / 8 - span / 2, span / 2 - (j + .5) / 8), n = H(i >> 2, j >> 2, seed) * .55 + H(i >> 1, j >> 1, seed + 1) * .45
  return b <= 0 || n > b * 1.5 ? null : n > .68 ? [70, 52, 40, 205] : n > .34 ? [43, 33, 30, 225] : [32, 25, 24, 235]
})
/** 焦土上还发红的裂缝。 */
const embers = (atlas, span, test, seed) => {
  const lit = new Map()
  for (const k of range(span * span)) {
    let x = (H(k, 1, seed) - .5) * span, z = (H(k, 2, seed) - .5) * span
    if (test(x, z) < .6) continue
    const flat = H(k, 3, seed) > .5
    for (const m of range(3 + Math.floor(H(k, 4, seed) * 6))) { lit.set(Math.floor((x + span / 2) * 8) + ',' + Math.floor((span / 2 - z) * 8), m % 3 ? [255, 138, 42, 255] : [255, 196, 92, 255]); if (flat) x += .125; else z += .125; if (H(k, m, 9) > .7) { if (flat) z += .125; else x += .125 } }
  }
  return sheet(atlas, span * 8, span * 8, (i, j) => lit.get(i + ',' + j) || null)
}
/** 巨物压顶时地上的影子，越靠边越淡，按四级透明度分档。 */
const shadow = (atlas, size) => sheet(atlas, size * 4, size * 4, (i, j) => { const r = Math.hypot(i + .5 - size * 2, j + .5 - size * 2) / (size * 2) + (H(i, j, 3) - .5) * .05; return r > 1 ? null : [12, 14, 20, Math.ceil((1 - r) * 4) * 32] })

module.exports = {sheet, swordSeal, swordHole, fingerMark, scorch, embers, shadow}
