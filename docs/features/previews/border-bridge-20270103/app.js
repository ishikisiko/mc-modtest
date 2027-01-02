'use strict';
(() => {
  const $ = s => document.querySelector(s);
  const M = window.BRIDGE_MODEL;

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
        <strong>三维比例说明：</strong>桥面净宽 7 格、双塔 3×3 升降井与牌坊按 1:1 MC 方块比例搭建；400 格跨海长度与 50 格净空按同比例缩编，方便单画面检视完整结构。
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

  $('#viewMode').addEventListener('click', e => {
    const btn = e.target.closest('button'); if (!btn) return;
    [...$('#viewMode').children].forEach(b => b.setAttribute('aria-pressed', String(b === btn)));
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
      loadingEl.textContent = '当前浏览器未开启 WebGL；下方工程断面与纵剖图仍可查看。';
      syncUI();
      console.warn('WebGL unavailable:', err);
    }
  })();

  // =========================================================================
  // 工程图 SVG：跨海高桥横断面 + 纵剖图
  // =========================================================================
  $('#crossSvg').innerHTML = `
    <rect x="0" y="0" width="560" height="360" fill="#f7faf9"/>
    <!-- 海水与海床 -->
    <rect x="20" y="218" width="520" height="96" fill="#2c7ea1" fill-opacity="0.22"/>
    <line x1="20" y1="218" x2="540" y2="218" stroke="#246a88" stroke-width="1.8" stroke-dasharray="6 4"/>
    <rect x="20" y="314" width="520" height="28" fill="#5e6e74"/>
    <!-- 深海主墩 -->
    <rect x="172" y="130" width="160" height="88" fill="#7c8b8f" stroke="#3c4c52" stroke-width="1.5"/>
    <rect x="158" y="218" width="188" height="96" fill="#3a5d66" stroke="#223b42" stroke-width="1.5"/>
    <!-- 桥面 9 格全宽（7 格净宽 + 两侧 1 格护栏灯柱） -->
    <rect x="142" y="114" width="220" height="18" fill="#475960" stroke="#1d2c35" stroke-width="1.5"/>
    <rect x="166" y="104" width="172" height="12" fill="#bac6c2" stroke="#536368" stroke-width="1.2"/>
    <rect x="142" y="88" width="24" height="26" fill="#637479" stroke="#1d2c35"/>
    <rect x="338" y="88" width="24" height="26" fill="#637479" stroke="#1d2c35"/>
    <rect x="146" y="64" width="16" height="24" fill="#637479" stroke="#1d2c35"/>
    <rect x="342" y="64" width="16" height="24" fill="#637479" stroke="#1d2c35"/>
    <rect x="146" y="50" width="16" height="14" fill="#8de3dc" stroke="#246a88"/>
    <rect x="342" y="50" width="16" height="14" fill="#8de3dc" stroke="#246a88"/>
    <!-- 修士剪影 -->
    <rect x="245" y="60" width="14" height="44" fill="#136c5b" fill-opacity="0.28" stroke="#136c5b" stroke-width="1.5"/>
    <text x="252" y="86" text-anchor="middle" font-size="11" fill="#136c5b" font-weight="600">1.8格</text>
    <!-- 标注 -->
    <text x="252" y="34" text-anchor="middle" font-size="12.5" fill="#14242a" font-weight="600">桥面净宽 7 格（5 格主车道 + 两侧石缘护栏）</text>
    <text x="380" y="62" font-size="12" fill="#246a88" font-weight="600">■ 海晶灯 / 蛙明灯柱（每 6 格）</text>
    <text x="380" y="114" font-size="12" fill="#14242a">■ 高桥桥面 Y≈113</text>
    <text x="380" y="176" font-size="12" fill="#495e65">■ 水上石墩 + 悬臂拱托</text>
    <text x="380" y="212" font-size="12" fill="#246a88" font-weight="600">海平面 Y=63（净空 ~50 格）</text>
    <text x="380" y="268" font-size="12" fill="#223b42">■ 暗海晶石深海主墩</text>
    <text x="252" y="333" text-anchor="middle" font-size="12" fill="#ffffff" font-weight="600">深海海峡海床 Y=36（水深 27 格，不抬浅）</text>
  `;

  $('#longSvg').innerHTML = `
    <rect x="0" y="0" width="640" height="360" fill="#f7faf9"/>
    <!-- 海水 -->
    <rect x="110" y="220" width="420" height="84" fill="#2c7ea1" fill-opacity="0.26"/>
    <line x1="18" y1="220" x2="622" y2="220" stroke="#246a88" stroke-width="1.6" stroke-dasharray="6 4"/>
    <!-- 两岸与海底地形 -->
    <path d="M 18 168 L 122 168 L 160 302 L 480 302 L 516 212 L 622 212 L 622 332 L 18 332 Z" fill="#cfd9d7" stroke="#5c7178" stroke-width="1.6"/>
    <!-- 三座深海主桥墩 -->
    <rect x="218" y="128" width="16" height="174" fill="#5e767d" stroke="#293d44"/>
    <rect x="312" y="128" width="16" height="174" fill="#5e767d" stroke="#293d44"/>
    <rect x="406" y="128" width="16" height="174" fill="#5e767d" stroke="#293d44"/>
    <!-- 跨海桥面 -->
    <rect x="114" y="118" width="412" height="12" fill="#32464f"/>
    <!-- 中跨牌坊 -->
    <rect x="314" y="88" width="12" height="30" fill="#246a88"/>
    <rect x="304" y="82" width="32" height="8" fill="#1d2c35"/>
    <!-- 北原塔与东海塔 -->
    <rect x="92" y="92" width="34" height="76" fill="#f8e6da" stroke="#a84c15" stroke-width="2"/>
    <rect x="514" y="92" width="34" height="120" fill="#dff0ea" stroke="#136c5b" stroke-width="2"/>
    <!-- 标注 -->
    <text x="54" y="158" text-anchor="middle" font-size="12" fill="#14242a" font-weight="600">北原冻崖</text>
    <text x="54" y="185" text-anchor="middle" font-size="11" fill="#495e65">基高 ~93</text>
    <text x="109" y="82" text-anchor="middle" font-size="12" fill="#a84c15" font-weight="600">北原关塔</text>
    <text x="109" y="190" text-anchor="middle" font-size="11" fill="#a84c15">升 ~20 格</text>
    <text x="320" y="72" text-anchor="middle" font-size="12" fill="#246a88" font-weight="600">中跨州界牌坊（跨度 ~400 格）</text>
    <text x="320" y="112" text-anchor="middle" font-size="11.5" fill="#14242a">高桥桥面 Y≈113（海面之上 ~50 格）</text>
    <text x="531" y="82" text-anchor="middle" font-size="12" fill="#136c5b" font-weight="600">东海高塔</text>
    <text x="531" y="232" text-anchor="middle" font-size="11" fill="#136c5b">降 ~48 格</text>
    <text x="586" y="202" text-anchor="middle" font-size="12" fill="#14242a" font-weight="600">东海海岸</text>
    <text x="586" y="229" text-anchor="middle" font-size="11" fill="#495e65">Y≈65</text>
    <text x="320" y="320" text-anchor="middle" font-size="11.5" fill="#1d2c35" font-weight="600">深海海峡海床 Y=36（每 48 格落一座主墩）</text>
  `;
})();
