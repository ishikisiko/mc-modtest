'use strict';
(() => {
  const S = Stage, $ = s => document.querySelector(s);
  let playing = true, last = 0, scene, activeIdx = -1;

  function renderSide(shot) {
    $('#side').innerHTML = `
      <span class="tag ${shot.tagKind}">${shot.tag}</span>
      <h2 class="name">${shot.name}</h2>
      <p class="summary">${shot.summary}</p>
      <h3>沉浸细节与实现依据</h3>
      <ul class="facts">${shot.facts.map(([k, txt]) => `<li><i class="dot ${k}"></i><span>${txt}</span></li>`).join('')}</ul>
      <div class="note">
        本页展示的是裂谷自然物理拦阻的交互方案预览；实际实装时全部判定由 NeoForge 服务端事件权威执行，客户端仅同步裂纹、粒子与音效表现。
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
    $('#caption').textContent = shot.caption;
    [...$('#expPick').children].forEach((b, i) => b.setAttribute('aria-pressed', String(i === idx)));
    [...$('#reel').children].forEach((li, i) => {
      const s = scene.SHOTS[i];
      li.setAttribute('aria-current', String(i === idx));
      const p = t < s.t ? 0 : (t >= s.end ? 1 : (t - s.t) / (s.end - s.t));
      li.querySelector('i').style.setProperty('--p', p.toFixed(3));
    });

    const h = scene.hud;
    $('#qiRealm').textContent = h.realm;
    $('#qiVal').textContent = h.qi + '%';
    $('#qiFill').style.width = h.qi + '%';
    $('#qiFill').classList.toggle('drain', h.drain);
    $('#qiMeter').classList.toggle('calm', h.calm);
    $('#qiSub').textContent = h.note;
    $('#heatVignette').style.opacity = h.heat.toFixed(2);
  }

  $('#play').onclick = () => {
    playing = !playing;
    $('#play').classList.toggle('on', playing);
  };

  $('#expPick').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b || !scene) return;
    const s = scene.SHOTS[Number(b.dataset.shot)];
    S.draw(s.t + .05);
    syncUI();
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
      scene = S.loadWorld(InterceptScene.build);
      $('#loading').hidden = true;
      buildReel();
      S.draw(0);
      syncUI();
      requestAnimationFrame(loop);
    } catch (err) {
      $('#loading').textContent = '当前浏览器未开启 WebGL，三维场景无法渲染，可向下查看机制对照表。';
      console.warn('WebGL unavailable:', err);
    }
  })();
})();
