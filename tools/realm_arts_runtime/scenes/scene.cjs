'use strict'
// 一招的全部画面：模型、逐拍动作、铺地纹样和声响。写成一份二进制加一张贴图，由 RealmArtScenes 读取。
const zlib = require('zlib')
const {Atlas, IDENTITY, png, range} = require('./voxel.cjs')

// lit 随世界光照并按朝向打光，soft 只随世界光照，bright 满亮度，glow 叠加光
const KINDS = ['lit', 'bright', 'glow', 'soft']

class Scene {
  constructor(id, length, width) {
    Object.assign(this, {id, length, atlas: new Atlas(width), shapes: [], models: [], clips: [], actors: [], drapes: [], cues: [], hit: {}})
  }
  shape(s) { this.shapes.push(s); return this.shapes.length - 1 }
  /** parts 为 [形状, 矩阵] 的列表。 */
  model(parts) { this.models.push(parts.map(([s, m]) => [s, m || IDENTITY])); return this.models.length - 1 }
  /** 一串连续的模型。blend 为真时各模型的部件一一对应，播放时在相邻两帧之间过渡。 */
  clip(models, blend = false) {
    models.forEach((m, i) => { if (m !== models[0] + i) throw Error('片段里的模型须连续登记') })
    this.clips.push({first: models[0], count: models.length, blend})
    return this.clips.length - 1
  }
  still(shape) { return this.clip([this.model([[shape]])]) }
  /** pose(t) 返回 {m, a, f}：矩阵、不透明度、片段内的帧。snap 给出 [x, z] 时按该处地面抬高或降低。 */
  actor({clip, phase = 0, from, to, snap = null, pose}) {
    to = Math.min(to, this.length)
    if (to <= from) return
    const rows = range(to - from + 1).map(i => { const {m, a = 1, f = 0} = pose(from + i); return [...m, a, f] })
    if (rows.some(r => r.some(v => !Number.isFinite(v)))) throw Error(`${this.id} 动作里有无效数值，片段 ${clip}`)
    const still = rows.every(r => r.every((v, i) => Math.abs(v - rows[0][i]) < 1e-5))
    this.actors.push({phase, clip, from, samples: rows.length, still, snap, rows: still ? [rows[0]] : rows})
  }
  /** 铺在地面上的纹样。图的右侧朝施法者右手，图的上边朝前方。 */
  drape({phase = 0, patch, at, span, yaw = 0, mode = 'lit', from, to, alpha}) {
    to = Math.min(to, this.length)
    this.drapes.push({phase, patch, at, span, yaw, mode, from, values: range(to - from + 1).map(i => alpha(from + i))})
  }
  cue(c) { this.cues.push(c) }

  bytes() {
    const sheet = this.atlas.pack(), out = []
    const u8 = v => out.push(Buffer.from([v & 255])), wide = (n, f) => (...v) => { const b = Buffer.alloc(n * v.length); v.forEach((x, i) => b[f](x, i * n)); out.push(b) }
    const u16 = wide(2, 'writeUInt16BE'), i16 = wide(2, 'writeInt16BE'), u32 = wide(4, 'writeUInt32BE'), f32 = wide(4, 'writeFloatBE')
    u32(0x59584131); u16(sheet.width, sheet.height)
    u16(this.shapes.length)
    for (const s of this.shapes) {
      u8(KINDS.indexOf(s.kind)); u8(s.slab ? 0 : s.double ? 2 : 1)
      if (s.slab) {
        f32(s.unit, ...s.origin); u8(s.k); u16(s.quads.length)
        for (const q of s.quads) { u8(q.f); i16(q.d, ...q.r); u16(q.patch.u, q.patch.v) }
      } else {
        u16(s.quads.length)
        for (const q of s.quads) { f32(...q.p.flat(), ...q.uv.flatMap(([u, v]) => [u + s.patch.u, v + s.patch.v])) }
      }
    }
    u16(this.models.length)
    for (const m of this.models) { u16(m.length); for (const [s, matrix] of m) { u16(s); f32(...matrix) } }
    u16(this.clips.length)
    for (const c of this.clips) { u16(c.first); u8(c.count); u8(c.blend ? 1 : 0) }
    u16(this.actors.length)
    for (const a of this.actors) {
      u8(a.phase); u16(a.clip, a.from, a.samples); u8((a.snap ? 1 : 0) | (a.still ? 2 : 0)); f32(...(a.snap || [0, 0]))
      for (const r of a.rows) f32(...r)
    }
    u8(this.drapes.length)
    for (const d of this.drapes) {
      u8(d.phase); u8(KINDS.indexOf(d.mode)); u16(d.from, d.values.length, d.patch.u, d.patch.v, d.patch.w, d.patch.h)
      f32(...d.at, ...d.span, d.yaw, ...d.values)
      // 每八像素一格记有没有内容，播放时跳过空白的地面
      const w = Math.ceil(d.patch.w / 8), h = Math.ceil(d.patch.h / 8), mask = Buffer.alloc(Math.ceil(w * h / 8))
      for (let y = 0; y < d.patch.h; y++) for (let x = 0; x < d.patch.w; x++) if (d.patch.rgba[(y * d.patch.w + x) * 4 + 3]) { const bit = (y >> 3) * w + (x >> 3); mask[bit >> 3] |= 1 << (bit & 7) }
      out.push(mask)
    }
    const cues = Buffer.from(JSON.stringify({hit: this.hit, cues: this.cues.map(c => ({phase: 0, ...c}))}, (_, v) => typeof v === 'number' ? Math.round(v * 1000) / 1000 : v))
    u32(cues.length); out.push(cues)
    const quads = s => this.shapes[s].quads.length, per = m => this.models[m].reduce((n, [s]) => n + quads(s), 0)
    const busy = range(this.length + 1).map(t => this.actors.filter(a => t >= a.from && t < a.from + a.samples).reduce((n, a) => {
      const r = a.rows[a.still ? 0 : t - a.from], c = this.clips[a.clip]
      return r[12] < .004 || Math.abs(r[0] * r[5] * r[10]) + Math.abs(r[1] * r[6] * r[8]) + Math.abs(r[2] * r[4] * r[9]) < 1e-9 ? n : n + per(c.first + Math.min(c.count - 1, Math.floor(r[13]) % c.count))
    }, 0))
    const stats = {id: this.id, atlas: sheet.width + 'x' + sheet.height, shapes: this.shapes.length, actors: this.actors.length, stored: this.shapes.reduce((n, s) => n + s.quads.length, 0), busiest: Math.max(...busy), at: busy.indexOf(Math.max(...busy))}
    return {data: zlib.gzipSync(Buffer.concat(out), {level: 9}), image: png(sheet), stats}
  }
}

module.exports = {Scene}
