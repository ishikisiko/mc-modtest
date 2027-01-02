'use strict';
(() => {
  const $ = s => document.querySelector(s);
  const M = window.TUNNEL_MODEL;

  // =========================================================================
  // 1. 首屏三维舞台与五段过境播放器
  // =========================================================================
  const stageEl = $('#stage'), captionEl = $('#caption'), playBtn = $('#play'), reelEl = $('#reel'), sideEl = $('#side'), loadingEl = $('#loading');
  let curTime = 0, playing = true, lastFrame = 0, webglOk = false, activeBeat = -1;

  const beatRows = M.BEATS.map((b, i) => {
    const li = document.createElement('li');
    const btn = document.createElement('button');
    btn.textContent = b.tab;
    btn.onclick = () => { curTime = b.from + 0.05; playing = true; syncUI(); if (webglOk) Stage.draw(curTime); };
    const track = document.createElement('div');
    track.className = 'track';
    const bar = document.createElement('i');
    track.append(bar);
    const scrub = e => {
      const r = track.getBoundingClientRect();
      const f = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width));
      curTime = b.from + f * (b.to - b.from);
      playing = false;
      syncUI();
      if (webglOk) Stage.draw(curTime);
    };
    let down = false;
    track.addEventListener('pointerdown', e => { down = true; track.setPointerCapture(e.pointerId); scrub(e); });
    track.addEventListener('pointermove', e => { if (down) scrub(e); });
    track.addEventListener('pointerup', () => { down = false; });
    li.append(btn, track);
    reelEl.append(li);
    return { li, bar, b };
  });

  function renderSide(b) {
    sideEl.innerHTML = `
      <span class="tag ${b.tagKind}">${b.tag}</span>
      <h2 class="name">${b.title}</h2>
      <p class="summary">${b.summary}</p>
      <h3>本段工程核对</h3>
      <ul class="facts">${b.facts.map(f => `<li><i class="dot ${f.kind}"></i><span>${f.text}</span></li>`).join('')}</ul>
      <div class="scale-box">
        <strong>三维比例说明：</strong>断面（7×6 廊道、19×14 崖门、3×3 双井轿厢）严格按 1:1 MC 方块比例搭建；前后石廊长度与升降高度按同比例缩编，方便在单画面里看清完整五段结构。
      </div>
    `;
  }

  function syncUI() {
    let idx = M.BEATS.findIndex(b => curTime >= b.from && curTime < b.to);
    if (idx < 0) idx = M.BEATS.length - 1;
    if (idx !== activeBeat) { activeBeat = idx; renderSide(M.BEATS[idx]); }
    captionEl.textContent = M.BEATS[idx].caption;
    playBtn.classList.toggle('on', playing);
    beatRows.forEach(({ li, bar, b }, i) => {
      li.setAttribute('aria-current', String(i === idx));
      const p = curTime >= b.to ? 1 : (curTime <= b.from ? 0 : (curTime - b.from) / (b.to - b.from));
      bar.style.setProperty('--p', p.toFixed(3));
    });
  }

  playBtn.onclick = () => { playing = !playing; syncUI(); };

  $('#cutMode').addEventListener('click', e => {
    const btn = e.target.closest('button'); if (!btn) return;
    [...$('#cutMode').children].forEach(b => b.setAttribute('aria-pressed', String(b === btn)));
    if (webglOk && Stage.current) {
      Stage.current.setMode(btn.dataset.mode);
      Stage.draw(curTime);
    }
  });

  function loop(now) {
    if (lastFrame && playing && webglOk) {
      const dt = Math.min(.08, (now - lastFrame) / 1000);
      curTime = (curTime + dt) % M.LENGTH;
      Stage.draw(curTime);
      syncUI();
    }
    lastFrame = now;
    requestAnimationFrame(loop);
  }

  (async () => {
    try {
      await Stage.prepare();
      Stage.mount(stageEl);
      Stage.loadWorld(M.build);
      webglOk = true;
      loadingEl.hidden = true;
      syncUI();
      Stage.draw(0);
      requestAnimationFrame(loop);
    } catch (err) {
      loadingEl.textContent = '当前浏览器未开启 WebGL；下方工程断面尺寸图与五条山脊隧道参数表仍可查看。';
      syncUI();
      console.warn('WebGL unavailable:', err);
    }
  })();

  // =========================================================================
  // 2. SVG 工程图纸：主廊道 9×9 标准横断面 + 五段纵剖标尺图
  // =========================================================================
  function drawCrossSection() {
    const cell = 30, ox = 110, oy = 32;
    const cols = [];
    // 绘制 9×9 格（i=0..8, j=0..8，j=0 为顶部外包壳）
    for (let j = 0; j < 9; j++) {
      for (let i = 0; i < 9; i++) {
        const x = ox + i * cell, y = oy + j * cell;
        const isShell = i === 0 || i === 8 || j === 0 || j === 8;
        const isFloor = j === 7 && i >= 1 && i <= 7;
        const isCurb = isFloor && (i === 1 || i === 7);
        const isRoad = isFloor && i >= 2 && i <= 6;
        const isLamp = j === 1 && i === 4;
        const isArchTop = j === 1 && i >= 1 && i <= 7 && !isLamp;
        const isRibCorner = j === 2 && (i === 1 || i === 7);

        let fill = '#f4f8f7', stroke = '#d2dfdd';
        if (isShell) { fill = '#2b343d'; stroke = '#1b2228'; }
        else if (isLamp) { fill = '#f2c15a'; stroke = '#b88220'; }
        else if (isArchTop) { fill = '#637178'; stroke = '#48545a'; }
        else if (isRibCorner) { fill = '#7d8c91'; stroke = '#536066'; }
        else if (isCurb) { fill = '#99a8ac'; stroke = '#6d7c80'; }
        else if (isRoad) { fill = '#b8c3bf'; stroke = '#859390'; }
        cols.push(`<rect x="${x}" y="${y}" width="${cell}" height="${cell}" fill="${fill}" stroke="${stroke}" stroke-width="1"/>`);
      }
    }
    // 1.8 格高修士比例剪影站在正中
    const px = ox + 4.5 * cell, py = oy + 7 * cell;
    cols.push(`
      <rect x="${px - 7}" y="${py - 54}" width="14" height="54" fill="#136c5b" fill-opacity="0.28" stroke="#136c5b" stroke-width="1.5"/>
      <text x="${px}" y="${py - 24}" text-anchor="middle" font-size="11.5" fill="#136c5b" font-weight="600">修士 1.8格</text>
    `);
    // 尺寸标注
    cols.push(`
      <line x1="${ox + cell}" y1="${oy + 9 * cell + 16}" x2="${ox + 8 * cell}" y2="${oy + 9 * cell + 16}" stroke="#14242a" stroke-width="1.4"/>
      <text x="${ox + 4.5 * cell}" y="${oy + 9 * cell + 34}" text-anchor="middle" font-size="12.5" fill="#14242a">净宽 7 格（中 5 格官道 + 两侧各 1 格石缘）</text>
      <line x1="${ox - 18}" y1="${oy + 2 * cell}" x2="${ox - 18}" y2="${oy + 7 * cell}" stroke="#14242a" stroke-width="1.4"/>
      <text x="${ox - 24}" y="${oy + 4.7 * cell}" text-anchor="end" font-size="12.5" fill="#14242a">净高 5~6 格</text>
      <text x="${ox + 9 * cell + 14}" y="${oy + 20}" font-size="12" fill="#2b343d" font-weight="600">■ 外包 1 格防渗硬岩壳</text>
      <text x="${ox + 9 * cell + 14}" y="${oy + 50}" font-size="12" fill="#b88220" font-weight="600">■ 顶心蛙明灯（全段照明）</text>
      <text x="${ox + 9 * cell + 14}" y="${oy + 80}" font-size="12" fill="#536066" font-weight="600">■ 每 12 格内收石拱肋</text>
      <text x="${ox + 9 * cell + 14}" y="${oy + 228}" font-size="12" fill="#495e65">■ 5 格青石官道 + 疾行中线</text>
    `);
    $('#crossSvg').innerHTML = cols.join('');
  }

  function drawLongitudinal() {
    $('#longSvg').innerHTML = `
      <rect x="0" y="0" width="640" height="360" fill="#f7faf9"/>
      <!-- 连续山脊外廓 -->
      <path d="M 18 242 L 96 240 Q 210 140 310 58 L 320 112 L 332 58 Q 430 105 544 176 L 622 176 L 622 325 L 18 325 Z" fill="#cfd9d7" stroke="#64787f" stroke-width="1.6"/>
      <!-- 中轴立面硬岩芯（顶至基岩） -->
      <rect x="296" y="64" width="48" height="261" fill="#2d2936" fill-opacity="0.72"/>
      <!-- 隧道内部五段空腔 -->
      <path d="M 96 218 L 266 218 L 266 112 L 372 112 L 372 152 L 544 152 L 544 176 L 348 176 L 348 240 L 96 240 Z" fill="#ffffff" stroke="#1d2c35" stroke-width="2"/>
      <!-- 天窗裂隙 -->
      <rect x="309" y="56" width="22" height="58" fill="#8ec2dc" fill-opacity="0.65"/>
      <!-- 双井升降台 -->
      <rect x="342" y="152" width="24" height="88" fill="#f8e6da" stroke="#a84c15" stroke-width="1.8" stroke-dasharray="4 3"/>
      <rect x="344" y="186" width="20" height="6" fill="#a84c15"/>
      <!-- 两端关门 -->
      <rect x="84" y="204" width="16" height="36" fill="#a84c15"/>
      <rect x="538" y="140" width="16" height="36" fill="#136c5b"/>
      <!-- 基岩线 -->
      <line x1="18" y1="312" x2="622" y2="312" stroke="#1d2c35" stroke-width="2" stroke-dasharray="6 4"/>
      <text x="26" y="305" font-size="11.5" fill="#1d2c35">基岩层 Y=-64（硬岩芯直插至此，封死地下绕挖）</text>
      <!-- 标尺文字 -->
      <text x="92" y="194" text-anchor="middle" font-size="12" fill="#a84c15" font-weight="600">① 东荒崖门</text>
      <text x="182" y="233" text-anchor="middle" font-size="12" fill="#14242a">② 前廊 ~120 格 (Y≈106)</text>
      <text x="320" y="46" text-anchor="middle" font-size="12" fill="#246a88" font-weight="600">山脊裂隙天窗</text>
      <text x="312" y="142" text-anchor="middle" font-size="12" fill="#14242a" font-weight="600">③ 山腹洞厅</text>
      <text x="372" y="226" text-anchor="start" font-size="12" fill="#a84c15" font-weight="600" stroke="#cfd9d7" stroke-width="3" paint-order="stroke">← 双井升降 32 格</text>
      <text x="454" y="168" text-anchor="middle" font-size="12" fill="#14242a">④ 后廊 ~120 格 (Y≈138)</text>
      <text x="546" y="130" text-anchor="middle" font-size="12" fill="#136c5b" font-weight="600">⑤ 灵岳出关</text>
      <rect x="278" y="274" width="84" height="20" rx="2" fill="#1d2c35"/>
      <text x="320" y="288" text-anchor="middle" font-size="11.5" fill="#ffffff" font-weight="600">硬岩芯 8~12 格</text>
    `;
  }

  drawCrossSection();
  drawLongitudinal();

  // =========================================================================
  // 3. 五条山脊隧道参数对照表
  // =========================================================================
  const SPECS = [
    ['东荒 — 灵岳', '风鸣隧', '基高 106 → 140（中段升 32 格）', '筑基初期', '下界合金级（乌曜夜阙镐起）', 'netherite', '暖灰砖转青石板；天窗裂隙山风 + 地下岩瀑深潭'],
    ['灵岳 — 北原', '寒脊隧', '基高 140 → 93（中段降 48 格）', '筑基后期', '下界合金级（乌曜夜阙镐起）', 'netherite', '青石板转寒青石；飘雪冰窟天窗 + 霜覆石阶'],
    ['西漠 — 南疆', '赤涧隧', '基高 79 → 87（平层跨谷大厅）', '元婴初期', '破岳级（紫霄雷宸镐起）', 'poyue', '红砂岩转湿青石；地下旱谷转暗河溶洞与萤苔'],
    ['南疆 — 魔域', '镇魔关隧', '基高 87 → 103（中段升 16 格）', '元婴初期', '破岳级（紫霄雷宸镐起）', 'poyue', '湿青石转玄黑石；熔岩裂谷室内石桥与地热喷口'],
    ['魔域 — 中州', '天枢主关', '基高 103 → 89（平层仪殿关）', '元婴后期', '元婴/化神级（或不可破坏）', 'nascent', '磨制黑石转青石汉白玉；三重阵门仪殿（中州正门）'],
  ];

  $('#specRows').innerHTML = SPECS.map(([b, name, lift, gate, rock, cls, theme]) => `
    <tr>
      <td><strong>${b}</strong></td>
      <td>${name}</td>
      <td>${lift}</td>
      <td>${gate}</td>
      <td><span class="tier-pill ${cls}">${rock}</span></td>
      <td>${theme}</td>
    </tr>
  `).join('');
})();
