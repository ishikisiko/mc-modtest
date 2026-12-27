"use strict";

const town = TRIAL.town;
town.front = [-.48, .8, 1];
const views = {
  well: {
    label: "井边成树", point: [41.25,4.94,11.7], eye: [49.85,4.8,22.55], fov: 48,
    note: "树根周围 "+TRIAL.radius+" 格内有至少 2 × 2 格的露天水源，朝水的一侧就会挂枣。",
    alternate: "old", action: "对照原树", back: "看望泉枣",
    altNote: "原来这里铺着长条草地，前后各有一棵金合欢。"
  },
  bark: {
    label: "树干近景", point:[25.6,2.48,53.83], eye:[30.15,2.17,58.57], fov:48,
    note: "三种树皮都按原版原木的尺寸绘制，每面 16 × 16 像素。",
    alternate: "old", action: "对照原版金合欢", back: "看望泉枣",
    altNote: "这是原先种在驼棚旁的金合欢。两棵树的树根在同一格。"
  },
  fruit: {
    label: "枝下摘枣", point: [43.51,3.38,11.86], eye: [46,2.25,14.5], fov: 49,
    note: "站在树下就能摘枣。果皮从蜜黄转成枣红，熟透后可以当干粮。",
    alternate: "picked", action: "摘下熟枣", back: "查看挂果",
    altNote: "采后枝叶留在原处。下次结果时，枣串会朝着当时最近的水面生长。"
  },
  dry: {
    label: "驼棚树荫", point: [25.4,4.97,53.3], eye: [38.2,3.45,45.05], fov: 49,
    note: "驼棚旁没有露天水面。这里的枣树也能长成，树荫下可以歇脚。",
    alternate: "old", action: "对照原树", back: "看望泉枣",
    altNote: "原来的金合欢种在一片方形草地上。"
  },
  shoot: {
    label: "沙中幼苗", point: [25.5,.48,53.5], eye: [26.42,1.04,54.96], fov: 40, stage: "young",
    note: "一株树苗直接种在沙子或红沙上，留够空间就能生长，也可以用骨粉催长。"
  },
  ward: {
    label: "西泉巷", point: [36,1,32], eye: [88,91,114], fov: 44,
    note: "两棵树分别栽在汲水院和驼棚，旁边仍留出 "+town.reserve.slice(2).join(" × ")+" 格给玩家搭建。",
    alternate: "old", action: "对照原树", back: "看望泉枣",
    altNote: "汲水院和驼棚原来各留了一块草地。"
  },
  city: {
    label: "泉驿全城",
    note: "试种的街坊在泉驿城西南。城里的其他树木保持原样。"
  }
};
const el = id => document.getElementById(id);
const poster = el("poster");
const action = el("action");
const embedded = window.self !== window.top;
const stages = Object.keys(TRIAL.stages);
const skins = Object.keys(TRIAL.skins);
let skin = skins[0];
let view, stage, plots, shadows;
let live = false;

function frame(key, alternate=false, bark=skin) {
  const site = views[key];
  const version = alternate ? site.alternate : (site.stage || "ripe");
  const pose = key + (alternate ? "-"+version : "");
  const visibleBark = version === "ripe" || version === "picked";
  return {version, pose, visibleBark, filename: pose + (visibleBark ? "-"+bark : "")+".jpg"};
}

function position(site) {
  if (!site.point) return null;
  return {
    point: site.point.map((c,i) => c+town.origin[i]),
    offset: site.eye.map((c,i) => c-site.point[i]),
    fov: site.fov
  };
}

function show(key, alternate=false, keepAngle=false) {
  view = key;
  const site = views[key];
  alternate = Boolean(alternate && site.alternate);
  const shot = frame(key, alternate);
  stage = shot.version;
  for (const b of nav.children) b.setAttribute("aria-pressed", String(b.dataset.key === key));
  for (const b of el("skins").children) {
    b.setAttribute("aria-pressed", String(shot.visibleBark && b.dataset.skin === skin));
  }
  el("note").textContent = alternate ? site.altNote : site.note;
  action.hidden = !site.alternate;
  action.textContent = alternate ? site.back : site.action;
  action.onclick = () => show(key, !alternate, true);
  history.replaceState(null, "", "#"+shot.pose+"/"+skin);
  el("external").href = "index.html"+location.hash;
  if (!live) {
    poster.alt = site.label;
    poster.src = shot.filename;
    return;
  }
  plots.forEach(({plot,texture,colors,maps}, i) => {
    plot.visible = stages[i] === stage;
    if (plot.visible && maps && texture.image !== maps[skin][0]) {
      [texture.image, colors.image] = maps[skin];
      texture.needsUpdate = true;
      colors.needsUpdate = true;
    }
  });
  shadows?.change(stages.indexOf(stage));
  if (keepAngle) drawScene();
  else {
    camera.near = key === "city" ? 1.5 : .06;
    viewpoint(town, position(site));
  }
}

function locateTree() {
  const [pose, bark] = location.hash.slice(1).split("/");
  const [key, variant] = pose.split("-");
  if (skins.includes(bark)) skin = bark;
  show(Object.hasOwn(views,key) ? key : "well", variant && variant === views[key]?.alternate);
}

async function loadStage(name) {
  const loader = new THREE.ImageLoader();
  const changing = name === "ripe" || name === "picked";
  const keys = changing ? skins : [""];
  const [raw, ...atlases] = await Promise.all([
    unpack(name+".fittings.gz", surfaceRequest.signal),
    ...keys.map(key => {
      const base = name + (key ? "-"+key : "") + ".fittings";
      return Promise.all([loader.loadAsync(base+".png"), loader.loadAsync(base+"-colors.png")]);
    })
  ]);
  const [texture, colors] = atlases[0].map(image => {
    const tile = new THREE.Texture(image);
    tile.needsUpdate = true;
    return tile;
  });
  const maps = changing ? Object.fromEntries(keys.map((key,i) => [key,atlases[i]])) : null;
  const plot = buildFittings(raw, texture, colors, TRIAL.stages[name].cols);
  const [x,y,z] = town.origin;
  plot.position.set(x, y-2, z);
  return {plot,texture,colors,maps};
}

async function explore() {
  initializeViewer();
  new ResizeObserver(() => resize()).observe(canvas);
  scene.background.setHex(0xb7d9e5);
  controls.maxPolarAngle = Math.PI * .85;
  controls.minDistance = .4;
  const [,rows] = await Promise.all([
    loadSurface("ximo",town), Promise.all(stages.map(loadStage)),
    prepareDoors(["current-iron","current-plank"])
  ]);
  plots = rows;
  if (renderer.capabilities.isWebGL2) shadows = sunlight(plots);
  for (const {plot,texture,colors} of plots) {
    model.add(plot);
    model.userData.textures.push(texture,colors);
  }
  for (const gate of town.gates) {
    const [x,y,z] = gate.door;
    createDoor({...gate,door:[x+.5,y,z+.5]},false);
  }
  live = true;
  locateTree();
  el("help").textContent = "拖动旋转，右键平移，滚轮缩放，WASD 移动。";
  poster.hidden = true;
  statusText.textContent = "";
  window.ready = true;
}

for (const key of skins) {
  const b = document.createElement("button");
  const sample = new Image();
  sample.alt = "";
  sample.src = frame("bark",false,key).filename;
  const label = document.createElement("span");
  label.textContent = TRIAL.skins[key];
  b.append(sample,label);
  b.dataset.skin = key;
  b.onclick = () => {
    skin = key;
    if (stage === "young") show("bark");
    else show(view, stage === "picked", true);
  };
  el("skins").append(b);
}
for (const [key,site] of Object.entries(views)) {
  const button = document.createElement("button");
  button.textContent = site.label;
  button.dataset.key = key;
  button.onclick = () => show(key);
  nav.append(button);
}
document.body.classList.toggle("embedded",embedded);
el("external").hidden = !embedded;
el("full").hidden = !document.fullscreenEnabled;
el("full").onclick = () => el("stage").requestFullscreen();
addEventListener("hashchange",locateTree);
locateTree();
if (!embedded && canvas.getContext("webgl2",{antialias:true})) {
  explore().catch(error => {
    console.warn("打开三维预览失败，保留同机位图册。",error);
    live = false;
    poster.hidden = false;
    locateTree();
    statusText.textContent = "";
    el("help").textContent = "当前使用固定机位图册。";
    window.ready = true;
  });
} else {
  el("help").textContent = "当前使用固定机位图册。";
  window.ready = true;
}
