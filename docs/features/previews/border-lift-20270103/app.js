'use strict';
(() => {
  const S = Stage, L = LIFTS, T = S.T, { ease, span, mix } = S;
  const $ = s => document.querySelector(s);

  const RISE = 9.0; // 井道演示落差 9 格（完整展示下站台 -> 井道运行 -> 上站台）
  let styleId = 'pavilion', envMode = 'shaft', motionMode = 'auto';
  let worldGroup, activeLift, lowStation, highStation, hero, shaftGroup;
  let simTime = 0, lastFrame = 0, webglOk = false;

  // 构造简洁高质感的 MC 井道与上下两层停靠站台
  function buildShaftEnv(theme) {
    const cells = new Map(), key = (x, y, z) => x + ',' + y + ',' + z;
    const set = (x, y, z, b) => cells.set(key(x, y, z), b);
    const wall = theme === 'prismarine' ? 'prismarine_bricks' : (theme === 'blackstone' ? 'polished_blackstone_bricks' : 'tuff_bricks');
    const trim = theme === 'prismarine' ? 'dark_prismarine' : (theme === 'blackstone' ? 'blackstone' : 'deepslate_bricks');
    const floor = theme === 'prismarine' ? 'polished_andesite' : 'stone_bricks';
    const lamp = theme === 'prismarine' ? 'sea_lantern' : 'froglight';

    // 井道背壁（z = -3）与左右侧壁（x = -3, +3），正面（+Z）完全敞开便于 360° 观察
    for (let x = -4; x <= 4; x++) for (let y = -1; y <= 14; y++) {
      set(x, y, -3, Math.abs(x) === 4 || y === 9 ? trim : wall);
    }
    for (const x of [-3, 3]) for (let z = -2; z <= 1; z++) for (let y = -1; y <= 14; y++) {
      if (z === 1 && (y === 2 || y === 11)) { set(x, y, z, lamp); continue; }
      set(x, y, z, z === 1 ? trim : wall);
    }
    // 井底承台
    for (let x = -2; x <= 2; x++) for (let z = -2; z <= 1; z++) set(x, -1, z, trim);
    // 下层站台（y = -1 路面，顶部齐平 y = 0）与上层浅挑站台（y = 8 路面，顶部齐平 y = 9，留出中段观景净空）
    for (let x = -4; x <= 4; x++) for (let z = 2; z <= 4; z++) {
      set(x, -1, z, Math.abs(x) === 4 || z === 2 ? 'polished_andesite' : floor);
    }
    for (let x = -4; x <= 4; x++) for (let z = 2; z <= 3; z++) {
      set(x, 8, z, Math.abs(x) === 4 || z === 2 ? 'polished_andesite' : floor);
    }
    return S.voxelMesh(cells);
  }

  function renderSide() {
    const item = L.CATALOG.find(c => c.id === styleId);
    $('#side').innerHTML = `
      <span class="tag ${item.tagKind}">${item.tag}</span>
      <h2 class="name">${item.name}</h2>
      <p class="summary">${item.summary}</p>
      <h3>组成与美化细节</h3>
      <ul class="parts">${item.parts.map(([k, v]) => `<li><strong>${k}：</strong>${v}</li>`).join('')}</ul>
      <p class="fit">${item.fit}</p>
    `;
  }

  function setCameraDefault() {
    if (envMode === 'solo') {
      const tall = styleId === 'pavilion' || styleId === 'gear';
      S.orbit.yaw = 32; S.orbit.pitch = 18; S.orbit.dist = tall ? 11.8 : 9.6; S.orbit.target.set(.35, tall ? 1.85 : 1.05, .1);
    } else {
      S.orbit.yaw = 28; S.orbit.pitch = 9; S.orbit.dist = 22.8; S.orbit.target.set(0, 5.2, .4);
    }
  }

  function mountCurrent() {
    renderSide();
    if (!webglOk) return;
    if (worldGroup) S.scene.remove(worldGroup);
    worldGroup = new T.Group();
    S.scene.add(worldGroup);

    const item = L.CATALOG.find(c => c.id === styleId);
    activeLift = item.build();
    worldGroup.add(activeLift.car);

    hero = S.creature('figure');
    hero.face(0, 1);
    worldGroup.add(hero.root);

    shaftGroup = new T.Group();
    if (envMode === 'shaft') {
      shaftGroup.add(buildShaftEnv(activeLift.shaftTheme));
      shaftGroup.add(L.buildShaftRails(activeLift, RISE));
      lowStation = L.buildStationKit(activeLift);
      highStation = L.buildStationKit(activeLift);
      highStation.group.position.y = RISE;
      shaftGroup.add(lowStation.group, highStation.group);
    } else {
      // 单独近景展示台 + 呼梯仪碑（移去正前方门禁，便于 360° 无遮挡细看轿厢）
      const pad = new T.Mesh(new T.BoxGeometry(8.5, .2, 7.5), new T.MeshLambertMaterial({ color: 0x45535a }));
      pad.position.set(.4, -.96, .2); pad.receiveShadow = true;
      shaftGroup.add(pad);
      lowStation = L.buildStationKit(activeLift, { hideGate: true });
      highStation = null;
      shaftGroup.add(lowStation.group);
    }
    worldGroup.add(shaftGroup);
    setCameraDefault();
    stepScene(simTime);
    S.render();
  }

  function stepScene(t) {
    if (!activeLift) return;
    let y = 0, moving = false, dir = 1, lowOpen = 0, highOpen = 0, label = '';
    if (envMode === 'solo') {
      moving = motionMode === 'rise' || motionMode === 'auto';
      lowOpen = motionMode === 'low' ? 1 : (motionMode === 'rise' ? 0 : (Math.sin(t * 1.1) > 0 ? 1 : 0));
      activeLift.car.position.set(0, 0, 0);
      hero.root.position.set(0, 0, 0);
      hero.pose('idle', t);
      lowStation?.setOpen(lowOpen);
      activeLift.update(t, moving, 1);
      $('#stateRead').textContent = moving ? '近景检视：运行态（阵纹 / 齿轮 / 光栏点亮）' : '近景检视：停靠开门态';
      return;
    }

    if (motionMode === 'low') {
      y = 0; lowOpen = 1; highOpen = 0; label = '停靠下层站台：站台门开启，修士步入轿厢';
    } else if (motionMode === 'rise') {
      y = RISE * .38; moving = true; dir = 1; lowOpen = 0; highOpen = 0; label = '高速上升中（8 格/秒）：门禁闭锁，阵纹与运行机关点亮';
    } else if (motionMode === 'high') {
      y = RISE; lowOpen = 0; highOpen = 1; label = '停靠上层站台：门禁开启，直通上层高廊 / 跨海桥面';
    } else {
      // 12 秒自动往返循环
      const c = t % 12;
      if (c < 2.4) {
        y = 0; lowOpen = ease(span(c, 0, .7)) * (1 - ease(span(c, 1.8, 2.4)));
        label = '下层开门：修士进厢 → 关门锁止';
      } else if (c < 6.0) {
        const k = ease(span(c, 2.4, 6.0));
        y = mix(0, RISE, k); moving = true; dir = 1;
        label = '高速上升中（8 格/秒）：防坠光丝与阵盘亮起';
      } else if (c < 8.4) {
        y = RISE; highOpen = ease(span(c, 6.0, 6.7)) * (1 - ease(span(c, 7.8, 8.4)));
        label = '抵达上层站台：站台门开启放行';
      } else {
        const k = ease(span(c, 8.4, 12.0));
        y = mix(RISE, 0, k); moving = true; dir = -1;
        label = '空厢返程下行：另一侧双井同步承接来客';
      }
    }

    activeLift.car.position.set(0, y, 0);
    hero.root.position.set(0, y, 0);
    hero.pose('idle', t);
    lowStation?.setOpen(lowOpen);
    highStation?.setOpen(highOpen);
    activeLift.update(t, moving, dir);
    $('#stateRead').textContent = label;
  }

  function buildGallery() {
    const wall = $('#wall');
    wall.innerHTML = '';
    for (const item of L.CATALOG) {
      const card = document.createElement('article');
      card.className = 'card';
      card.setAttribute('aria-selected', String(item.id === styleId));
      const cv = document.createElement('canvas');
      cv.width = 480; cv.height = 360;
      const cap = document.createElement('div');
      cap.className = 'cap';
      cap.innerHTML = `<span class="badge ${item.tagKind}">${item.tag}</span><h3>${item.name}</h3><p>${item.short}</p>`;
      card.append(cv, cap);
      card.onclick = () => {
        styleId = item.id;
        syncButtons();
        mountCurrent();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      };
      wall.append(card);

      if (webglOk) {
        const inst = item.build();
        inst.update(1.5, true, 1);
        const h = S.creature('figure'); h.face(0, 1);
        const g = new T.Group(); g.add(inst.car, h.root);
        S.snapshot(cv, g, {
          yaw: 32,
          pitch: 19,
          dist: item.id === 'legacy' ? 7.8 : (item.id === 'cloud' ? 8.8 : 11.4),
          target: [0, item.id === 'pavilion' ? 2.0 : (item.id === 'gear' ? 1.85 : .9), 0],
        });
      }
    }
  }

  function syncButtons() {
    [...$('#stylePick').children].forEach(b => b.setAttribute('aria-pressed', String(b.dataset.style === styleId)));
    [...$('#envPick').children].forEach(b => b.setAttribute('aria-pressed', String(b.dataset.env === envMode)));
    [...$('#motionPick').children].forEach(b => b.setAttribute('aria-pressed', String(b.dataset.motion === motionMode)));
    [...$('#wall').children].forEach((c, i) => c.setAttribute('aria-selected', String(L.CATALOG[i].id === styleId)));
  }

  $('#stylePick').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    styleId = b.dataset.style; syncButtons(); mountCurrent();
  });
  $('#envPick').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    envMode = b.dataset.env; syncButtons(); mountCurrent();
  });
  $('#motionPick').addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b) return;
    motionMode = b.dataset.motion; syncButtons(); stepScene(simTime); if (webglOk) S.render();
  });
  $('#stage').addEventListener('dblclick', () => { setCameraDefault(); if (webglOk) S.render(); });

  function loop(now) {
    if (lastFrame && webglOk) {
      const dt = Math.min(.06, (now - lastFrame) / 1000);
      simTime += dt;
      stepScene(simTime);
      S.render();
    }
    lastFrame = now;
    requestAnimationFrame(loop);
  }

  (async () => {
    try {
      await S.prepare();
      S.mount($('#stage'));
      webglOk = true;
      $('#loading').hidden = true;
      mountCurrent();
      buildGallery();
      syncButtons();
      requestAnimationFrame(loop);
    } catch (err) {
      $('#loading').textContent = '当前浏览器未开启 WebGL，三维模型无法渲染。';
      renderSide();
      console.warn('WebGL unavailable:', err);
    }
  })();
})();
