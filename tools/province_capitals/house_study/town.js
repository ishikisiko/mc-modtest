"use strict";

const elem = id => document.getElementById(id);
const sides = ["before","after"];
const versions = new Map();
const doors = [];
const setPressed = (button,active) => button.setAttribute("aria-pressed",String(active));
let region, city, site, side, shot;
let loading = 0;
let stills = false;

function pin() {
  const label = elem("pin");
  if (!window.ready || shot==="near") {
    label.hidden = true;
    return;
  }
  camera.updateMatrixWorld();
  const [x,y,z] = site.position;
  const at = new THREE.Vector3(x+.5,y+Math.max(...site.heights)+2,z+.5).project(camera);
  label.hidden = Math.abs(at.x)>.85 || Math.abs(at.y)>.8 || Math.abs(at.z)>1;
  label.style.left = (at.x+1)*50+"%";
  label.style.top = (1-at.y)*50+"%";
  label.textContent = site.name;
}

function target() {
  if (shot==="whole") return null;
  const [width,,depth] = city.size;
  if (shot==="top") {
    const distance = Math.max(width/camera.aspect,depth)/(1.83*Math.tan(Math.PI/9));
    return {point:[width/2,model.userData.bounds.max.y,depth/2],offset:[0,distance,.01]};
  }
  const [x,y,z] = site.position;
  const [w,d] = site.size;
  const wide = shot==="street";
  const height = Math.max(...site.heights);
  const angle = (site.turn+site.face)*Math.PI/2;
  const u = wide ? -.47 : .34;
  const dir = new THREE.Vector3(u*Math.cos(angle)-Math.sin(angle),wide?1.75:1.17,
    Math.cos(angle)+u*Math.sin(angle)).normalize();
  const span = Math.max(d,w/camera.aspect,height*1.1);
  const distance = wide ? 128 : Math.max(29,span*2.12+8);
  return {point:[x+.5,y+height*.35,z+.5],offset:dir.multiplyScalar(distance).toArray(),fov:45};
}

function update() {
  for (const b of nav.children) setPressed(b,b.dataset.key===region);
  for (const b of elem("views").children) setPressed(b,b.dataset.view===shot);
  for (const b of elem("version").children) setPressed(b,b.dataset.side===side);
  document.title = city.name+" · "+site.name;
  elem("title").textContent = city.name;
  elem("unit").href = "index.html#"+[region,site.id,"outside",side].join("/");
  history.replaceState(null,"","#"+[region,site.id,side,shot].join("/"));
  select.value = site.id;
}

async function showStill() {
  const serial = ++loading;
  window.ready = false;
  const picture=elem("still");
  const key = shot==="near" ? site.id : "city";
  picture.src = "stills/"+[region,key,side,shot].join("-")+".jpg";
  picture.alt = shot==="near" ? site.name : city.name;
  try {
    await picture.decode();
    if (serial!==loading) return;
    statusText.textContent="";
    window.ready=true;
  } catch {
    if (serial===loading) statusText.textContent="街景图暂时无法载入，请切换视角或查看单栋。";
  }
}

function look(id,view) {
  site = city.buildings.find(b=>b.id===id) || city.buildings[0];
  shot = stills && view==="street" ? "near" : view;
  update();
  if (stills) return showStill();
  if (window.ready) {
    viewpoint(city,target());
    pin();
  }
}

function compare(which) {
  side = which;
  update();
  if (stills) return showStill();
  if (!window.ready) return;
  for (const [name,group] of versions) group.visible = name===side;
  drawScene();
}

async function layer(prefix,info,signal) {
  const loader = new THREE.TextureLoader();
  const [raw,map,colors] = await Promise.all([unpack(prefix+".fittings.gz",signal),
    loader.loadAsync(prefix+".fittings.png"),loader.loadAsync(prefix+".fittings-colors.png")]);
  if (signal.aborted) {
    map.dispose();
    colors.dispose();
    return;
  }
  const group = buildFittings(raw,map,colors,info.cols);
  return {group,map,colors};
}

async function openTown(id,key,which="after",view="near") {
  const current = ++loading;
  window.ready=false;
  region=id;
  city=TOWNS.cities[id];
  side=which;
  const places=[...city.buildings].sort((a,b)=>Number(b.role==="inn")-Number(a.role==="inn"));
  select.replaceChildren(...places.map(b=>new Option(b.name,b.id)));
  const start = places.find(b=>b.id===key) || places[0];
  if (stills) return look(start.id,view);
  look(start.id,view);
  pin();
  const surface=loadSurface(region,city);
  const {signal}=surfaceRequest;
  try {
    const [base, ...layers] = await Promise.all([surface,
      ...sides.map(s=>layer(region+"-"+s,city[s],signal))]);
    if (!base || current!==loading) return;
    versions.clear();
    sides.forEach((s,i)=>{
      const {group,map,colors} = layers[i];
      versions.set(s,group);
      group.visible = side===s;
      model.add(group);
      model.userData.textures.push(map,colors);
    });
    for (const door of doors) door.dispose();
    doors.length=0;
    for (const gate of city.gates) {
      const [x,y,z]=gate.door;
      doors.push(createDoor({...gate,door:[x+.5,y,z+.5]},false));
    }
    statusText.textContent="";
    window.ready=true;
    look(site.id,shot);
  } catch (error) {
    if (current!==loading || signal.aborted) return;
    surfaceRequest.abort();
    failed(error);
  }
}

function restoreTown() {
  const [r,b,s,v]=location.hash.slice(1).split("/");
  const start = Object.hasOwn(TOWNS.cities,r) ? r : Object.keys(TOWNS.cities)[0];
  return openTown(start,b,s==="before"?"before":"after",
    ["whole","top","street","near"].includes(v)?v:"near");
}

async function startTown() {
  try {
    initializeViewer();
    await prepareDoors(["current-iron","current-plank"]);
    controls.addEventListener("change",pin);
    window.addEventListener("resize",pin);
  } catch (error) {
    console.warn(error);
    stills=true;
    canvas.hidden=true;
    elem("still").hidden=false;
    elem("hint").textContent="当前显示同一机位的静态图。";
    document.querySelector('[data-view="street"]').hidden=true;
  }
  for (const [key,c] of Object.entries(TOWNS.cities)) {
    const b=document.createElement("button");
    b.textContent=c.name.split("·")[0];
    b.dataset.key=key;
    b.onclick=()=>{
      const place = c.buildings.find(b=>b.id===site?.id) || c.buildings.find(b=>b.role===site?.role);
      return openTown(key,place?.id,side,shot);
    };
    nav.append(b);
  }
  select.onchange=()=>look(select.value,"near");
  for (const b of elem("views").children) b.onclick=()=>look(site.id,b.dataset.view);
  for (const b of elem("version").children) b.onclick=()=>compare(b.dataset.side);
  window.addEventListener("hashchange",restoreTown);
  await restoreTown();
}

startTown().catch(e=>{
  failed(e);
  elem("unit").textContent="返回单栋预览";
});
