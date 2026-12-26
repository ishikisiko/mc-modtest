// The same wind-up and release poses as the 32-unit study. Actual travel is server-owned.
const {
  skeleton,
  root,
  joint,
  point,
  rest,
  rad,
  sin,
  cos,
  mix,
  clamp,
  smooth,
  hold,
  norm,
  dot,
  minus,
  unit,
} = require('./rig.cjs');
const blendVec = (a, b, q) => a.map((v, i) => mix(v, b[i], q));
const restAt = (n, x, yaw, z = 0) => ({
  tilt: 0,
  wind: 0,
  lean: 0,
  coil: 0,
  lift: 0,
  step: 0,
  ...rest[n],
  at: [x, 0, z],
  yaw,
});
const plusPose = (pose, b, q = 1) => {
  for (const [key, val] of Object.entries(b)) {
    pose[key] = Array.isArray(val) ? blendVec(pose[key], val, q) : mix(pose[key] ?? 0, val, q);
  }
};
// Point only at a committed world-space mark, never at a moving target.
function tipToward(p, mark, weight) {
  if (weight <= 0) return;
  const body = joint(joint(root(), ...p.at, 0, p.yaw), 0, 29 - p.drop, 0, p.pitch, p.twist, p.lean);
  const trunk = joint(body, 0, -29, 0);
  const d = norm(minus(mark, point(trunk, ...p.right)));
  const local = trunk.axes.map((v) => dot(v, d));
  p.blade = blendVec(p.blade, local, weight);
}
const full = Math.PI * 2;
const frac = (a, b, t) => clamp((t - a) / (b - a));
const swing = (t, start, impact, rest, finish) => hold(t, start, impact, rest, finish);
function basePose(i, t) {
  const p = restAt(i, 0, 90);
  const breath = 0.54 * sin(t * 4);
  p.pitch += breath;
  p.drop += breath * 0.42;
  p.turn += sin(t * 2.8) * 1.7;
  return p;
}

function cutLane(t, m) {
  const p = basePose(0, t);
  const [lock, start, stop, repeat, finish] = m.beats;
  const coil = swing(t, 0, lock, start, start + 0.16);
  plusPose(
    p,
    {
      right: [-13.1, 32, -9.3],
      left: [9, 42, 18.5],
      twist: -41,
      turn: 39,
      drop: 6.21,
      pitch: 12,
      stride: 9.1,
      blade: [-0.33, 0.39, -1],
      width: 2.12,
    },
    coil,
  );
  const q = frac(start, stop, t);
  const lunge = swing(t, lock, start + 0.14, stop, stop + 0.34);
  plusPose(
    p,
    {
      right: [-22, 34.8, 11.4],
      left: [11.83, 35, -9.13],
      twist: 9,
      turn: -11,
      pitch: 20,
      lean: 3.8,
      stride: 12.51,
      drop: 6.81,
      wind: 1.24,
      blade: [-1, -0.03, -0.32],
    },
    lunge,
  );
  p.at[0] = m.reach * unit * smooth(start, stop, t);
  p.lift = 3.17 * sin(q * Math.PI);
  p.step = sin(q * full * 1.6);
  const turn = smooth(stop - 0.05, stop + 0.32, t);
  const sheathe = swing(t, stop - 0.02, stop + 0.32, repeat + 0.1, finish + 0.58);
  p.yaw -= m.returnYaw * turn;
  plusPose(
    p,
    {
      right: [-5.19, 34, 15.21],
      left: [9.3, 32, 6.73],
      twist: -24,
      turn: 17,
      pitch: 5.43,
      drop: 3.76,
      blade: [1, 0.09, 0.36],
      wind: 0.67,
    },
    sheathe,
  );
  tipToward(p, [0, 29, 20], sheathe);
  return p;
}

function turningSwords(t, m) {
  const [lock, first, second, out] = m.beats;
  const p = basePose(0, t);
  const a = smooth(lock, first, t);
  const b = smooth(second, out, t);
  const action = swing(t, 0.03, lock, second + 0.12, out + 0.57);
  p.yaw = 90 + 360 * b;
  plusPose(
    p,
    {
      twist: mix(-34, 23, a),
      turn: mix(33, -19, a),
      lean: -5 + 14 * b,
      pitch: 4 + 5 * b,
      drop: 3.27 + 3 * sin(b * Math.PI),
      width: 1.56,
      stride: 7.26 - 13.74 * a,
      right: [-16 + 19 * a, 38 + 5 * b, 13.21],
      left: [13, 39, -6],
      wind: 0.61 + 0.71 * sin(Math.PI * b),
    },
    action,
  );
  const slash = (a - 0.5) * m.arc;
  const strike = 90 + slash + 360 * b;
  const focus = [sin(strike * rad) * 62, 44 - a * 15 + 17 * b, cos(strike * rad) * 62];
  tipToward(p, focus, action);
  return p;
}

function retreatMoon(t, m) {
  const [mark, cast, pass, fade] = m.beats;
  const p = basePose(0, t);
  const ready = swing(t, 0, mark, mark + 0.02, cast);
  const cut = swing(t, mark, cast, cast + 0.26, pass + 0.33);
  const leave = smooth(m.steps[0].start / 20, m.steps[0].end / 20, t);
  plusPose(
    p,
    {
      pitch: 10,
      twist: -45,
      turn: 44,
      right: [-16.2, 45.3, 3.9],
      left: [9.7, 39.8, 16.63],
      blade: [-0.82, 0.9, -0.1],
      drop: 4.5,
    },
    ready,
  );
  plusPose(
    p,
    {
      pitch: -7,
      twist: 27,
      turn: -25,
      right: [-8.73, 36.69, 19.6],
      left: [10, 30, -7],
      drop: 2,
      blade: [0.6, -0.38, 0.91],
      wind: -0.34,
    },
    cut,
  );

  p.at[1] = sin(leave * Math.PI) * 8.4;
  p.stride += sin(leave * Math.PI) * 5.93;
  return p;
}

function threeStars(t, m) {
  const [rise, ...casts] = m.beats;
  const p = basePose(0, t);
  const lift = swing(t, 0, rise, casts[2] + 0.29, casts[2] + 0.99);
  let send = 0;
  for (const fire of casts) send += swing(t, fire - 0.15, fire, fire + 0.06, fire + 0.23);
  plusPose(
    p,
    {
      left: [9, 58 - send * 13, 16 + 4 * send],
      right: [-15.36, 27.54, 7.77],
      pitch: -3 + 8 * send,
      twist: -25 + 12 * send,
      turn: 20,
      tilt: 2,
      blade: [-0.88, -0.44, 0.23],
      wind: 0.31 + send * 0.53,
    },
    lift,
  );
  return p;
}

function threeBeats(t, m) {
  const [aim, jab, hook, turn, punch, vanish] = m.beats;
  const p = basePose(1, t);
  const guard = swing(t, 0, aim, jab, jab + 0.31);
  const first = swing(t, aim, jab, jab + 0.1, jab + 0.4);
  const second = swing(t, jab + 0.14, hook, hook + 0.07, hook + 0.4);
  const coil = swing(t, hook + 0.06, turn, punch - 0.16, punch);
  const release = swing(t, punch - 0.24, punch, punch + 0.19, punch + 0.71);
  const rest = swing(t, punch + 0.29, punch + 0.68, vanish + 0.16, vanish + 0.68);
  plusPose(
    p,
    { drop: 4.22, pitch: 11, twist: 18, turn: -19, left: [9, 43.24, 3.71], right: [-10.04, 38.97, 15.4] },
    guard,
  );
  plusPose(
    p,
    {
      twist: -20,
      turn: 17,
      pitch: 11,
      drop: 4.22,
      stride: 10.44,
      left: [8.09, 41, 22.19],
      right: [-12.52, 36.6, 5.46],
      wind: 0.86,
    },
    first,
  );
  plusPose(
    p,
    {
      twist: 38,
      pitch: 12,
      turn: -32,
      stride: -10.2,
      drop: 3.81,
      lean: 7.2,
      right: [3.36, 42, 16.04],
      left: [9.7, 37, 8.1],
      wind: 1.08,
    },
    second,
  );
  plusPose(
    p,
    {
      drop: 6.71,
      twist: -34,
      turn: 30,
      pitch: 9,
      width: 3.53,
      stride: 8.48,
      right: [-15.2, 31, 1.6],
      left: [10.92, 46.71, 17.16],
      coil: 1,
    },
    coil,
  );
  plusPose(
    p,
    {
      right: [-6.41, 39.31, 21.31],
      left: [13, 30.68, 1.79],
      pitch: 16,
      lean: -6,
      drop: 6.21,
      twist: 13,
      turn: -14,
      stride: -12.32,
      wind: 1.17,
      coil: 1,
    },
    release,
  );
  plusPose(p, { right: [-12.1, 26.77, 7.74], left: [10.78, 28, 8.31], pitch: 13.12, drop: 4.83, coil: 0 }, rest);

  return p;
}

function bodyRush(t, m) {
  const [aim, run, brake, release] = m.beats;
  const p = basePose(1, t);
  const down = swing(t, 0, aim, run, run + 0.31);
  const press = swing(t, aim, run + 0.07, brake, release);
  const stop = swing(t, brake - 0.15, brake + 0.14, release, release + 0.51);
  const stride = smooth(run, brake, t);
  plusPose(
    p,
    {
      right: [-15, 41, 8.68],
      left: [4.1, 42.16, 14.51],
      twist: -39,
      turn: 35,
      pitch: 14.8,
      drop: 7.6,
      lean: 7.24,
      stride: 11.2,
      width: 2.91,
    },
    down,
  );
  plusPose(
    p,
    {
      right: [-11.01, 40, 2.82],
      left: [-2.6, 40.7, 9.19],
      pitch: 23.7,
      twist: 52,
      turn: -45,
      lean: -15.04,
      drop: 7.05,
      stride: -12.23,
      wind: 1.22,
      coil: 0.9,
    },
    press,
  );
  plusPose(
    p,
    {
      twist: 37,
      turn: -29,
      drop: 9.4,
      lean: -10,
      pitch: 12,
      stride: -14.26,
      width: 2.84,
      right: [-8.7, 34.56, 10.72],
      left: [1.33, 44, 8.1],
      wind: 0.82,
    },
    stop,
  );

  p.step = sin(stride * full * 1.5);
  p.lift = 4 * Math.abs(p.step);
  return p;
}

function shiverRings(t, m) {
  const [coil, burstAt, end] = m.beats;
  const p = basePose(1, t);
  const raise = swing(t, 0, coil, burstAt - 0.16, burstAt + 0.04);
  const release = swing(t, burstAt - 0.17, burstAt + 0.09, end - 0.05, end + 0.54);
  plusPose(
    p,
    {
      right: [2.39, 45.96, 14.21],
      left: [-4.59, 41.06, 16.86],
      width: 2.76,
      twist: -7.9,
      turn: 9.2,
      pitch: 12.82,
      stride: -1,
      drop: 6.49,
      coil: 1,
    },
    raise,
  );
  plusPose(
    p,
    {
      right: [-28.82, 43.7, 7.15],
      left: [28.82, 43.7, 7.15],
      width: 3.31,
      drop: 4,
      pitch: -7.4,
      twist: 0,
      turn: -2,
      tilt: -8,
      stride: 2.1,
      wind: 1.03,
    },
    release,
  );
  return p;
}

function skyUppercut(t, m) {
  const [lock, release, end] = m.beats;
  const p = basePose(1, t);
  const gather = swing(t, 0, lock, release - 0.2, release + 0.04);
  const upstroke = swing(t, release - 0.22, release + 0.09, end - 0.22, end + 0.46);
  const relax = swing(t, end - 0.18, end + 0.24, end + 0.35, end + 0.79);
  plusPose(
    p,
    {
      twist: -44,
      turn: 37,
      right: [-12.23, 24, 4.19],
      left: [6.12, 40.49, 14.29],
      pitch: 16.46,
      drop: 8.03,
      lean: 11,
      stride: 9,
      coil: 0.95,
      width: 2.21,
    },
    gather,
  );
  plusPose(
    p,
    {
      twist: 26,
      turn: -20,
      pitch: -9.76,
      drop: 1.41,
      lean: -5,
      tilt: -24,
      right: [-6.33, 61.93, 12.62],
      left: [11.8, 30.2, -1.6],
      wind: 1,
      coil: 1,
      stride: -8.31,
    },
    upstroke,
  );
  plusPose(p, { right: [-17, 32.61, 11.84], drop: 4.43, twist: 6, turn: -4, pitch: 5 }, relax);

  return p;
}

function lotus(t, m) {
  const [lock, cast, arrive, open, end] = m.beats;
  const p = basePose(2, t);
  const ready = swing(t, 0.01, lock, lock + 0.04, cast + 0.02);
  const offer = swing(t, lock, cast, arrive + 0.1, open + 0.31);
  const flourish = swing(t, arrive, open + 0.15, end - 0.12, end + 0.29);
  plusPose(p, { right: [-8.21, 40, 10.13], left: [8.62, 37.15, 14.87], twist: -17, turn: 17, drop: 3.16 }, ready);
  plusPose(
    p,
    {
      right: [-6.61, 45.45, 21.04],
      left: [12.33, 36, 0],
      twist: 21,
      turn: -21,
      tilt: -8,
      pitch: 7,
      stride: 8.14,
      drop: 3.42,
      wind: 0.86,
    },
    offer,
  );
  plusPose(
    p,
    {
      right: [-24, 43.81, 9.44],
      left: [24.13, 46.16, 9.63],
      twist: 5,
      turn: -4,
      pitch: -6,
      wind: 0.69,
      drop: 1.53,
      width: 1.46,
    },
    flourish,
  );
  return p;
}

function twinWisps(t, m) {
  const [raise, start, expand, end] = m.beats;
  const p = basePose(2, t);
  const prepare = swing(t, 0, raise, start, start + 0.3);
  const circle = swing(t, raise, start + 0.37, end - 0.17, end + 0.33);
  plusPose(p, { right: [-10, 42, 12.83], left: [10, 42.1, 12.72], twist: -17, turn: 19, drop: 2.2 }, prepare);
  plusPose(
    p,
    {
      right: [-24, 40.1, 9.72],
      left: [24.57, 43.6, 8.91],
      twist: 19,
      turn: -21,
      wind: 0.91,
      pitch: 1.2,
      drop: 3.61,
    },
    circle,
  );
  p.yaw += 360 * smooth(start, end, t);
  return p;
}

function greenMist(t, m) {
  const [aim, push, expand, end] = m.beats;
  const p = basePose(2, t);
  const ready = swing(t, 0, aim, aim + 0.01, push + 0.12);
  const action = swing(t, aim, push, push + 0.48, expand + 0.55);
  plusPose(
    p,
    {
      right: [-14, 42, 11.5],
      left: [-4.61, 36.8, 13.34],
      twist: -26,
      turn: 22,
      pitch: 8,
      stride: 4.41,
      drop: 3.94,
    },
    ready,
  );
  plusPose(
    p,
    {
      right: [-17.41, 43, 15.32],
      left: [15.6, 41, 17.22],
      twist: 15,
      turn: -13,
      pitch: 9.2,
      drop: 2.36,
      wind: 1,
      lean: 4,
      stride: 7.44,
    },
    action,
  );
  return p;
}

function restoreBreath(t, m) {
  const [take, drink, heal, relax] = m.beats;
  const p = basePose(2, t);
  const reach = swing(t, 0, take, take + 0.05, drink - 0.12);
  const mouth = swing(t, take + 0.03, drink, drink + 0.21, heal + 0.13);
  const calm = swing(t, drink + 0.12, heal, relax, relax + 0.51);
  plusPose(
    p,
    { right: [-5.14, 31.27, 10.05], left: [14, 40.36, 9.64], twist: -15, turn: 12, pitch: 10.4, tilt: 17 },
    reach,
  );
  plusPose(
    p,
    {
      right: [-3.51, 48.01, 12.44],
      left: [12.15, 34.63, 11.71],
      twist: 2,
      turn: -6,
      tilt: -18.1,
      pitch: -5,
      drop: 1.21,
    },
    mouth,
  );
  plusPose(
    p,
    { right: [-14.83, 35.01, 10.12], left: [16.63, 36, 10.22], tilt: -8.3, twist: -3, turn: 5, wind: 0.32 },
    calm,
  );
  return p;
}

const attacks = {
  lingering_cut: cutLane,
  returning_wind: turningSwords,
  swallow_return: retreatMoon,
  star_swords: threeStars,
  triple_break: threeBeats,
  shoulder_rush: bodyRush,
  bronze_wave: shiverRings,
  sky_punch: skyUppercut,
  fire_lotus: lotus,
  twin_flames: twinWisps,
  jade_mist: greenMist,
  restore_pill: restoreBreath,
};

// Walk and run share the planted-foot convention used by BeastGait. The planted
// foot recedes in local Z while the other foot lifts and comes forward.
function gait(index, fraction, running) {
  const p = restAt(index, 0, 0);
  const a = fraction * full;
  p.stride = (running ? 10.5 : 6.5) * sin(a);
  p.step = cos(a);
  p.lift = running ? 5.7 : 3.8;
  p.drop += 0.9 * Math.cos(a * 2);
  p.pitch += running ? 7 : 2;
  p.wind = running ? 0.7 : 0.26;
  p.twist += (running ? 10 : 6) * sin(a);
  p.turn -= 0.7 * (p.twist - rest[index].twist);
  for (const [side, key] of [
    [1, 'left'],
    [-1, 'right'],
  ]) {
    p[key] = plusOffset(p[key], 0, -1.6 * Math.abs(cos(a)), (running ? 5.3 : 3.6) * -side * sin(a));
  }
  return p;
}
function plusOffset(v, x, y, z) {
  return [v[0] + x, v[1] + y, v[2] + z];
}

const actors = { lu_tingzhou: 0, han_fushan: 1, wen_jiansu: 2 };

function compile(name, config) {
  const i = actors[name];
  const source = config.fighters[name];
  const bind = skeleton(i, {}, true);
  const clips = {};
  function clip(key, ticks, loop, poseAt) {
    const frames = [];
    for (let tick = 0; tick <= ticks; tick++) {
      const tree = skeleton(i, poseAt(tick / ticks, tick / 20));
      if (tree.length !== bind.length) throw Error(key + ' changed the joint count');
      frames.push(
        tree.map((node, j) => {
          const a = bind[j];
          if (a.parent !== node.parent || a.label !== node.label || a.mat !== node.mat)
            throw Error(key + ' changed joint ' + j);
          const state = [...node.position, ...node.rotation];
          if (node.size) state.push(...node.size.map((size, k) => size / a.size[k]));
          if (!state.every(Number.isFinite)) throw Error(key + ' invalid pose at ' + tick);
          return state;
        }),
      );
    }
    clips[key] = { loop, frames };
  }
  clip('idle', 48, true, (q) => {
    const p = restAt(i, 0, 0);
    p.pitch += 0.74 * sin(full * q);
    p.tilt -= 1.2 * sin(full * q);
    p.drop += 0.32 * sin(full * q);
    p.wind = 0.13 * sin(full * q);
    return p;
  });
  // 住处的动作不进入选招器。拳击落点与服务端练功声在第 10、20、30 刻对齐。
  clip('residence', i === 1 ? 44 : 72, i !== 1, (q, t) => {
    const p = restAt(i, 0, 0);
    const v = sin(full * q);
    if (i === 0) {
      p.drop = 12.3 + .37 * v;
      p.pitch = 9 + 1.3 * v;
      p.stride = 1;
      p.turn += 8 * v;
      p.right = [-7.4, 29.4 + v, 18];
      p.left = [7, 33 + v, 15];
    } else if (i === 1) {
      const tick = t * 20;
      const right = hold(tick, 3, 10, 11, 17) + hold(tick, 23, 30, 32, 41);
      const left = hold(tick, 13, 20, 21, 27);
      p.right = blendVec(p.right, [-5, 40, 31], right);
      p.left = blendVec(p.left, [3, 39, 30], left);
      p.twist += 37 * right - 21 * left;
      p.turn -= 27 * right - 15 * left;
      p.drop += 2.8 * (right + left);
      p.pitch += 4.6 * (right + left);
      p.wind = .3 * (right + left);
    } else {
      p.pitch += 7 + 3 * v;
      p.tilt += 13 - 3 * v;
      p.turn += v * 14;
      p.right = [-10 + 6 * cos(full * q), 27 - 3 * v, 18 + 4 * v];
      p.left = [8, 31 + 2 * v, 16];
    }
    return p;
  });
  clip('walk', 20, true, (q) => gait(i, q, false));
  clip('run', 15, true, (q) => gait(i, q, true));
  for (const [name, ticks, strength] of [
    ['stagger', 10, 1],
    ['hurt', 8, 0.43],
  ]) {
    clip(name, ticks, false, (q) => {
      const p = restAt(i, 0, 0);
      const v = hold(q, 0, 0.22, 0.38, 1) * strength;
      p.pitch -= 24 * v;
      p.lean += 10 * v;
      p.tilt -= 9 * v;
      p.drop += 5 * v;
      p.wind -= 0.38 * v;
      p.left = plusOffset(p.left, 3 * v, -5 * v, -3 * v);
      return p;
    });
  }
  clip('death', 20, false, (q) => {
    const p = restAt(i, 0, 0);
    const v = smooth(0.08, 0.85, q);
    p.pitch += 17 * sin(q * Math.PI);
    p.drop += 8 * v;
    p.wind = -0.2 * v;
    p.lean += 6 * v;
    p.tilt -= 12 * v;
    p.fall = -86 * v;
    p.at[1] = 12 * v * v;
    return p;
  });
  for (const move of source.moves) {
    const spec = { ...move, beats: move.beats.map((t) => t / 20), arc: config.sweep.degrees,
      returnYaw: config.sweep.return_yaw };
    clip(move.id, move.ticks, false, (_, time) => {
      const p = attacks[move.id](time, spec);
      // The diagonal study faced +X. The in-game root faces +Z and its
      // horizontal travel already comes from the server's swept step.
      p.yaw -= 90;
      p.at[0] = 0;
      return p;
    });
  }
  return { bind, clips };
}

if (require.main === module) {
  const fs = require('node:fs');
  const config = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
  process.stdout.write(JSON.stringify(compile(process.argv[3], config)));
}
