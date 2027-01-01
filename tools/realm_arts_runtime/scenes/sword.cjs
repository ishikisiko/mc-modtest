'use strict'
// 天河飞剑。模型和贴图由 sword.py 画好，这里只登记。剑尖在原点，剑首朝 +y，单位为一格。
const fs = require('fs'), path = require('path')
const {Atlas, readPng, cross, add, scaled, dot, range} = require('./voxel.cjs')

function loadSword(scene) {
  const image = readPng(fs.readFileSync(path.join(__dirname, 'sword.png')))
  const sheet = scene.atlas.put(image.width, image.height, new Uint8Array(image.rgba))
  const edge = scene.atlas.put(8, 1, Uint8Array.from(range(8).flatMap(i => [158, 204, 255, Math.round((1 - (i + .5) / 8) ** 1.2 * 112)])))
  const rows = JSON.parse(fs.readFileSync(path.join(__dirname, 'sword.json'))).map(([part, glow, p, uv]) => (
    {part, glow, p: range(4).map(i => p.slice(i * 3, i * 3 + 3)), uv: range(4).map(i => uv.slice(i * 2, i * 2 + 2))}))
  const middle = (q) => scaled(q.p.reduce(add), .25)
  const solid = (name) => {
    const own = rows.filter(r => r.part === name && !r.glow)
    return own.map(q => {
      // 左右对称的件有一半顶点顺序相反，统一成朝外，供播放时剔除背面。
      const c = middle(q), near = own.filter(r => Math.abs(middle(r)[1] - c[1]) < 3)
      const core = scaled(near.map(middle).reduce(add), 1 / near.length)
      const n = cross(add(q.p[2], scaled(q.p[0], -1)), add(q.p[3], scaled(q.p[1], -1)))
      return dot(n, add(c, scaled(core, -1))) < 0 ? {p: [...q.p].reverse(), uv: [...q.uv].reverse()} : {p: q.p, uv: q.uv}
    })
  }
  const body = ['blade', 'collar', 'guard', 'grip', 'ring', 'pommel', 'jade'].flatMap(solid)
  const loose = name => rows.filter(r => r.part === name).map(({p, uv}) => ({p, uv}))
  const shapes = {
    body: scene.shape({kind: 'lit', patch: sheet, quads: body}),
    rest: scene.shape({kind: 'lit', patch: sheet, double: true, quads: loose('tassel_rest')}),
    fall: scene.shape({kind: 'lit', patch: sheet, double: true, quads: loose('tassel_fall')}),
    edge: scene.shape({kind: 'glow', patch: edge, double: true, quads: rows.filter(r => r.glow).map(({p}) => ({p, uv: [[0, 0], [8, 0], [8, 1], [0, 1]]}))}),
  }
  const clip = (...parts) => scene.clip([scene.model(parts.map(p => [p]))])
  // 剑浪里的小剑看不清剑首和剑穗，用省面的一把
  const small = scene.shape({kind: 'lit', patch: sheet, quads: ['blade', 'guard', 'grip'].flatMap(solid)})
  return {rest: clip(shapes.body, shapes.rest, shapes.edge), fall: clip(shapes.body, shapes.fall, shapes.edge), small: clip(small, shapes.edge)}
}
module.exports = {loadSword}
