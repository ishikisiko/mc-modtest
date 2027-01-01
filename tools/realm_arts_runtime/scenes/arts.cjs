'use strict'
// 三招的逐拍编排。一秒二十拍，命中拍与伤害表一致：天河 27、39、53，云崩 22、36、53，离火 24、48、78。
const {PI, TAU, hash: H, mix, clamp, smooth, rise, range, chain, move, size, turnX, turnY, turnZ, add, scaled, dot, cross, unit, basis, polar} = require('./voxel.cjs')
const {Scene} = require('./scene.cjs')
const {loadSword} = require('./sword.cjs')
const {loadHand} = require('./hand.cjs')
const {loadPhoenix} = require('./phoenix.cjs')
const fire = require('./fire.cjs')
const water = require('./water.cjs')
const cloud = require('./cloud.cjs')
const ground = require('./ground.cjs')

const NONE = size(0)
/** 在 at 拍跳到 1，再按 fall 拍落回。 */
const pulse = (t, at, fall) => t < at ? 0 : 1 - smooth((t - at) / fall)
const upright = (at, lean, yaw, k) => { const y = unit(lean); let x = [Math.cos(yaw), 0, Math.sin(yaw)]; x = unit(add(x, scaled(y, -dot(x, y)))); const z = cross(x, y); return basis(scaled(x, k), scaled(y, k), scaled(z, k), at) }
const sound = (scene, tick, phase, at, ...layers) => scene.cue({tick, phase, kind: 'sound', at, layers})

// ---------------------------------------------------------------- 天河剑瀑
function tianhe() {
  const s = new Scene('tianhe_jianpu', 78, 1024), C = [0, 0, 17], WAVES = [27, 39], CUT = 53
  const sword = loadSword(s), reach = water.river(s), spouts = [3, 8].map(k => water.spout(s, k)), wave = [1, 5].map(k => water.crest(s, k)), pill = water.pill(s), streaks = water.streaks(s)

  // 金丹从丹田升到剑尖，停一停，射上天去引出天河
  s.actor({clip: pill, phase: -1, from: 1, to: 16, pose(t) {
    const up = rise(t, 1, 7), go = clamp((t - 9) / 6) ** 2
    const at = [mix(0, .2, up) * (1 - go), mix(1.15, 3.55, up) + go * 17, mix(.5, .35, up) + go * 20]
    return {m: chain(move(...at), turnY(t * .5), size(rise(t, 1, 4) * (1 + pulse(t, 9, 4) * .5) * (1 - rise(t, 14, 16))))}
  }})

  // 河水从远处流进来，第二批剑坠完后流尽
  const SLOTS = 64, SPEED = .42, FAR = 52
  const open = (z, t) => smooth((z - mix(FAR + 4, -20, clamp((t - 11) / 10))) / 7) * smooth((mix(FAR + 14, -20, clamp((t - 50) / 15)) - z) / 7)
  for (const i of range(SLOTS)) s.actor({clip: reach[((-i % water.LOOP) + water.LOOP) % water.LOOP], from: 11, to: 66, pose(t) {
    const z = FAR - ((i + t * SPEED) % SLOTS), taper = smooth((FAR - z) / 15) * smooth((z + 12) / 10), k = open(z, t) * taper
    if (k < .004) return {m: NONE}
    const wide = (1 + Math.sin(z * .2) * .128) * k, tall = Math.sqrt(k), dx = (water.PATH(z + .5) - water.PATH(z - .5)), dy = water.TOP(z + .5) - water.TOP(z - .5)
    return {m: [wide, 0, dx, water.PATH(z), 0, tall, dy, water.TOP(z) + (1 - taper) * 3, 0, 0, 1, z]}
  }})

  // 二十六把剑，先后两批，奇偶相间。落点匀在十格半的圆里
  const swords = range(26).map(i => {
    const a = i * 2.399963, r = 10.5 * Math.sqrt((i + .55) / 26), at = add(C, polar(a, r)), k = 1 / (17.2 + H(i, 8) * 2.6)
    const lean = unit([(H(i) - .5) * .20, 1, (H(i, 4) - .5) * .20]), side = (at[0] - water.PATH(at[2])) / water.WIDE
    return {i, at, k, lean, yaw: (H(i, 2) - .5) * 1.5, land: WAVES[i % 2], drift: [(clamp(side, -.78, .78) - side) * water.WIDE, 0, 0]}
  })
  for (const w of swords) {
    // 先从河底一寸寸凝出来，倒悬片刻，再直坠到地
    const {at, k, land, lean, yaw, drift, i} = w, z = at[2], begin = land - 10 + (28 - z) / 12, long = 178.5 * k, ceiling = water.TOP(z) - 1.35
    const form = t => smooth((t - begin) / (land - 4.6 - begin)), fall = t => clamp((t - land + 4.6) / 4.6) ** 1.9
    const place = t => add(add(at, scaled(drift, 1 - fall(t))), [0, mix(ceiling - (2.4 + long) * form(t), -.9, fall(t)) - pulse(t, land, 3) * .35, 0])
    const pose = t => { const g = form(t), shake = t >= land ? Math.sin((t - land) * 2.1) * .055 * pulse(t, land, 9) : 0; return chain(upright(place(t), add(lean, [shake, 0, shake * .6]), yaw, k), size(mix(.45, 1, g), g + .001, mix(.45, 1, g))) }
    s.actor({clip: sword.fall, from: Math.floor(begin), to: land, snap: [at[0], z], pose: t => ({m: t <= begin ? NONE : pose(t)})})
    s.actor({clip: sword.rest, from: land, to: CUT, snap: [at[0], z], pose: t => ({m: pose(t)})})
    s.actor({clip: streaks, from: land - 5, to: land + 2, snap: [at[0], z], pose: t => ({m: chain(move(...place(t)), size(1, mix(.4, 1.25, clamp((t - land + 5) / 5)), 1)), a: rise(t, land - 5, land - 2) * (1 - clamp((t - land) / 2))})})
    // 剑首上方带着一截水，剑一坠就被扯断，跟着落下来
    const mouth = add(at, drift)
    s.actor({clip: spouts[i % 2], from: Math.floor(begin), to: land + 2, pose(t) {
      const grow = form(t), gone = clamp((t - land + 4) / 5)
      return {m: chain(move(mouth[0], ceiling + .55 - gone * gone * 8, z), turnY(i), size(mix(.3, .68, grow) * (1 - gone), (grow * .66 + .03) * (1 + gone), mix(.3, .68, grow) * (1 - gone)))}
    }})
  }

  // 剑阵由内向外点亮，落剑和收招时纹路亮一下
  const seal = ground.swordSeal(s.atlas), span = [seal.span, seal.span], center = [C[0], C[2]]
  seal.rings.forEach((patch, n) => s.drape({patch, at: center, span, mode: 'bright', from: 7 + n * 3, to: 70, alpha: t => rise(t, 7 + n * 3, 11 + n * 3) * (1 - rise(t, 58 + n * 2, 68 + n))}))
  s.drape({patch: seal.lines, at: center, span, mode: 'glow', from: 26, to: 62, alpha: t => Math.max(pulse(t, 27, 8), pulse(t, 39, 8), pulse(t, 53, 8)) * .8})
  const holes = [2, 6, 9].map(k => ground.swordHole(s.atlas, k))
  for (const w of swords) s.drape({patch: holes[w.i % 3], at: [w.at[0], w.at[2]], span: [2.5, 2.5], yaw: w.yaw, mode: 'bright', from: w.land, to: CUT + 24, alpha: t => 1 - rise(t, CUT + 12, CUT + 24)})

  // 收招：插着的剑一齐碎开，外圈十八道剑浪推出去
  for (const i of range(18)) {
    const a = i * TAU / 18 + .09, r = t => mix(6.9, 11.6, smooth((t - CUT + 4) / 8)) + Math.max(0, t - CUT - 4) * .16
    s.actor({clip: wave[i % 2], from: CUT - 4, to: CUT + 11, snap: [C[0] + Math.sin(a) * 9.4, C[2] + Math.cos(a) * 9.4], pose(t) { const up = rise(t, CUT - 4, CUT) * (1 - rise(t, CUT + 3, CUT + 11)); return {m: chain(move(...add(C, polar(a, r(t), -.3))), turnY(a), size(.75 + .25 * up, up * 1.15 + .001, .8 + .2 * up))} }})
    s.actor({clip: sword.small, from: CUT - 2, to: CUT + 9, snap: [C[0] + Math.sin(a) * 9.4, C[2] + Math.cos(a) * 9.4], pose(t) { const k = rise(t, CUT - 2, CUT + 1) * (1 - rise(t, CUT + 4, CUT + 9)) / 36; return {m: chain(move(...add(C, polar(a + .17, r(t) + 1.9, 1.2 + H(i, 3) * .8))), turnY(a + .17), turnX(-PI / 2 + .1), size(k))} }})
  }

  const landed = n => swords.filter(w => w.i % 2 === n).map(w => w.at)
  s.cue({tick: 4, until: 11, every: 1, pick: 2, phase: -1, kind: 'bits', points: range(8).map(i => add([.2, 3.4, .35], polar(i * TAU / 8, .8, (i % 3 - 1) * .5))), count: 1, speed: .05, size: .07, life: 8, gravity: -.01, colors: ['#ffe28a', '#fff8d8'], glow: true})
  s.cue({tick: 18, until: 56, every: 1, pick: 3, kind: 'bits', points: range(60).map(i => { const z = 2 + H(i) * 32; return [water.PATH(z) + (H(i, 1) - .5) * 15, water.TOP(z) - 1.9, z] }), count: 1, speed: .03, size: .13, life: 26, gravity: .035, colors: ['#eaf5ff', '#9cc9f6']})
  WAVES.forEach((at, n) => {
    s.cue({tick: at, kind: 'debris', points: landed(n), count: 3, speed: .24, size: .26, snap: true})
    s.cue({tick: at, kind: 'bits', points: landed(n), count: 7, speed: .26, size: .12, life: 16, gravity: .04, colors: ['#ffffff', '#cfe6fb', '#6fabec'], snap: true})
    s.cue({tick: at, kind: 'shake', at: C, power: .34, reach: 34})
    sound(s, at - 7, 0, add(C, [0, 9, 0]), ['minecraft:item.trident.riptide_2', .9, 1.15 + n * .06])
    sound(s, at, 0, C, ['minecraft:item.trident.hit_ground', 1.6, .72 + n * .08], ['minecraft:block.anvil.land', .42, 1.5 + n * .1], ['minecraft:entity.generic.explode', .5, 1.45])
  })
  sound(s, 3, -1, [0, 1.5, 0], ['minecraft:block.beacon.activate', .7, 1.55], ['minecraft:block.amethyst_block.resonate', 1.2, .8])
  sound(s, 11, 0, add(C, [0, 12, 0]), ['minecraft:item.trident.return', 1.1, .62], ['minecraft:ambient.underwater.enter', .7, .8])
  s.cue({tick: CUT, kind: 'bits', points: swords.flatMap(w => range(3).map(k => add(w.at, scaled(w.lean, 1 + k * 3)))), count: 3, speed: .2, size: .17, life: 17, gravity: .03, colors: ['#ffffff', '#cde4f1', '#7ba3c1', '#dcb158'], snap: true})
  s.cue({tick: CUT, kind: 'debris', points: range(18).map(i => add(C, polar(i * TAU / 18, 10))), count: 1, speed: .3, size: .28, snap: true})
  s.cue({tick: CUT, kind: 'shake', at: C, power: .42, reach: 36})
  sound(s, CUT, 2, C, ['minecraft:block.glass.break', 1.3, .78], ['minecraft:block.amethyst_cluster.break', 1.4, .7], ['minecraft:item.trident.riptide_3', .9, .9], ['minecraft:entity.player.attack.sweep', 1.2, .6])
  s.hit = {bits: {count: 9, speed: .24, size: .11, life: 12, gravity: .02, colors: ['#ffffff', '#cfe6fb', '#f5d888'], glow: true}, layers: [['minecraft:entity.player.attack.crit', .8, .85], ['minecraft:item.trident.hit', .7, 1.2]]}
  return s
}

// ---------------------------------------------------------------- 云崩二指
function yunbeng() {
  const s = new Scene('yunbeng_erzhi', 96, 2048), hand = loadHand(s), BURST = 53, X = [0, 0, 31]
  const banks = range(5).map(k => cloud.bank(s, k + 1, {wide: 8 + k % 3 * 1.6, deep: 6.5 + k % 2 * 1.5, tall: 3 + k % 3 * .7, puffs: 4 + k % 3}))
  const white = [2, 7].map(k => cloud.puff(s, k, ['#dfe6f2', '#f2f5fb', '#ffffff'])), dust = [3, 5, 9].map(k => cloud.puff(s, k, ['#8a7056', '#a88d6b', '#c4ab84', '#d8c49f'], 1.25, .25))
  const fingers = [{x: -5, turn: 9, strike: 22, contact: 24, lift: 28, flip: 1}, {x: 5, turn: -9, strike: 36, contact: 31.4, lift: 51, flip: -1}]

  // 云从四面压过来，被指头捅开，交会那一下整片荡开
  for (const i of range(17)) {
    const a = i * 2.399963, r = 5 + 24 * Math.sqrt((i + .2) / 17), home = [Math.sin(a) * r, 35.5 + H(i, 4) * 3.4, 30 + Math.cos(a) * r * .8], from = H(i) * 2
    s.actor({clip: banks[i % 5], phase: -1, from: Math.floor(from), to: 84, pose(t) {
      const come = rise(t, from, from + 9), push = Math.max(...fingers.map(f => pulse(t, f.strike - 2, 9))), flee = smooth((t - BURST) / 22), grow = come * (1 - rise(t, 64 + H(i, 9) * 8, 82))
      const out = mix(1.35, 1, come) + flee * .42
      return {m: chain(move(home[0] * out + Math.sin(t * .02 + i) * .6, home[1] + (1 - come) * 9 - push * 1.1 + flee * 3, (home[2] - 30) * out + 30), turnY(Math.round(H(i, 6) * 3) * PI / 2), size(grow, grow * (1 - push * .12), grow))}
    }})
  }

  fingers.forEach((f, n) => {
    const turn = f.turn * PI / 180, spot = (along, across = 0, y = 0) => add([f.x, y, 0], [Math.sin(turn) * along + Math.cos(turn) * across, 0, Math.cos(turn) * along - Math.sin(turn) * across]), foot = spot(f.contact), S = f.strike
    // 探下来，往上收一收，猛按到地，压住，再提回云里
    s.actor({clip: hand.clip, phase: n, from: S - 13, to: f.lift + 15, snap: [foot[0], foot[2]], pose(t) {
      const come = smooth((t - S + 13) / 6), wind = smooth((t - S + 7) / 4), slam = clamp((t - S + 3) / 3) ** 2.4, away = clamp((t - f.lift) / 10) ** 1.4
      let y = t < S - 3 ? mix(46, 13, come) + wind * 2.4 : mix(15.4, 0, slam)
      if (t >= S) y = -.45 * pulse(t, S + 2, 6) - (t < S + 2 ? .45 : 0) + away * 40 + (t < f.lift ? Math.sin(t * 2.4) * .03 : 0)
      return {m: chain(move(foot[0], y, foot[2]), turnY(turn), size(f.flip, 1, 1)), f: hand.last * (t < S ? slam : 1 - smooth((t - f.lift) / 8))}
    }})
    const center = spot(23.5)
    s.drape({phase: n, patch: ground.shadow(s.atlas, 15), at: [foot[0], foot[2]], span: [15, 15], from: S - 14, to: S, alpha: t => rise(t, S - 14, S - 2) * .95})
    s.drape({phase: n, patch: ground.fingerMark(s.atlas, n + 1), at: [center[0], center[2]], span: [11, 47], yaw: turn, from: S, to: 96, alpha: t => 1 - rise(t, 80, 95)})
    // 落指同一拍，整条八格宽的地面一起塌下去，尘土从两边翻起
    for (const side of [-1, 1]) for (const i of range(9)) {
      const at = spot(2.5 + i * 5.2 + H(i, side + 2, n) * 1.5, side * 3.9)
      s.actor({clip: dust[(i + n) % 3], phase: n, from: S, to: S + 17, snap: [at[0], at[2]], pose(t) { const u = (t - S) / 17, out = 1 - (1 - u) ** 2.2, k = Math.sin(clamp(u * .93 + .07) * PI) ** .7 * mix(.5, .95, out) * (.7 + H(i, n, side + 5) * .7); return {m: chain(move(at[0] + Math.cos(turn) * side * out * 2.8, .1 + out * 1.1 * k, at[2] - Math.sin(turn) * side * out * 2.8), turnY(i * 1.7), size(k))} }})
    }
    for (const i of range(9)) {
      const a = i * TAU / 9 + .2
      s.actor({clip: dust[i % 3], phase: n, from: S, to: S + 15, snap: [foot[0], foot[2]], pose(t) { const u = (t - S) / 15, out = 1 - (1 - u) ** 2.4, k = Math.sin(clamp(u * .9 + .1) * PI) ** .6 * mix(.6, 1.15, out) * (.75 + H(i, n) * .5); return {m: chain(move(...add(foot, polar(a, 3.8 + out * 4.2, .1 + out * k))), turnY(a), size(k))} }})
    }
    const line = range(10).flatMap(i => [-1, 1].map(e => spot(3 + i * 4.6, e * 3.4)))
    s.cue({tick: S, phase: n, kind: 'debris', points: line, count: 2, speed: .40, size: .46, snap: true})
    s.cue({tick: S, phase: n, kind: 'debris', points: range(8).map(i => add(foot, polar(i * TAU / 8, 4))), count: 2, speed: .46, size: .58, snap: true})
    s.cue({tick: S, phase: n, kind: 'bits', points: range(8).map(i => add(foot, polar(i * TAU / 8, 3.8, .6))), count: 3, speed: .34, size: .15, life: 15, gravity: .04, colors: ['#d9eadb', '#a6c4b5', '#f0c350'], snap: true})
    s.cue({tick: S, phase: n, kind: 'shake', at: foot, power: .62, reach: 46})
    sound(s, S - 6, n, spot(f.contact, 0, 14), ['minecraft:entity.breeze.shoot', 1.6, .5], ['minecraft:entity.ender_dragon.flap', 1.3, .55])
    sound(s, S, n, foot, ['minecraft:entity.generic.explode', 1.5, .52 + n * .05], ['minecraft:item.mace.smash_ground_heavy', 1.5, .62], ['minecraft:block.deepslate.break', 1.5, .5])
    sound(s, f.lift, n, spot(f.contact, 0, 4), ['minecraft:block.stone.break', 1.1, .55], ['minecraft:block.amethyst_block.chime', .9, .6])
  })

  // 两指交会，半空一圈云环炸开，地上的尘浪从八格推到十八格
  for (const [r0, r1, n, y, big] of [[2, 18, 20, 9, 1.75], [1, 12.5, 11, 9.6, 1.3]]) for (const i of range(n)) {
    const a = i * TAU / n + H(i, n) * .1
    s.actor({clip: white[i % 2], phase: 2, from: BURST, to: BURST + 23, pose(t) { const u = (t - BURST) / 14, out = 1 - (1 - clamp(u)) ** 2.3, k = mix(.5, big, out) * (1 - rise(t, BURST + 9, BURST + 23)) * (.85 + H(i, 3, n) * .3); return {m: chain(move(...add(X, polar(a, mix(r0, r1, out), y + (H(i, 5, n) - .5) * 1.4 + out * 1.2))), turnY(a), size(k, k * .8, k))} }})
  }
  for (const i of range(40)) {
    const a = i * TAU / 40 + H(i) * .1, snap = [X[0] + Math.sin(a) * 13, X[2] + Math.cos(a) * 13]
    s.actor({clip: dust[i % 3], phase: 2, from: BURST, to: BURST + 20, snap, pose(t) { const out = 1 - (1 - clamp((t - BURST) / 12)) ** 1.9, k = mix(.9, 1.7, out) * rise(t, BURST - 1, BURST + 2) * (1 - rise(t, BURST + 10, BURST + 20)) * (.6 + H(i, 8) * .7); return {m: chain(move(...add(X, polar(a, mix(8, 18, out) + (H(i, 4) - .5) * 1.6, .2 + Math.sin(clamp((t - BURST) / 16) * PI) * .7))), turnY(a), size(k))} }})
  }
  const rim = (r, n, y = 0) => range(n).map(i => add(X, polar(i * TAU / n, r, y)))
  s.cue({tick: BURST, phase: 2, kind: 'bits', points: rim(3, 14, 9), count: 5, speed: .42, size: .22, life: 20, gravity: .02, colors: ['#ffffff', '#dcebff', '#f0c350']})
  s.cue({tick: BURST, phase: 2, kind: 'debris', points: rim(9, 16), count: 1, speed: .36, size: .36, snap: true})
  s.cue({tick: BURST + 5, phase: 2, kind: 'debris', points: rim(14, 20), count: 1, speed: .30, size: .32, snap: true})
  s.cue({tick: BURST, phase: 2, kind: 'shake', at: X, power: .55, reach: 46})
  sound(s, 1, -1, [0, 14, 16], ['minecraft:entity.lightning_bolt.thunder', .34, .58], ['minecraft:entity.breeze.idle_ground', 1.2, .5])
  sound(s, BURST, 2, add(X, [0, 6, 0]), ['minecraft:entity.lightning_bolt.thunder', .95, .9], ['minecraft:entity.generic.explode', 1.3, .7], ['minecraft:entity.breeze.wind_burst', 1.5, .6])
  s.hit = {bits: {count: 12, speed: .32, size: .14, life: 13, gravity: .03, colors: ['#d9eadb', '#ffffff', '#f0c350']}, layers: [['minecraft:entity.player.attack.strong', 1, .6], ['minecraft:block.stone.break', .8, .7]]}
  return s
}

// ---------------------------------------------------------------- 离火围场
function lihuo() {
  const s = new Scene('lihuo_weichang', 122, 1024), C = [0, 0, 17], GAP = .2218, CLOSE = 24, SWEEP = 48, FLARE = 78, F = fire.FRAMES
  // 每半圈八段。四种段轮流用，起燃和火苗的相位各自错开
  const PER = 8, EDGE = GAP + .12, HALF = (PI - 2 * EDGE) / PER / 2
  const walls = [1, 2, 3, 4].map(seed => fire.arc(s, {seed, half: HALF, rows: [[21.0, 2 + seed % 2, 8.5, 13.5, 1.5, .14], [18.5, 3, 5.2, 9.0, 1.3, .03], [16.1, 3, 2.0, 4.2, .9, -.08]]}))
  const low = [11, 12, 13].map(seed => fire.arc(s, {seed, half: HALF, rows: [[21.1, 3, 2.4, 4.0, 1.05, .06], [19.2, 3, 1.5, 2.8, .85, -.04]]}))
  const posts = k => range(2).map(v => fire.burn(s, [[0, 21.0, 0, 15.9 * k, 1.7 * mix(.8, 1, k), .14, 90 + v], [.3, 18.5, 0, 10.6 * k, 1.45 * mix(.8, 1, k), .03, 94 + v], [-.1, 16.1, 0, 5 * mix(.7, 1, k), 1.0, -.08, 98 + v]]))
  const tall = posts(1), half = posts(.5), small = [21, 22, 23].map(seed => fire.burn(s, [[0, 0, 0, 2.1 + seed % 3 * .5, .62, -.02, seed]]))
  const beat = (t, k) => ((t / 2 + k * 3) % F + F) % F

  // 矮到四成以下就往地里沉，不把火压成一片
  const place = a => ({snap: [C[0] + Math.sin(a) * 18.5, C[2] + Math.cos(a) * 18.5], m: (v, high) => chain(move(C[0], -Math.max(0, .4 - v) * (high * 1.3 + 1), C[2]), turnY(a), size(1, Math.max(.4, v), 1))})
  const fallen = t => 1 - rise(t, 58, 69)
  for (const side of [-1, 1]) for (const i of range(PER)) {
    // near 为 0 时紧挨施法者身前的缺口，为 1 时在最远处
    const a = side * (PI - EDGE - HALF * (2 * i + 1)), near = i / (PER - 1), begin = 11 + near * 7, k = i + (side > 0 ? 5 : 0), p = place(a)
    const scale = i === 0 ? .50 : i === 1 ? .74 : 1
    s.actor({clip: walls[(i + (side > 0 ? 2 : 0)) % 4], from: Math.floor(begin), to: 69, snap: p.snap, pose(t) { const up = rise(t, begin, begin + 6), y = scale * (up + Math.sin(up * PI) * .12 + pulse(t, CLOSE, 9) * .14 + pulse(t, SWEEP, 9) * .10) * fallen(t); return {m: p.m(y, 13.5), f: beat(t, k)} }})
    s.actor({clip: low[(i + (side > 0 ? 1 : 0)) % 3], phase: 2, from: 60, to: 109, snap: p.snap, pose(t) { const u = Math.min(t, FLARE + 2) === FLARE + 2 ? t - 2 : Math.min(t, FLARE), y = rise(t, 60, 70) * (1 - .35 * rise(t, 72, 77) * (1 - rise(t, 77, 78))) * (1 + pulse(u, FLARE, 13) * 1.35 * rise(t, 76, 78)) * (1 - rise(t, 92 + near * 4, 106 + near * 3)); return {m: p.m(y, 4), f: beat(t, k + 1)} }})
  }
  // 两个缺口各立一对火柱。身前那对矮一半，不挡视线
  for (const [gate, set, h] of [[PI, half, 1], [0, tall, 1]]) for (const side of [-1, 1]) {
    const a = gate + side * (GAP + .055), k = side + 2 + (gate ? 4 : 0), p = place(a), begin = gate ? 10 : 18
    s.actor({clip: set[side > 0 ? 1 : 0], from: begin, to: 108, snap: p.snap, pose(t) { const up = rise(t, begin, begin + 6), y = h * (up + Math.sin(up * PI) * .15 + pulse(t, CLOSE, 9) * .10) * mix(1, gate ? .55 : .42, 1 - fallen(t)) * (1 + pulse(t, FLARE, 12) * .25) * (1 - rise(t, 92, 107)); return {m: p.m(y, gate ? 8 : 16), f: beat(t, k)} }})
  }

  // 火鸟从场心腾起，贴地扑出去，命中后拉高散成火星
  const bird = loadPhoenix(s)
  s.actor({clip: bird.clip, phase: 1, from: 39, to: 71, snap: [0, 26], pose(t) {
    const born = rise(t, 39, 44), gone = rise(t, 61, 71), u = t < SWEEP ? t : t < SWEEP + 2 ? SWEEP : t - 2, go = clamp((u - 40) / 18)
    const at = add(C, [0, 2.2 + rise(u, 40, 45) * 4.4 - rise(u, 45, 48) * 1.6 + clamp((u - 50) / 18) ** 1.7 * 15, mix(-.5, 25, go ** 1.15)])
    const pitch = -(rise(u, 40, 44) * .30 - rise(u, 45, 48) * .22 + rise(u, 51, 62) * .46)
    const flap = u < 44 ? mix(.5, .78, rise(u, 39, 43)) : u < SWEEP ? mix(.78, -.16, smooth((u - 44) / 4)) : u < 54 ? mix(-.16, .62, smooth((u - 48) / 6)) : u < 58 ? mix(.62, -.08, smooth((u - 54) / 4)) : mix(-.08, .42, smooth((u - 58) / 8))
    const k = mix(.35, 1, born) * (1 - gone) + .001
    return {m: chain(move(...at), turnX(pitch), size(k * mix(.6, 1, born), k, k)), f: bird.frame(flap)}
  }})
  // 扇形地火，前缘在命中那一拍推到十八格
  const SPREAD = 52.5 * PI / 180
  for (const [r, n, h] of [[3.4, 4, .8], [6.8, 8, .95], [10.2, 12, 1.1], [13.6, 15, 1.25], [17, 18, 1.45]]) for (const i of range(n)) {
    const a = mix(-SPREAD + .04, SPREAD - .04, n === 1 ? .5 : i / (n - 1)) + (H(i, n) - .5) * .05, d = r + (H(i, n, 2) - .5) * .7, at = add(C, polar(a, d)), begin = 42 + r / 3, stay = 9 + H(i, n, 3) * 6
    s.actor({clip: small[i % 3], phase: 1, from: Math.floor(begin), to: Math.ceil(begin + stay + 4), snap: [at[0], at[2]], pose(t) { const k = rise(t, begin, begin + 2.5) * (1 - rise(t, begin + stay - 3, begin + stay + 3)); return {m: chain(move(...at), turnY(a), size(mix(.8, 1.25, k) * h, k * h * 1.25 + .001, mix(.8, 1.25, k) * h)), f: beat(t, i + n)} }})
  }

  const gap = (x, z) => { const a = Math.abs(Math.atan2(x, z)); return Math.min(a, PI - a) < GAP }
  const ring = (x, z) => { const r = Math.hypot(x, z); return gap(x, z) || r < 14.4 || r > 22.9 ? 0 : clamp(Math.min(r - 14.4, 22.9 - r) / 1.1 + .15) }
  const fan = (x, z) => { const r = Math.hypot(x, z), a = Math.abs(Math.atan2(x, z)); return r > 18.2 || a > SPREAD + .03 ? 0 : clamp(Math.min(18.2 - r, (SPREAD + .03 - a) * r) / 1.6 + .05) * .62 }
  s.drape({patch: ground.scorch(s.atlas, 46, ring, 3), at: [C[0], C[2]], span: [46, 46], from: 15, to: 122, alpha: t => rise(t, 15, 26) * (1 - rise(t, 110, 122))})
  s.drape({patch: ground.embers(s.atlas, 46, ring, 5), at: [C[0], C[2]], span: [46, 46], mode: 'glow', from: 18, to: 122, alpha: t => rise(t, 18, 28) * (.62 + .2 * Math.sin(t * .35)) * (1 - rise(t, 108, 121))})
  s.drape({phase: 1, patch: ground.scorch(s.atlas, 38, fan, 8), at: [C[0], C[2]], span: [38, 38], from: 46, to: 122, alpha: t => rise(t, 46, 49) * (1 - rise(t, 104, 120))})
  s.drape({phase: 1, patch: ground.embers(s.atlas, 38, (x, z) => fan(x, z) * 1.7, 4), at: [C[0], C[2]], span: [38, 38], mode: 'glow', from: 47, to: 100, alpha: t => pulse(t, 47, 52) * .9})

  const spots = (r0, r1, n, y = 0) => range(n).map(i => { const a = mix(GAP + .05, PI - GAP - .05, H(i, 21)) * (i % 2 ? 1 : -1); return add(C, polar(a, mix(r0, r1, H(i, 22)), y + H(i, 23) * 2)) })
  const SPARK = {colors: ['#ffe98a', '#ffcb4d', '#fb7d24', '#ec541d'], glow: true}
  s.cue({tick: 16, until: 62, every: 1, pick: 4, kind: 'bits', points: spots(15.5, 21.5, 60, 2), count: 1, speed: .05, up: .16, size: .17, life: 26, gravity: -.004, ...SPARK})
  s.cue({tick: 64, until: 104, every: 1, pick: 2, phase: 2, kind: 'bits', points: spots(18.3, 21.7, 40, .5), count: 1, speed: .04, up: .10, size: .13, life: 20, gravity: -.003, ...SPARK})
  s.cue({tick: CLOSE, kind: 'bits', points: spots(16, 21, 40, 1), count: 3, speed: .20, up: .16, size: .19, life: 20, gravity: .008, ...SPARK})
  s.cue({tick: CLOSE, kind: 'shake', at: C, power: .30, reach: 36})
  const fanned = range(22).map(i => add(C, polar((H(i) - .5) * 1.75, 3 + H(i, 5) * 14.5, .4)))
  s.cue({tick: SWEEP, phase: 1, kind: 'bits', points: fanned, count: 4, speed: .24, up: .14, size: .18, life: 18, gravity: .012, snap: true, ...SPARK})
  s.cue({tick: SWEEP, phase: 1, kind: 'debris', points: fanned.filter((_, i) => i % 2), count: 1, speed: .28, size: .26, snap: true})
  s.cue({tick: SWEEP, phase: 1, kind: 'shake', at: add(C, [0, 0, 8]), power: .40, reach: 36})
  s.cue({tick: 62, until: 70, every: 1, pick: 6, phase: 1, kind: 'bits', points: range(40).map(i => add(C, [(H(i) - .5) * 20, 14 + H(i, 1) * 6, 16 + H(i, 2) * 9])), count: 2, speed: .09, size: .2, life: 20, gravity: .012, ...SPARK})
  s.cue({tick: FLARE, phase: 2, kind: 'bits', points: spots(18.3, 21.7, 44, .6), count: 4, speed: .22, up: .2, size: .18, life: 20, gravity: .012, ...SPARK})
  s.cue({tick: FLARE, phase: 2, kind: 'debris', points: spots(18.3, 21.7, 18), count: 1, speed: .34, size: .30, snap: true})
  s.cue({tick: FLARE, phase: 2, kind: 'shake', at: C, power: .44, reach: 38})
  sound(s, 5, -1, [0, 1, 1], ['minecraft:item.flintandsteel.use', .8, .7], ['minecraft:entity.blaze.ambient', .6, .6])
  sound(s, 13, 0, [0, 1, 2], ['minecraft:item.firecharge.use', 1.4, .6], ['minecraft:entity.blaze.shoot', .8, .55])
  sound(s, CLOSE, 0, C, ['minecraft:entity.generic.explode', .85, .82], ['minecraft:item.firecharge.use', 1.8, .5], ['minecraft:block.fire.ambient', 2, .6])
  sound(s, CLOSE + 12, 0, C, ['minecraft:block.fire.ambient', 2, .75])
  sound(s, 40, 1, add(C, [0, 4, 0]), ['minecraft:entity.phantom.swoop', 1.6, .6], ['minecraft:entity.blaze.shoot', 1.1, .7])
  sound(s, SWEEP, 1, add(C, [0, 3, 8]), ['minecraft:entity.ender_dragon.flap', 1.8, .7], ['minecraft:entity.generic.explode', .95, .95])
  sound(s, FLARE - 6, 2, C, ['minecraft:entity.blaze.shoot', 1.3, .5])
  sound(s, FLARE, 2, C, ['minecraft:item.firecharge.use', 2, .48], ['minecraft:entity.generic.explode', 1.05, .66])
  sound(s, 98, 2, C, ['minecraft:block.fire.extinguish', .8, .6])
  s.hit = {bits: {count: 10, speed: .22, up: .08, size: .13, life: 14, gravity: .006, ...SPARK}, layers: [['minecraft:entity.generic.burn', .6, .8], ['minecraft:item.firecharge.use', .5, 1.2]]}
  return s
}

const ARTS = {tianhe_jianpu: tianhe, yunbeng_erzhi: yunbeng, lihuo_weichang: lihuo}
module.exports = {ARTS, SCENES: Object.keys(ARTS)}
