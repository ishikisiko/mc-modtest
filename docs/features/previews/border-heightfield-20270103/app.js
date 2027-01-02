'use strict';
(() => {
  const HF = window.HF, T = THREE;
  const $ = s => document.querySelector(s);
  const clamp = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
  const smooth = x => { const t = clamp(x); return t * t * (3 - 2 * t); };

  // 解码 base64 TypedArray
  const b2buf = s => { const r = atob(s), a = new Uint8Array(r.length); for (let i = 0; i < r.length; i++) a[i] = r.charCodeAt(i); return a.buffer; };
  const patches = HF.patches.map(p => ({
    ...p,
    hBaseF: new Int16Array(b2buf(p.hBase)),
    sdF: new Int16Array(b2buf(p.sd)),
    pdF: new Int16Array(b2buf(p.pd)),
    ruggedF: new Uint8Array(b2buf(p.rugged)),
    owarpF: new Int8Array(b2buf(p.owarp)),
    ownerF: new Uint8Array(b2buf(p.owner)),
  }));

  const PAL = {
    zhongzhou: [0x68 / 255, 0x86 / 255, 0x58 / 255],
    donghuang: [0x4c / 255, 0x76 / 255, 0x4e / 255],
    lingyue:   [0x6a / 255, 0x76 / 255, 0x70 / 255],
    beiyuan:   [0x9e / 255, 0xb2 / 255, 0xb0 / 255],
    donghai:   [0x5a / 255, 0x8e / 255, 0x72 / 255],
    ximo:      [0xba / 255, 0x98 / 255, 0x66 / 255],
    nanjiang:  [0x3e / 255, 0x74 / 255, 0x56 / 255],
    moyu:      [0x74 / 255, 0x5a / 255, 0x60 / 255],
  };

  // =========================================================================
  // 1. 实时高度场计算（与 WorldPlan.java + OrdinaryLandRelief.java 同源）
  // =========================================================================
  let patchIdx = 0;
  let viewMode = 'proposed'; // current | proposed | diff
  let camPreset = 'iso';
  const params = { lift: 58, bw: 200, pw: 68, ch: 27, relief: true, guides: true };

  function applyRelief(h, rugged, owarp) {
    const rl = HF.relief, shore = HF.seaLevel + rl.shore_clearance;
    if (h <= shore) return h;
    const rise = rl.plain_rise + (rl.rocky_rise - rl.plain_rise) * rugged;
    const rampW = rl.plain_ramp + (rl.rocky_ramp - rl.plain_ramp) * rugged;
    const origin = shore + owarp * rl.level_warp_amplitude;
    const level = (h - origin) / rise;
    const lower = Math.floor(level);
    const ramp = smooth((level - lower - (1 - rampW) * 0.5) / rampW);
    const reshaped = origin + (lower + ramp) * rise;
    const strength = rl.strength * smooth((h - shore) / rl.shore_blend);
    return clamp(h + (reshaped - h) * strength, HF.minY, HF.maxY);
  }

  function evaluatePatch(p) {
    const N = p.n * p.n;
    const cur = new Float32Array(N);
    const prop = new Float32Array(N);
    const sea = HF.seaLevel;

    for (let i = 0; i < N; i++) {
      const hb = p.hBaseF[i] * 0.1;
      const sd = p.sdF[i] * 0.1;
      const pd = p.pdF[i] * 0.1;
      const rg = p.ruggedF[i] * 0.01;
      const ow = p.owarpF[i] * 0.01;

      // 现状
      let hc = hb;
      if (!p.curPassable || p.curGate) {
        let inf = 1 - smooth(sd / HF.defaultBW);
        if (p.curGate) inf *= smooth(pd / HF.defaultPass);
        hc = p.curSep === 'sea' ? (hc + (sea - HF.defaultChannel - hc) * inf) : (hc + HF.defaultRidge * inf);
      }
      hc = clamp(hc, HF.minY, HF.maxY);
      if (params.relief) hc = applyRelief(hc, rg, ow);
      cur[i] = Math.floor(hc);

      // 改后
      let hp = hb;
      if (p.kind === 'leak_seal') {
        const inf = 1 - smooth(sd / params.bw);
        hp += HF.defaultRidge * inf;
      } else if (p.kind === 'existing_gate') {
        const inf = (1 - smooth(sd / params.bw)) * smooth(pd / params.pw);
        hp += HF.defaultRidge * inf;
      } else if (p.kind === 'open_sea') {
        const inf = (1 - smooth(sd / params.bw)) * smooth(pd / params.pw);
        hp = hp + (sea - params.ch - hp) * inf;
      } else {
        const inf = (1 - smooth(sd / params.bw)) * smooth(pd / params.pw);
        hp += params.lift * inf;
      }
      hp = clamp(hp, HF.minY, HF.maxY);
      if (params.relief) hp = applyRelief(hp, rg, ow);
      prop[i] = Math.floor(hp);
    }
    return { cur, prop };
  }

  // =========================================================================
  // 2. Three.js 920×920 格真实高度场三维渲染器
  // =========================================================================
  const wrap = $('#canvasWrap'), loadingEl = $('#loading');
  let renderer, scene, camera, sun, terrainMesh, skirtMesh, waterMesh, roadLine, passMarker;
  let webglOk = false, W = 0, H = 0;
  const orbit = { yaw: 32, pitch: 34, dist: 142, target: new T.Vector3(0, 14, 0) };
  const WORLD_SIZE = 72;   // 920 格映射到 72 世界单位
  const Y_SCALE = 0.23;    // 高度夸大 1.5 倍便于看清陡坎与山脊
  const Y_BASE = 24;

  function setCamPreset(name) {
    camPreset = name;
    [...$('#camPick').children].forEach(b => b.setAttribute('aria-pressed', String(b.dataset.cam === name)));
    if (name === 'iso') { orbit.yaw = 32; orbit.pitch = 34; orbit.dist = 142; orbit.target.set(0, 14, 0); }
    else if (name === 'pass') { orbit.yaw = 82; orbit.pitch = 25; orbit.dist = 128; orbit.target.set(0, 17, 0); }
    else { orbit.yaw = 0; orbit.pitch = 84; orbit.dist = 132; orbit.target.set(0, 10, 0); }
    render3D();
  }

  function render3D() {
    if (!webglOk || !W) return;
    const rad = Math.PI / 180, a = orbit.yaw * rad, b = orbit.pitch * rad;
    camera.position.set(
      orbit.target.x + Math.sin(a) * Math.cos(b) * orbit.dist,
      orbit.target.y + Math.sin(b) * orbit.dist,
      orbit.target.z + Math.cos(a) * Math.cos(b) * orbit.dist
    );
    camera.lookAt(orbit.target);
    renderer.render(scene, camera);
  }

  function initWebGL() {
    renderer = new T.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
    renderer.outputEncoding = T.sRGBEncoding;
    renderer.setClearColor(0, 0);
    wrap.prepend(renderer.domElement);
    scene = new T.Scene();
    camera = new T.PerspectiveCamera(28, 1, 1, 600);
    const hemi = new T.HemisphereLight(0xffffff, 0x5c6b74, 0.72);
    sun = new T.DirectionalLight(0xfff4df, 0.96);
    sun.position.set(-55, 88, 46);
    scene.add(hemi, sun);

    let drag = null;
    renderer.domElement.addEventListener('pointerdown', e => {
      drag = [e.clientX, e.clientY, orbit.yaw, orbit.pitch];
      renderer.domElement.setPointerCapture(e.pointerId);
    });
    renderer.domElement.addEventListener('pointermove', e => {
      if (!drag) return;
      orbit.yaw = drag[2] - (e.clientX - drag[0]) * 0.35;
      orbit.pitch = clamp(drag[3] + (e.clientY - drag[1]) * 0.28, 10, 86);
      render3D();
    });
    for (const ev of ['pointerup', 'pointercancel']) renderer.domElement.addEventListener(ev, () => { drag = null; });
    renderer.domElement.addEventListener('wheel', e => {
      e.preventDefault();
      orbit.dist = clamp(orbit.dist * (e.deltaY > 0 ? 1.08 : 0.92), 54, 185);
      render3D();
    }, { passive: false });
    renderer.domElement.addEventListener('dblclick', () => setCamPreset(camPreset));

    const resize = () => {
      const w = wrap.clientWidth, h = wrap.clientHeight;
      if (!w || !h || (w === W && h === H)) return;
      W = w; H = h;
      renderer.setPixelRatio(Math.min(2, devicePixelRatio || 1));
      renderer.setSize(w, h);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      render3D();
    };
    new ResizeObserver(resize).observe(wrap);
    resize();
    webglOk = true;
    loadingEl.hidden = true;
  }

  function colorFor(y, diff, owner, aId, bId) {
    if (viewMode === 'diff') {
      if (Math.abs(diff) < 1.5) return [0.76, 0.79, 0.78];
      if (diff > 0) {
        const k = clamp(diff / 75);
        return [0.92, 0.84 - k * 0.62, 0.72 - k * 0.62];
      }
      const k = clamp(-diff / 35);
      return [0.72 - k * 0.56, 0.84 - k * 0.28, 0.94];
    }
    const sea = HF.seaLevel;
    if (y < sea) {
      const k = clamp((y - 26) / (sea - 26));
      return [0.10 + 0.14 * k, 0.24 + 0.24 * k, 0.34 + 0.22 * k];
    }
    const base = owner === 0 ? (PAL[aId] || PAL.donghuang) : (owner === 1 ? (PAL[bId] || PAL.lingyue) : [0x6e / 255, 0x6c / 255, 0x66 / 255]);
    const tRock = clamp((y - 98) / 86);
    let r = base[0] * (1 - tRock) + 0.62 * tRock;
    let g = base[1] * (1 - tRock) + 0.63 * tRock;
    let b = base[2] * (1 - tRock) + 0.61 * tRock;
    if (y >= 182) {
      const tSnow = clamp((y - 182) / 36);
      r = r * (1 - tSnow) + 0.94 * tSnow;
      g = g * (1 - tSnow) + 0.96 * tSnow;
      b = b * (1 - tSnow) + 0.98 * tSnow;
    }
    return [r, g, b];
  }

  function rebuildMesh(p, cur, prop) {
    if (!webglOk) return;
    for (const o of [terrainMesh, skirtMesh, waterMesh, roadLine, passMarker]) {
      if (o) { scene.remove(o); o.geometry?.dispose(); o.material?.dispose(); }
    }
    const n = p.n, step = WORLD_SIZE / (n - 1), half = WORLD_SIZE / 2;
    const active = viewMode === 'current' ? cur : prop;

    // 1. 地表网格（阶梯感 flatShading + 顶点色）
    const geo = new T.PlaneGeometry(WORLD_SIZE, WORLD_SIZE, n - 1, n - 1);
    geo.rotateX(-Math.PI / 2);
    const pos = geo.attributes.position;
    const cols = new Float32Array(n * n * 3);
    const cTmp = new T.Color();
    for (let j = 0; j < n; j++) {
      for (let i = 0; i < n; i++) {
        const idx = j * n + i;
        const y = active[idx];
        pos.setY(idx, (y - Y_BASE) * Y_SCALE);
        const [r, g, b] = colorFor(y, prop[idx] - cur[idx], p.ownerF[idx], p.aId, p.bId);
        cTmp.setRGB(r, g, b).convertSRGBToLinear();
        cols[idx * 3] = cTmp.r; cols[idx * 3 + 1] = cTmp.g; cols[idx * 3 + 2] = cTmp.b;
      }
    }
    geo.setAttribute('color', new T.BufferAttribute(cols, 3));
    geo.computeVertexNormals();
    terrainMesh = new T.Mesh(geo, new T.MeshPhongMaterial({ vertexColors: true, flatShading: true, shininess: 4, specular: 0x111111 }));
    scene.add(terrainMesh);

    // 2. 四周剖面岩壁底托，形成厚实区块切块观感
    const sp = [], sn = [], floorY = -2.2;
    const addWall = (pts, norm) => {
      for (let k = 0; k < pts.length - 1; k++) {
        const [x0, y0, z0] = pts[k], [x1, y1, z1] = pts[k + 1];
        sp.push(x0, y0, z0, x0, floorY, z0, x1, floorY, z1, x0, y0, z0, x1, floorY, z1, x1, y1, z1);
        for (let m = 0; m < 6; m++) sn.push(...norm);
      }
    };
    const pxAt = i => -half + i * step, pzAt = j => -half + j * step, pyAt = (i, j) => (active[j * n + i] - Y_BASE) * Y_SCALE;
    addWall(Array.from({ length: n }, (_, i) => [pxAt(i), pyAt(i, n - 1), pzAt(n - 1)]), [0, 0, 1]);
    addWall(Array.from({ length: n }, (_, i) => [pxAt(n - 1 - i), pyAt(n - 1 - i, 0), pzAt(0)]), [0, 0, -1]);
    addWall(Array.from({ length: n }, (_, j) => [pxAt(n - 1), pyAt(n - 1, n - 1 - j), pzAt(n - 1 - j)]), [1, 0, 0]);
    addWall(Array.from({ length: n }, (_, j) => [pxAt(0), pyAt(0, j), pzAt(j)]), [-1, 0, 0]);
    const sGeo = new T.BufferGeometry();
    sGeo.setAttribute('position', new T.Float32BufferAttribute(sp, 3));
    sGeo.setAttribute('normal', new T.Float32BufferAttribute(sn, 3));
    skirtMesh = new T.Mesh(sGeo, new T.MeshLambertMaterial({ color: 0x39454c, side: T.DoubleSide }));
    scene.add(skirtMesh);

    // 3. 半透明海平面（Y=63）
    const wGeo = new T.PlaneGeometry(WORLD_SIZE - 0.15, WORLD_SIZE - 0.15);
    wGeo.rotateX(-Math.PI / 2);
    waterMesh = new T.Mesh(wGeo, new T.MeshLambertMaterial({ color: 0x2c7ea1, transparent: true, opacity: 0.62, depthWrite: false }));
    waterMesh.position.y = (HF.seaLevel - Y_BASE) * Y_SCALE;
    waterMesh.visible = params.guides;
    scene.add(waterMesh);

    // 4. 中点官道穿口带（立体宽带，始终清晰贴合山口地形）
    const jMid = Math.floor(n / 2), zMid = pzAt(jMid), hw = 0.72;
    const rp = [];
    for (let i = 0; i < n - 1; i++) {
      const y0 = (Math.max(active[jMid * n + i], HF.seaLevel + 1) - Y_BASE) * Y_SCALE + 0.7;
      const y1 = (Math.max(active[jMid * n + i + 1], HF.seaLevel + 1) - Y_BASE) * Y_SCALE + 0.7;
      const x0 = pxAt(i), x1 = pxAt(i + 1);
      rp.push(x0, y0, zMid - hw, x0, y0, zMid + hw, x1, y1, zMid + hw, x0, y0, zMid - hw, x1, y1, zMid + hw, x1, y1, zMid - hw);
    }
    const rGeo = new T.BufferGeometry();
    rGeo.setAttribute('position', new T.Float32BufferAttribute(rp, 3));
    roadLine = new T.Mesh(rGeo, new T.MeshBasicMaterial({ color: p.kind === 'leak_seal' ? 0xd94848 : 0xf4b24e, side: T.DoubleSide }));
    roadLine.visible = params.guides;
    scene.add(roadLine);

    // 中点山口立柱标
    const midY = Math.max(active[jMid * n + Math.floor(n / 2)], HF.seaLevel + 1);
    const mGeo = new T.CylinderGeometry(0.45, 0.45, 7, 8);
    passMarker = new T.Mesh(mGeo, new T.MeshBasicMaterial({ color: p.kind === 'leak_seal' ? 0xe05254 : 0xf4b24e }));
    passMarker.position.set(0, (midY - Y_BASE) * Y_SCALE + 3.5, 0);
    passMarker.visible = params.guides;
    scene.add(passMarker);

    render3D();
  }

  // =========================================================================
  // 3. 右侧实时横截面小图 + 指标读数
  // =========================================================================
  function renderMiniProfile(p, cur, prop) {
    const n = p.n, jMid = Math.floor(n / 2), jSide = Math.floor(n * 0.16);
    const W = 360, H = 132, L = 32, R = 10, T0 = 12, B = 20;
    const px = i => L + (i / (n - 1)) * (W - L - R);
    const py = y => H - B - (clamp(y, 24, 250) - 24) / (250 - 24) * (H - T0 - B);
    const lineOf = (arr, j) => Array.from({ length: n }, (_, i) => `${i ? 'L' : 'M'}${px(i).toFixed(1)},${py(arr[j * n + i]).toFixed(1)}`).join(' ');

    const ySea = py(HF.seaLevel).toFixed(1);
    const yCap = py(HF.maxY).toFixed(1);
    $('#miniSvg').innerHTML = `
      <line x1="${L}" y1="${yCap}" x2="${W - R}" y2="${yCap}" stroke="#e3b6b6" stroke-dasharray="3 3"/>
      <text x="${L - 4}" y="${(+yCap + 3).toFixed(1)}" text-anchor="end" font-size="9.5" fill="#a1282a">248</text>
      <line x1="${L}" y1="${ySea}" x2="${W - R}" y2="${ySea}" stroke="#246a88" stroke-dasharray="4 3"/>
      <text x="${L - 4}" y="${(+ySea + 3).toFixed(1)}" text-anchor="end" font-size="9.5" fill="#246a88">63</text>
      <line x1="${px(n / 2).toFixed(1)}" y1="${T0}" x2="${px(n / 2).toFixed(1)}" y2="${H - B}" stroke="#c2d0ce" stroke-dasharray="2 3"/>
      <path d="${lineOf(cur, jSide)}" fill="none" stroke="#136c5b" stroke-width="2"/>
      <path d="${lineOf(prop, jSide)}" fill="none" stroke="#a84c15" stroke-width="2.2"/>
      <path d="${lineOf(prop, jMid)}" fill="none" stroke="#e08b3a" stroke-width="1.8" stroke-dasharray="5 3"/>
      <text x="${L + 2}" y="${H - 5}" font-size="10" fill="#495e65">${p.aName}侧</text>
      <text x="${px(n / 2).toFixed(1)}" y="${H - 5}" text-anchor="middle" font-size="10" fill="#14242a">州界中心</text>
      <text x="${W - R - 2}" y="${H - 5}" text-anchor="end" font-size="10" fill="#495e65">${p.bName}侧</text>
    `;

    // 指标统计
    let maxSide = 0, minSide = 999, maxDiff = -999, minDiff = 999, capHits = 0;
    for (let i = 0; i < cur.length; i++) {
      const d = prop[i] - cur[i];
      if (d > maxDiff) maxDiff = d;
      if (d < minDiff) minDiff = d;
      if (prop[i] >= HF.maxY - 1) capHits++;
    }
    for (let i = 0; i < n; i++) {
      const y = prop[jSide * n + i];
      if (y > maxSide) maxSide = y;
      if (y < minSide) minSide = y;
    }
    // 估算山口中点官道最大纵坡（步长 ~10.5 格）
    const dxStep = (p.span * 2) / (n - 1);
    let maxSlope = 0, passMidY = prop[jMid * n + Math.floor(n / 2)];
    for (let i = 1; i < n; i++) {
      const dy = Math.abs(prop[jMid * n + i] - prop[jMid * n + i - 1]);
      const sl = dy / dxStep;
      if (sl > maxSlope) maxSlope = sl;
    }

    const capWarn = capHits > 12;
    $('#patchStats').innerHTML = `
      <div><dt>改后侧翼峰值 / 最低</dt><dd class="${capWarn ? 'warn' : ''}">Y=${maxSide} / ${minSide}${capWarn ? '（触顶）' : ''}</dd></div>
      <div><dt>相对现状最大抬升 / 下切</dt><dd>+${Math.max(0, maxDiff)} / ${Math.min(0, minDiff)} 格</dd></div>
      <div><dt>山口中心地表高度</dt><dd>Y=${passMidY}${passMidY < HF.seaLevel ? '（水下需架桥）' : ''}</dd></div>
      <div><dt>官道山口最大纵坡估算</dt><dd class="${maxSlope > 0.45 ? 'warn' : ''}">${Math.round(maxSlope * 100)}%（约 1:${(1 / Math.max(0.01, maxSlope)).toFixed(1)}）</dd></div>
    `;
  }

  function updateLab() {
    const p = patches[patchIdx];
    const kindLabels = {
      open_ridge: ['开放边 → 山脊山口', ''],
      open_sea: ['开放边 → 冰崖海峡渡口', ''],
      leak_seal: ['漏口边 → 封堵为连续山脊', ''],
      existing_gate: ['现有 gate=true 关隘参照', 'old'],
    };
    const [kText, kCls] = kindLabels[p.kind];
    $('#patchKind').textContent = kText;
    $('#patchKind').className = 'pill ' + kCls;
    $('#patchTitle').textContent = p.title;
    $('#patchSummary').textContent = p.summary;
    $('#lgA').textContent = `${p.aName}（基高 ${p.aBase}）`;
    $('#lgB').textContent = `${p.bName}（基高 ${p.bBase}）`;

    // 禁用不适用的滑块以防误解
    $('#slLift').disabled = p.kind !== 'open_ridge';
    $('#slSea').disabled = p.kind !== 'open_sea';
    $('#slPW').disabled = p.kind === 'leak_seal';

    const { cur, prop } = evaluatePatch(p);
    rebuildMesh(p, cur, prop);
    renderMiniProfile(p, cur, prop);
  }

  // 挂载样块标签与控件
  const tabsEl = $('#patchTabs');
  patches.forEach((p, i) => {
    const btn = document.createElement('button');
    btn.textContent = `${i + 1}. ${p.aName}—${p.bName}`;
    btn.setAttribute('aria-selected', String(i === 0));
    btn.onclick = () => {
      patchIdx = i;
      [...tabsEl.children].forEach((b, k) => b.setAttribute('aria-selected', String(k === i)));
      updateLab();
    };
    tabsEl.append(btn);
  });

  $('#viewMode').addEventListener('click', e => {
    const btn = e.target.closest('button'); if (!btn) return;
    viewMode = btn.dataset.mode;
    [...$('#viewMode').children].forEach(b => b.setAttribute('aria-pressed', String(b === btn)));
    updateLab();
  });
  $('#camPick').addEventListener('click', e => {
    const btn = e.target.closest('button'); if (!btn) return;
    setCamPreset(btn.dataset.cam);
  });

  const bindSlider = (id, outId, key, fmt) => {
    const el = $(id);
    el.oninput = () => { params[key] = Number(el.value); $(outId).textContent = fmt(params[key]); updateLab(); };
  };
  bindSlider('#slLift', '#valLift', 'lift', v => `+${v} 格`);
  bindSlider('#slBW', '#valBW', 'bw', v => `${v} 格`);
  bindSlider('#slPW', '#valPW', 'pw', v => `${v} 格`);
  bindSlider('#slSea', '#valSea', 'ch', v => `${v} 格`);

  $('#chkRelief').onchange = e => { params.relief = e.target.checked; updateLab(); };
  $('#chkGuides').onchange = e => { params.guides = e.target.checked; updateLab(); };
  $('#resetBtn').onclick = () => {
    Object.assign(params, { lift: 58, bw: 200, pw: 68, ch: 27, relief: true, guides: true });
    $('#slLift').value = 58; $('#valLift').textContent = '+58 格';
    $('#slBW').value = 200; $('#valBW').textContent = '200 格';
    $('#slPW').value = 68; $('#valPW').textContent = '68 格';
    $('#slSea').value = 27; $('#valSea').textContent = '27 格';
    $('#chkRelief').checked = true; $('#chkGuides').checked = true;
    updateLab();
  };

  try {
    initWebGL();
  } catch (err) {
    loadingEl.textContent = '当前浏览器未启用 WebGL；右侧实时横截面与下方整片大陆高度场卷帘仍可正常查看。';
    console.warn('WebGL unavailable:', err);
  }
  updateLab();

  // =========================================================================
  // 4. 整片大陆卷帘对比（20,000 × 20,000 格）
  // =========================================================================
  let contIdx = 0, wipeFrac = 0.5, showOverlay = true;
  const contPick = $('#contSeedPick');
  HF.continents.forEach((c, i) => {
    const btn = document.createElement('button');
    btn.textContent = c.label;
    btn.setAttribute('aria-pressed', String(i === 0));
    btn.onclick = () => {
      contIdx = i;
      [...contPick.children].forEach((b, k) => b.setAttribute('aria-pressed', String(k === i)));
      renderContinent();
    };
    contPick.append(btn);
  });

  function renderContinent() {
    const c = HF.continents[contIdx];
    $('#imgCur').src = c.curImg;
    $('#imgProp').src = c.propImg;
    const ov = $('#contOverlay');
    if (!showOverlay) { ov.innerHTML = ''; return; }
    const parts = [];
    const cr = (c.coreRadius / (2 * c.radius)) * 1000;
    parts.push(`<circle cx="500" cy="500" r="${cr.toFixed(1)}" fill="none" stroke="#ffffff55" stroke-dasharray="8 6" stroke-width="1.5"/>`);
    for (const b of c.borders) {
      const d = b.pts.map(([u, v], k) => `${k ? 'L' : 'M'}${(u * 1000).toFixed(1)},${(v * 1000).toFixed(1)}`).join(' ');
      const col = b.extraLeak ? '#ff595e' : (b.gate ? '#ffb74d' : (b.required ? '#7be3a9' : '#ffffff88'));
      parts.push(`<path d="${d}" fill="none" stroke="${col}" stroke-width="${b.required || b.extraLeak ? 2.4 : 1.5}" stroke-dasharray="${b.required && !b.gate ? '8 5' : ''}"/>`);
      if (b.required) {
        const [cu, cv] = b.crossing;
        parts.push(`<circle cx="${(cu * 1000).toFixed(1)}" cy="${(cv * 1000).toFixed(1)}" r="7" fill="${b.gate ? '#f0a248' : '#7be3a9'}" stroke="#14242a" stroke-width="2"/>`);
      }
    }
    for (const r of c.regions) {
      const [u, v] = r.uv;
      parts.push(`<text x="${(u * 1000).toFixed(1)}" y="${(v * 1000).toFixed(1)}" text-anchor="middle" fill="#ffffff" font-size="24" font-weight="600" stroke="#132128" stroke-width="6" paint-order="stroke">${r.name}</text>`);
    }
    ov.innerHTML = parts.join('');
  }

  function applyWipe(f) {
    wipeFrac = clamp(f, 0.04, 0.96);
    const pct = (wipeFrac * 100).toFixed(2);
    $('#wipeClip').style.clipPath = `inset(0 ${(100 - wipeFrac * 100).toFixed(2)}% 0 0)`;
    $('#wipeHandle').style.left = pct + '%';
  }

  const wipeBox = $('#wipeBox');
  let wipeDown = false;
  const moveWipe = e => {
    const rect = wipeBox.getBoundingClientRect();
    applyWipe((e.clientX - rect.left) / rect.width);
  };
  wipeBox.addEventListener('pointerdown', e => { wipeDown = true; wipeBox.setPointerCapture(e.pointerId); moveWipe(e); });
  wipeBox.addEventListener('pointermove', e => { if (wipeDown) moveWipe(e); });
  for (const ev of ['pointerup', 'pointercancel']) wipeBox.addEventListener(ev, () => { wipeDown = false; });

  $('#chkOverlay').onchange = e => { showOverlay = e.target.checked; renderContinent(); };
  renderContinent();
  applyWipe(0.5);
})();
