'use strict';
(async () => {
  const $ = id => document.getElementById(id), S = Stage, F = Devices, R = RULES, P = PLAN, K = F.KINDS;
  const el = (tag, attrs = {}, ...kids) => {
    const e = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs)) if (k === 'class') e.className = v; else if (k.startsWith('on')) e[k] = v; else if (v !== false && v != null) e.setAttribute(k, v === true ? '' : v);
    e.append(...kids.flat().filter(k => k != null && k !== false)); return e;
  };
  const press = (box, on) => [...box.querySelectorAll('[data-v]')].forEach(b => b.setAttribute('aria-pressed', String(b.dataset.v === String(on))));
  const canvas = (w, h) => el('canvas', { width: w, height: h, 'aria-hidden': true });
  const gl = (() => { try { const c = document.createElement('canvas'); return !!(c.getContext('webgl2') || c.getContext('webgl')); } catch { return false; } })();
  await Promise.all([S.prepare(), Promise.race([document.fonts.load('20px Drafting', '洞天八器'), new Promise(ok => setTimeout(ok, 4000))]).catch(() => {})]);

  // ================================================================ 演示
  const view = { scene: 0, t: 0, on: !matchMedia('(prefers-reduced-motion:reduce)').matches }, list = P.SCENES, scene = () => list[view.scene];
  if (gl) S.mount($('stage'));
  const reel = list.map((s, i) => {
    const track = el('div', { class: 'track' }, s.steps.map((st, k) => { const e = el('i'); e.style.flex = (s.steps[k + 1]?.[0] ?? s.len) - st[0]; return e; }));
    const seek = e => { const b = track.getBoundingClientRect(), t = S.clamp((e.clientX - b.left) / b.width) * s.len; if (view.scene !== i) open(i, t); else { view.t = t; paint(); } };
    track.onpointerdown = e => { track.setPointerCapture(e.pointerId); view.on = false; seek(e); }; track.onpointermove = e => { if (e.buttons) seek(e); };
    return el('li', {}, el('button', { onclick: () => { view.on = true; open(i); } }, s.tab), track);
  });
  $('reel').append(...reel);
  // 每台设备的取景
  const look = kind => ({ yaw: 24, pitch: 11, ...(kind === 'storm' ? { at: [0, 5.5, 2.6], far: 34 } : kind === 'wood' ? { at: [0, 4.3, 1], far: 30 } : kind === 'fall' ? { at: [0, 3.9, 1], far: 27 } : { at: [0, 3.5, 1], far: 25 }) });
  const objects = {}; // 界面小图用的器物
  const wake = d => { d.run(1, .5); return d.root; }, drop = (o, x, y, z, turn = 0) => { o.position.set(x, y, z); o.rotation.z = turn; return o; }, group = (...l) => { const g = new S.T.Group(); g.add(...l); return g; };
  const model = {
    eye: [() => { const e = F.eye(K.storm.color); e.charge(1, 1); return e; }, { yaw: 25, pitch: 10 }],
    ...Object.fromEntries([['tower', 'storm'], ['fire', 'fire'], ['ice', 'ice'], ['tide', 'tide']].map(([name, kind]) => [name, [() => wake(F.build(kind)), { ...look(kind), far: look(kind).far * .94 }]])),
    stand: [() => F.seat('night', 'violetglow'), { yaw: 35, pitch: 26 }],
    vault: [() => { const v = F.vault(); v.run(1, 1); return v; }, { at: [0, 2.2, 0], far: 27, yaw: 28, pitch: 18 }],
    crane: [() => { const c = F.crane(); c.flap(.35); return c; }, { at: [0, .1, 0], far: 7.6, yaw: 140, pitch: 20 }],
    load: [() => { const c = F.crane(), b = S.blade('quenched', 2.5), g = F.tag(['ice', 'tide', 'storm']); c.flap(.35); g.stamp(1); return group(drop(c, 0, 1.45, 0), drop(b, -.52, 0, 0), drop(g, .5, -.1, .25)); }, { at: [0, .6, 0], far: 10.6, yaw: 24, pitch: 12 }],
    tag: [() => { const g = F.tag(['ice', 'tide', 'storm']); g.stamp(1); return g; }, { yaw: 16, pitch: 6 }],
    rack: [() => { const all = [0, 1, 2].map(i => { const b = S.blade('quenched', 2.5), h = group(b), a = i / 3 * 6.283; b.position.x = -.5; h.rotation.y = 1.25; return drop(h, Math.sin(a) * .46, 2.25, Math.cos(a) * .46, Math.PI / 2); }); return group(F.rack('night'), ...all); }, { at: [0, 1.75, 0], far: 9.4, yaw: 20, pitch: 12 }],
    sword: [() => group(drop(S.blade('jindan_zixiao', 2.6), 0, 0, 0)), { yaw: 24, pitch: 52 }],
    pipe: [() => S.models([-1, 0, 1].flatMap(x => [['pipe_body', [x, 0, 0]], ['pipe_arms_east', [x, 0, 0]], ['pipe_arms_west', [x, 0, 0]], ...['up', 'down', 'north', 'south'].map(s => ['pipe_caps_' + s, [x, 0, 0]])])), { yaw: 35, pitch: 26 }],
  };
  const shots = {};
  function shot(name, size = 120) { const c = canvas(size, size), key = name + size; if (!gl) return c; shots[key] ??= (() => { const src = canvas(size, size), [make, o] = model[name], m = objects[name] ??= make(); S.picture(src, m, o); return src; })(); c.getContext('2d').drawImage(shots[key], 0, 0); return c; }
  function side() {
    const s = scene(), group = (kind, title) => [el('h3', {}, title), el('ul', {}, s.uses.filter(u => u[0] === kind).map(([, name, text, pic]) => el('li', {}, pic ? shot(pic) : el('i', { class: kind, 'aria-hidden': true }), el('span', { class: kind }, name, el('small', {}, text)))))];
    $('side').replaceChildren(el('p', { class: 'name' }, s.title), ...group('old', '用到已有的'), ...group('add', '要新加的'), el('p', { class: 'note' }, s.note));
  }
  function open(i, t = 0) {
    view.scene = i; view.t = t; reel.forEach((li, k) => { li.setAttribute('aria-current', String(k === i)); [...li.lastChild.children].forEach(e => e.style.setProperty('--p', 0)); });
    if (gl) S.show(scene().build); side(); paint();
  }
  let shown = '';
  function paint() {
    const s = scene(), t = Math.min(view.t, s.len); if (gl) S.draw(t); let now = 0;
    s.steps.forEach((st, i) => { if (t >= st[0]) now = i; reel[view.scene].lastChild.children[i].style.setProperty('--p', S.span(t, st[0], s.steps[i + 1]?.[0] ?? s.len)); });
    if (shown !== s.steps[now][1]) $('caption').textContent = shown = s.steps[now][1]; $('play').classList.toggle('on', view.on);
  }
  let last = 0; const live = new Map(); // live：鼠标停着、需要动起来的小图
  function frame(now) {
    const dt = Math.min(.1, (now - last) / 1000 || 0); last = now;
    if (view.on && !document.hidden && scrollY < innerHeight * .8) {
      view.t += dt; if (view.t >= scene().len + 1.4) { if (view.scene < list.length - 1) open(view.scene + 1); else { view.t = scene().len; view.on = false; } } paint();
    }
    live.forEach(s => { s.t += dt; s.draw(s.t); }); requestAnimationFrame(frame);
  }
  $('play').onclick = () => { if (!view.on && view.scene === list.length - 1 && view.t >= scene().len - .05) open(0); view.on = !view.on; paint(); };

  // ================================================================ 小图：八台设备和八处地方各画一张，鼠标停上去就动
  const wholes = {}, still = { fire: 1.1, ice: 2.3, tide: 1.1, storm: 2.55, wood: 3, fall: 2, crystal: 2.4, sun: 3 };
  // 卡片底下有字条，设备往上让；墙上右下角有小图，设备往左让
  function device_(c, kind, t, power) { if (!gl) return; const d = wholes[kind] ??= F.whole(kind), o = look(kind), [x, y, z] = o.at, wide = c.width === 720; d.run(t, kind === 'ice' ? power * .6 : power); S.picture(c, d.root, { ...o, at: wide ? [x + .6, y - .1, z] : [x, y - .8, z], far: o.far * (wide ? 1 : 1.1) }); }
  function place_(c, kind, t) { if (!gl) return; const v = Places.view(kind); v.run(t); S.picture(c, v.root, { bare: true, at: [0, .4, -9], far: 11, fov: 46, yaw: 0, pitch: 5 }); }
  function alive(list, kind, host) { const start = () => list.forEach(([c, draw]) => live.set(c, { t: still[kind], draw: t => draw(c, kind, t, .9) })), stop = () => list.forEach(([c]) => live.delete(c)); host.addEventListener('pointerenter', start); host.addEventListener('pointerleave', stop); host.addEventListener('focus', start); host.addEventListener('blur', stop); }

  // ================================================================ 自己排一条
  const plan = { billet: 0, route: ['ice', 'tide', 'storm'], start: 6 };
  const cards = {}; $('picks').append(...R.PICKS.map(k => { const c = canvas(600, 460), role = el('em', { style: 'font-style:normal' }), b = el('button', { 'data-v': k, onclick: () => { const i = plan.route.indexOf(k); if (i >= 0) plan.route.splice(i, 1); else { if (plan.route.length >= R.BILLETS[plan.billet][1]) plan.route.pop(); plan.route.push(k); } redo(); } }, c, el('span', {}, el('b', {}, K[k].name), role)); cards[k] = { b, role, c }; alive([[c, device_]], k, b); return b; }));
  $('billet').append(...R.BILLETS.map(([n], i) => el('button', { 'data-v': i, onclick: () => { plan.billet = i; plan.route.length = Math.min(plan.route.length, R.BILLETS[i][1]); redo(); } }, n)));
  $('swap').onclick = () => { const r = plan.route; [r[0], r[r.length - 1]] = [r.at(-1), r[0]]; redo(); }; $('clear').onclick = () => { plan.route = []; redo(); }; $('start').oninput = e => { plan.start = +e.target.value; clock(); };
  const clockText = h => { const d = Math.max(0, Math.floor((h - 1e-6) / 24)), m = Math.round((h - d * 24) * 60); return ['当天', '第二天', '第三天', '第四天', '第五天', '第六天', '第七天'][d] + ' ' + Math.floor(m / 60) + ':' + String(m % 60).padStart(2, '0'); };
  const swords = {};
  function redo() {
    const cap = R.BILLETS[plan.billet][1], r = plan.route; press($('billet'), plan.billet); $('room').textContent = `${R.BILLETS[plan.billet][0]}烧透以后最多再过 ${cap} 台。${r.length < cap ? `还能加 ${cap - r.length} 台。` : '排满了，再点别的会换掉最后一台。'}`; $('swap').disabled = r.length < 2; $('clear').disabled = !r.length;
    for (const k of R.PICKS) { const i = r.indexOf(k), c = cards[k]; c.b.setAttribute('aria-pressed', String(i >= 0)); c.role.textContent = i < 0 ? K[k].region : `第 ${i + 1} 台，${i === 0 ? '定底子' : i === r.length - 1 ? '定招式' : '添变化'}`; }
    const s = R.sword(r); $('swordName').textContent = s.name; $('swordLines').replaceChildren(...s.lines.map(([a, b]) => el('div', {}, el('dt', {}, a), el('dd', {}, b))));
    if (gl) {
      const g = swords[s.model] ??= (() => { const T = S.T, g = new T.Group(), b = S.blade(s.model, 2), a = S.halo(0xffffff, 1.5), z = S.halo(0xffffff, 1.5); b.rotation.x = Math.PI / 2; b.position.x = -.5; a.position.set(-.35, 0, -.4); z.position.set(.45, 0, -.4); g.add(b, a, z); g.userData.glow = [a, z]; g.userData.bounds = new T.Box3(new T.Vector3(-.78, -.2, -.1), new T.Vector3(.78, .2, .1)); return g; })();
      g.userData.glow.forEach((h, i) => { const k = i ? r.at(-1) : r[0]; if (k) h.material.color.set(K[k].color); h.set(k ? .75 : 0); }); S.picture($('blade'), g, { yaw: 0, pitch: 0, zoom: 1.72 });
    }
    clock(); if (ready) day();
  }
  let ready = false;
  const svg = (tag, attrs, text) => { const e = document.createElementNS('http://www.w3.org/2000/svg', tag); for (const [k, v] of Object.entries(attrs)) e.setAttribute(k, v); if (text != null) e.textContent = text; return e; };
  function clock() {
    const rows = R.run(plan.route, plan.start), end = rows.at(-1).done, days = Math.max(2, Math.ceil(end / 24)), W = 1390, left = 92, H = 30, top = 30, hour = (W - left - 8) / (days * 24), x = h => left + h * hour, high = top + rows.length * H;
    $('finish').textContent = `${plan.start} 点放进去，${clockText(end)} 出剑，真实时间约 ${Math.round((end - plan.start) * R.MINUTES)} 分钟。`;
    const g = svg('svg', { viewBox: `0 0 ${W} ${high + 6}`, role: 'img', 'aria-label': $('finish').textContent });
    for (let d = 0; d < days; d++) { for (const [a, b] of [[0, 6], [18, 24]]) g.append(svg('rect', { x: x(d * 24 + a), y: top, width: (b - a) * hour, height: high - top, fill: '#d6dfe0' })); g.append(svg('text', { x: x(d * 24) + 6, y: 18, 'font-size': 14, fill: '#14242a' }, ['当天', '第二天', '第三天', '第四天', '第五天', '第六天', '第七天'][d])); for (const h of [6, 12, 18]) g.append(svg('text', { x: x(d * 24 + h), y: 18, 'font-size': 13, fill: '#4a5f65', 'text-anchor': 'middle' }, h + ' 点')); if (d) g.append(svg('line', { x1: x(d * 24), x2: x(d * 24), y1: 4, y2: high, stroke: '#9fb2b1' })); }
    rows.forEach((r, i) => {
      const y = top + i * H, f = R.FRAMES[r.k]; g.append(svg('text', { x: 0, y: y + 20, 'font-size': 15, fill: '#14242a' }, K[r.k].name));
      for (let d = -1; d < days; d++) for (const [a, b] of f.hours) { const p = Math.max(0, a + d * 24), q = Math.min(days * 24, b + d * 24); if (q > p) { const o = svg('rect', { x: x(p), y: y + 12, width: (q - p) * hour, height: 6, fill: '#9db6b6' }); o.append(svg('title', {}, `${K[r.k].name}：${f.when}`)); g.append(o); } }
      const [p, q] = [r.bars[0][0], r.bars.at(-1)[1]]; if (p - r.came > .5) g.append(svg('line', { x1: x(r.came), x2: x(p), y1: y + 15, y2: y + 15, stroke: '#a84c15', 'stroke-width': 2, 'stroke-dasharray': '3 4' }));
      for (const [a, b] of r.bars) { const o = svg('rect', { x: x(a), y: y + 7, width: Math.max(3, (b - a) * hour - 1), height: 16, rx: 2, fill: '#a84c15' }); o.append(svg('title', {}, `${K[r.k].name}：${clockText(a)} 到 ${clockText(b)}`)); g.append(o); }
      const say = p - r.came > .5 ? `等了 ${Math.round(p - r.came)} 个钟头` : ''; if (say && p - r.came > 3) g.append(svg('text', { x: x(r.came) + 6, y: y + 11, 'font-size': 12.5, fill: '#4a5f65' }, say));
    });
    $('chart').replaceChildren(g);
  }

  // ================================================================ 东西怎么送
  const item = (kind, pic, name, text) => el('li', {}, pic === 'home' ? el('img', { src: window.GAME.icons.home, alt: '', class: 'pixel' }) : shot(pic, 160), el('div', {}, el('h4', { class: kind }, name), el('p', {}, text)));
  const hop = (pic, kind, name, text) => el('li', {}, shot(pic, 300), el('h4', { class: kind }, name), el('p', {}, text));
  $('flow').append(
    el('div', {}, el('h3', {}, '从外面进来'), el('ul', { class: 'ways' }, item('add', 'crane', '纸鹤寄回', '在制符案上折好带着。野外挖到东西，折一只寄一叠，约一分钟到家。'), item('old', 'pipe', '采掘站加空间阵台', '固定的矿场走这条。两头都得加载着，还要耗灵石。'), item('old', 'home', '归府符', '人直接回家，东西自己放。'))),
    el('div', { class: 'yard' }, el('h3', {}, '在洞天里走'), el('ol', { class: 'hops' }, hop('vault', 'old', '乾坤阵', '料和成品都存这'), hop('load', 'add', '纸鹤和路条', '先后写在路条上，照着送'), hop('rack', 'add', '候架', `没到时辰先排队，放 ${R.RACK} 块`), hop('tower', 'add', '设备', '炼完盖一个印')), el('p', { class: 'back' }, '还有下一台就接着送，印盖满了回乾坤阵'),
      el('ul', { class: 'rules' }, el('li', {}, '同一种设备立了几座，就送去排队最短的那座。'), el('li', {}, '候架满了，坯子留在乾坤阵，有空位再送。'), el('li', {}, '纸鹤只是画面，货一直记在乾坤阵的账上。关服、卸载区块都不丢。'), el('li', {}, '矿、锭、药材这类散料，照旧用传输管和物流接口。'))),
    el('div', {}, el('h3', {}, '炼好以后'), el('ul', { class: 'ways' }, item('add', 'sword', '送到你手上', '你在哪，纸鹤就飞到哪。正在打斗就等打完再落下来。'), item('old', 'vault', '留在乾坤阵', '攒着，回家再拿。'), item('add', 'load', '替你交订单', '州城铁匠铺的订单现在就有，以后可以让纸鹤跑这一趟。'))));
  const store = { feed: 4, count: {} }, lanes = {}, ALL = ['fire', ...R.PICKS];
  const lane = k => lanes[k] ??= (() => { const pic = canvas(360, 300), n = el('b'), can = el('p', { class: 'can' }), slots = el('div', { class: 'slots', 'aria-hidden': true }, Array.from({ length: R.RACK }, () => el('i'))), pile = el('p', { class: 'pile' }), change = d => () => { store.count[k] = Math.min(6, Math.max(1, (store.count[k] ?? 1) + d)); day(); }, less = el('button', { onclick: change(-1), 'aria-label': `少一座${K[k].name}` }, '－'), more = el('button', { onclick: change(1), 'aria-label': `多一座${K[k].name}` }, '＋'); alive([[pic, device_]], k, pic); device_(pic, k, still[k], .9); return { li: el('li', {}, pic, el('h4', {}, K[k].name), el('div', { class: 'count' }, less, n, more), can, slots, pile), n, can, slots, pile, less, more }; })();
  const tidy = n => Number.isInteger(n) ? n : n.toFixed(1);
  function day() {
    const d = R.day(plan.route, store.feed, store.count), goal = R.sword(plan.route).name; $('feed').value = store.feed; $('feedText').textContent = store.feed;
    $('dayRoute').textContent = `按上面排的这条算：${d.rows.map(r => K[r.k].name).join('、')}，出${goal}。`;
    d.rows.forEach(r => { const l = lane(r.k), n = store.count[r.k] ?? 1, jam = r.pile > 0; l.n.textContent = `${n} 座`; l.less.disabled = n <= 1; l.more.disabled = n >= 6; l.can.textContent = `一天能过 ${tidy(r.can)} 块，来了 ${tidy(r.come)} 块`; [...l.slots.children].forEach((e, i) => e.classList.toggle('full', i < Math.min(R.RACK, Math.ceil(r.pile)))); l.li.classList.toggle('jam', jam); l.pile.textContent = jam ? `每天多排 ${tidy(r.pile)} 块，第 ${Math.ceil(R.RACK * n / r.pile)} 天候架满` : '来多少过多少，不排队'; });
    $('lanes').replaceChildren(...d.rows.map(r => lane(r.k).li)); $('lanes').style.setProperty('--n', d.rows.length);
    const jam = d.out < store.feed - 1e-6, k = d.slow.k, n = store.count[k] ?? 1, next = R.day(plan.route, store.feed, { ...store.count, [k]: n + 1 }).out, hour = tidy(Math.round(d.out * 60 / 20 * 10) / 10);
    $('verdict').replaceChildren(el('b', {}, `一天出 ${tidy(d.out)} 把`), `，真实一小时 ${hour} 把。`, jam ? `${K[k].name}最慢。${n >= 6 ? '' : next > d.out ? `再立一座，一天能出 ${tidy(next)} 把。` : '光给它加一座还不够，另有一台同样慢。'}` : d.slow.can > store.feed ? '没有哪台堵着，还能多送。' : `没有哪台堵着。${K[k].name}刚好跑满。`);
  }
  $('feed').oninput = e => { store.feed = +e.target.value; day(); };

  // ================================================================ 八台设备
  const wall = Object.entries(R.FRAMES).map(([k, f]) => { const c = canvas(720, 640), p = canvas(330, 210), box = el('div', {}, c, p); alive([[c, device_], [p, place_]], k, box); return [k, c, p, el('article', {}, box, el('h3', {}, `${K[k].region}　${K[k].name}`), el('p', {}, f.gives), el('dl', {}, el('dt', {}, '去哪收'), el('dd', {}, f.where), el('dt', {}, '平时'), el('dd', {}, f.when), el('dt', {}, '大天象'), el('dd', {}, `${f.storm}，来的是${f.beast}`)))]; });
  $('wall').append(...wall.map(w => w[3]));

  const steps = [['西漠这一台从头到尾', '收雷、立引雷塔、雷劈到剑槽里、剑里多出一道落雷。能在游戏里走完一遍，就知道手感对不对。'], ['加上北原和东海，同时做纸鹤和路条', '有了三台，先后才有得排，也才用得着送货。'], ['其余各州，再加大天象', '妖兽扑过来放在最后，八台设备先站稳。']];
  $('steps').append(...steps.map(([a, b]) => el('li', {}, el('div', {}, el('h3', {}, a), el('p', {}, b)))));
  const ask = [['现有的工坊机器怎么办', '我的想法是留着。机器照旧做锭和零件，这八台只管让兵器长本事。'], ['阵眼会不会用坏', '页面里按一直能用来做。想让人多出门，可以改成用久了变弱，再去收一次补满。'], ['设备只能立在洞天，还是哪里都行', '我建议只能立在洞天。野外不用加载，也不会有人在城里放雷。'], ['纸鹤寄东西要不要设限', '我建议一只寄一叠，路上约一分钟，秘境里和打斗时不能寄。这样进秘境还是得想好带什么。'], ['先后规则管哪些东西', '我建议先只做剑，手感对了再铺到护甲和法宝。']];
  $('ask').append(...ask.flatMap(([a, b]) => [el('dt', {}, a), el('dd', {}, b)]));

  ready = true; redo();
  const q = new URLSearchParams(location.search), first = list.findIndex(s => s.id === q.get('scene')); if (q.has('still')) view.on = false;
  $('loading').hidden = gl; if (!gl) $('loading').textContent = '这个浏览器没有开启三维显示，画面出不来。文字和图表可以正常看。';
  open(Math.max(0, first), +(q.get('t') || 0)); requestAnimationFrame(frame);
  // 先把后面要用的院子搭好，再把小窗口一张张画出来，都不挡住开头的演示
  const jobs = [...(gl ? P.warm : []), ...R.PICKS.map(k => () => device_(cards[k].c, k, still[k], .9)), ...wall.flatMap(([k, c, p]) => [() => device_(c, k, still[k], .9), () => place_(p, k, still[k])])];
  const work = () => { const j = jobs.shift(); if (!j) { document.body.dataset.drawn = '1'; return; } j(); setTimeout(work, 30); }; setTimeout(work, 300);
  window.DEMO = { open, view, paint, plan, redo }; document.body.dataset.ready = '1';
})();
