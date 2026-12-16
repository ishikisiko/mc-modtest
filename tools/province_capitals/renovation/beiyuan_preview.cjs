'use strict';
// 在沙盒里重跑北原整城预览的 buildCity()，输出夜市细木作、行人、招牌、摊位和各表面贴图（JSON）。
// 用法：node beiyuan_preview.cjs <解开的预览源码目录>；由 beiyuan_preview.py 调用。
const fs = require('fs'), vm = require('vm'), path = require('path'), zlib = require('zlib');
const src = process.argv[2];
const pixels = new Uint8Array(1024 * 512 * 3);
// marketAtlas 逐像素 fillRect 画贴图；字牌部分另行处理，这里只记纯色像素。
const canvas = {
  width: 0, height: 0,
  getContext: () => ({
    fillStyle: '', font: '', textAlign: '', textBaseline: '',
    fillRect(x, y, w, h) {
      const m = /rgb\((\d+),(\d+),(\d+)\)/.exec(this.fillStyle);
      if (!m || w !== 1 || h !== 1) return;
      const k = (y * 1024 + x) * 3;
      pixels[k] = +m[1]; pixels[k + 1] = +m[2]; pixels[k + 2] = +m[3];
    },
    save() {}, restore() {}, translate() {}, scale() {}, fillText() {}
  })
};
const ctx = {
  console, Math, JSON, Uint8Array, Uint16Array, Float32Array, Int16Array, Map, Set, Array, Object, Number, String,
  document: {createElement: () => canvas},
  THREE: {CanvasTexture: function (c) { this.canvas = c; }, NearestFilter: 0, LinearMipmapLinearFilter: 0, sRGBEncoding: 0}
};
ctx.globalThis = ctx;
vm.createContext(ctx);
for (const name of ['reference.js', 'existing.js', 'city.js', 'placement.js', 'joinery.js', 'night-market.js', 'fine-textures.js']) {
  vm.runInContext(fs.readFileSync(path.join(src, name), 'utf8'), ctx, {filename: name});
}
// 顶层 const 不挂在全局对象上，要在沙盒里取值。
ctx.__imported = JSON.parse(zlib.gunzipSync(Buffer.from(vm.runInContext('existingPayload', ctx), 'base64')).toString('utf8'));
vm.runInContext(`
const __people = [];
const __person = person;
person = function (x, z, coat, hair = '#3e3531', look = 0) {
  const start = marketFine.length;
  __person(x, z, coat, hair, look);
  __people.push({x, z, q: look, hair, y: bedY(x, z) + 1, start, end: marketFine.length});
};
readImported(__imported);
buildCity();
const atlas = marketAtlas();
globalThis.__result = {
  fine: marketFine.map(b => ({...b, finish: b.finish === 'plain' ? defaultFinish(b.color) : b.finish})),
  people: __people, signs: marketSigns, names: shopNames,
  plan: marketPlan.map(s => ({...s, y: bedY(s.x, s.z) + 1})),
  kinds: [...atlas.regions.keys()].filter(k => !k.startsWith('sign:'))
};
`, ctx);
const result = ctx.__result;
// 每种表面取 32×32：图集一格 64 像素，每两像素同值，起点为 (i%8*72+4, ⌊i/8⌋*72+4)。
result.textures = {};
result.kinds.forEach((kind, i) => {
  const x0 = (i % 8) * 72 + 4, y0 = Math.floor(i / 8) * 72 + 4, tile = [];
  for (let v = 0; v < 32; v++) for (let u = 0; u < 32; u++) {
    const k = ((y0 + v * 2) * 1024 + x0 + u * 2) * 3;
    tile.push(pixels[k], pixels[k + 1], pixels[k + 2]);
  }
  result.textures[kind] = tile;
});
process.stdout.write(JSON.stringify(result));
