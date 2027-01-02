'use strict';
(() => {
  const S = Stage, $ = s => document.querySelector(s);
  let playing = true, last = 0, scene, activeIdx = -1;

  function renderSide(shot) {
    $('#side').innerHTML = `
      <span class="tag ${shot.tagKind}">${shot.tag}</span>
      <h2 class="name">${shot.name}</h2>
      <p class="summary">${shot.summary}</p>
      <h3>关键结构与规则</h3>
      <ul class="facts">${shot.facts.map(([k, txt]) => `<li><i class="dot ${k}"></i><span>${txt}</span></li>`).join('')}</ul>
      <div class="scale-box">
        <strong>坐标与比例核对：</strong><br>
        谷底岩浆河 <code>Y=16</code>（豁免 <code>Y=63</code> 填水）· 中层铁索桥 <code>Y=54</code> · 南疆崖顶 <code>Y=74</code> · 魔域崖顶 <code>Y=86</code> · 地下硬岩核壳直达 <code>Y=-64</code> 基岩。
      </div>
    `;
  }

  function buildReel() {
    const ol = $('#reel');
    ol.innerHTML = '';
    scene.SHOTS.forEach((shot, i) => {
      const li = document.createElement('li');
      const btn = document.createElement('button');
      btn.textContent = shot.title;
      btn.onclick = () => { S.draw(shot.t + .05); syncUI(); };
      const track = document.createElement('div');
      track.className = 'track';
      const bar = document.createElement('i');
      track.append(bar);
      const scrub = ev => {
        const r = track.getBoundingClientRect();
        const k = S.clamp((ev.clientX - r.left) / r.width);
        S.draw(S.mix(shot.t, shot.end - .02, k));
        syncUI();
      };
      let dragging = false;
      track.addEventListener('pointerdown', e => { dragging = true; track.setPointerCapture(e.pointerId); scrub(e); });
      track.addEventListener('pointermove', e => { if (dragging) scrub(e); });
      for (const k of ['pointerup', 'pointercancel']) track.addEventListener(k, () => { dragging = false; });
      li.append(btn, track);
      ol.append(li);
    });
  }

  function syncUI() {
    const t = scene.time;
    const idx = Math.max(0, scene.SHOTS.findIndex(s => t < s.end));
    const shot = scene.SHOTS[idx];
    if (idx !== activeIdx) {
      activeIdx = idx;
      renderSide(shot);
    }
    $('#caption').textContent = scene.riftKind === 'closed'
      ? '封闭岩浆裂谷（东荒—魔域）：撤去桥体与双机楼，保留 52 格宽无水岩浆深渊、绝壁熔岩纹与地下 10 格宽硬岩核壳。'
      : shot.caption;
    [...$('#reel').children].forEach((li, i) => {
      const s = scene.SHOTS[i];
      li.setAttribute('aria-current', String(i === idx));
      const p = t < s.t ? 0 : (t >= s.end ? 1 : (t - s.t) / (s.end - s.t));
      li.querySelector('i').style.setProperty('--p', p.toFixed(3));
    });
  }

  $('#play').onclick = () => {
    playing = !playing;
    $('#play').classList.toggle('on', playing);
  };

  $('#viewMode').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b || !scene) return;
    scene.setMode(b.dataset.mode);
    [...$('#viewMode').children].forEach(x => x.setAttribute('aria-pressed', String(x === b)));
    S.draw(); syncUI();
  });

  $('#riftKind').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b || !scene) return;
    scene.setRiftKind(b.dataset.kind);
    [...$('#riftKind').children].forEach(x => x.setAttribute('aria-pressed', String(x === b)));
    S.draw(); syncUI();
  });

  function loop(now) {
    if (last && playing && scene) {
      const dt = Math.min(.06, (now - last) / 1000);
      S.draw((scene.time + dt) % scene.TOTAL);
      syncUI();
    }
    last = now;
    requestAnimationFrame(loop);
  }

  (async () => {
    try {
      await S.prepare();
      S.mount($('#stage'));
      scene = S.loadWorld(RiftScene.build);
      $('#loading').hidden = true;
      buildReel();
      S.draw(0);
      syncUI();
      requestAnimationFrame(loop);
    } catch (err) {
      $('#loading').textContent = '当前浏览器未开启 WebGL，三维模型无法渲染，可向下查看断面图与说明。';
      console.warn('WebGL unavailable:', err);
    }
  })();
})();
