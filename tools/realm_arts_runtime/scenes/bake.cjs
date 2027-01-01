'use strict'
// node bake.cjs <资源根> ：写出 assets/yuanxian 下的场景文件和贴图，标准错误输出规模。
const fs = require('fs'), path = require('path')
const {ARTS, SCENES} = require('./arts.cjs')
const {png} = require('./voxel.cjs')

function bakeScenes(root, only = SCENES) {
  const data = path.join(root, 'assets/yuanxian/realm_art_fx'), images = path.join(root, 'assets/yuanxian/textures/effect/realm_art')
  fs.mkdirSync(data, {recursive: true}); fs.mkdirSync(images, {recursive: true})
  // 飞溅小方块共用的浅色贴图，颜色由播放时给出
  const rgba = Buffer.alloc(4 * 4 * 4, 255)
  for (const i of [1, 6, 11, 12]) rgba.fill(226, i * 4, i * 4 + 3)
  fs.writeFileSync(path.join(images, 'bit.png'), png({width: 4, height: 4, rgba}))
  for (const id of only) {
    const started = Date.now(), baked = ARTS[id]().bytes()
    fs.writeFileSync(path.join(data, id + '.scene'), baked.data)
    fs.writeFileSync(path.join(images, id + '.png'), baked.image)
    process.stderr.write(JSON.stringify({...baked.stats, scene: baked.data.length, image: baked.image.length, ms: Date.now() - started}) + '\n')
  }
}
module.exports = {bakeScenes}
if (require.main === module) bakeScenes(process.argv[2], process.argv.slice(3).length ? process.argv.slice(3) : undefined)
