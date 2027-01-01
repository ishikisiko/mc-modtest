'use strict'
// 方块模型的公用件：体素出面、共面合片、贴图图集、PNG 读写。坐标与游戏一致，+z 朝前，+y 朝上。
const zlib = require('zlib')

const PI = Math.PI, TAU = PI * 2
const hash = (a, b = 0, c = 0) => { const n = Math.sin(a * 127.1 + b * 311.7 + c * 74.7) * 43758.5453; return n - Math.floor(n) }
const mix = (a, b, t) => a + (b - a) * t
const clamp = (t, lo = 0, hi = 1) => Math.max(lo, Math.min(hi, t))
const smooth = t => { t = clamp(t); return t * t * (3 - 2 * t) }
/** 从 a 拍到 b 拍由 0 平滑升到 1。 */
const rise = (t, a, b) => b <= a ? (t >= b ? 1 : 0) : smooth((t - a) / (b - a))
const range = n => Array.from({length: n}, (_, i) => i)
const rgb = s => { const n = parseInt(s.slice(1), 16); return [n >> 16, n >> 8 & 255, n & 255] }

// ---- 三乘四矩阵，按行存放
const IDENTITY = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0]
const mul = (a, b) => range(12).map(i => {
  const r = i >> 2, c = i & 3
  return a[r * 4] * b[c] + a[r * 4 + 1] * b[4 + c] + a[r * 4 + 2] * b[8 + c] + (c === 3 ? a[r * 4 + 3] : 0)
})
const chain = (...m) => m.reduce(mul)
const move = (x, y, z) => [1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z]
const size = (x, y = x, z = x) => [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0]
const turnX = a => [1, 0, 0, 0, 0, Math.cos(a), -Math.sin(a), 0, 0, Math.sin(a), Math.cos(a), 0]
const turnY = a => [Math.cos(a), 0, Math.sin(a), 0, 0, 1, 0, 0, -Math.sin(a), 0, Math.cos(a), 0]
const turnZ = a => [Math.cos(a), -Math.sin(a), 0, 0, Math.sin(a), Math.cos(a), 0, 0, 0, 0, 1, 0]
const apply = (m, [x, y, z], w = 1) => [0, 4, 8].map(r => m[r] * x + m[r + 1] * y + m[r + 2] * z + m[r + 3] * w)
const add = (a, b) => a.map((v, i) => v + b[i])
const scaled = (a, k) => a.map(v => v * k)
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]
const unit = a => scaled(a, 1 / (Math.hypot(...a) || 1))
const basis = (x, y, z, at) => [x[0], y[0], z[0], at[0], x[1], y[1], z[1], at[1], x[2], y[2], z[2], at[2]]
/** 以 dir 为 +z、up 为大致朝上的坐标架。 */
const along = (at, dir, up) => { const z = unit(dir), x = unit(cross(up, z)); return basis(x, cross(z, x), z, at) }
const polar = (angle, r, y = 0) => [Math.sin(angle) * r, y, Math.cos(angle) * r]

// ---- 图集
class Atlas {
  constructor(width) { this.width = width; this.patches = []; this.seen = new Map() }
  /** 同样的贴片只存一份。 */
  put(w, h, rgba) {
    const key = w + 'x' + h + ':' + zlib.crc32?.(rgba) + ':' + Buffer.from(rgba.buffer, rgba.byteOffset, rgba.length).toString('latin1')
    let patch = this.seen.get(key)
    if (!patch) {
      patch = {w, h, rgba, u: 0, v: 0}
      this.seen.set(key, patch)
      this.patches.push(patch)
    }
    return patch
  }
  /** 从高到矮逐行码放，行内剩下的高度再放矮片。 */
  pack() {
    this.seen.clear()
    const rows = [...this.patches].sort((a, b) => b.h - a.h || b.w - a.w), free = []
    let bottom = 0
    for (const p of rows) {
      if (p.w > this.width) throw Error('贴片宽于图集 ' + p.w)
      let slot = null
      for (const s of free) if (p.w <= s.w && p.h <= s.h && (!slot || s.h * s.w < slot.h * slot.w)) slot = s
      if (!slot) { slot = {x: 0, y: bottom, w: this.width, h: p.h}; bottom += p.h; free.push(slot) }
      p.u = slot.x; p.v = slot.y
      free.splice(free.indexOf(slot), 1)
      if (slot.w > p.w) free.push({x: slot.x + p.w, y: slot.y, w: slot.w - p.w, h: slot.h})
      if (slot.h > p.h) free.push({x: slot.x, y: slot.y + p.h, w: p.w, h: slot.h - p.h})
    }
    const height = Math.ceil(bottom / 16) * 16, out = Buffer.alloc(this.width * height * 4)
    for (const p of rows) for (let y = 0; y < p.h; y++) Buffer.from(p.rgba.buffer, p.rgba.byteOffset, p.rgba.length).copy(out, ((p.v + y) * this.width + p.u) * 4, y * p.w * 4, (y + 1) * p.w * 4)
    return {width: this.width, height, rgba: out}
  }
}

const CRC = range(256).map(n => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ n >>> 1 : n >>> 1; return n >>> 0 })
const crc32 = b => { let c = ~0 >>> 0; for (const v of b) c = CRC[(c ^ v) & 255] ^ c >>> 8; return ~c >>> 0 }
function png({width, height, rgba}) {
  const chunk = (name, data) => {
    const b = Buffer.alloc(12 + data.length)
    b.writeUInt32BE(data.length, 0); b.write(name, 4, 'latin1'); data.copy(b, 8)
    b.writeUInt32BE(crc32(b.subarray(4, 8 + data.length)), 8 + data.length)
    return b
  }
  const head = Buffer.alloc(13)
  head.writeUInt32BE(width, 0); head.writeUInt32BE(height, 4); head.set([8, 6, 0, 0, 0], 8)
  const raw = Buffer.alloc(height * (width * 4 + 1))
  for (let y = 0; y < height; y++) rgba.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4)
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, {level: 9})), chunk('IEND', Buffer.alloc(0))])
}
/** 只认八位 RGBA、不隔行的图。 */
function readPng(file) {
  const parts = []; let at = 8, width = 0, height = 0
  while (at < file.length) {
    const n = file.readUInt32BE(at), name = file.toString('latin1', at + 4, at + 8), data = file.subarray(at + 8, at + 8 + n)
    if (name === 'IHDR') { width = data.readUInt32BE(0); height = data.readUInt32BE(4); if (data[8] !== 8 || data[9] !== 6 || data[12]) throw Error('图片须为八位 RGBA') }
    if (name === 'IDAT') parts.push(data)
    at += 12 + n
  }
  const raw = zlib.inflateSync(Buffer.concat(parts)), w = width * 4, out = Buffer.alloc(w * height)
  for (let y = 0; y < height; y++) {
    const kind = raw[y * (w + 1)]
    for (let x = 0; x < w; x++) {
      const a = x < 4 ? 0 : out[y * w + x - 4], b = y ? out[(y - 1) * w + x] : 0, c = x < 4 || !y ? 0 : out[(y - 1) * w + x - 4]
      const p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c)
      out[y * w + x] = raw[y * (w + 1) + 1 + x] + [0, a, b, a + b >> 1, pa <= pb && pa <= pc ? a : pb <= pc ? b : c][kind]
    }
  }
  return {width, height, rgba: out}
}

// ---- 体素出面
const FACES = [[0, 1], [0, -1], [1, 1], [1, -1], [2, 1], [2, -1]]
const SHADE = {
  // 顶、底、前后、左右。受光的模型在游戏里还会按朝向打光，这里只垫亮底面。
  lit: [1, 1.18, 1.05, 1.05], sky: [1, .84, .93, .88], glow: [1, .86, .93, .93],
}
const DARK = {lit: [.55, .72, .87, 1], stone: [.52, .70, .86, 1], sky: [.88, .93, .97, 1], glow: [.90, .94, .98, 1]}

/**
 * inside(x,y,z) 判定体素中心，paint(x,y,z) 给颜色。k 为每个体素面的像素边长，grain(u,v,face) 返回亮度倍率。
 * 同一朝向、同一深度的面合成带镂空的矩形贴片，面数约为逐格出面的十分之一。
 */
function voxels(atlas, {unit: V, box: [x0, y0, z0], n: [nx, ny, nz], inside, paint, kind = 'lit', light = 'lit', dark = light, k = 1, grain = null, cost = 30, skip = null}) {
  const W = nx + 2, WH = W * (ny + 2), S = new Uint8Array(WH * (nz + 2)), dims = [nx, ny, nz], step = [1, W, WH]
  const id = (i, j, l) => i + 1 + (j + 1) * W + (l + 1) * WH
  const at = (i, j, l) => [x0 + (i + .5) * V, y0 + (j + .5) * V, z0 + (l + .5) * V]
  const tint = new Map()
  for (let l = 0; l < nz; l++) for (let j = 0; j < ny; j++) for (let i = 0; i < nx; i++) if (inside(...at(i, j, l))) S[id(i, j, l)] = 1
  const colour = (i, j, l) => { const q = id(i, j, l); let c = tint.get(q); if (!c) { c = paint(...at(i, j, l)); if (typeof c === 'string') c = rgb(c); tint.set(q, c) } return c }
  const quads = []
  FACES.forEach(([n, side], f) => {
    if (skip && skip.includes(f)) return
    const a = (n + 1) % 3, b = (n + 2) % 3, A = dims[a], B = dims[b], face = SHADE[light][n === 1 ? side > 0 ? 0 : 1 : n === 2 ? 2 : 3]
    for (let d = 0; d < dims[n]; d++) {
      const cells = new Uint8Array(A * B); let any = false
      const spot = (p, q) => { const c = [0, 0, 0]; c[n] = d; c[a] = p; c[b] = q; return c }
      for (let q = 0; q < B; q++) for (let p = 0; p < A; p++) { const s = id(...spot(p, q)); if (S[s] && !S[s + side * step[n]]) { cells[q * A + p] = 1; any = true } }
      if (!any) continue
      for (const [p0, q0, p1, q1] of pieces(cells, A, B, cost)) {
        const w = (p1 - p0) * k, h = (q1 - q0) * k, px = new Uint8Array(w * h * 4)
        for (let q = q0; q < q1; q++) for (let p = p0; p < p1; p++) {
          if (!cells[q * A + p]) continue
          const c = colour(...spot(p, q)), up = id(...spot(p, q)) + side * step[n], s = (i, j) => S[up + i * step[a] + j * step[b]]
          const corner = (i, j) => { const s1 = s(i, 0), s2 = s(0, j); return DARK[dark][s1 && s2 ? 0 : 3 - s1 - s2 - s(i, j)] }
          const ao = [corner(-1, -1), corner(1, -1), corner(-1, 1), corner(1, 1)]
          for (let y = 0; y < k; y++) for (let x = 0; x < k; x++) {
            const u = (x + .5) / k, v = (y + .5) / k, o = ((q - q0) * k + y) * w * 4 + ((p - p0) * k + x) * 4
            let g = face * mix(mix(ao[0], ao[1], u), mix(ao[2], ao[3], u), v)
            if (grain) g *= grain(p * k + x, q * k + y, f, d, c)
            for (let i = 0; i < 3; i++) px[o + i] = Math.min(255, Math.round(c[i] * g))
            px[o + 3] = 255
          }
        }
        quads.push({f, d: d + (side > 0 ? 1 : 0), r: [p0, q0, p1, q1], patch: atlas.put(w, h, px)})
      }
    }
  })
  return {kind, slab: true, unit: V, origin: [x0, y0, z0], k, quads}
}

/** 把一层露出的面切成若干矩形，切口取在能省下空白的地方。cost 是多一片相当于多少格空白。 */
function pieces(cells, A, B, cost) {
  const sum = new Uint32Array((A + 1) * (B + 1))
  for (let q = 0; q < B; q++) for (let p = 0, row = 0; p < A; p++) { row += cells[q * A + p]; sum[(q + 1) * (A + 1) + p + 1] = sum[q * (A + 1) + p + 1] + row }
  const count = (p0, q0, p1, q1) => sum[q1 * (A + 1) + p1] - sum[q0 * (A + 1) + p1] - sum[q1 * (A + 1) + p0] + sum[q0 * (A + 1) + p0]
  const trim = (p0, q0, p1, q1) => {
    if (!count(p0, q0, p1, q1)) return null
    while (!count(p0, q0, p0 + 1, q1)) p0++
    while (!count(p1 - 1, q0, p1, q1)) p1--
    while (!count(p0, q0, p1, q0 + 1)) q0++
    while (!count(p0, q1 - 1, p1, q1)) q1--
    return [p0, q0, p1, q1]
  }
  const price = r => r ? cost + (r[2] - r[0]) * (r[3] - r[1]) : 0, out = []
  const cut = r => {
    const [p0, q0, p1, q1] = r; let best = price(r) - .5, pick = null
    for (let p = p0 + 1; p < p1; p++) { const l = trim(p0, q0, p, q1), m = trim(p, q0, p1, q1), c = price(l) + price(m); if (c < best) { best = c; pick = [l, m] } }
    for (let q = q0 + 1; q < q1; q++) { const l = trim(p0, q0, p1, q), m = trim(p0, q, p1, q1), c = price(l) + price(m); if (c < best) { best = c; pick = [l, m] } }
    if (pick) pick.forEach(x => x && cut(x)); else out.push(r)
  }
  const all = trim(0, 0, A, B)
  if (all) cut(all)
  return out
}

module.exports = {PI, TAU, hash, mix, clamp, smooth, rise, range, rgb, IDENTITY, mul, chain, move, size, turnX, turnY, turnZ, apply, add, scaled, dot, cross, unit, basis, along, polar, Atlas, png, readPng, voxels, crc32}
