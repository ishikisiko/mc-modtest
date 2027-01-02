'use strict';
(() => {
  const G = window.GAME;
  const $ = s => document.querySelector(s);

  // =========================================================================
  // 1. 首屏三维演示播放器（含无 WebGL 降级）
  // =========================================================================
  const stageEl = $('#stage'), captionEl = $('#caption'), playBtn = $('#play'), reelEl = $('#reel'), sideEl = $('#side'), loadingEl = $('#loading');
  let sceneIndex = 0, sceneTime = 0, playing = true, lastFrame = 0, webglOk = false;

  const sceneRows = window.SCENES.map((sc, i) => {
    const li = document.createElement('li');
    const btn = document.createElement('button');
    btn.textContent = sc.tab;
    btn.onclick = () => selectScene(i, 0, true);
    const track = document.createElement('div');
    track.className = 'track';
    const bars = sc.beats.map(([a, b]) => {
      const bar = document.createElement('i');
      bar.style.flex = String(b - a);
      track.append(bar);
      return { a, b, bar };
    });
    const scrub = e => {
      const rect = track.getBoundingClientRect();
      const frac = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
      selectScene(i, frac * sc.length, false);
    };
    let down = false;
    track.addEventListener('pointerdown', e => { down = true; track.setPointerCapture(e.pointerId); scrub(e); });
    track.addEventListener('pointermove', e => { if (down) scrub(e); });
    track.addEventListener('pointerup', () => { down = false; });
    li.append(btn, track);
    reelEl.append(li);
    return { li, bars, sc };
  });

  function renderSide(sc) {
    sideEl.innerHTML = `
      <span class="tag ${sc.tagKind}">${sc.tag}</span>
      <h2 class="name">${sc.title}</h2>
      <p class="summary">${sc.summary}</p>
      <h3>本段核对要点</h3>
      <ul class="facts">${sc.facts.map(f => `<li><i class="dot ${f.kind}"></i><span>${f.text}</span></li>`).join('')}</ul>
      <p class="note">${sc.note}</p>
    `;
  }

  function updateUI() {
    const sc = window.SCENES[sceneIndex];
    const beat = sc.beats.find(([a, b]) => sceneTime >= a && sceneTime <= b) || sc.beats[sc.beats.length - 1];
    captionEl.textContent = beat[2];
    playBtn.classList.toggle('on', playing);
    sceneRows.forEach((row, i) => {
      row.li.setAttribute('aria-current', String(i === sceneIndex));
      row.bars.forEach(({ a, b, bar }) => {
        const p = i < sceneIndex ? 1 : (i > sceneIndex ? 0 : Math.max(0, Math.min(1, (sceneTime - a) / (b - a))));
        bar.style.setProperty('--p', p.toFixed(3));
      });
    });
  }

  function selectScene(idx, t = 0, keepPlay = true) {
    const changed = idx !== sceneIndex || !Stage.current;
    sceneIndex = idx;
    sceneTime = t;
    playing = keepPlay;
    renderSide(window.SCENES[idx]);
    if (webglOk && changed) Stage.show(window.SCENES[idx].build);
    if (webglOk) Stage.draw(sceneTime);
    updateUI();
  }

  playBtn.onclick = () => { playing = !playing; updateUI(); };

  function loop(now) {
    if (lastFrame && playing && webglOk) {
      const dt = Math.min(.08, (now - lastFrame) / 1000);
      sceneTime += dt;
      if (sceneTime >= window.SCENES[sceneIndex].length) {
        selectScene((sceneIndex + 1) % window.SCENES.length, 0, true);
      } else {
        Stage.draw(sceneTime);
        updateUI();
      }
    }
    lastFrame = now;
    requestAnimationFrame(loop);
  }

  (async () => {
    try {
      await Stage.prepare();
      Stage.mount(stageEl);
      webglOk = true;
      loadingEl.hidden = true;
      selectScene(0, 0, true);
      requestAnimationFrame(loop);
    } catch (err) {
      loadingEl.textContent = '当前浏览器未开启 WebGL，三维舞台已跳过；下方的十四条州界实算图、地形剖面与过境测算仍可正常操作。';
      renderSide(window.SCENES[0]);
      updateUI();
      console.warn('WebGL unavailable:', err);
    }
  })();

  // =========================================================================
  // 2. 十四条州界实算图 + 横截面剖面 + 边界总览表
  // =========================================================================
  const REGION_FILL = {
    donghuang: '#35543e', lingyue: '#5b6770', beiyuan: '#677c89', donghai: '#2e6778',
    ximo: '#8c6943', nanjiang: '#2f5d4e', moyu: '#4e3c47', zhongzhou: '#7b6c46',
  };

  const BORDER_NOTES = {
    'donghuang:lingyue': {
      cur: '开放递进边，无山脊无海峡，仅 400 格缓坡、青石官道与界碑。',
      prop: '拟在官道跨界处收束山口并叠加灵岳风口罡风；炼气九层硬闯吃力，筑基稳过。',
      env: '山谷罡风（三段削韧，单段 15；风隙与掩体可避）',
      gate: '拟在官道山口设风口石门与防风矮墙',
    },
    'beiyuan:lingyue': {
      cur: '开放递进边，无山脊无海峡，由山地高坡自然过渡至冻原。',
      prop: '拟作高海拔雪岭垭口，夜间寒风加强，迫使跨界选择昼间或筑基以上稳渡。',
      env: '高岭寒风（夜间风压翻倍，白天较温和）',
      gate: '拟设雪岭界门与避风驿棚',
    },
    'beiyuan:donghai': {
      cur: '开放递进边，北原基础海拔 93 跌至东海 56，高差天然明显但无独立海峡。',
      prop: '拟收束为冰崖入海与跨海石桥渡口，涨潮时浪涌限制低境强渡。',
      env: '潮涌寒浪（涨潮期冲击水面与低空）',
      gate: '拟设冻港桥头关口',
    },
    'donghai:ximo': {
      cur: '开放递进边，东海与西漠同处第四档（12 阶），官道直接连通。',
      prop: '保持同档畅通或仅作地貌分界（潮蚀崖转赤砾旱滩），无需强行卡死同档互通。',
      env: '间歇沙风（温和，同档金丹期顺畅通行）',
      gate: '保留界碑与商路驿亭',
    },
    'nanjiang:ximo': {
      cur: '开放递进边，西漠（12 阶）升至南疆（16 阶），目前平缓过渡。',
      prop: '拟作旱谷转瘴林河谷关口，用周期瘴雾与地形收束区分金丹与元婴活动区。',
      env: '谷地瘴潮（需元婴修为或避瘴准备）',
      gate: '拟设河谷栈道关门',
    },
    'moyu:nanjiang': {
      cur: '关隘边（gate=true）：已有 +95 格山脊与 200 格宽官道豁口，豁口内尚无建筑。',
      prop: '在已有豁口正中补建黑石关隘与阵禁，同时保留金丹外围采集陨星铁的险径。',
      env: '地热脉喷发（豁口两侧岩缝间歇喷涌）',
      gate: '已有 200 格地形豁口，拟补实体黑石关楼',
    },
    'moyu:zhongzhou': {
      cur: '关隘边（gate=true）：已有 +95 格山脊与 200 格宽豁口，是中州唯一正式官道入口。',
      prop: '建为中州主关隘，元婴境可凭通关条件入内购买化神丹，阻止低境越级直入。',
      env: '中州外环强灵压 + 关禁',
      gate: '已有 200 格地形豁口，拟建中州主关隘',
    },
    'donghuang:moyu': {
      cur: '封闭山脊（+95 格，宽 400 格），东荒 8 阶直邻魔域 16 阶。',
      prop: '保持封闭山脊并加地热与高空压剑，防止开局越级偷渡；金丹可从外围险处短探陨星铁。',
      env: '高空灵风 + 地下热脉震荡',
      gate: '无正式关隘（封闭天险）',
    },
  };

  function borderNote(b) {
    if (BORDER_NOTES[b.id]) return BORDER_NOTES[b.id];
    const isLeak = b.extraLeak;
    const isSea = b.separator === 'sea';
    return {
      cur: isLeak
        ? '因南疆（16）与中州（20）阶差为 4 ≤ stepMax(5)，本子命中 35% extraRouteChance，生成了无山脊平地漏口。'
        : (isSea ? '封闭深海水道（海床压至 Y=36，总宽 400 格），无官道。' : '封闭高耸山脊（最高 +95 格，总宽 400 格），无官道。'),
      prop: isLeak
        ? '建议关闭南疆—中州的随机开放概率，统一并入中州外环封闭山脊，只从魔域—中州关隘进中州。'
        : '保留现有封闭山脊/深海水道，并叠加随海拔增强的高空灵压，防止筑基飞剑 20 秒直接翻越进中州。',
      env: isSea ? '深海暗流 + 高空强灵压' : '中州外环强灵压（高度越高越猛）',
      gate: '无正式关隘（封闭中州外环）',
    };
  }

  function statusOf(b, mode) {
    if (b.gate) return { cls: 'gate', label: '关隘边（有豁口）' };
    if (b.extraLeak) return mode === 'proposed'
      ? { cls: 'ridge', label: '封闭山脊（拟封漏口）' }
      : { cls: 'leak', label: '35% 随机漏口（开放）' };
    if (b.passable) return mode === 'proposed'
      ? { cls: 'open', label: '开放递进边（拟收束山口）' }
      : { cls: 'open', label: '开放递进边（平缓）' };
    return b.separator === 'sea'
      ? { cls: 'sea', label: '封闭深海水道' }
      : { cls: 'ridge', label: '封闭山脊' };
  }

  let worldIdx = 0, viewMode = 'current', sliceMode = 'mid', selectedBorderId = 'donghuang:lingyue';

  const worldPick = $('#worldPick');
  G.worlds.forEach((w, i) => {
    const btn = document.createElement('button');
    btn.textContent = w.label;
    btn.setAttribute('aria-pressed', String(i === 0));
    btn.onclick = () => {
      worldIdx = i;
      [...worldPick.children].forEach((b, k) => b.setAttribute('aria-pressed', String(k === i)));
      if (w.key === 'large_leak') selectedBorderId = 'nanjiang:zhongzhou';
      renderAtlas();
    };
    worldPick.append(btn);
  });

  $('#modePick').addEventListener('click', e => {
    const btn = e.target.closest('button'); if (!btn) return;
    viewMode = btn.dataset.mode;
    [...$('#modePick').children].forEach(b => b.setAttribute('aria-pressed', String(b === btn)));
    renderAtlas();
  });

  $('#slicePick').addEventListener('click', e => {
    const btn = e.target.closest('button'); if (!btn) return;
    sliceMode = btn.dataset.slice;
    [...$('#slicePick').children].forEach(b => b.setAttribute('aria-pressed', String(b === btn)));
    renderDetail();
  });

  function renderAtlas() {
    const wp = G.worlds[worldIdx].data;
    const svg = $('#worldSvg');
    const pad = 34, size = 680 - pad * 2, R = wp.coreRadius * 1.04;
    const mx = x => pad + (x + R) / (2 * R) * size;
    const mz = z => pad + (z + R) / (2 * R) * size;

    const strokeColor = cls => ({ open: '#3a9d6a', gate: '#e59a38', ridge: '#eef2f1', sea: '#4eb3de', leak: '#e05254' })[cls];
    const parts = [];

    // 核心圈
    const cr = wp.coreRadius / (2 * R) * size;
    parts.push(`<circle cx="340" cy="340" r="${cr.toFixed(1)}" fill="#192931" stroke="#475f68" stroke-dasharray="6 5" stroke-width="1.5"/>`);

    // 八州多边形
    for (const r of wp.regions) {
      const pts = r.poly.map(([x, z]) => `${mx(x).toFixed(1)},${mz(z).toFixed(1)}`).join(' ');
      parts.push(`<polygon points="${pts}" fill="${REGION_FILL[r.id] || '#3d5159'}" fill-opacity="0.72" stroke="#152229" stroke-width="1.2"/>`);
    }

    // 14 条州界（点击可选）
    const sorted = [...wp.borders].sort((a, b) => (a.id === selectedBorderId ? 1 : 0) - (b.id === selectedBorderId ? 1 : 0));
    for (const b of sorted) {
      const st = statusOf(b, viewMode);
      const sel = b.id === selectedBorderId;
      const d = b.path.map(([x, z], idx) => `${idx ? 'L' : 'M'}${mx(x).toFixed(1)},${mz(z).toFixed(1)}`).join(' ');
      const w = sel ? 6.5 : (st.cls === 'open' ? 2.6 : 4.2);
      const dash = st.cls === 'open' && viewMode === 'current' ? 'stroke-dasharray="7 4"' : '';
      if (sel) parts.push(`<path d="${d}" fill="none" stroke="#ffd166" stroke-width="11" stroke-opacity="0.34" stroke-linecap="round"/>`);
      parts.push(`<path d="${d}" fill="none" stroke="${strokeColor(st.cls)}" stroke-width="${w}" ${dash} stroke-linecap="round"/>`);
      // 宽透明点击热区
      parts.push(`<path class="hit-border" data-id="${b.id}" d="${d}" fill="none" stroke="transparent" stroke-width="18" style="cursor:pointer"/>`);
      if (b.gate || (viewMode === 'proposed' && b.required)) {
        const [cx, cz] = b.crossingWorld;
        parts.push(`<circle cx="${mx(cx).toFixed(1)}" cy="${mz(cz).toFixed(1)}" r="${sel ? 7 : 5}" fill="${b.gate ? '#f0a248' : '#74d6a3'}" stroke="#14242a" stroke-width="1.6" style="pointer-events:none"/>`);
      }
    }

    // 州名与阶位
    for (const r of wp.regions) {
      const [cx, cz] = r.center;
      parts.push(`
        <g style="pointer-events:none">
          <text x="${mx(cx).toFixed(1)}" y="${(mz(cz) - 2).toFixed(1)}" text-anchor="middle" fill="#f4f8f7" font-size="16" font-weight="600" stroke="#132128" stroke-width="4" paint-order="stroke">${r.name}</text>
          <text x="${mx(cx).toFixed(1)}" y="${(mz(cz) + 15).toFixed(1)}" text-anchor="middle" fill="#b9ced2" font-size="12" stroke="#132128" stroke-width="3" paint-order="stroke">${r.tier}阶 · 基高${r.base}</text>
        </g>
      `);
    }

    svg.innerHTML = parts.join('');
    svg.querySelectorAll('.hit-border').forEach(el => {
      el.onclick = () => { selectedBorderId = el.dataset.id; renderAtlas(); };
    });

    const openCnt = wp.borders.filter(b => statusOf(b, viewMode).cls === 'open').length;
    const gateCnt = wp.borders.filter(b => b.gate).length;
    const leakCnt = wp.borders.filter(b => statusOf(b, viewMode).cls === 'leak').length;
    const closedCnt = wp.borders.length - openCnt - gateCnt - leakCnt;
    $('#mapFoot').textContent = `种子 ${wp.seed}（核心半径 ${wp.coreRadius.toLocaleString()} 格）：共 14 条州界 — 开放递进 ${openCnt} 条、关隘 ${gateCnt} 条、封闭 ${closedCnt} 条${leakCnt ? `、南疆—中州随机漏口 ${leakCnt} 条` : ''}。点击地图上的边界线可切换剖面。`;

    renderDetail();
    renderTable();
  }

  function renderDetail() {
    const wp = G.worlds[worldIdx].data;
    const b = wp.borders.find(x => x.id === selectedBorderId) || wp.borders[0];
    const st = statusOf(b, viewMode);
    const note = borderNote(b);

    $('#borderTitle').textContent = `${b.aName}（${b.aTier}阶）— ${b.bName}（${b.bTier}阶）`;
    $('#borderBadges').innerHTML = `
      <span class="badge ${st.cls}">${st.label}</span>
      <span class="badge ridge">带宽 400 格（单侧 200 格）</span>
      ${b.required ? '<span class="badge open">主干官道经过</span>' : '<span class="badge ridge">无主干官道</span>'}
    `;
    $('#borderMeta').innerHTML = `边界长度约 <strong>${b.length.toLocaleString()} 格</strong><br>两州基础海拔 ${b.aBase} ↔ ${b.bBase}`;

    // 绘制横截面剖面 SVG
    const svg = $('#profileSvg');
    const prof = b.profile;
    const curArr = sliceMode === 'mid' ? prof.curMid : prof.curSide;
    const propArr = sliceMode === 'mid' ? prof.propMid : prof.propSide;
    const W = 640, H = 250, L = 48, R = 20, T = 18, B = 32;
    const minY = 24, maxY = 245;
    const px = off => L + (off + 320) / 640 * (W - L - R);
    const py = y => H - B - (Math.max(minY, Math.min(maxY, y)) - minY) / (maxY - minY) * (H - T - B);

    const grid = [40, 63, 100, 150, 200, 240].map(y => {
      const yy = py(y).toFixed(1);
      const isSea = y === 63;
      return `<line x1="${L}" y1="${yy}" x2="${W - R}" y2="${yy}" stroke="${isSea ? '#246a88' : '#e0e8e6'}" stroke-dasharray="${isSea ? '5 4' : ''}" stroke-width="${isSea ? 1.4 : 1}"/>
              <text x="${L - 8}" y="${(+yy + 4).toFixed(1)}" text-anchor="end" font-size="11.5" fill="${isSea ? '#246a88' : '#647980'}">${isSea ? '63海' : y}</text>`;
    }).join('');

    const curLine = prof.offsets.map((off, i) => `${i ? 'L' : 'M'}${px(off).toFixed(1)},${py(curArr[i]).toFixed(1)}`).join(' ');
    const propLine = prof.offsets.map((off, i) => `${i ? 'L' : 'M'}${px(off).toFixed(1)},${py(propArr[i]).toFixed(1)}`).join(' ');
    const curArea = `${curLine} L${px(320).toFixed(1)},${py(minY).toFixed(1)} L${px(-320).toFixed(1)},${py(minY).toFixed(1)} Z`;

    const bandX0 = px(-200).toFixed(1), bandW = (px(200) - px(-200)).toFixed(1);
    const curPeak = Math.max(...curArr).toFixed(0), propPeak = Math.max(...propArr).toFixed(0);
    const curLow = Math.min(...curArr).toFixed(0);

    svg.innerHTML = `
      <rect x="${bandX0}" y="${T}" width="${bandW}" height="${H - T - B}" fill="#eef4f2"/>
      ${grid}
      <line x1="${px(0).toFixed(1)}" y1="${T}" x2="${px(0).toFixed(1)}" y2="${H - B}" stroke="#8ca0a5" stroke-dasharray="3 3"/>
      <path d="${curArea}" fill="#136c5b" fill-opacity="0.11"/>
      <path d="${curLine}" fill="none" stroke="#136c5b" stroke-width="2.6"/>
      <path d="${propLine}" fill="none" stroke="#a84c15" stroke-width="2.3" stroke-dasharray="7 4"/>
      <text x="${px(-290).toFixed(1)}" y="${H - 10}" font-size="12" fill="#495e65">← ${b.aName}侧（-320格）</text>
      <text x="${px(0).toFixed(1)}" y="${H - 10}" text-anchor="middle" font-size="12" fill="#14242a">州界中心（0）</text>
      <text x="${px(290).toFixed(1)}" y="${H - 10}" text-anchor="end" font-size="12" fill="#495e65">${b.bName}侧（+320格）→</text>
      <text x="${W - R}" y="${T + 13}" text-anchor="end" font-size="12" fill="#495e65">当前最高 Y=${curPeak} / 最低 Y=${curLow} · 拟改最高 Y=${propPeak}</text>
    `;

    $('#borderInfo').innerHTML = `
      <div><dt>当前游戏现状</dt><dd>${note.cur}</dd></div>
      <div><dt>拟改处理方案</dt><dd>${note.prop}</dd></div>
      <div><dt>拟配边界环境</dt><dd>${note.env}</dd></div>
      <div><dt>关口与建筑</dt><dd>${note.gate}</dd></div>
    `;
  }

  function renderTable() {
    const wp = G.worlds[worldIdx].data;
    const tbody = $('#borderRows');
    const orderRank = b => (b.required ? 0 : (b.extraLeak ? 1 : 2));
    const list = [...wp.borders].sort((a, b) => orderRank(a) - orderRank(b) || a.id.localeCompare(b.id));
    tbody.innerHTML = list.map(b => {
      const st = statusOf(b, viewMode);
      const note = borderNote(b);
      return `
        <tr data-id="${b.id}" aria-selected="${b.id === selectedBorderId}">
          <td><strong>${b.aName} — ${b.bName}</strong><br><small style="color:var(--sub)">${b.aTier}阶 ↔ ${b.bTier}阶</small></td>
          <td><span class="badge ${st.cls}">${st.label}</span></td>
          <td>${b.length.toLocaleString()} 格</td>
          <td>${b.aBase} ↔ ${b.bBase}</td>
          <td>${note.cur}</td>
          <td>${note.prop}</td>
        </tr>
      `;
    }).join('');
    tbody.querySelectorAll('tr').forEach(tr => {
      tr.onclick = () => { selectedBorderId = tr.dataset.id; renderAtlas(); };
    });
  }

  renderAtlas();

  // =========================================================================
  // 3. 过境测算器（精确读取 poise.json 与 flying_sword/rules.json）
  // =========================================================================
  const BASE_POISE = G.poise.player; // 30
  const REALMS = [
    { id: 'qi3', name: '炼气三层', rank: 1, poise: Math.round(BASE_POISE * G.poise.growth.qi_refining[2]) },
    { id: 'qi9', name: '炼气九层', rank: 2, poise: Math.round(BASE_POISE * G.poise.growth.qi_refining[8]) },
    { id: 'zj1', name: '筑基初期', rank: 3, poise: Math.round(BASE_POISE * G.poise.growth.foundation_establishment[0]) },
    { id: 'zj3', name: '筑基后期', rank: 4, poise: Math.round(BASE_POISE * G.poise.growth.foundation_establishment[2]) },
    { id: 'jd1', name: '金丹初期', rank: 5, poise: Math.round(BASE_POISE * G.poise.growth.golden_core[0]) },
    { id: 'yy1', name: '元婴初期', rank: 6, poise: Math.round(BASE_POISE * G.poise.growth.nascent_soul[0]) },
    { id: 'hs1', name: '化神初期', rank: 7, poise: Math.round(BASE_POISE * G.poise.growth.spirit_transformation[0]) },
  ];

  const SIM_BORDERS = [
    { id: 'donghuang:lingyue', name: '东荒 — 灵岳（风口）', targetRank: 3, hit: 15, airMult: 1.5, closed: false, desc: '一轮三段罡风，每段削韧 15；风隙持续 8 秒。' },
    { id: 'beiyuan:lingyue', name: '灵岳 — 北原（雪岭）', targetRank: 4, hit: 20, airMult: 1.6, closed: false, desc: '夜间寒风三段削韧 20；白天减半至 10。' },
    { id: 'beiyuan:donghai', name: '北原 — 东海（冰崖海）', targetRank: 5, hit: 32, airMult: 1.7, closed: false, desc: '涨潮涌浪与寒风三段削韧 32；退潮时可沿桥平稳通过。' },
    { id: 'moyu:nanjiang', name: '南疆 — 魔域（关隘）', targetRank: 6, hit: 62, airMult: 2.0, closed: false, desc: '实体石关与地热脉喷发，三段削韧 62；金丹外围可贴边短探陨星铁。' },
    { id: 'moyu:zhongzhou', name: '魔域 — 中州（主关隘）', targetRank: 6, hit: 70, airMult: 2.2, closed: false, desc: '中州唯一正式官道关隘；元婴境可达标通过并入城购买化神丹。' },
    { id: 'donghuang:zhongzhou', name: '东荒 — 中州（封闭边）', targetRank: 7, hit: 110, airMult: 2.6, closed: true, desc: '封闭山脊/深海水道，外环强灵压持续压制，高空增幅最大。' },
  ];

  const sw = r => G.swords.find(s => s.realm === r);
  const METHODS = [
    { id: 'walk', name: '徒步正面硬闯', air: false, speed: 5.6, dodgeHits: 0, qiPerSec: 0, minRank: 1 },
    { id: 'shelter', name: '借掩体 / 等风隙', air: false, speed: 3.4, dodgeHits: 2, qiPerSec: 0, minRank: 1 },
    { id: 'tunnel', name: '地下掘进隧道', air: false, speed: 1.4, dodgeHits: 2, qiPerSec: 0, minRank: 1 },
    { id: 'sword_zj', name: '筑基玄铁飞剑', air: true, speed: +(sw('foundation_establishment').boost * 20).toFixed(1), dodgeHits: 0, qiPerSec: sw('foundation_establishment').boostCost, minRank: 3 },
    { id: 'sword_jd', name: '金丹飞剑', air: true, speed: +(sw('golden_core').boost * 20).toFixed(1), dodgeHits: 0, qiPerSec: sw('golden_core').boostCost, minRank: 5 },
    { id: 'lingxu', name: '元婴《凌虚步》', air: true, speed: 16.0, dodgeHits: 1, qiPerSec: 0, minRank: 6 },
    { id: 'yukong', name: '化神《御空诀》', air: true, speed: 28.0, dodgeHits: 2, qiPerSec: 0, minRank: 7 },
  ];

  let sBorder = SIM_BORDERS[0].id, sRealm = 'qi9', sMethod = 'walk', sAlt = 0;

  function mountChips(el, list, getVal, setVal) {
    el.innerHTML = '';
    list.forEach(item => {
      const btn = document.createElement('button');
      btn.className = 'chip';
      btn.textContent = item.name;
      btn.setAttribute('aria-pressed', String(item.id === getVal()));
      btn.onclick = () => { setVal(item.id); renderSim(); };
      el.append(btn);
    });
  }

  const altRange = $('#altRange'), altRead = $('#altRead');
  altRange.oninput = () => { sAlt = Number(altRange.value); renderSim(); };

  function renderSim() {
    mountChips($('#simBorder'), SIM_BORDERS, () => sBorder, v => { sBorder = v; });
    mountChips($('#simRealm'), REALMS, () => sRealm, v => { sRealm = v; });
    mountChips($('#simMethod'), METHODS, () => sMethod, v => {
      sMethod = v;
      const m = METHODS.find(x => x.id === v);
      if (!m.air) sAlt = 0;
      else if (sAlt < 30) sAlt = 45;
      altRange.value = String(sAlt);
    });

    const b = SIM_BORDERS.find(x => x.id === sBorder);
    const r = REALMS.find(x => x.id === sRealm);
    const m = METHODS.find(x => x.id === sMethod);

    altRange.disabled = !m.air;
    altRead.textContent = m.air ? `高空 +${sAlt} 格` : '地面 / 地下（+0 格）';

    const altFactor = m.air ? 1 + (sAlt / 60) * (b.airMult - 1) : 1;
    const effectiveHit = Math.round(b.hit * altFactor);
    const hitsTaken = Math.max(0, 3 - m.dodgeHits);
    const totalDrain = effectiveHit * hitsTaken;
    const remaining = r.poise - totalDrain;
    const crossSec = Math.round(400 / m.speed);
    const qiBurn = m.qiPerSec ? Math.round(crossSec * m.qiPerSec * altFactor) : 0;

    let cls = 'pass', tag = '可以稳定通过', title = '正面可扛过本段边界', detail = '';
    if (r.rank < m.minRank) {
      cls = 'block'; tag = '未达道具/身法门槛'; title = `${r.name}尚不能使用「${m.name}」`;
      detail = `该通行方式需要更高境界解锁，请切换对应境界或改用地面通行方式测算。`;
    } else if (m.id === 'tunnel') {
      cls = b.closed && r.rank < b.targetRank - 1 ? 'risk' : 'pass';
      tag = cls === 'pass' ? '工程可行' : '需泄压支洞与准备';
      title = `约需手动掘进 400 格地下通道`;
      detail = b.closed
        ? '封闭边地下伴有灵脉震荡（削韧按 1 段计），耗时较长；若玩家花时间修通隧道，按方案保留这项沙盒工程成果。'
        : '开放边地下可修筑带支护的隧道躲开地表风潮，作为长期往返工程有效。';
    } else if (m.air && sAlt >= 25 && remaining <= 0) {
      cls = 'block'; tag = '高空灵风压制'; title = `高空 +${sAlt} 格风压过强，被迫降退回`;
      detail = `高度抬升使单段削韧放大至 ${effectiveHit}（三段合计 ${totalDrain}），超过${r.name}的 ${r.poise} 点基础韧性${qiBurn ? `，且 400 格飞行预计消耗 ${qiBurn} 点灵力` : ''}。需要压低高度走地面山口，或提升境界。`;
    } else if (remaining <= 0) {
      cls = 'block'; tag = '正面硬闯失衡'; title = `韧性不足（${r.poise} < ${totalDrain}），会被吹退打断`;
      detail = `${b.desc} ${r.name}基础韧性为 ${r.poise}，正面硬吃 ${hitsTaken} 段冲击（合计 ${totalDrain}）会直接破韧失衡。改选「借掩体 / 等风隙」躲开两段后，可留出余量险过。`;
    } else if (m.dodgeHits > 0 && r.poise <= effectiveHit * 3) {
      cls = 'risk'; tag = '冒险可行'; title = `靠掩体与间歇可险过（余韧 ${remaining}）`;
      detail = `${r.name}正面硬扛仍会失衡（三段需 ${effectiveHit * 3}），但借掩体或甲兽挡下 2 段后，仅承受 1 段 ${effectiveHit} 削韧，可逐步推进过界。`;
    } else {
      cls = 'pass'; tag = '稳步通过'; title = `${r.name}可稳定穿过${b.name.split('（')[0]}`;
      detail = `单轮承受 ${hitsTaken} 段冲击（合计削韧 ${totalDrain}），低于当前 ${r.poise} 点基础韧性（剩余 ${remaining}），可顺畅过境。`;
    }

    $('#simVerdict').className = 'verdict-card ' + cls;
    $('#simVerdict').innerHTML = `<p class="v-tag">${tag}</p><h3>${title}</h3><p>${detail}</p>`;

    // 韧性条
    const cap = Math.max(r.poise, totalDrain, 1);
    const segs = [];
    for (let i = 0; i < hitsTaken; i++) {
      const w = (effectiveHit / cap * 100).toFixed(1);
      const broke = effectiveHit * (i + 1) > r.poise;
      segs.push(`<div class="poise-seg ${broke ? 'break' : 'hit'}" style="width:${w}%">第${i + 1}段 -${effectiveHit}</div>`);
    }
    if (remaining > 0) {
      segs.push(`<div class="poise-seg left" style="width:${(remaining / cap * 100).toFixed(1)}%">余韧 ${remaining}</div>`);
    }
    $('#poiseChart').innerHTML = `<div class="poise-bar">${segs.join('')}</div>`;
    $('#poiseNote').textContent = `${r.name}基础韧性 ${r.poise}（来自 poise.json）；当前高度系数 ×${altFactor.toFixed(2)}，承受 ${hitsTaken} 段共削韧 ${totalDrain}。`;

    $('#simMetrics').innerHTML = `
      <div><dt>玩家基础韧性（poise.json）</dt><dd>${r.poise}</dd></div>
      <div><dt>400 格带宽预计耗时</dt><dd>约 ${crossSec} 秒</dd></div>
      <div><dt>单段冲击削韧（含高度）</dt><dd>${effectiveHit} × ${hitsTaken} 段</dd></div>
      <div><dt>飞剑灵力消耗估算</dt><dd>${qiBurn ? qiBurn + ' 灵力' : '不耗飞剑灵力'}</dd></div>
    `;
  }

  renderSim();

  // =========================================================================
  // 4. 待定三项决策卡
  // =========================================================================
  const CHOICES = [
    {
      title: '1. 五条开放递进边要不要改地形？',
      opts: [
        {
          name: '选项 A：保持现有平缓高度场',
          cost: '改动小 · 不换地图版本', costCls: 'low',
          text: '不动 WorldPlan 地形高度；在官道跨界处补关口建筑、界碑增强与边界环境压迫。现有 V11 存档、官道全通与宗门避让完全不受影响。',
        },
        {
          name: '选项 B：给开放边加收束山脊 / 海峡与山口',
          cost: '改动大 · 需重验官道', costCls: 'high',
          text: '如上方剖面图橙色虚线所示，给 5 条开放边增加温和山脊（+48 格）并留官道山口，同时关掉南疆—中州 35% 漏口。地貌辨识度最强，但需进入新规则版本并重验各种子官道连通。',
        },
      ],
    },
    {
      title: '2. 州界需要多强的阻挡力？',
      opts: [
        {
          name: '选项 A：地貌关隘 + 取消未探索直传',
          cost: '纯探索体感', costCls: 'low',
          text: '不加额外环境扣韧机制，靠关隘建筑、地貌切换和隔壁州的高阶妖兽强度自然劝退，玩家随时可以潜行或绕行。',
        },
        {
          name: '选项 B：增加周期环境压迫与高空压剑',
          cost: '推荐 · 按境界分层', costCls: 'high',
          text: '用既有韧性体系做周期风潮/热脉/灵压，并随高度压制低境飞剑；筑墙、修隧道、借甲兽避风都能生效，后期可自然衔接阵桩与工业。',
        },
      ],
    },
    {
      title: '3. 舆图直传入口怎么调整？',
      opts: [
        {
          name: '选项 A：亲自到过该州城后解锁传送',
          cost: '推荐 · 兼顾首探与跑图', costCls: 'low',
          text: '保留舆图传送功能，但服务端校验玩家是否已踏入对应州城或激活城内传送亭台。第一次跨州必须亲身走过州界，之后往返不拖节奏。',
        },
        {
          name: '选项 B：生存模式关闭舆图直传',
          cost: '重旅途 · 跑图耗时高', costCls: 'high',
          text: '舆图仅作地图查看，跨州一律走官道、飞剑或 Waystones 传送碑；世界尺度感最强，但中后期跨州办事成本显著提高。',
        },
      ],
    },
  ];

  $('#choiceCards').innerHTML = CHOICES.map(c => `
    <article class="choice-card">
      <h3>${c.title}</h3>
      ${c.opts.map(o => `
        <div class="opt">
          <div class="opt-head">
            <span class="opt-title">${o.name}</span>
            <span class="opt-cost ${o.costCls}">${o.cost}</span>
          </div>
          <p>${o.text}</p>
        </div>
      `).join('')}
    </article>
  `).join('');
})();
