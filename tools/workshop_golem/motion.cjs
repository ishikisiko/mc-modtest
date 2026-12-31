"use strict";

const GOLEM_ACTIONS = [
  { id: "idle", label: "待机", duration: 5.6 },
  { id: "walk", label: "走路", duration: 1.12 },
  { id: "work", label: "操作工位", duration: 3.8 },
  { id: "greet", label: "听令作揖", duration: 3.2 }
];

// 模型空间：向前为 -Z，向下为 +Y。旋转均为弧度。
const golemPose = (() => {
  const TAU = 2 * Math.PI;
  const { sin, cos } = Math;
  const cache = new WeakMap();
  const add = (a, b) => a.map((v, i) => v + b[i]);
  const sub = (a, b) => a.map((v, i) => v - b[i]);
  const scale = (v, k) => v.map(x => x * k);
  const dot = (a, b) => a[0]*b[0] + a[1]*b[1] + a[2]*b[2];
  const rotate = (m, v) => m.map(row => dot(row, v));
  const transpose = m => m.map((_, i) => m.map(row => row[i]));

  function matrix([x, y, z]) {
    const cx = cos(x), cy = cos(y), cz = cos(z);
    const sx = sin(x), sy = sin(y), sz = sin(z);
    return [
      [cy*cz + sy*sx*sz, -cy*sz + sy*sx*cz, sy*cx],
      [cx*sz, cx*cz, -sx],
      [-sy*cz + cy*sx*sz, sy*sz + cy*sx*cz, cy*cx]
    ];
  }

  // 给定子骨骼的绝对姿态，回算父骨骼下的局部 YXZ 姿态。
  function relative(inv, target) {
    const columns = transpose(matrix(target));
    return [
      Math.asin(-dot(inv[1], columns[2])),
      Math.atan2(dot(inv[0], columns[2]), dot(inv[2], columns[2])),
      Math.atan2(dot(inv[1], columns[0]), dot(inv[1], columns[1]))
    ];
  }

  function smooth(t, start, end) {
    const u = Math.max(0, Math.min(1, (t - start) / (end - start)));
    return u * u * (3 - 2 * u);
  }

  function hold(t, start, arrive, leave, end) {
    return smooth(t, start, arrive) - smooth(t, leave, end);
  }

  function vertices(bone) {
    const points = [];
    for (const face of bone.quads) {
      for (let i = 0; i < face.length; i += 5) points.push(face.slice(i, i + 3));
    }
    return points;
  }

  const workPitch = .155;
  const workShift = [.05, .19, -.36];
  const bowArm = -1.29;
  const clasp = .71;

  function measurements(rig) {
    if (cache.has(rig)) return cache.get(rig);
    const bones = Object.fromEntries(rig.map(b => [b.name, b]));
    const hip = scale(add(bones.left_leg.pivot, bones.right_leg.pivot), .5);
    const floor = 24 - bones.body.pivot[1];
    const chest = Math.min(...vertices(bones.body).map(p => p[2]));
    const joints = [];
    for (const side of [1, -1]) {
      const name = side > 0 ? "left" : "right";
      const arm = bones[name + "_arm"], leg = bones[name + "_leg"];
      const sole = vertices(leg).filter(p => p[1] + leg.pivot[1] >= floor - .001);
      const toe = Math.min(...sole.map(p => p[2]));
      const heel = Math.max(...sole.map(p => p[2]));
      const points = vertices(arm);
      // 两臂转向胸前，再按拳头内缘计算肩轴收拢量，短臂也能在胸饰前相触。
      const folded = matrix([bowArm, side * clasp, 0]);
      const inside = points.map(p => add(arm.pivot, rotate(folded, p)))
        .reduce((a, b) => side * a[0] < side * b[0] ? a : b);
      const tuck = [side * .01 - inside[0], 0, Math.min(-.44, chest - .54 - inside[2])];
      const press = [-1.18, side > 0 ? .15 : -.43, 0];
      const axis = matrix(press)[2];
      const depth = Math.min(...points.map(p => dot(axis, p)));
      joints.push({ name, side, arm: arm.pivot, leg: leg.pivot, toe, heel, press, depth, tuck });
    }
    const data = { hip, floor, joints };
    cache.set(rig, data);
    return data;
  }

  function torso(data, r, shift) {
    const m = matrix(r);
    const t = add(shift, sub(data.hip, rotate(m, data.hip)));
    return { r, t, inv: transpose(m) };
  }

  function step(joint, phase) {
    // 接地 58%，走带速度恒定。蹬地时绕鞋尖，迎地时绕鞋跟，支撑点不随脚踝滑动。
    const p = (phase + (joint.side > 0 ? 0 : .5)) % 1;
    const pass = smooth(p, .58, 1);
    const pitch = -.115 * (1 - smooth(p, 0, .085))
      + .23 * hold(p, .485, .64, .66, .81)
      - .18 * hold(p, .79, .925, .925, 1)
      - .115 * smooth(p, .925, 1);
    const lift = p < .58 ? 0 : .99 * sin(Math.PI * (p - .58) / .42) ** 2;
    return { pitch, lift, stride: 6.1 * (p - .29 - pass) };
  }

  function placeFoot(data, joint, body, motion) {
    const { leg, toe, heel } = joint;
    const { pitch, lift, stride } = motion;
    const axis = [pitch, 0, 0];
    const edge = [0, data.floor - leg[1], pitch > 0 ? toe : heel];
    const target = add(add(leg, [0, -lift, stride]), sub(edge, rotate(matrix(axis), edge)));
    return {
      r: relative(body.inv, axis),
      t: sub(rotate(body.inv, sub(target, body.t)), leg)
    };
  }

  function workArm(data, joint, body, t) {
    const brace = joint.side > 0;
    const reach = brace ? hold(t, .24, .85, 2.86, 3.42) : hold(t, .61, 1.04, 2.57, 3.18);
    const push = brace ? reach :
      hold(t, 1.04, 1.32, 1.55, 1.88) + hold(t, 1.93, 2.12, 2.39, 2.68);
    // 扶住接口时，肩轴随躯干退让。右手收回后再沿同一方向复按。
    const aim = [-.08 - .69 * reach - .41 * push, joint.press[1] * reach, -.07 * joint.side * (1 - reach)];
    const base = torso(data, [workPitch, 0, 0], workShift);
    const shoulder = add(base.t, rotate(matrix(base.r), joint.arm));
    const depth = Math.max(...data.joints.map(j => j.depth));
    shoulder[2] += depth - joint.depth - .18 - .48 * Math.max(0, 6.35 + depth);
    const goal = sub(rotate(body.inv, sub(shoulder, body.t)), joint.arm);
    return { r: relative(body.inv, aim), t: scale(goal, push) };
  }

  function sample(mode, seconds, rig) {
    const data = measurements(rig);
    const duration = (GOLEM_ACTIONS.find(a => a.id === mode) || GOLEM_ACTIONS[0]).duration;
    const phase = (seconds / duration % 1 + 1) % 1;
    const t = phase * duration, a = TAU * phase;
    let body, head, extra, arm;
    if (mode === "walk") {
      const balance = sin(a + .04);
      const rise = .21 * cos(2 * a - .6);
      body = torso(data, [.075 + .017 * sin(2 * a), -.085 * cos(a), .048 * balance],
        [.34 * balance, rise, -.08]);
      head = [-.045 + .035 * sin(2 * a - .72), .065 * cos(a - .25), -.029 * sin(a - .4)];
      extra = [.068 * sin(2 * a - 1.5), 0, -.035 * sin(a - .58)];
      arm = ({ side }) => ({
        r: [-.12 + side * .47 * cos(a - .24), 0, -side * (.09 + .035 * balance ** 2)]
      });
    } else if (mode === "work") {
      const lean = hold(t, .19, .85, 2.86, 3.48);
      const load = hold(t, 1.01, 1.36, 1.55, 1.84) + hold(t, 1.94, 2.17, 2.39, 2.73);
      const inspect = hold(t, .75, 1.14, 2.46, 2.97);
      const glance = hold(t, .03, .43, .62, .98);
      const nod = hold(t, 2.6, 2.81, 2.84, 3.13);
      body = torso(data, [workPitch * lean + .028 * load, -.023 * load, -.015 * load],
        add(scale(workShift, lean), [-.13 * load, .12 * load, -.04 * load]));
      head = [.137 * glance + .115 * inspect + .14 * nod, -.17 * glance + .185 * inspect, -.05 * inspect];
      extra = [-.055 * load + .058 * nod, 0, 0];
      arm = joint => workArm(data, joint, body, t);
    } else if (mode === "greet") {
      const alert = hold(t, .04, .29, .47, .86);
      const lift = hold(t, .34, .91, 2.33, 2.92);
      const close = hold(t, .65, 1.03, 2.25, 2.62);
      const bow = hold(t, 1.05, 1.53, 1.86, 2.37);
      const nod = hold(t, 1.13, 1.64, 1.88, 2.29);
      const settle = hold(t, 2.27, 2.43, 2.44, 2.76);
      const follow = hold(t, 2.83, 2.99, 3.0, 3.19);
      body = torso(data, [.39 * bow - .04 * settle, 0, 0],
        [0, -.18 * alert + .31 * bow - .12 * settle, .6 * bow]);
      head = [-.105 * alert + .19 * nod - .055 * settle, 0, .055 * alert];
      extra = [-.07 * nod + .067 * settle, 0, 0];
      arm = ({ side, tuck }) => ({
        r: [-.08 + (bowArm + .08) * lift + .16 * follow, side * clasp * close, -side * .07 * (1 - close)],
        t: scale(tuck, close)
      });
    } else {
      const breathe = sin(2 * a);
      const look = hold(t, .59, 1.25, 2.31, 3.08);
      const listen = hold(t, 1.36, 1.77, 2.15, 2.82);
      const shift = hold(t, .91, 1.56, 2.37, 3.32);
      const glance = hold(t, 3.63, 4.23, 4.49, 5.31);
      body = torso(data, [.016 * breathe, -.075 * shift, .025 * shift],
        [.22 * shift, -.135 * breathe, 0]);
      head = [-.065 * look + .09 * glance, -.255 * look + .13 * glance, .092 * listen - .028 * glance];
      extra = [.028 * sin(2 * a - .77), 0, -.04 * listen];
      arm = ({ side }) => ({
        r: [-.08 + .047 * sin(2 * a - .48) - .079 * shift * side, 0, -side * (.07 + .025 * listen)]
      });
    }
    const pose = { body: { t: body.t, r: body.r }, head: { r: head }, extra: { r: extra } };
    for (const joint of data.joints) {
      const motion = mode === "walk" ? step(joint, phase) : { pitch: 0, lift: 0, stride: 0 };
      pose[joint.name + "_leg"] = placeFoot(data, joint, body, motion);
      pose[joint.name + "_arm"] = arm(joint);
    }
    return pose;
  }
  return sample;
})();

// 从导出的鞋底和手掌求接地点。每帧依次记录局部位移 XYZ、转角 XYZ（弧度）。
// 相同骨骼曲线只写一次，客户端按真实经过的时间在相邻帧间插值。
function bakeClip(models, {id, duration}) {
  const frames = Math.round(duration * 100);
  const tracks = [];
  const indices = new Map();
  const joints = {};
  for (const [key, rig] of Object.entries(models)) {
    const curves = Object.fromEntries(rig.map(b => [b.name, []]));
    for (let frame = 0; frame <= frames; frame++) {
      const pose = golemPose(id, duration * frame / frames, rig);
      for (const {name} of rig) {
        const {t = [0, 0, 0], r} = pose[name];
        curves[name].push(...t, ...r);
      }
    }
    joints[key] = {};
    for (const [name, values] of Object.entries(curves)) {
      if (!values.every(Number.isFinite)) throw new Error([key, id, name].join("/"));
      const data = values.map(v => Math.round(v * 1e6) / 1e6);
      const signature = JSON.stringify(data);
      if (!indices.has(signature)) {
        indices.set(signature, tracks.length);
        tracks.push(data);
      }
      joints[key][name] = indices.get(signature);
    }
  }
  return {duration, tracks, joints};
}

const models = JSON.parse(require("node:fs").readFileSync(0, "utf8"));
const clips = Object.fromEntries(GOLEM_ACTIONS.map(action => [action.id, bakeClip(models, action)]));
process.stdout.write(JSON.stringify(clips));
