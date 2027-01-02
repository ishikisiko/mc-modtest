'use strict';
(async () => {
  const G = window.GAME, $ = id => document.getElementById(id);
  const el = (tag, attrs = {}, ...kids) => {
    const e = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs)) if (k === 'class') e.className = v; else if (k.startsWith('on')) e[k] = v; else if (v !== false && v != null) e.setAttribute(k, v === true ? '' : v);
    e.append(...kids.flat().filter(k => k != null && k !== false)); return e;
  };
  const press = (box, on) => [...box.querySelectorAll('button[data-v]')].forEach(b => b.setAttribute('aria-pressed', String(b.dataset.v === String(on))));
  document.documentElement.style.setProperty('--items', `url(${G.sheet.image})`);
  const icon = (id, size = 32) => {
    const at = G.items[id][1], s = G.sheet.side, k = size / 32, e = el('i', { class: 'icon', title: G.items[id][0], 'aria-hidden': true });
    e.style.cssText = `width:${size}px;height:${size}px;background-position:${-(at % s) * size}px ${-Math.floor(at / s) * size}px;background-size:${s * 32 * k}px ${G.sheet.rows * 32 * k}px`; return e;
  };
  const nameOf = id => G.items[id]?.[0] || id;

  await Stage.prepare();
  // 浏览器不支持三维时，演示区只留说明，下面几节照常可用
  const gl = (() => { try { const c = document.createElement('canvas'); return !!(c.getContext('webgl2') || c.getContext('webgl')); } catch { return false; } })(), blank = 'data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw==';
  const P = window.PLAN, { Y, CHAIN, CAPS, PEAK } = P, recipe = CHAIN.map(P.recipeOf);
  const moldPic = Object.fromEntries(CHAIN.map(c => { const t = P.tablet(c); t.reveal(1); return [c, gl ? Stage.thumb(t, 96, 58, 20) : blank]; }));
  const gearPic = Object.fromEntries(Object.entries(P.DEVICES).map(([k, [, make]]) => [k, gl ? Stage.thumb(make(), 96) : blank]));
  const pic = (src, size = 40) => el('img', { class: 'thumb', src, width: size, height: size, alt: '' });

  // ================================================================ 工艺演示
  const view = { chapter: 2, scene: 0, t: 0, on: !matchMedia('(prefers-reduced-motion:reduce)').matches };
  if (gl) Stage.mount($('stage'));
  const chapter = () => P.CHAPTERS[view.chapter], scene = () => chapter().scenes[view.scene];

  P.CHAPTERS.forEach((c, i) => {
    if (i) $('rail').append(el('div', { class: 'link' }, `4 个，上限 ${CAPS[i]} 瓦`));
    $('rail').append(el('button', { 'data-v': i, onclick: () => open(i, 0) }, icon(Y(c.id), 48), el('span', {}, el('span', { class: 'name' }, nameOf(Y(c.id))), el('small', {}, c.realm), el('small', {}, c.region))));
  });
  function open(i, s, t = 0) {
    view.chapter = i; view.scene = s; view.t = t; press($('rail'), i);
    $('scenes').replaceChildren(...chapter().scenes.map((x, k) => el('button', { 'data-v': k, onclick: () => open(i, k) }, el('b', {}, x.tab), el('small', {}, x.place)))); press($('scenes'), s);
    const sc = scene(); if (gl) Stage.show(sc.build);
    $('track').replaceChildren(...sc.steps.map((st, k) => { const e = el('i'); e.style.flex = (sc.steps[k + 1]?.[0] ?? sc.len) - st[0]; return e; }));
    side(); paint();
  }
  let shown = '';
  function paint() {
    const sc = scene(), t = view.t; if (gl) Stage.draw(t);
    let now = 0; sc.steps.forEach((s, i) => { if (t >= s[0]) now = i; const end = sc.steps[i + 1]?.[0] ?? sc.len; $('track').children[i].style.setProperty('--p', Stage.span(t, s[0], end)); });
    if (shown !== sc.steps[now][1]) $('caption').textContent = shown = sc.steps[now][1];
    $('play').classList.toggle('on', view.on); if (sc.kind === 'work') trace(gl ? Stage.current.clock(t) : 0);
  }
  let last = 0;
  function frame(now) {
    const dt = Math.min(.1, (now - last) / 1000 || 0); last = now;
    if (view.on && !document.hidden && scrollY < innerHeight) {
      view.t += dt; const sc = scene();
      if (view.t >= sc.len + 1.2) { if (view.scene < chapter().scenes.length - 1) open(view.chapter, view.scene + 1); else { view.t = sc.len; view.on = false; } }
      paint();
    }
    requestAnimationFrame(frame);
  }
  $('play').onclick = () => { if (!view.on && view.t >= scene().len - .05) view.t = 0; view.on = !view.on; paint(); };
  const seek = e => { const b = $('track').getBoundingClientRect(); view.t = Stage.clamp((e.clientX - b.left) / b.width) * scene().len; paint(); };
  $('track').onpointerdown = e => { $('track').setPointerCapture(e.pointerId); view.on = false; seek(e); };
  $('track').onpointermove = e => { if (e.buttons) seek(e); };

  const row = (pict, name, extra, kind) => el('li', {}, pict, el('span', { class: kind }, name), extra && el('em', {}, extra));
  function side() {
    const c = chapter(), s = scene(), out = [el('header', {}, icon(Y(c.id), 64), el('div', {}, el('p', { class: 'name' }, nameOf(Y(c.id))), el('p', {}, c.does)))];
    if (s.kind === 'work') {
      const r = recipe[s.index];
      out.push(el('h3', {}, '这一批的功率'), el('div', { id: 'trace' }), el('p', { class: 'sum' }, `每批 ${r.seconds} 秒。耗能从 ${r.watts * r.seconds} 变成 ${r.watts * (r.seconds - 1) + PEAK[s.index]}，一颗下品灵石能供 ${G.power.stone}。`));
      out.push(el('h3', {}, '原料（不变）'), el('ul', { class: 'list' }, Object.entries(r.inputs).filter(([k]) => G.items[k]).map(([k, n]) => row(icon(k), nameOf(k), '×' + n, 'old'))));
      out.push(el('h3', {}, '要放进机器的模子'), el('ul', { class: 'list' }, row(pic(moldPic[c.id]), P.MOLDS[c.id], '反复使用', 'add')));
    } else if (s.need) {
      out.push(el('h3', {}, '要带的材料'), el('ul', { class: 'list' }, s.need.map(k => row(icon(k), nameOf(k), '', 'old'))));
      if (s.beast) out.push(el('h3', {}, '借用的妖兽'), el('ul', { class: 'plain old' }, el('li', {}, el('span', {}, s.beast + (s.beast === '潜影贝' ? '，原版生物' : '，用它现有的招式')))));
      else out.push(el('h3', {}, '借用的现象'), el('ul', { class: 'plain old' }, el('li', {}, el('span', {}, '落雷会把雷砂矿变成雷晶矿'))));
      out.push(el('h3', {}, '新增'), el('ul', { class: 'list' }, s.gear.map(k => k === 'mold' ? row(pic(moldPic[c.id]), P.MOLDS[c.id], '反复使用', 'add') : row(pic(gearPic[k]), P.DEVICES[k][0], '', 'add'))));
    } else {
      out.push(el('h3', {}, '画面里的新器物'), el('ul', { class: 'list' }, s.gear.map(k => row(pic(gearPic[k], 56), P.DEVICES[k][0], '', 'add'))));
      out.push(el('h3', {}, '现在就有的用处'), el('ul', { class: 'plain old' }, s.now.map(x => el('li', {}, el('span', {}, x)))), el('h3', {}, '可以加的用处'), el('ul', { class: 'plain add' }, s.next.map(x => el('li', {}, el('span', {}, x)))));
    }
    $('side').replaceChildren(...out); $('side').scrollTop = 0;
  }

  // ---------------------------------------------------------------- SVG 小工具
  const svg = (tag, attrs = {}, ...kids) => { const e = document.createElementNS('http://www.w3.org/2000/svg', tag); for (const [k, v] of Object.entries(attrs)) if (k.startsWith('on')) e[k] = v; else if (v != null) e.setAttribute(k, v); e.append(...kids.flat().filter(Boolean)); return e; };
  const text = (x, y, s, attrs = {}) => svg('text', { x, y, 'font-size': 14, fill: '#16262c', ...attrs }, s);
  const C = { ink: '#16262c', sub: '#4d6168', line: '#c8d4d4', jade: '#15705f', copper: '#ab4f17', jadeWash: '#a9cfc4', copperWash: '#e3a980' };
  const picIn = (id, x, y, size) => { const at = G.items[id][1], s = G.sheet.side; return svg('svg', { x, y, width: size, height: size, viewBox: `${at % s * 32} ${Math.floor(at / s) * 32} 32 32`, overflow: 'hidden' }, svg('image', { href: G.sheet.image, width: s * 32, height: G.sheet.rows * 32, style: 'image-rendering:pixelated' })); };

  // 演示右侧的功率曲线
  function trace(clock) {
    const i = scene().index, r = recipe[i], W = 292, H = 150, L = 34, B = 24, cap = CAPS[i], top = cap * 1.12, x = s => L + s / r.seconds * (W - L - 6), y = w => H - B - w / top * (H - B - 12), n = r.seconds - 1;
    const d = `M${x(0)} ${y(0)}V${y(r.watts)}H${x(n)}V${y(PEAK[i])}H${x(r.seconds)}V${y(0)}Z`, id = 'run';
    $('trace').replaceChildren(svg('svg', { class: 'trace', viewBox: `0 0 ${W} ${H}` },
      svg('defs', {}, svg('clipPath', { id }, svg('rect', { x: 0, y: 0, width: x(clock), height: H }))),
      svg('line', { x1: L, x2: W - 6, y1: y(0), y2: y(0), stroke: C.sub }),
      svg('path', { d, fill: '#d3dddd' }), svg('path', { d, fill: clock > n ? C.copper : C.jade, 'clip-path': `url(#${id})` }),
      svg('line', { x1: L, x2: W - 6, y1: y(cap), y2: y(cap), stroke: C.jade, 'stroke-width': 2 }), text(L + 4, y(cap) + 17, `工坊上限 ${cap} 瓦`, { fill: C.jade, 'font-size': 13 }),
      text(L - 6, y(r.watts) + 4, r.watts, { 'text-anchor': 'end', 'font-size': 13, fill: C.sub }), text(x(n) - 6, y(PEAK[i]) + 5, PEAK[i] + ' 瓦', { 'text-anchor': 'end', 'font-size': 14, fill: C.copper }),
      text(L, H - 7, '0 秒', { 'font-size': 12.5, fill: C.sub }), text(W - 6, H - 7, r.seconds + ' 秒', { 'font-size': 12.5, fill: C.sub, 'text-anchor': 'end' })));
  }

  // ================================================================ 现在 / 改造后
  const mode = { power: 1, chain: 1, smith: 1 }, redraw = {};
  const wire = box => { const k = box.dataset.switch; box.append(...['现在', '改造后'].map((n, i) => el('button', { 'data-v': i, onclick: () => { mode[k] = i; press(box, i); redraw[k](); } }, n))); press(box, mode[k]); };

  // 定型功率
  let capAt = 1;
  $('caps').append(el('span', {}, '给工坊装上'), ...CAPS.map((w, i) => el('button', { 'data-v': i, onclick: () => { capAt = i; redraw.power(); } }, i ? icon(Y(CHAIN[i - 1]), 32) : null, el('span', {}, i ? `4 个${nameOf(Y(CHAIN[i - 1]))}，${w} 瓦` : `不装，${w} 瓦`))));
  redraw.power = () => {
    press($('caps'), capAt); const W = 1440, H = 430, L = 62, top = 26, base = 318, cap = CAPS[capAt], y = w => base - Math.log2(w / 4) / 7.3 * (base - top), now = mode.power;
    const o = svg('svg', { viewBox: `0 -22 ${W} ${H + 22}`, role: 'img', 'aria-label': '五个阶段部件在一批加工里的功率' });
    for (let w = 4; w <= 512; w *= 2) o.append(svg('line', { x1: L, x2: W, y1: y(w), y2: y(w), stroke: C.line }), text(L - 10, y(w) + 5, w, { 'text-anchor': 'end', fill: C.sub, 'font-size': 13 }));
    o.append(text(0, -6, '瓦，每格翻一倍', { fill: C.sub, 'font-size': 13 }));
    o.append(svg('rect', { x: L, y: top - 14, width: W - L, height: y(cap) - top + 14, fill: '#8fa3a5', opacity: .2 }));
    const each = (W - L) / 5;
    CHAIN.forEach((c, i) => {
      const r = recipe[i], sec = 5.6, x0 = L + each * i + 30, xn = x0 + (r.seconds - 1) * sec, x1 = xn + 15, peak = now ? PEAK[i] : r.watts, ok = peak <= cap;
      o.append(svg('path', { d: `M${x0} ${base}V${y(r.watts)}H${xn}V${base}Z`, fill: C.jade }), svg('rect', { x: xn, y: y(peak), width: 15, height: base - y(peak), fill: now ? C.copper : C.jade, opacity: ok ? 1 : .55 }));
      o.append(text(x0 + 7, y(r.watts) + 21, r.watts + ' 瓦', { fill: '#fff' }));
      if (now) o.append(text(x1 + 6, y(peak) + 5, peak + ' 瓦', { fill: C.copper, 'font-size': 17 }));
      o.append(picIn(Y(c), x0, base + 16, 40), text(x0 + 50, base + 34, nameOf(Y(c)), { class: 'name', 'font-size': 20 }), text(x0 + 50, base + 55, `一批 ${r.seconds} 秒`, { fill: C.sub, 'font-size': 13 }));
      o.append(text(x0, base + 84, ok ? '能做完' : `最后一秒缺 ${peak - cap} 瓦，停下来等`, { fill: ok ? C.jade : C.copper, 'font-size': 15 }));
      if (now) o.append(text(x0, base + 105, `每批耗能 ${r.watts * r.seconds} → ${r.watts * (r.seconds - 1) + PEAK[i]}`, { fill: C.sub, 'font-size': 13 })); else o.append(text(x0, base + 105, `每批耗能 ${r.watts * r.seconds}`, { fill: C.sub, 'font-size': 13 }));
    });
    o.append(svg('line', { x1: L, x2: W, y1: y(cap), y2: y(cap), stroke: C.ink, 'stroke-width': 2.5 }), svg('rect', { x: L, y: y(cap) - 27, width: 138, height: 26, fill: C.ink }), text(L + 69, y(cap) - 9, `工坊上限 ${cap} 瓦`, { 'text-anchor': 'middle', fill: '#fff' }));
    $('powerChart').replaceChildren(o);
  };

  // 部件先后
  const partIds = G.tiers.map(t => t.part), made = Object.fromEntries(partIds.map(p => [p, P.recipeOf(p)])), ups = p => Object.keys(made[p].inputs).map(k => k.split(':')[1]).filter(k => partIds.includes(k));
  const above = (p, set = new Set()) => { ups(p).forEach(q => { if (!set.has(q)) { set.add(q); above(q, set); } }); return set; };
  const realmNames = ['炼气', '筑基', '金丹', '元婴', '化神'];
  // 画一次；悬停时只切换高亮，不重建图
  let lightChain = () => {};
  redraw.chain = () => {
    const now = mode.chain, W = 1440, H = 470, cx = t => 70 + t.realm * 306, cy = t => 72 + (t.rank - 1) * 134, at = Object.fromEntries(G.tiers.map(t => [t.part, [cx(t), cy(t)]]));
    const o = svg('svg', { viewBox: `0 0 ${W} ${H}`, role: 'img', 'aria-label': '十五种部件的配方关系' }), edges = svg('g'), marks = []; realmNames.forEach((n, i) => o.append(text(70 + i * 306, 24, n, { class: 'name', 'font-size': 20, fill: C.sub }))); o.append(edges);
    const core = new Set(CHAIN), line = (a, b) => { const [x0, y0] = at[a], [x1, y1] = at[b], s = x1 > x0 ? [x0 + 62, y0 + 26] : [x0 + 26, y0 + 56], e = x1 > x0 ? [x1 - 8, y1 + 26] : [x1 + 26, y1 - 8]; return x1 > x0 ? `M${s}C${s[0] + 90} ${s[1]} ${e[0] - 90} ${e[1]} ${e}` : y1 > y0 ? (y1 - y0 > 140 ? `M${x0 - 4} ${y0 + 26}C${x0 - 52} ${y0 + 60} ${x1 - 52} ${y1 - 10} ${x1 - 6} ${y1 + 26}` : `M${s}L${e}`) : `M${x0 + 26} ${y0 - 6}L${x1 + 26} ${y1 + 58}`; };
    for (const b of partIds) for (const a of ups(b)) { const e = svg('path', { d: line(a, b), class: 'edge fade' }); edges.append(e); marks.push([e, [a, b], 1]); }
    if (now) CHAIN.slice(1).forEach((b, i) => { const a = CHAIN[i], [x0, y0] = at[a], [x1, y1] = at[b], low = Math.max(y0, y1) + 92, e = svg('path', { d: y0 === y1 ? `M${x0 + 26} ${y0 + 58}C${x0 + 30} ${low + 26} ${x1 - 40} ${low + 26} ${x1 + 14} ${y1 + 60}` : `M${x0 - 8} ${y0 + 26}C${x0 - 66} ${y0 + 50} ${x0 - 70} ${low + 2} ${x0 + 60} ${low + 2}H${x1 - 50}C${x1 - 10} ${low + 2} ${x1 + 8} ${low - 14} ${x1 + 14} ${y1 + 60}`, class: 'edge gate fade' }), tag = svg('g', { class: 'fade' }, svg('rect', { x: (x0 + x1) / 2 - 66, y: low - 11, width: 148, height: 26, fill: C.copper }), text((x0 + x1) / 2 + 8, low + 7, `装 4 个，才有 ${CAPS[i + 1]} 瓦`, { 'text-anchor': 'middle', fill: '#fff' })); o.append(e, tag); marks.push([e, [a, b]], [tag, [a, b]]); });
    for (const t of G.tiers) {
      const [x, y] = at[t.part], big = core.has(t.part), e = svg('g', { class: 'node fade', onpointerenter: () => lightChain(t.part) }, svg('rect', { x: x - 6, y: y - 4, width: big ? 176 : 132, height: 60, fill: big ? (now ? '#f4dfcf' : '#fff') : '#f1f5f4' }), picIn(Y(t.part), x, y, 52), text(x + 62, y + 25, nameOf(Y(t.part)), { class: 'name', 'font-size': 20 }), text(x + 62, y + 45, big && now ? '要' + P.MOLDS[t.part] : big ? '阶段部件' : '普通部件', { 'font-size': 13, fill: big && now ? C.copper : C.sub }));
      o.append(e); marks.push([e, [t.part]]);
    }
    const list = p => [...above(p)].map(q => nameOf(Y(q))).join('、');
    lightChain = focus => {
      const keep = focus ? new Set([focus, ...above(focus)]) : null, k = CHAIN.indexOf(focus), last = CHAIN[k - 1]; if (keep && now) for (let i = k; i > 0;) keep.add(CHAIN[--i]);
      for (const [e, ids, recipe] of marks) { const hot = keep && ids.every(x => keep.has(x)); e.classList.toggle('dim', !!keep && !hot); if (recipe) { e.classList.toggle('hot', !!hot); if (hot) edges.append(e); } }
      $('chainRead').textContent = focus ? (ups(focus).length ? `${nameOf(Y(focus))}的配方往上追，用到${list(focus)}。` : `${nameOf(Y(focus))}直接用原料做，不用别的部件。`) + (k > 0 ? (above(focus).has(last) ? `里面已经有上一代的${nameOf(Y(last))}。` : `里面没有上一代的${nameOf(Y(last))}${now ? '，改造后要靠它把工坊供能提上来' : ''}。`) : '')
        : now ? '灰线是现有配方，全部保留。橙线是新增的供能要求，把五个阶段部件连成一条。' : '灰线是现有配方。镇磁骨、叠雷芯、九曜光栅的配方里，都没有用到上一代的阶段部件。';
    };
    o.onpointerleave = () => lightChain(null); $('chainChart').replaceChildren(o); lightChain(null);
  };

  // ================================================================ 材料分工
  const from = { raw_xuantie: '玄铁矿，各州地下', raw_silver: '银矿，常在铜矿旁', magnetite: '磁铁矿，长在铁矿旁', cinnabar: '辰砂矿', edge_tempering_sand: '浅水和岸边的淬锋砂层', raw_tin: '东荒赭溪兽道、灵岳层瀑石海的锡石矿', green_vein_jade: '灵岳悬根云谷的青纹玉矿，东荒也有',
    raw_cold_iron: '北原风脊冻原、镜冰洼地的寒铁矿', tide_crystal: '东海三汊潮滩、礁冠海床，采后会再长', thunder_sand: '西漠赤砾风槽、盐镜荒盆的雷砂矿', thunder_crystal: '落雷或引雷符把雷砂矿变成的雷晶矿', wood_amber: '南疆板根雨林、浮毯苇沼的木珀矿', raw_meteoric_iron: '魔域紫晶沉沟、中州云松台原的深板岩', gengjin_sand: '庚金矿，留住矿母能持续采', gengjin_core: '庚金矿的矿母',
    red_furnace_vine: '下界绯红菌林，能种在熔灰土上', star_dew_grass: '末地外岛，能种在星砂土上', ochre_boar_clay_plate: '东荒的赭背獠猪', springcup_shell: '灵岳的泉盏螺', spring_calcium_bead: '灵岳的泉盏螺', saltbill_crystal: '西漠的盐喙走禽', tide_shrimp_spring_joint: '东海的潮沟锤虾', buttress_mantis_resin: '南疆的板根螳', tide_salt_sac: '东海的泥甲潮蟹', frost_plume: '寒翎雉', redplate_scale: '赤甲蜥', echo_beast_crystal_chips: '魔域的晶棘啸兽', echo_beast_whole_spike: '魔域的晶棘啸兽', river_guard_pivot_tenon: '中州的旧渡石卫', shulker_shell: '末地的潜影贝',
    spirit_leaf: '野外采集，灵土可种', dew_blossom: '野外采集，灵土可种', blood_berry: '野外采集，灵土可种', sunroot: '野外采集，灵土可种', ningyuan_log: '凝元果树', ningyuan_fruit_low_3: '凝元果树', ningyuan_fruit_high_3: '凝元果树，花芽要施培元肥', low_grade_spirit_stone: '下品灵石矿', medium_grade_spirit_stone: '一颗值 100 颗下品灵石', 'forging_materials/bone_qi_refining': '炼气境的妖兽', 'forging_materials/bone_foundation_establishment': '筑基境的妖兽', 'forging_materials/core_nascent_soul': '元婴境的妖兽', 'forging_materials/sun_amber_heat': '余火甲虫' };
  const has = s => s.split(' ').map(k => k.includes(':') ? k : Y(k)).filter(k => G.items[k]), mc = s => s.split(' ').map(k => 'minecraft:' + k), tag = s => '#yuanxian:forging_materials/' + s;
  const home = { raw_tin: '东荒', green_vein_jade: '灵岳', raw_cold_iron: '北原', tide_crystal: '东海', thunder_sand: '西漠', thunder_crystal: '西漠', wood_amber: '南疆', raw_meteoric_iron: '魔域', gengjin_sand: '中州', gengjin_core: '中州' };
  const beastly = [...has('ochre_boar_clay_plate springcup_shell spring_calcium_bead redplate_scale frost_plume saltbill_crystal tide_shrimp_spring_joint tide_salt_sac buttress_mantis_resin echo_beast_crystal_chips echo_beast_whole_spike river_guard_pivot_tenon minecraft:shulker_shell'), tag('core_nascent_soul'), tag('sun_amber_heat')].filter(k => G.items[k]);
  const used = has('talisman_lightning talisman_ward pill_huiling ningyuan_fertilizer pick_oil repair_brace pipe_expander seal_alignment local_medicine sealed_medicine defense_medicine cold_parcel priority_waybill defense_arms defense_stone array_stabilizer array_express wardrobe_seal');
  const suit = Object.keys(G.items).filter(k => G.tiers.some(t => k === Y(t.set + '_ingot'))).sort((a, b) => { const f = k => { const t = G.tiers.find(t => k === Y(t.set + '_ingot')); return t.realm * 3 + t.rank; }; return f(a) - f(b); });
  const mids = has('bronze_strip carbon_bar red_plate white_alloy_plate jade_circuit sun_disc frost_plate wood_bundle star_filament gravity_spine solar_core chitong_ingot xuantie_ingot tin_ingot silver_ingot cold_iron_ingot meteoric_iron_ingot blood_spirit_ingot gengjin_ingot xuantie_concentrate tin_concentrate silver_concentrate cold_iron_concentrate meteoric_concentrate jade_powder magnetic_powder gold_granule silver_wire thunder_electrode blood_paste amber_glue amber_oil herbal_dew herbal_residue flotation_soap quench_coolant warm_coolant star_distillate ore_sludge minecraft:paper talisman_paper spiritual_ink minecraft:mud_bricks');
  const base = [...has('raw_xuantie raw_silver magnetite cinnabar edge_tempering_sand'), ...mc('copper_ingot iron_ingot gold_ingot charcoal obsidian lapis_lazuli amethyst_shard prismarine_shard glowstone_dust glass magma_block blaze_powder ghast_tear netherite_scrap sand dirt stone_bricks water_bucket'), ...has('spirit_leaf dew_blossom blood_berry sunroot red_furnace_vine star_dew_grass'), ...mc('sugar_cane ink_sac carrot brown_mushroom bowl'), ...has('ningyuan_log ningyuan_fruit_low_3 ningyuan_fruit_high_3'), tag('bone_qi_refining'), tag('bone_foundation_establishment'), ...has('low_grade_spirit_stone medium_grade_spirit_stone')].filter(k => G.items[k]);
  const groups = [['基础原料', base, '照常包料。', 'old'], ['地区特产', has(Object.keys(home).join(' ')), '产地的铁匠能包。外州的铁匠，要先和产地通商路。', 'add'], ['稀有兽材', beastly, '铁匠不包。自己去打，或者向别的玩家买。', 'add'], ['通用中间件', mids, '照常代工。', 'old'], ['阶段部件', CHAIN.map(Y), '要先交对应的模子。', 'add'], ['工艺模具', CHAIN.map(c => 'mold:' + c), '铁匠不卖。做出来后可以反复用，也可以卖给别的玩家。', 'add'], ['消耗品', used, '照常成批代工。', 'old'], ['装备锭', suit, '十五套的材阶不变，按用到的部件算。', 'old']];
  const catOf = {}; groups.forEach(([n, ids]) => ids.forEach(k => { catOf[k] = n; }));
  const makers = {}, users = {};
  const note = (out, ins) => { (makers[out] ??= ins); Object.keys(ins).forEach(k => (users[k] ??= new Set()).add(out)); };
  G.recipes.filter(r => r.route === 'normal').forEach(r => note(Object.keys(r.outputs)[0], r.inputs)); G.ingots.forEach(t => Object.entries(t).forEach(([k, v]) => { const better = makers[k]; if (!better) note(k, v); else if (!G.recipes.some(r => r.route === 'normal' && Object.keys(r.outputs)[0] === k)) note(k, v); }));
  G.recipes.filter(r => r.route !== 'normal').forEach(r => { const k = Object.keys(r.outputs)[0]; if (!makers[k]) note(k, r.inputs); }); G.recipes.forEach(r => Object.keys(r.outputs).slice(1).forEach(k => { if (!makers[k] && !['minecraft:bucket', 'minecraft:bowl'].includes(k)) makers[k] = { [Object.keys(r.outputs)[0]]: 0 }; }));
  let picked = Y('thunder_core');
  const wallIcon = (id, s) => id.startsWith('mold:') ? pic(moldPic[id.slice(5)], s + 4) : icon(id, s), full = id => id.startsWith('mold:') ? P.MOLDS[id.slice(5)] : nameOf(id);
  $('wall').append(...groups.map(([n, ids, rule, kind]) => el('div', { class: 'group' }, el('div', {}, el('p', { class: 'name' }, n), el('small', {}, ids.length + ' 种')), el('div', { class: 'cells' }, ids.map(k => el('button', { 'data-v': k, title: full(k), 'aria-label': full(k), onclick: () => choose(k) }, wallIcon(k, 32)))), el('p', { class: 'rule' }, el('span', { class: kind }, kind === 'add' ? '要改：' : '不变：'), rule))));
  function choose(id, quiet) {
    picked = id; press($('wall'), id); const mold = id.startsWith('mold:') && id.slice(5), core = CHAIN.find(c => Y(c) === id), ins = mold ? {} : makers[id] || {}, outs = mold ? [Y(mold)] : [...(users[id] || [])].filter(k => G.items[k]);
    const near = new Set([id, ...Object.keys(ins), ...outs, ...(core ? ['mold:' + core] : [])]); document.querySelectorAll('#wall .cells').forEach(c => { c.classList.toggle('lit', !quiet); [...c.children].forEach(b => b.classList.toggle('on', near.has(b.dataset.v))); });
    const chip = (k, n) => el('button', { onclick: () => choose(k) }, wallIcon(k, 32), full(k) + (n ? ' ×' + n : '')), short = id.split(':')[1], by = Object.entries(ins)[0];
    $('card').replaceChildren(...[el('div', { class: 'top' }, wallIcon(id, 64), el('div', {}, el('p', { class: 'name' }, full(id)), el('small', {}, catOf[id] || ''))),
      mold ? el('p', {}, '在野外取模，做一次就能反复用。过程看上面的工艺演示。') : from[short] ? el('p', {}, from[short] + '。') : by ? '' : el('p', {}, '原版材料。'),
      by && by[1] === 0 ? el('p', {}, '做' + nameOf(by[0]) + '时一起产出。') : by && el('div', {}, el('h3', {}, '做它要用'), el('div', { class: 'chips' }, Object.entries(ins).filter(([k]) => G.items[k]).map(([k, n]) => chip(k, n)), core && el('button', { class: 'add', onclick: () => choose('mold:' + core) }, pic(moldPic[core], 34), P.MOLDS[core]))),
      outs.length ? el('div', {}, el('h3', {}, '拿去做'), el('div', { class: 'chips' }, outs.slice(0, 12).map(k => chip(k)), outs.length > 12 && el('span', {}, `还有 ${outs.length - 12} 种`))) : ''].filter(Boolean));
  }

  // ================================================================ 铁匠代工
  const picks = [...CHAIN.map(Y), Y('meteoric_iron_ingot')], bill = { item: Y('thunder_core'), at: '东荒', mold: false, route: false }, water = new Set(['minecraft:bucket', 'minecraft:bowl']);
  const how = {}; G.ingots.forEach(t => Object.entries(t).forEach(([k, v]) => { how[k] = [v, { [k]: G.batch }]; })); G.recipes.filter(r => r.route === 'normal').forEach(r => { how[Object.keys(r.outputs)[0]] = [r.inputs, r.outputs]; });
  const byproduct = {}; G.recipes.filter(r => r.route === 'normal').forEach(r => Object.keys(r.outputs).slice(1).forEach(k => { if (!how[k] && !water.has(k)) byproduct[k] = [r.inputs, r.outputs]; }));
  // 和游戏一样先扣中间件，再按整批展开。只走常规工序。
  function expand(id, count) {
    const stock = {}, raw = {}, stages = new Set();
    (function need(k, n) {
      const have = Math.min(stock[k] || 0, n); stock[k] = (stock[k] || 0) - have; n -= have; if (!n) return;
      const r = how[k] || byproduct[k]; if (!r) { raw[k] = (raw[k] || 0) + n; return; }
      const core = k.split(':')[1]; if (CHAIN.includes(core)) stages.add(core); const times = Math.ceil(n / r[1][k]);
      for (const [q, m] of Object.entries(r[0])) need(q, m * times); for (const [q, m] of Object.entries(r[1])) if (!water.has(q)) stock[q] = (stock[q] || 0) + m * times; stock[k] -= n;
    })(id, count); return { raw, stages: CHAIN.filter(c => stages.has(c)) };
  }
  const regions = ['东荒', '灵岳', '北原', '东海', '西漠', '南疆', '魔域', '中州'];
  redraw.smith = () => {
    press($('picks'), bill.item); $('rules').disabled = !mode.smith; const many = bill.item === Y('meteoric_iron_ingot') ? 18 : 4, { raw, stages } = expand(bill.item, many), now = mode.smith; let sum = 0; const lack = [];
    const rows = Object.entries(raw).map(([k, n]) => {
      const where = home[k.split(':')[1]], beast = beastly.includes(k), own = now && (beast || (where && where !== bill.at && !bill.route)), price = (G.prices[k] || 0) * n; if (own) lack.push(k); else sum += price; return [own ? 0 : 1, k, n, own ? (beast ? '自己去打' : '从' + where + '带来') : '铁匠包料', own ? '' : price];
    }).sort((a, b) => a[0] - b[0]), stuck = now && stages.length && !bill.mold;
    $('bill').replaceChildren(el('div', { class: 'verdict' }, el('p', { class: 'name ' + (stuck || lack.length ? 'add' : 'old') }, stuck ? '接不了，先交' + stages.map(s => P.MOLDS[s]).join('、') : lack.length ? `能接，要自己带 ${lack.length} 样料` : '能接，全部由铁匠包料'), el('p', {}, `${nameOf(bill.item)} ×${many}，包料 ${sum} 灵石`)),
      stages.length && now ? el('ul', { class: 'rows' }, stages.map(s => el('li', {}, pic(moldPic[s], 38), P.MOLDS[s], el('em', { class: bill.mold ? 'old' : 'add' }, bill.mold ? '已交' : '要先交')))) : '',
      el('ul', { class: 'rows' }, rows.map(([ok, k, n, say, price]) => el('li', {}, icon(k), el('span', {}, nameOf(k) + ' ×' + n), el('em', { class: ok ? 'old' : 'add' }, say, price !== '' && el('small', {}, price + ' 灵石'))))));
  };
  const tick = (k, s) => el('label', {}, el('input', { type: 'checkbox', onchange: e => { bill[k] = e.target.checked; redraw.smith(); } }), s), smithSeg = el('div', { class: 'seg', 'data-switch': 'smith' });
  $('orderForm').append(el('h3', {}, '规则'), el('div', { style: 'display:flex' }, smithSeg), el('h3', {}, '产物'), el('div', { class: 'picks', id: 'picks' }, picks.map(k => el('button', { 'data-v': k, onclick: () => { bill.item = k; redraw.smith(); } }, icon(k, 32), nameOf(k)))), el('fieldset', { id: 'rules' }, el('h3', { style: 'margin-top:22px' }, '玩家的情况'), el('label', {}, '铁匠铺在', el('select', { onchange: e => { bill.at = e.target.value; redraw.smith(); } }, regions.map(r => el('option', {}, r)))), tick('mold', '交了要用的模子'), tick('route', '已经和产地通了商路')));

  // ================================================================ 先做什么
  const steps = [['叠雷芯整条做完', '锻坯架、潮滩取凹槽、雷砂矿取雷纹、刻阵台最后一秒 96 瓦、阵桩。做完就能在游戏里把取模、升级、反过来打晶棘啸兽走一遍。'], ['五个部件的定型功率和铁匠规则', '大多是改配方数据。工坊供不上时，机器沿用现有的缺供能状态停下来等。'], ['其余四件的取模和用处', '按你对叠雷芯的手感来调，再做獠猪、霜狼、板根螳、潜影贝这四处，以及支架、寻脉桩、光栅架、空相门。']];
  $('steps').append(...steps.map(([a, b]) => el('li', {}, el('div', {}, el('h3', {}, a), el('p', {}, b)))));
  const ask = [['模子能用多久', '我按一直能用来做。另一种做法是用几十批后要修补。'], ['铁匠还包不包地区特产', '我按产地照包、外州要通商路来做。不喜欢搭机器的玩家仍然走得通。'], ['陨星铁锭要不要跟着收紧', '现在东荒铁匠有货就能代炼，扩建镇星鼎要 18 个。我建议按地区特产处理。'], ['五种新用处留哪些', '阵桩、寻脉桩、光栅架、空相门、夹钢支架都是新玩法。我最想留阵桩和空相门。']];
  $('ask').append(...ask.flatMap(([a, b]) => [el('dt', {}, a), el('dd', {}, b)]));

  document.querySelectorAll('.seg[data-switch]').forEach(wire); redraw.power(); redraw.chain(); choose(picked, true); redraw.smith();
  const q = new URLSearchParams(location.search); if (q.has('still')) view.on = false; const first = CHAIN.indexOf(q.get('part')); $('loading').hidden = gl; if (!gl) $('loading').textContent = '这个浏览器没有开启三维显示，画面出不来。文字和图表可以正常看。'; open(first < 0 ? 2 : first, +(q.get('scene') || 0), +(q.get('t') || 0));
  requestAnimationFrame(frame); window.DEMO = { open, view, paint }; document.body.dataset.ready = '1';
})();
