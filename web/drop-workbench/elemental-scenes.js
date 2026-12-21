// Loaded in the same module as the game's realm-art stage. Positions are in blocks.
// Everything is sampled at an absolute time, including impacts and afterimages: a seek
// must reproduce the frame without simulating any of the previous frames.
const TICK = 1 / 20;
const FLOOR = [0, 0, 0];
const REST = [-11, -7, 6, -6, 0, 0, -4, 3];
const HAND_NAMES = {
    metal: ['金针', '双针', '三针贯穿'], wood: ['寄种', '续种', '藤鞭催发'],
    water: ['水刃', '水刃', '水刃', '水环回身'], fire: ['火弹', '火弹', '灼痕引爆'],
    earth: ['岩弹', '大岩震地'],
};
const CAST_POSES = {
    metal: {basic: 'draw', ward: 'press', burst: 'sweep', field: 'overhead', escape: 'lunge'},
    wood: {basic: 'throw', ward: 'shape', burst: 'pull', field: 'raise', escape: 'weave'},
    water: {basic: 'sweep', ward: 'weave', burst: 'double', field: 'seal', escape: 'shoulder'},
    fire: {basic: 'palm', ward: 'guard', burst: 'seal', field: 'press', escape: 'retreat', aura: 'guard'},
    earth: {basic: 'throw', ward: 'brace', burst: 'slam', field: 'stomp', escape: 'kneel'},
};
const fadeTail = u => 1 - smooth((u - .64) / .36);
const axis = z => [0, 0, z];
const circleAt = (at, r) => ({x: at[0], z: at[2], form: 'disc', a: r, turn: 0});
const sweepArc = (at, r, height, start = 0, end = TAU, count = 40) =>
    ringPath({x: at[0], z: at[2]}, r, at[1] + height, start, end, count);

function realmClip(art, rules) {
    const strikes = art.damage.steps.flatMap(step => step.times.map((time, i) => ({
        at: Math.round(time * 20) / 20,
        label: step.times.length > 1 ? `${step.label} ${i + 1}/${step.times.length}` : step.label,
    }))).sort((a, b) => a.at - b.at);
    // Damage timings omit early shields, healing, telegraphs and contact-triggered effects.
    const markers = [...strikes];
    for (const e of art.events) {
        if (strikes.some(hit => Math.abs(hit.at - e.t) < .32)) continue;
        const name = EFFECT_NAMES[e.fx];
        const label = e.mode === 'mark' || SUPPORT.has(e.mode) ? `${name} · ${MODE_NAMES[e.mode]}` : name;
        markers.push({at: e.t, label});
    }
    // RealmArtCast adds persistent fields and control to the baked timeline.
    const extension = {
        fuyan_xian: ['火墙', rules.ember_wall_ticks],
        yanhui_dengzhen: ['灯阵火墙', rules.lantern_wall_ticks],
        chuanjia_jinxian: ['钉住首敌', rules.metal_pin_ticks],
        suishuang_ci: ['满层冻结', rules.frost_root_ticks],
        yinman_shu: ['藤蔓落地', rules.vine_duration_ticks],
        pangen_suo: ['藤蔓落地', rules.vine_duration_ticks],
        bigu_changlin: ['藤蔓落地', rules.vine_duration_ticks],
    }[art.id];
    let tail;
    if (extension) {
        const line = art.events.findLast(e => e.form === 'line' && e.mode !== 'mark');
        const start = art.id === 'yanhui_dengzhen' ? strikes.at(-1).at : strikes[0].at;
        const refresh = art.route === 'wood' ? strikes.at(-1).at : start;
        tail = {line, start, end: refresh + extension[1] * TICK};
        markers.push({at: start + .24, label: extension[0]});
    }
    markers.sort((a, b) => a.at - b.at);
    // A vine remains as an anchor after the action. Keep looping the move rather
    // than spending several seconds on just the idle green sparks.
    const length = tail && art.route !== 'wood' ? Math.max(art.length, tail.end + .18) : art.length;
    const peak = art.events.filter(e => e.mode !== 'mark').sort((a, b) => b.h - a.h)[0];
    return {art, markers, length, tail, poster: peak.t + peak.d * .57};
}

function spellClip(entry, combo, rules) {
    const {spell} = entry.preview;
    const {element, role, radius: r} = spell;
    const hand = combo && entry.preview.combo;
    const reach = hand ? hand.range : spell.range;
    const shots = [];
    const markers = [];
    let tick = 0;
    const distance = Math.min(reach, role === 'basic' ? 10 : 12);
    for (const [i, step] of (hand ? hand.steps : [spell]).entries()) {
        const cast = {...spell, ...step};
        const release = (tick + cast.windup_ticks) * TICK;
        const speed = Math.min(12, reach / Math.max(1, cast.recovery_ticks - 1));
        const projectile = ['bolt', 'impact', 'return'].includes(cast.shape);
        const hit = release + (projectile ? Math.ceil(distance / speed) * TICK : 0);
        const label = hand ? `${i + 1}/${hand.steps.length} · ${HAND_NAMES[element][i]}` : entry.name;
        shots.push({cast, index: i, start: tick * TICK, release, hit, label});
        tick += cast.windup_ticks + (cast.pulses - 1) * cast.pulse_interval_ticks + 1 + cast.recovery_ticks;
    }
    const launch = shots[0].release;
    const last = shots.at(-1);
    const interval = spell.pulse_interval_ticks * TICK;
    const travel = role === 'escape';
    const arrival = launch + (travel ? spell.pulses * TICK : 0);
    const duration = travel ? {water: rules.water_pool_ticks, fire: rules.fire_trail_ticks}[element]
        : role === 'aura' ? rules.fire_ring_ticks : spell.ward_ticks;
    const end = (element === 'water' ? arrival : launch) + (duration || 0) * TICK;
    const length = Math.max(tick * TICK + .26, last.hit + .72, end + .22);
    const destination = travel ? (element === 'fire' ? -reach : reach) : 0;
    let poster = last.hit + .1;
    if (role === 'field') {
        for (let i = 0; i < spell.pulses; i++) markers.push({at: launch + i * interval, label: `第 ${i + 1} 段`});
        poster = markers[Math.floor(spell.pulses / 2)].at + interval * .4;
    } else if (travel) {
        const move = {metal: '金光穿行', wood: '借木', water: '化水', fire: '后跃', earth: '入地'};
        markers.push({at: launch, label: move[element]}, {at: arrival, label: '现身'});
        if (element === 'water') markers.push({at: arrival + .15, label: '水洼迟滞'});
        if (element === 'fire') markers.push({at: arrival + .15, label: '原地留火'});
        poster = element === 'wood' ? arrival + .14 : mix(launch, arrival, .63);
    } else if (role === 'aura' || role === 'ward') {
        markers.push({at: launch, label: role === 'aura' ? '火环随身' : '护体'});
        poster = launch + .95;
    } else {
        for (const shot of shots) markers.push({at: shot.release, label: shot.label});
        if (role === 'burst') poster = launch + .26;
        if (role === 'basic' && !hand && last.hit > launch) poster = mix(launch, last.hit, .62);
        if (hand && element === 'water') poster = last.hit + .24;
    }
    const art = {id: entry.id.split(':')[1], route: element, realmIndex: role === 'field' || travel ? 1 : 0,
        motion: CAST_POSES[element][role], events: [{t: launch}], length};
    return {art, spell, shots, markers, length, launch, interval, end, destination, arrival, distance, poster,
        hand: !!hand, radius: r, rules};
}

function castingPosition(clip, t) {
    const {spell, destination, launch, arrival, rules} = clip;
    if (spell.role === 'escape') {
        const u = clamp((t - launch) / (arrival - launch));
        if (spell.element === 'wood') return axis(t < launch ? 0 : destination);
        const y = spell.element === 'fire' ? rules.fire_leap_height * 4 * u * (1 - u) : 0;
        return [0, y, destination * u];
    }
    if (spell.role === 'aura') {
        const u = smooth((t - launch) / (clip.end - launch));
        return [1.4 * Math.sin(u * TAU), 0, u * 8];
    }
    if (spell.role === 'ward' && spell.element === 'water') return axis(smooth((t - launch) / 2.5) * 4);
    return FLOOR;
}

function spellPose(clip, t) {
    const {spell, art, shots, launch, arrival} = clip;
    const shot = shots.findLast(s => t >= s.start) || shots[0];
    const [prepare, strike] = POSES[art.motion];
    const ready = smooth((t - shot.start) / (shot.release - shot.start));
    const active = smooth((ready - .48) * 2 + (t - shot.release) * 3);
    const turn = shot.index % 2 ? -1 : 1;
    const flight = spell.role === 'escape' && t >= launch && t < arrival;
    const relax = 1 - smooth((t - Math.max(shot.release, arrival) - .06) / .36);
    const hold = spell.role === 'field' && t > launch && t < launch + (spell.pulses - 1) * clip.interval;
    const pulse = hold ? .65 + .3 * Math.cos((t - launch) * TAU / clip.interval) : 0;
    const strength = Math.max(relax * smooth(ready * 1.8), pulse);
    const values = vectorMix(REST, vectorMix(prepare, strike, active), strength);
    if (turn === -1) {
        [values[0], values[1], values[2], values[3]] = [values[1], values[0], -values[3], -values[2]];
    }
    if ((spell.role === 'aura' || spell.role === 'ward' && spell.element === 'water') && t > launch) {
        values[6] = 25 * Math.sin(t * 12) * Math.sin(PI * clamp((t - launch) / (clip.end - launch)));
        values[7] = -values[6];
    }
    const hidden = flight && ['earth', 'water'].includes(spell.element);
    const twist = turn * mix(-.52, .27, active) * strength;
    return {at: castingPosition(clip, t), values, twist, hidden};
}

// Use a short sparring distance for aimed spells; the size of a field and every
// travel distance stay in world units. A target is an illustration, not a hit test.
function sparringLine(clip) {
    const {spell, distance: z, destination: end, hand} = clip;
    const {role, element, radius: r} = spell;
    if (role === 'escape') {
        switch (element) {
            case 'metal': return [axis(end * .32), axis(end * .61), axis(end * .86)];
            case 'wood': return [];
            case 'water': return [axis(end * .41), [1.8, 0, end - 1.7]];
            case 'fire': return [[.8, 0, 1.6], [-1.6, 0, .8]];
            case 'earth': return [[1.7, 0, end + .5], [-1.9, 0, end - .6], axis(end + 2.5)];
        }
    }
    if (role === 'ward') return element === 'fire' ? [axis(2), [2.4, 0, -.2], [-2, 0, .7]] : [axis(2.25)];
    if (role === 'aura') return [[1, 0, 3], [-1, 0, 5.8], [1.3, 0, 9.4]];
    if (element === 'metal' && role !== 'field') return [axis(z * .53), axis(z * .82), axis(z * 1.14)];
    if (role === 'basic') {
        if (!hand) return [axis(z)];
        if (element === 'water') return [axis(z), [2, 0, .6], [-1.8, 0, 1.3]];
        return [axis(z), [2, 0, z - 1], [-1.9, 0, z + .6]];
    }
    if (spell.shape === 'cone') return [[-4.5, 0, 4.3], [1, 0, 7.3], [6.2, 0, 6.9], [-3.9, 0, 9]];
    return [axis(z), ...Array.from({length: role === 'field' ? 5 : 3}, (_, i) =>
        add(axis(z), polar(i * 2.4, r * (.38 + .19 * noise(i + 1)))))];
}

function sparks(p, at, u, reach, v, count = 20) {
    if (u < 0 || u >= 1) return;
    const alpha = v.opacity * (1 - u) ** 1.45;
    for (let i = 0; i < count; i++) {
        const a = noise(i * 6.73 + 1) * TAU;
        const distance = reach * (.28 + noise(i * 19.1) * .76);
        const arc = f => add(at, polar(a, distance * f, distance * Math.sin(f * PI) * noise(i * 2.8)));
        const tip = arc(u);
        p.stroke([arc(Math.max(0, u - .12)), tip], rgba(v.color, alpha * .83), 1.35);
        p.bead(tip, Math.max(.9, v.scale * .045), i % 3 ? v.core : v.accent, alpha);
    }
}

function traceRing(p, at, r, u, v) {
    if (u < 0 || u >= 1) return;
    const radius = r * (1 - (1 - u) ** 3);
    const alpha = v.opacity * Math.sin(PI * (u ** .62));
    p.glow(sweepArc(at, radius, .08), v.color, v.core, .95 * alpha, 1.8);
    for (let i = 0; i < 4; i++) {
        const a = i * PI / 2 + u * 1.8;
        p.glow(sweepArc(at, radius * .82, .18, a, a + 1.12, 12), v.color, v.core, alpha * .7, 1.1);
    }
}

function handSeal(p, pose, u, v) {
    if (u <= 0 || u >= 1) return;
    const at = add(pose.at, [0, 1.19, .78]);
    const glow = Math.sin(PI * u) ** .6;
    const r = .22 + .54 * smooth(u * 1.8);
    const point = (a, f) => add(at, [r * f * Math.cos(a), r * f * Math.sin(a), 0]);
    p.aura(at, 2 * v.scale, v.color, glow * .42);
    for (const ratio of [1, .77]) {
        const path = Array.from({length: 33}, (_, i) => point(i * TAU / 32, ratio));
        p.glow(path, v.color, v.core, .78 * glow, 1.12);
    }
    for (let i = 0; i < 8; i++) {
        const a = TAU * i / 8 + u * 1.62;
        p.glow([point(a, .95), point(a + .59, .34), point(a + 1.18, .95)], v.color, v.core, glow * .8, .94);
        p.bead(point(a, 1.22), 1.25, v.core, glow);
    }
}

function stone(p, at, size, spin, v, heavy = false) {
    const faces = [];
    const map = pt => add(at, rotateY(rotateX(pt, spin * .58), spin));
    const pieces = heavy ? 7 : 3;
    for (let i = 0; i < pieces; i++) {
        const s = size * (i ? .38 + noise(i * 9) * .26 : .95);
        const off = i ? polar(i * 2.4, size * .39, (noise(i * 2.2) - .5) * size) : FLOOR;
        p.faces(faces, off, [s, s * .92, s], tint(v.color, .57 + noise(i + 1) * .29),
            {map, opacity: v.opacity, edge: .58, grain: heavy ? 6 : 1});
    }
    p.sorted(faces);
    for (const side of [-1, 1]) {
        const line = [[-.46, .44, .49], [.06, .12, .49], [-.15, -.11, .49], [.38, -.38, .49]];
        p.glow(line.map(pt => map(pt.map(n => n * size * side))), v.color, v.core, v.opacity * .83, 1);
    }
}

function fissures(p, at, r, u, v) {
    if (u < 0 || u >= 1) return;
    const power = smooth(u * 3.2);
    for (let i = 0; i < 10; i++) {
        const a = i * TAU / 10 + noise(i) * .32;
        const path = Array.from({length: 6}, (_, k) =>
            add(at, polar(a + .23 * noise(i * 19 + k), k * .19 * r * power, .055)));
        p.stroke(path, rgba([32, 23, 19], (1 - u) * v.opacity), 4);
        p.glow(path, v.color, v.core, fadeTail(u) * .79 * v.opacity, 1);
        const rise = Math.sin(u * PI);
        const chunk = add(path[4], [0, r * .32 * rise * noise(i + 9), 0]);
        stone(p, chunk, r * (.06 + noise(i * 15) * .08) * rise, a + u * 6, v);
    }
}

function growingVine(p, from, to, width, twist, v) {
    const point = f => {
        const curl = Math.sin(PI * f) * width;
        const a = twist + f * TAU;
        return add(vectorMix(from, to, f), [curl * Math.sin(a), curl * .83, curl * Math.cos(a)]);
    };
    const strand = Array.from({length: 21}, (_, i) => point(i / 20));
    p.glow(strand, v.accent, v.color, v.opacity, Math.max(1.4, v.scale * .085));
    p.stroke(strand.map((q, i) => add(q, [.06, .035 * Math.cos(i), 0])), rgba(v.core, v.opacity * .86), 1);
    for (let i = 3; i < 20; i += 4) {
        const size = .46 + .35 * noise(i * twist);
        leaf(p, strand[i], twist + i * 2.2, size * .28, size, size * .54, v);
    }
}

function foam(p, at, r, phase, v) {
    const a = phase * TAU;
    for (let i = 0; i < 3; i++) {
        const start = a + i * 2.1;
        const points = sweepArc(at, r, 0, start, start + 1.84, 24);
        const crest = points.map((q, k) => add(q, [0, r * (.03 + .17 * Math.sin(k * .24 + a) ** 2), 0]));
        p.poly([...points, ...crest.slice().reverse()], rgba(v.color, .45 * v.opacity));
        p.glow(crest, v.color, v.core, v.opacity, 1.35);
        for (let k = 0; k < crest.length; k += 3) {
            p.bead(add(crest[k], [0, r * .09 * noise(k), 0]), 1.14, v.core, v.opacity * .92);
        }
    }
}

function flameRing(p, at, r, age, v) {
    const ring = sweepArc(at, r, .12);
    p.poly(ring, rgba(v.accent, .11 * v.opacity));
    p.glow(ring, v.color, v.core, v.opacity, 1.8);
    p.glow(sweepArc(at, r * .85, .05), v.accent, v.color, .73 * v.opacity, 1);
    const count = Math.ceil(9 * r);
    for (let i = 0; i < count; i++) {
        const a = i * TAU / count + age * .38;
        const f = (age * 1.84 + noise(i * 5)) % 1;
        const base = add(at, polar(a, r * (.89 + noise(i) * .14), .11));
        const height = (.7 + .6 * Math.sin(f * PI)) * (.66 + noise(i * 1.3) * .66);
        fireTongue(p, base, height, .54, age + i, v);
        p.bead(add(base, polar(a - .5, .32 * f, height * f + .85)), 1.28, v.core, v.opacity * (1 - f));
    }
}

function bladeWheel(p, center, r, a, v) {
    const at = (k, reach, height = 0) => add(center, polar(a + k, reach * r, height));
    for (const radius of [.37, .77, .85]) {
        p.glow(sweepArc(center, radius * r, 0), v.color, v.core, v.opacity, 1.5);
    }
    for (let i = 0; i < 12; i++) {
        const k = TAU * i / 12;
        const edge = [at(k, .41), at(k + .28, .79), at(k + .15, 1.12, .09), at(k - .1, .7)];
        p.poly(edge, rgba(i % 2 ? v.color : v.core, v.opacity * .76));
        p.glow(edge.slice(1), v.color, v.core, v.opacity, 1.45);
    }
    p.aura(center, v.scale * r, v.color, v.opacity * .45);
}

function needles(p, shot, z, age, spacing, v) {
    const count = shot.cast.rays ?? 1;
    const reach = z * (count === 1 ? .58 : count === 2 ? .91 : 1.35);
    const flight = smooth(age / .11);
    for (let i = 0; i < count; i++) {
        const x = (i - (count - 1) / 2) * spacing;
        const tip = 1.2 + (reach - 1.2) * flight;
        const start = 1.1 + (tip - 1.1) * smooth((age - .06) / .3);
        const end = [x, 1.27, tip];
        p.glow([[x, 1.27, start], end], v.color, v.core, v.opacity, 2.1);
        p.glow([[x, 1.34, start], end], v.accent, v.color, .6 * v.opacity, 1.2);
        p.poly([[x - .13, 1.27, tip - .82], end, [x + .13, 1.27, tip - .82]], rgba(v.core, v.opacity));
        p.aura(end, v.scale * .84, v.color, v.opacity * .54);
    }
}

function projectile(p, at, u, v, large, side) {
    const size = large ? 1.42 : .77;
    const r = size * (.69 + .24 * Math.sin(u * PI));
    p.aura(at, v.scale * r * 1.35, v.color, v.opacity * .67);
    if (v.element === 'earth') {
        stone(p, at, r * 1.32, u * 3.2, v, large);
    } else if (v.element === 'fire') {
        for (let i = 0; i < 5; i++) {
            const base = add(at, polar(i * 2.17 + u * 6, r * .33, (noise(i) - .5) * r));
            fireTongue(p, base, r * 1.27, r * .83, i + u * .3, v);
        }
        p.bead(at, r * v.scale * .29, v.core, v.opacity);
        bladeWheel(p, at, r * .78, u * 7, {...v, opacity: v.opacity * .72});
    } else if (v.element === 'water') {
        const arc = sweepArc(at, r * 1.65, 0, -1.46, 1.46, 25)
            .map(([x, y, z]) => [x, y + x * side * .37, z - r * .8]);
        const back = arc.map((pt, i) => add(pt, [0, .09, -r * .66 * Math.sin(PI * i / 25)]));
        p.poly([...arc, ...back.reverse()], rgba(v.color, v.opacity * .69));
        p.glow(arc, v.color, v.core, v.opacity, 2);
    } else {
        for (let i = 0; i < 7; i++) leaf(p, at, i * TAU / 7 + u * 4, r * .23, r, (i % 2 ? 1 : -1) * r * .42, v);
        p.bead(at, r * v.scale * .23, v.core, v.opacity);
    }
}

function handEffects(p, clip, t, v) {
    const z = clip.distance;
    const target = [0, 1.04, z];
    const finisher = clip.shots.at(-1);
    for (const shot of clip.shots) {
        const age = t - shot.release;
        if (t < shot.start || t > shot.hit + .72) continue;
        const hitAge = t - shot.hit;
        const finish = clip.hand && shot === finisher;
        const wide = !clip.hand || finish;
        const fade = fadeTail(clamp((hitAge + .1) / .52));
        const theme = {...v, opacity: fade};
        const side = shot.index % 2 ? -1 : 1;
        if (age < 0) {
            if (shot.hit > shot.release) {
                const charge = smooth((t - shot.start) / (shot.release - shot.start));
                const at = [side * .32, 1.35 + Math.sin(PI * charge) * .37, .89 * charge];
                projectile(p, at, 0, {...v, opacity: charge}, wide, side);
            }
            continue;
        }
        if (v.element === 'metal') {
            if (clip.hand) {
                needles(p, shot, z, age, clip.rules.needle_spacing, theme);
            } else {
                const ray = [[0, 1.26, 1], [0, 1.26, z * 1.38]];
                p.glow(ray, v.color, v.core, fade, Math.max(1, v.scale * .155));
                for (let i = 0; i < 8; i++) {
                    const a = i * TAU / 8 + t * 4;
                    const off = [Math.cos(a) * .74, Math.sin(a) * .74, 0];
                    p.glow([add(ray[0], off), vectorMix(ray[0], ray[1], .77)], v.accent, v.color, fade * .7, 1);
                }
            }
            continue;
        }
        if (shot.cast.shape === 'burst') {
            const lash = smooth(age * 9);
            const tip = [Math.sin(age * 14) * 1.8, 1.2 + Math.sin(age * 9), z * lash];
            growingVine(p, [0, 1.3, .65], tip, 1.26, 3 * PI * age, theme);
            for (let i = 0; i < 5; i++) {
                const at = add(axis(z), polar(i * TAU / 5, shot.cast.radius * .65));
                growingVine(p, at, add(at, [0, 2.45 * Math.sin(PI * smooth(age * 1.85)), 0]), .56, i + age * 3, theme);
            }
        } else {
            const flight = Math.max(TICK, shot.hit - shot.release);
            const u = clamp(age / flight);
            const height = v.element === 'earth' ? (finish ? 3 : 1.3) : .34;
            const path = q => [side * .32 * (1 - q), mix(1.35, 1, q) + height * Math.sin(q * PI), mix(.89, z, q)];
            if (hitAge < .3) {
                const trail = Array.from({length: 15}, (_, i) => path(mix(smooth(hitAge / .3), u, i / 14)));
                const glow = 1 - smooth(hitAge / .3);
                p.glow(trail, v.color, v.core, glow * .88, wide ? 2.25 : 1.5);
                for (const sign of [-1, 1]) {
                    const edge = trail.map((q, i) => add(q, [sign * i * .052, Math.sin(i * .6) * sign * .15, 0]));
                    p.glow(edge, v.accent, v.color, glow * .82, 1.1);
                }
                for (let i = 0; i < 12; i++) {
                    const f = i / 12;
                    const spark = add(trail[i], [Math.sin(t * 18 + i) * f * .65, noise(i) * f * .92, 0]);
                    p.bead(spark, (wide ? 2 : 1.25) * f + .56, v.color, .89 * glow);
                }
            }
            if (hitAge < .19) projectile(p, path(u), u, {...v, opacity: 1 - smooth(hitAge / .19)}, wide, side);
        }
        if (hitAge < 0) continue;
        sparks(p, target, hitAge / .52, wide ? 2.8 : 1.6, v);
        const r = finish ? shot.cast.radius : wide ? 1.86 : 1.27;
        if (shot.cast.shape === 'return') {
            const back = smooth(hitAge / .26);
            const at = axis(z * (1 - back));
            foam(p, at, mix(1.2, r, back), back, {...v, opacity: fadeTail(hitAge / .69)});
            traceRing(p, FLOOR, r, (hitAge - .14) / .48, v);
        } else {
            traceRing(p, axis(z), r, hitAge / .52, v);
        }
        if (v.element === 'earth') fissures(p, axis(z), r, hitAge / .54, v);
        if (v.element === 'fire' && finish) eruption(p, axis(z), r, hitAge / .58, v);
        if (v.element === 'wood' && !finish && (shot === finisher || t < finisher.hit)) {
            const sprout = {...v, opacity: fadeTail(hitAge / .72)};
            growingVine(p, axis(z), add(axis(z), [0, 2.22 * smooth(hitAge * 6), 0]), .74, t + shot.index * PI, sprout);
        }
        if (v.element === 'fire' && !finish && (shot === finisher || t < finisher.hit)) {
            flameRing(p, axis(z), .63 + .12 * shot.index, hitAge, {...v, opacity: fadeTail(hitAge / .72)});
        }
    }
}

function eruption(p, center, r, u, v) {
    const alpha = fadeTail(u);
    p.aura(add(center, [0, 1, 0]), v.scale * r * 1.36, v.color, .68 * alpha);
    const flame = {...v, opacity: v.opacity * alpha};
    for (let i = 0; i < 17; i++) {
        const f = i / 17;
        const at = add(center, polar(i * 2.4, f * r * smooth(u * 3), .12));
        const h = r * (1.54 - f) * Math.sin(PI * clamp((u - f * .16) * 1.18));
        fireTongue(p, at, h, r * .47, i + u, flame);
    }
    sparks(p, center, u, r * 1.25, v, 32);
}

function waterFan(p, u, reach, v) {
    const r = reach * (.09 + .91 * smooth(1.5 * u));
    for (let layer = 0; layer < 5; layer++) {
        const f = layer / 5;
        const rip = sweepArc(FLOOR, r * (1 - f * .63), .09, -PI / 3, PI / 3, 54);
        const crest = rip.map(([x, , z], i) => {
            const h = (2.6 - f * 1.7) * (.7 + .21 * Math.sin(i * .68 + 7 * u) + .15 * noise(i + layer));
            return [x, h * Math.sin(PI * u), z + .45];
        });
        p.poly([...rip, ...crest.slice().reverse()], rgba(layer % 2 ? v.color : v.accent, .37 * v.opacity));
        p.glow(crest, v.color, v.core, .87 * v.opacity, 1.65);
        for (let i = 2; i < crest.length; i += 3) {
            p.bead(add(crest[i], [0, noise(i + layer) * .65, .12]), 1.65, v.core, v.opacity);
        }
    }
}

function burstEffects(p, clip, t, v) {
    const age = t - clip.launch;
    const center = axis(clip.distance);
    const r = clip.radius;
    if (age < 0) {
        if (v.element === 'earth') stone(p, add(center, [0, 5.2 + age * 4, 0]), 3.9, age * 2,
            {...v, opacity: smooth(t / .26)}, true);
        if (v.element === 'wood' || v.element === 'fire') {
            sigil(p, circleAt(center, r), {...v, u: t, opacity: smooth(t / clip.launch) * .8});
        }
        return;
    }
    const u = clamp(age / .7);
    const theme = {...v, opacity: fadeTail(u)};
    if (v.element === 'metal') {
        const at = [0, 1.28, 1 + clip.distance * 1.27 * smooth(u * 1.42)];
        p.glow([[0, 1.26, .68], at], v.color, v.core, theme.opacity, 2.3);
        bladeWheel(p, at, 2.15, age * 13, theme);
        for (const side of [-1, 1]) {
            const edge = add(at, [side * 1.55, .03, 0]);
            p.glow([[side * .11, 1.31, 1.33], edge], v.accent, v.color, theme.opacity * .76, 1.7);
        }
        return;
    }
    if (v.element === 'water') {
        waterFan(p, u, r * 2, theme);
        return;
    }
    traceRing(p, center, r, u, v);
    if (v.element === 'wood') {
        for (let i = 0; i < 10; i++) {
            const a = i * TAU / 10;
            const tip = add(center, polar(a + u * 1.92, (1 - smooth(u)) * r * .55, 5 * Math.sin(u * PI) + .1));
            growingVine(p, add(center, polar(a, r * .88)), tip, 1.2, a + u, theme);
        }
        sparks(p, center, 1 - u, r * .86, theme);
    } else if (v.element === 'fire') {
        eruption(p, center, r, u, theme);
    } else {
        const hit = smooth(age / .15);
        stone(p, add(center, [0, 5.2 - 4.74 * hit, 0]), 3.9, hit * .62, {...v, opacity: 1 - smooth((u - .34) / .4)}, true);
        fissures(p, center, r, clamp((age - .08) / .61), theme);
        const seal = circleAt(center, r * .9);
        sigil(p, seal, {...theme, u, opacity: theme.opacity * hit});
    }
}

function areaEffects(p, clip, t, v) {
    const center = axis(clip.distance);
    const zone = circleAt(center, clip.radius);
    const remaining = clip.launch + clip.spell.pulses * clip.interval - t;
    const strength = smooth(t / clip.launch) * smooth(remaining / .27);
    sigil(p, zone, {...v, u: t * .33, opacity: strength * .71});
    if (t < clip.launch || remaining <= 0) return;
    const wave = Math.floor((t - clip.launch) / clip.interval);
    const u = ((t - clip.launch) % clip.interval) / clip.interval;
    const theme = {...v, opacity: fadeTail(u)};
    traceRing(p, center, clip.radius, u, v);
    for (let i = 0; i < 16; i++) {
        const a = i * 2.4 + wave * .67;
        const offset = wave * 27 + i;
        const r = clip.radius * (.15 + .76 * Math.sqrt(noise(offset * 2.7)));
        const at = add(center, polar(a, r, .06));
        const rise = Math.sin(u * PI);
        if (v.element === 'metal') {
            const y = (1 - smooth(u * 1.64 - .46 * noise(offset))) * 6;
            const point = add(at, [0, y, 0]);
            const root = add(point, [.65, 3.74, .16]);
            p.poly([add(root, [-.18, 0, 0]), point, add(root, [.18, 0, 0])], rgba(v.color, .8 * theme.opacity));
            p.glow([root, point], v.color, v.core, theme.opacity, 1.55);
            if (y < .25) p.aura(at, v.scale * 1.45, v.color, .78 * theme.opacity);
        } else if (v.element === 'wood') {
            const tip = add(at, polar(a - .62, 1.18, rise * (2.35 + 3.7 * noise(offset))));
            growingVine(p, at, tip, rise, i * 3 + t * 2, theme);
        } else if (v.element === 'water') {
            crystal(p, at, .38 + .32 * noise(offset), (.6 + noise(offset) * 3.4) * rise, theme, a);
        } else if (v.element === 'fire') {
            fireTongue(p, at, rise * (2.21 + 4.62 * noise(offset)), 2.16, i + t, theme);
            p.aura(at, v.scale * 2.48, v.accent, rise * .47);
        } else {
            const spiral = sweepArc(center, r * (.9 - u * .32), rise * .34, a + u * 2, a + u * 2.8, 18);
            p.glow(spiral, v.color, v.core, theme.opacity * .76, 1.21);
            stone(p, spiral.at(-1), (.38 + .68 * noise(offset)) * rise, a + u, theme);
        }
    }
    if (v.element === 'water') foam(p, center, clip.radius * (.32 + .67 * u), u, theme);
    sparks(p, center, u, clip.radius * .86, theme, 28);
}

function guardian(p, clip, pose, t, v) {
    const age = t - clip.launch;
    if (age < 0 || t >= clip.end) return;
    const at = pose.at;
    const r = clip.rules.visual_scale * .83;
    const strength = smooth(age / .17) * smooth((clip.end - t) / .24);
    const theme = {...v, opacity: strength};
    const glow = strength * (.72 + .21 * Math.cos(age * 5));
    const field = {...v, opacity: glow, u: age * .46};
    sigil(p, circleAt(at, r), field);
    p.aura(add(at, [0, 1.21, 0]), v.scale * 2.77, v.color, .34 * glow);
    if (v.element === 'fire') {
        traceRing(p, at, clip.radius, age / .57, theme);
        flameRing(p, at, r, age, theme);
    } else if (v.element === 'water') {
        for (let j = 0; j < 5; j++) {
            const h = j * .37 + .28;
            const path = sweepArc(at, r * (.72 + .16 * Math.sin(h)), h, t * 3 + j, t * 3 + j + 5.36)
                .map(q => add(q, [0, .33 * Math.cos(q[0] * 2 + j * .76 + age * 5), 0]));
            p.glow(path, v.color, v.core, .92 * glow, 1.56);
            p.poly([...path, ...path.map(q => add(q, [0, .18, 0])).reverse()], rgba(v.color, .22 * glow));
        }
        foam(p, at, r, age * .45, theme);
    } else if (v.element === 'wood') {
        for (let i = 0; i < 7; i++) {
            const a = i * TAU / 7 + age * 1.2;
            const base = add(at, polar(a, r * .83, .06));
            const tip = add(at, polar(a + 1.8, .65, 2.45 * smooth(age / .31)));
            growingVine(p, base, tip, .59, a + age * 3, theme);
        }
        for (let i = 0; i < 16; i++) {
            const u = (noise(i) + age * .66) % 1;
            const q = add(at, polar(i * 2.4 + age, 1.33, u * 3.5));
            p.bead(q, 1.89, v.core, strength * Math.sin(u * PI));
        }
    } else if (v.element === 'earth') {
        const plates = [];
        for (let i = 0; i < 7; i++) {
            const a = i * TAU / 7 + age * .69;
            const h = (1.84 + .22 * Math.sin(i * 2.41 + t * 3)) * smooth(age / .22);
            const center = add(at, polar(a, r * .85, h / 2));
            const map = q => add(center, rotateY(q, a));
            p.faces(plates, FLOOR, [1.06, h, .34], tint(v.color, .69), {map, edge: .85, opacity: strength, grain: 8});
            p.faces(plates, [0, h * .4, 0], [1.12, .085, .41], v.core, {map, opacity: strength});
        }
        p.sorted(plates);
    } else {
        for (let i = 0; i < 9; i++) {
            const a = i * TAU / 9 + t * 2;
            const center = add(at, polar(a, r * .83, .98 + Math.sin(a * 3 + t) * .17));
            const diamond = [[0, -1, .03], [.3, .07, 0], [0, 1.4, .15], [-.3, .07, 0]]
                .map(q => add(center, rotateY(q, a)));
            p.poly(diamond, rgba(v.color, glow * .48), rgba(v.core, glow));
            p.glow([diamond[0], diamond[2]], v.color, v.core, glow, 1.6);
        }
        const rebound = (age - .83) / .59;
        traceRing(p, at, 4.28, rebound, theme);
        sparks(p, add(at, [0, 1.22, r]), rebound, 2.56, theme);
    }
}

// Two real anchors keep the departure and arrival of the wood escape visible.
function tree(p, at, mirror) {
    const faces = [];
    const map = q => add(at, [mirror * q[0], q[1], q[2]]);
    const log = [103, 76, 55];
    p.faces(faces, [0, 1.62, 0], [.67, 3.24, .69], log, {map, grain: 12});
    p.faces(faces, [.69, 2.45, 0], [1.25, .4, .41], log, {map, grain: 4});
    for (const [x, y, z, w, hue] of [[0, 3.5, 0, 2.45, 1], [1.32, 3.03, .06, 1.69, .88],
        [-.92, 3.52, -.33, 1.51, .8], [.28, 4.35, -.1, 1.72, 1.15], [.29, 3.69, 1.15, 1.2, .93]]) {
        p.faces(faces, [x, y, z], [w, 1.12, w * .88], tint([61, 125, 88], hue), {map, grain: 23});
    }
    p.sorted(faces);
    for (let i = 0; i < 6; i++) {
        const x = -.74 + i * .48;
        const branch = Array.from({length: 10}, (_, k) => map([x + .11 * Math.sin(k + i),
            3.15 - (.08 + .17 * noise(i + 1)) * k, .32 + .27 * noise(i * 3)]));
        p.stroke(branch, '#63955e', 1.65);
        for (let j = 3; j < 10; j += 2) p.bead(branch[j], 1.6, [142, 205, 94], .88, false);
    }
}

function travelEffects(p, clip, pose, t, v) {
    const {launch, arrival, destination, radius, rules} = clip;
    const u = clamp((t - launch) / (arrival - launch));
    const after = t - arrival;
    const age = t - launch;
    const fading = 1 - smooth(after / .52);
    const at = pose.at;
    if (v.element === 'wood') {
        for (const [point, start] of [[FLOOR, 0], [axis(destination), arrival - .11]]) {
            const f = clamp((t - start) / .64);
            if (f === 0 || f === 1) continue;
            const effect = {...v, opacity: fadeTail(f)};
            for (let i = 0; i < 17; i++) {
                const a = i * 2.4 + f * 6;
                const q = add(point, polar(a, .28 + 1.57 * Math.sin(f * PI), f * 3.32 * noise(i + 5)));
                leaf(p, q, a, .15, .72, .34, effect);
            }
            growingVine(p, point, add(point, [.45, 3.25 * smooth(f * 4), .32]), 1.07, 7 * f, effect);
            traceRing(p, point, 2.25, f, effect);
        }
        if (after > 0) {
            for (let i = 0; i < 10; i++) {
                const pt = add(at, polar(i * 2.4, .86, after * 3.18 + noise(i) * .76));
                p.glow([pt, add(pt, [0, .28, 0])], v.color, v.core, 1 - smooth(after / .67), 1.75);
            }
        }
        return;
    }
    if (age < 0) return;
    if (v.element === 'metal') {
        const tip = add(at, [0, 1.02, .72]);
        for (let i = 0; i < 11; i++) {
            const a = i * TAU / 11;
            const offset = [Math.cos(a) * .71, Math.sin(a) * .71, 0];
            const tail = add([0, 1, destination * u * noise(i + 4) * .71], offset);
            p.glow([tail, tip], v.color, i % 2 ? v.core : WHITE, .67 * fading, i % 2 ? 1.35 : .75);
        }
        p.aura(tip, v.scale * 2.78, v.color, .89 * fading);
        traceRing(p, axis(destination), 2.34, after / .54, v);
    } else if (v.element === 'water') {
        if (fading > 0) {
            const water = {...v, opacity: fading};
            foam(p, at, 1.47, u * 1.84, water);
            for (let i = 0; i < 7; i++) {
                const path = Array.from({length: 21}, (_, k) => {
                    const f = k / 20;
                    const a = f * 4.5 + i;
                    return [Math.cos(a) * (1 - f * .5), f * (.94 + .61 * Math.sin(a)), at[2] * f];
                });
                p.glow(path, v.color, v.core, .66 * fading, 1.67);
            }
        }
        if (after >= 0) {
            const strength = smooth((clip.end - t) / .33);
            p.poly(sweepArc(at, radius, .035), rgba(v.color, strength * .29));
            for (let i = 0; i < 3; i++) {
                const f = (after * .74 + i / 3) % 1;
                p.glow(sweepArc(at, radius * f, .075), v.color, v.core, strength * .8 * (1 - f), 1.21);
            }
            foam(p, at, radius, t * .23, {...v, opacity: strength * .83});
        }
    } else if (v.element === 'fire') {
        const distance = destination * u;
        for (let i = 0; i < 10; i++) {
            const f = i / 10;
            const q = [Math.sin(i * 2) * .26, 4 * f * u * (1 - f * u) * rules.fire_leap_height, distance * f];
            fireTongue(p, q, 1.3, .74, t + i, {...v, opacity: fading * .76});
        }
        flameRing(p, FLOOR, radius, age, {...v, opacity: smooth((clip.end - t) / .27)});
    } else {
        if (fading > 0) {
            for (let i = 0; i < 17; i++) {
                const delay = i / 17;
                const f = clamp((u - delay) * 2.8 + Math.max(0, after) * 1.8);
                if (delay > u || f >= 1) continue;
                const side = i % 2 ? 1 : -1;
                const q = [side * (.29 + .62 * noise(i)), .87 * Math.sin(f * PI), delay * destination];
                stone(p, q, .81 * (1 - f), f * 4 + i, v);
                const tip = add(q, [side * f, .61 * f, -.42]);
                p.aura(tip, v.scale * .64, v.color, (1 - f) * .56);
                p.bead(tip, v.scale * .09, v.core, 1 - f);
            }
            p.glow([[0, .06, 0], add(at, [0, .06, 0])], v.color, v.core, fading * .83, 1.84);
        }
        if (after >= 0) {
            const f = clamp(after / .66);
            traceRing(p, at, radius, f, v);
            fissures(p, at, radius, f, v);
        }
    }
}

function dummyImpact(clip, target, index, t) {
    const {spell, launch, shots, distance, destination, arrival} = clip;
    const {role, element} = spell;
    if (role === 'escape') {
        if (element === 'metal') return launch + target[2] / destination * (arrival - launch);
        if (element === 'water') return index ? arrival : Infinity;
        return element === 'earth' ? arrival : launch + .08;
    }
    if (role === 'aura') return launch + [.03, 1.75, 3.62][index];
    if (role === 'ward') return launch + (element === 'fire' ? .075 : .83);
    if (role === 'field') return launch + clamp(Math.floor((t - launch) / clip.interval), 0, spell.pulses - 1) * clip.interval;
    if (role === 'burst') {
        if (element === 'water') return launch + target[2] / (2 * spell.radius) * .42;
        if (element === 'metal') return launch + target[2] / distance * .31;
        return launch + (element === 'earth' ? .13 : .055);
    }
    const shot = shots.findLast(s => (!index || !clip.hand || element === 'metal' && index < s.cast.maximum_targets
        || s === shots.at(-1)) && s.hit <= t);
    if (!shot) return Infinity;
    if (element === 'water' && index) return shot.hit + .2;
    return shot.hit;
}

function sparringTarget(p, clip, target, index, t, v) {
    const {spell, launch} = clip;
    const age = t - dummyImpact(clip, target, index, t);
    const f = clamp(age / .41);
    const recoil = Math.sin(PI * f);
    const near = spell.role === 'ward' && v.element !== 'fire';
    const attack = near ? smooth((t - launch - .35) / .46) : 0;
    const last = clip.shots.at(-1);
    const inReach = last.cast.shape !== 'return' || Math.hypot(target[0], target[2]) <= last.cast.radius;
    const handPush = clip.hand && last.cast.push && inReach && age >= 0 && t >= last.hit;
    const push = spell.push > 0 || handPush || near && v.element === 'metal';
    const pole = clip.hand && last.cast.shape === 'impact' ? axis(clip.distance)
        : castingPosition(clip, Math.max(0, t - Math.max(0, age)));
    const heading = Math.atan2(target[0] - pole[0], target[2] - pole[2]);
    const move = push ? smooth(f * 1.31) * 2.32 : recoil * .17;
    const pos = add(target, polar(heading, move - attack * .83, recoil * (push ? .59 : .09)));
    const hit = f > 0 && f < 1 && (!near || push);
    const armor = BODY.enemy;
    p.poly(sweepArc(pos, .49, .04), rgba([6, 12, 23], .55));
    const arm = near ? -11 - 88 * attack * (1 - smooth(age / .37)) : -12;
    const body = hit ? [vectorMix(armor[0], WHITE, recoil * .9), ...armor.slice(1)] : armor;
    figure(p, pos, PI + heading, [arm,-9,6,-6,hit ? -19 * recoil : 0,0,-5,5], body, '', 1, 1, true);
    if (hit) sparks(p, add(pos, [0, 1.2, 0]), f, 1.58, v, 11);
    if (spell.role === 'escape' && v.element === 'water' && age >= 0 && t < clip.end) {
        traceRing(p, pos, .94, (age * 1.48) % 1, v);
    }
}

function spellFootprint(clip, at, t = Infinity) {
    const {spell, radius: r, distance, destination} = clip;
    if (spell.role === 'escape') {
        if (spell.element === 'fire') return circleAt(FLOOR, r);
        if (spell.element === 'water' || spell.element === 'earth') return circleAt(axis(destination), r);
        if (spell.element === 'wood') return circleAt(FLOOR, clip.rules.wood_entry_radius);
        return {x: 0, z: 0, a: destination, b: 2 * r, form: 'line', turn: 0};
    }
    if (spell.role === 'aura') return circleAt(at, r);
    if (spell.role === 'ward') {
        if (spell.element === 'metal') return circleAt(at, clip.rules.metal_retort_range);
        return circleAt(at, spell.push ? r : clip.rules.visual_scale);
    }
    if (spell.shape === 'cone') return {x: 0, z: 0, form: 'fan', a: r * 2, b: 120, turn: 0};
    const {cast} = clip.shots.findLast(shot => shot.start <= t);
    if (spell.shape === 'ray') {
        const width = clip.hand ? clip.rules.aim_width * 1.2 + (cast.rays - 1) * clip.rules.needle_spacing
            : clip.rules.aim_width * 2;
        return {x: 0, z: 0, form: 'line', a: distance * 1.35, b: width, turn: 0};
    }
    return circleAt(cast.shape === 'return' ? FLOOR : axis(distance), cast.radius);
}

class ElementalStage extends Stage {
    setClip(clip) {
        this.clip = clip;
        this.inset.style.visibility = '';
        if (clip.spell) {
            this.art = clip.art;
            this.colors = PALETTES[clip.spell.element];
            this.terrain = {};
            this.targets = sparringLine(clip);
            const {role, element} = clip.spell;
            this.bounds = [...outline(spellFootprint(clip, FLOOR), 0), ...this.targets,
                ...outline(circleAt(FLOOR, 2.2), 0), [0, 3.3, 0]];
            if (role === 'aura') this.bounds.push(...outline(circleAt(axis(8), clip.radius), 0));
            if (role === 'escape') this.bounds.push(...outline(circleAt(axis(clip.destination), 1.5), 0));
            if (role === 'ward' && element === 'water') {
                this.bounds.push(...outline(circleAt(axis(4), clip.rules.visual_scale), 0));
            }
            if (role !== 'ward') {
                const height = {field: element === 'metal' ? 10 : 7, burst: element === 'fire' ? 10 : 6,
                    escape: element === 'wood' ? 5.6 : 3.8};
                this.bounds.push([0, height[role] ?? 3.8, role === 'escape' ? clip.destination : clip.distance]);
            }
        } else {
            super.setArt(clip.art);
        }
        this.resetView();
    }

    resetView() {
        this.yaw = this.clip.spell ? -1.04 : -.74;
        this.pitch = this.clip.spell ? .44 : .53;
        this.zoom = 1;
        this.dirty = true;
    }

    backdrop() {
        super.backdrop();
        const {spell, destination} = this.clip;
        if (spell?.role === 'escape' && spell.element === 'wood') {
            const p = new Painter(this.cache.getContext('2d'), this.project);
            tree(p, [-1.2, 0, -.8], -1);
            tree(p, [-1.3, 0, destination], 1);
        }
    }

    draw(t) {
        const clip = this.clip;
        if (!clip.spell) {
            super.draw(t);
            if (clip.tail && t >= clip.tail.start && t < clip.tail.end) this.lingering(t);
            return;
        }
        this.resize();
        if (this.dirty) this.backdrop();
        const ctx = this.ctx;
        ctx.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
        ctx.drawImage(this.cache, 0, 0, this.w, this.h);
        const p = new Painter(ctx, this.project);
        const [color, accent, core] = this.colors;
        const v = {color, accent, core, opacity: 1, scale: this.scale, large: this.art.realmIndex, element: this.art.route};
        const pose = spellPose(clip, t);
        const {at} = pose;
        const role = clip.spell.role;
        if (this.coverage) this.boundary(p, spellFootprint(clip, at, t), [255, 196, 125], .81);
        const warmup = clip.shots.find(shot => t >= shot.start && t < shot.release + .16);
        if (warmup && !pose.hidden) handSeal(p, pose, (t - warmup.start) / (warmup.release + .16 - warmup.start), v);
        if (role === 'basic') handEffects(p, clip, t, v);
        if (role === 'burst') burstEffects(p, clip, t, v);
        if (role === 'field') areaEffects(p, clip, t, v);
        if (role === 'escape') travelEffects(p, clip, pose, t, v);
        if (role === 'ward') guardian(p, clip, pose, t, v);
        if (role === 'aura' && t >= clip.launch && t < clip.end) {
            const age = t - clip.launch;
            flameRing(p, at, clip.radius, age, {...v, opacity: smooth((clip.end - t) / .28)});
            traceRing(p, at, clip.radius, age / .41, v);
        }
        this.targets.forEach((target, i) => sparringTarget(p, clip, target, i, t, v));
        if (role === 'escape' && (v.element === 'metal' || v.element === 'fire')) {
            for (let i = 5; i > 0; i--) {
                const prior = t - .045 * i;
                if (prior < clip.launch || prior > clip.arrival) continue;
                const ghost = spellPose(clip, prior);
                figure(p, ghost.at, ghost.twist, ghost.values, [color, accent, core, color], '', 1, .36 - i * .055);
            }
        }
        if (!pose.hidden) {
            const floor = [at[0], 0, at[2]];
            p.poly(sweepArc(floor, .54, .034), rgba([4, 10, 20], .66));
            p.stroke(sweepArc(floor, .71, .046), rgba(core, .78), 1.1);
            const alpha = role === 'escape' && v.element === 'wood' ? .12 + .88 * smooth(Math.abs(t - clip.launch) / .14) : 1;
            figure(p, at, pose.twist, pose.values, BODY.player, '', 1, alpha);
            if (role === 'ward' || role === 'aura') {
                const alpha = smooth((t - clip.launch) / .23) * smooth((clip.end - t) / .36);
                const a = t * 4;
                p.glow(sweepArc(at, 1.2, 1.1 + Math.sin(t * 4) * .32, a, a + 2.75), color, core, alpha * .8, 1.4);
            }
        }
        this.inset.style.visibility = pose.hidden ? 'hidden' : '';
        if (!pose.hidden) this.closeup(pose, t);
    }

    lingering(t) {
        const {start, end, line} = this.clip.tail;
        const p = new Painter(this.ctx, this.project);
        const [color, accent, core] = this.colors;
        const opacity = smooth((t - start) / .19) * smooth((end - t) / .24);
        const v = {color, accent, core, opacity, scale: this.scale};
        if (this.art.route === 'wood') {
            const at = eventCenter(line);
            const tip = add(at, [0, 1.4 * smooth((t - start) * 3), 0]);
            growingVine(p, at, tip, .68, t * 2, v);
            for (let i = 0; i < 9; i++) {
                const u = (t + noise(i)) % 1;
                p.bead(add(at, polar(i * 2.4, .65, u * 1.88)), 1.55, core, opacity * Math.sin(u * PI));
            }
            return;
        }
        if (this.art.route === 'fire') {
            if (this.coverage) this.boundary(p, line, color, opacity * .48);
            const points = [position(line, 0, 0, .07), position(line, line.a, 0, .07)];
            p.glow(points, accent, color, opacity, 3);
            for (let i = 0; i <= line.a * 2; i++) {
                const at = position(line, i * .5, .27 * Math.sin(i), .09);
                fireTongue(p, at, 1.12 + .77 * Math.sin(i * 2 + t * 7), .67, i + t, v);
                p.bead(add(at, [0, ((t + noise(i)) % 1) * 2.3, 0]), 1.07, core, opacity);
            }
            return;
        }
        const first = this.dummies.filter(d => !d.ally && inside(line, d.p[0], d.p[2]))
            .sort((a, b) => a.p[2] - b.p[2])[0];
        if (!first) return;
        const at = first.p;
        if (this.art.route === 'water') {
            for (let i = 0; i < 5; i++) crystal(p, add(at, polar(i * TAU / 5, .43)), .38, 1.7 + .74 * noise(i), v, i);
        } else {
            p.glow([add(at, [0, .1, 0]), add(at, [0, 3, 0])], color, core, opacity, 2.1);
            sigil(p, circleAt(at, 1.16), {...v, u: t, large: 1});
        }
    }
}
