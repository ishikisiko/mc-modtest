"use strict";

// viewer.js 负责州城表面、街市、地标、相机和资源释放。这里仅替换地块和取景。
const byId = id => document.getElementById(id);
const cities = CAPITALS.cities;
const sides = ["after", "before"];
const openings = new Map();
const shots = {city: "整城", top: "全城俯视", road: "相邻街区", ward: "原宅地", ground: "留地近景", entry: "街口"};
// 让宅地朝向观察者，长谷城沿谷口横向展开。
const fronts = {
  donghuang: [1.1,1.2,.24], lingyue: [-1,.85,.48], beiyuan: [.45,.82,1],
  donghai: [-.67,.8,1], ximo: [-.48,.8,1], nanjiang: [.49,.83,1], moyu: [.54,.85,1]
};
const pressed = (button, on) => button.setAttribute("aria-pressed", String(on));
const enabled = button => button.getAttribute("aria-pressed") === "true";
const lines = byId("lines").getContext("2d");
const viewport = byId("viewport");
const locate = byId("locate");
const still = byId("still");
let region, town, side, shot, versions, sunshine, frames;
let live = false;
let request = 0;

function menu(id, items, action) {
  byId(id).replaceChildren(...items.map(([key, name]) => {
    const b = document.createElement("button");
    b.dataset.key = key;
    b.textContent = name;
    b.onclick = () => action(key);
    return b;
  }));
}

function selectButtons() {
  for (const b of document.querySelectorAll("button[data-key]")) {
    pressed(b, b.dataset.key === (b.parentElement.id === "regions" ? region : shot));
  }
  for (const b of byId("compare").children) pressed(b, b.dataset.side === side);
  byId("section").href = "index.html#street/" + region + (side === "before" ? "/before" : "");
  byId("plan").href = "index.html#town/" + region;
  document.querySelector("#tabs [aria-current]").href = "#" + region + "/city";
  const [,, w, d] = town.reserve;
  const overview = shot === "ground" ? town.reserveNote : town.idea;
  byId("summary").textContent = side === "after" ? overview : "当前分包中的宅地，保留原来的入口与铺面。";
  byId("share").textContent = "新稿为玩家留出 " + w + " × " + d + " 格，占原宅地的四分之一。";
  history.replaceState(null, "", "#" + [region, shot, side === "before" ? "before" : ""].filter(Boolean).join("/"));
  byId("external").href = "city.html" + location.hash;
}

function mapCorners(x, z, w, d) {
  const [left, floor, top] = town.origin;
  const points = [];
  for (const [u, v] of [[x,z],[x+w,z],[x+w,z+d],[x,z+d]]) {
    const p = new THREE.Vector3(u+left, floor+.08, v+top).project(camera);
    if (Math.abs(p.z) > 1) return [];
    points.push([(p.x+1)*canvas.clientWidth/2, (1-p.y)*canvas.clientHeight/2]);
  }
  return points;
}

function cornersOnScreen(area) {
  const bounds = area === "lot" ? [0,0,...town.lot] : town.reserve;
  if (live) return mapCorners(...bounds);
  // 静态相机保留同样的投影坐标，按图片的实际显示尺寸居中。
  const [w,h] = frames.size;
  const scale = Math.min(viewport.clientWidth/w, viewport.clientHeight/h);
  return frames[shot][area].map(([x,y]) => [
    viewport.clientWidth/2 + (x-w/2)*scale, viewport.clientHeight/2 + (y-h/2)*scale
  ]);
}

function perimeter(points, color, fill) {
  if (!points.length) return;
  lines.beginPath();
  for (const [x,z] of points) lines.lineTo(x,z);
  lines.closePath();
  lines.fillStyle = fill;
  lines.fill();
  lines.lineJoin = "round";
  lines.lineWidth = 5;
  lines.strokeStyle = "#182424b8";
  lines.stroke();
  lines.lineWidth = 2.6;
  lines.strokeStyle = color;
  lines.stroke();
}

function mark() {
  locate.hidden = true;
  lines.canvas.hidden = !window.ready || !(enabled(byId("plot")) || enabled(byId("reserve")));
  lines.clearRect(0, 0, viewport.clientWidth, viewport.clientHeight);
  if (!window.ready) return;
  if (live) {
    // 远景提高深度精度，避免远处屋面和地表闪动。走进街巷时再贴回近裁面。
    camera.near = Math.max(.075, (camera.position.y-model.userData.bounds.max.y)*.35);
    camera.updateProjectionMatrix();
    camera.updateMatrixWorld();
  }
  if (lines.canvas.hidden) return;
  if (enabled(byId("plot"))) {
    const points = cornersOnScreen("lot");
    perimeter(points, "#ffdc74", "#f4ba4412");
    if (points.length && (live ? camera.position.distanceTo(controls.target) > 220 : shot !== "ward")) {
      const x = points.reduce((sum, p) => sum+p[0], 0)/4;
      const y = Math.min(...points.map(p => p[1]))-7;
      if (x>45 && x<canvas.clientWidth-45 && y>44 && y<canvas.clientHeight) {
        locate.style.left = x+"px";
        locate.style.top = y+"px";
        locate.hidden = false;
      }
    }
  }
  if (enabled(byId("reserve"))) perimeter(cornersOnScreen("reserve"), "#91ffdc", "transparent");
}

function place(key) {
  const [width, ,depth] = town.size;
  if (key === "city") return null;
  if (key === "top") {
    const rise = Math.max(width/camera.aspect, depth) / (1.84*Math.tan(Math.PI/9));
    return {point: [width/2, model.userData.bounds.max.y, depth/2], offset: [0,rise,.01]};
  }
  const [x,y,z] = town.origin;
  const [w,d] = town.lot;
  if (key === "road") {
    const [u,,v] = town.sights.find(s => s.key==="market").point;
    const center = [x+w/2,y,z+d/2];
    const dx = u-center[0], dz = v-center[2];
    const range = Math.hypot(dx,dz);
    const dir = new THREE.Vector3(-dz,range,dx);
    if (dir.x*fronts[region][0]+dir.z*fronts[region][2]<0) dir.multiplyScalar(-1);
    dir.y = range*1.3;
    const distance = Math.max(232,(range+153)/Math.min(1.6,camera.aspect)/.69);
    return {point:[center[0]+dx*.4, y+4, center[2]+dz*.4], offset:dir.setLength(distance).toArray(), fov:43};
  }
  if (key === "ward" || key === "ground") {
    const direction = {
      donghuang: [.44,1.25,-1], lingyue: [-.65,1.04,1], beiyuan: [-.7,1.08,-1],
      donghai: [.67,1.08,1], ximo: [.64,1.05,1], nanjiang: [-.55,1.06,1], moyu: [.65,1.16,-1]
    }[region];
    const offset = new THREE.Vector3(...direction);
    if (key === "ground") {
      const [u,v,a,b] = town.reserve;
      return {point:[x+u+a/2, y, z+v+b/2], offset:offset.setLength(74).toArray(), fov:39};
    }
    return {point:[x+w/2, y+3, z+d/2], offset:offset.setLength(156).toArray(), fov:39};
  }
  const sight = town.sights.find(s => s.key === key);
  if (sight) return sight;
  const index = key === "entry" ? 0 : Number(key.slice(1))-2;
  const [,eye,target] = town.views[index];
  return {point:target.map((n,i) => n+town.origin[i]), offset:eye.map((n,i) => n-target[i]), fov:65};
}

function poster() {
  const view = shot === "ward" ? "nearby" : shot;
  const file = region + (side==="before" ? "-old-" : "-") + view + ".jpg";
  if (still.getAttribute("src") !== file) still.src = file;
  still.alt = town.name + " · " + document.querySelector("#shots [aria-pressed=true],#closeups [aria-pressed=true]").textContent;
}

function look(key) {
  shot = key;
  pressed(byId("plot"), ["city","top","road"].includes(key));
  pressed(byId("reserve"), false);
  selectButtons();
  if (!window.ready || !live) {
    if (!live || location.protocol !== "file:") poster();
    mark();
    return;
  }
  viewpoint(town, place(shot));
  mark();
}

function compare(which) {
  if (side === which) return;
  side = which;
  selectButtons();
  if (!live || !window.ready) {
    poster();
    return;
  }
  for (const name of sides) versions[name].visible = side === name;
  sunshine?.change(sides.indexOf(side));
  drawScene();
}

async function loadPlot(prefix, info, signal) {
  const loader = new THREE.TextureLoader();
  const [raw, texture, colors] = await Promise.all([
    unpack(prefix+".fittings.gz", signal),
    loader.loadAsync(prefix+".fittings.png"),
    loader.loadAsync(prefix+".fittings-colors.png")
  ]);
  if (signal.aborted) return;
  const plot = buildFittings(raw, texture, colors, info.cols);
  const [left, floor, top] = town.origin;
  plot.position.set(left, floor-2, top);
  return {plot, texture, colors};
}

async function useStills(revision) {
  live = false;
  still.hidden = false;
  byId("hint").textContent = "当前环境使用固定机位，可切换视角和新旧稿。";
  poster();
  try {
    const data = await (await get(region+"-frames.json")).json();
    if (request !== revision) return;
    frames = data;
    statusText.textContent = "";
    window.ready = true;
    mark();
  } catch (error) {
    if (request === revision) failed(error);
  }
}

async function loadTown(id, view="city", which="after") {
  const revision = ++request;
  window.ready = false;
  region = id;
  town = cities[id];
  town.front = fronts[id];
  side = which;
  document.title = town.name + " · 原宅地改稿";
  document.querySelector("h1").textContent = town.name;
  byId("size").textContent = town.size[0]+" × "+town.size[2]+" 格";
  menu("primary", Object.entries(shots), look);
  menu("sites", town.sights.map(s => [s.key, s.name]), look);
  menu("closeups", town.views.slice(1).map(([name],i) => ["v"+(i+3),name]), look);
  if (view === "v2") view = "entry";
  const detail = town.sights.some(s => s.key === view) || town.views.some((_,i) => view === "v"+(i+2));
  if (!Object.hasOwn(shots,view) && !detail) view = "city";
  still.hidden = false;
  look(view);
  if (!live) return useStills(revision);
  const surface = loadSurface(id, town);
  const {signal} = surfaceRequest;
  try {
    const [loaded, ...plots] = await Promise.all([surface,
      ...sides.map(name => loadPlot(id+"-"+name, town[name], signal))
    ]);
    if (!loaded || revision !== request) return;
    sunshine?.dispose();
    sunshine = renderer.capabilities.isWebGL2 ? sunlight(plots) : null;
    sunshine?.change(sides.indexOf(side));
    versions = {};
    sides.forEach((name, i) => {
      const {plot, texture, colors} = plots[i];
      versions[name] = plot;
      plot.visible = name === side;
      model.add(plot);
      model.userData.textures.push(texture, colors);
    });
    for (const door of openings.values()) door.dispose();
    openings.clear();
    for (const gate of town.gates) {
      const [x,y,z] = gate.door;
      openings.set(gate.id, createDoor({...gate, door:[x+.5,y,z+.5]}, false));
    }
    statusText.textContent = "";
    window.ready = true;
    still.hidden = true;
    viewpoint(town, place(shot));
    mark();
  } catch (error) {
    if (revision === request) {
      surfaceRequest.abort();
      console.warn("三维场景加载中断，改用同机位图册。", error);
      await useStills(revision);
    }
  }
}

function restoreCity() {
  const [id,view,version] = location.hash.slice(1).split("/");
  loadTown(Object.hasOwn(cities,id) ? id : "lingyue", view, version==="before" ? version : "after");
}

function measure() {
  const ratio = Math.min(2, devicePixelRatio);
  lines.canvas.width = Math.round(viewport.clientWidth * ratio);
  lines.canvas.height = Math.round(viewport.clientHeight * ratio);
  lines.setTransform(ratio,0,0,ratio,0,0);
  if (live) {
    resize(false);
    if (window.ready && preset) viewpoint(town, place(shot));
    else drawScene();
  }
  mark();
}

async function startCity() {
  if (window.self !== window.top) {
    document.body.classList.add("embedded");
    for (const link of [byId("section"),byId("plan")]) {
      link.target = "_blank";
      link.rel = "noopener";
      byId("links").insertBefore(link, byId("external"));
    }
  }
  byId("edition").textContent = "设计预览　·　对照 "+CAPITALS.version;
  menu("regions", Object.entries(cities).map(([id,c]) => [id, c.region]), id => {
    if (id === region) {
      look("city");
      return;
    }
    loadTown(id, Object.hasOwn(shots, shot) ? shot : "city", side);
  });
  for (const button of byId("compare").children) button.onclick = () => compare(button.dataset.side);
  locate.onclick = () => look("ward");
  for (const name of ["plot", "reserve"]) {
    const b = byId(name);
    b.onclick = () => {
      const show = !enabled(b);
      const close = name === "reserve" && shot === "ground";
      if (show && !close && !["city","top","road","ward"].includes(shot)) look("ward");
      pressed(b, show);
      mark();
    };
  }
  byId("expand").hidden = !document.fullscreenEnabled;
  byId("expand").onclick = () => document.fullscreenElement ? document.exitFullscreen() : viewport.requestFullscreen();
  document.addEventListener("fullscreenchange", () => {
    byId("expand").textContent = document.fullscreenElement ? "退出全屏" : "全屏";
  });
  if (canvas.getContext("webgl2",{antialias:true}) || canvas.getContext("webgl",{antialias:true})) {
    try {
      initializeViewer();
      controls.maxPolarAngle = Math.PI*.85;
      controls.minDistance = .5;
      await prepareDoors(["current-iron","current-plank"]);
      live = true;
      controls.removeEventListener("change", drawScene);
      controls.addEventListener("change", mark);
      controls.addEventListener("change", drawScene);
      canvas.addEventListener("pointerdown", () => canvas.focus({preventScroll:true}));
      canvas.addEventListener("webglcontextlost", () => {
        surfaceRequest?.abort();
        window.ready = false;
        useStills(++request);
      });
    } catch (error) {
      console.warn("三维显示初始化失败，改用同机位图册。", error);
    }
  }
  new ResizeObserver(measure).observe(viewport);
  addEventListener("hashchange", restoreCity);
  restoreCity();
}

startCity().catch(failed);
