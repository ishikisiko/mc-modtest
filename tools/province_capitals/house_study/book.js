"use strict";

const byId = id => document.getElementById(id);
const groups = ["inn","house","courtyard","apothecary","smith","market","warehouse","guide","qianji","stable","waystone","gate","tower"];
const floors = ["floor","upstairs","third"];
const rooms = ["inside","guest","loft"];
let painter, region, city, house, edition, view, level, rows, revision = 0;
let sequence = [];

function pressed(button, active) {
  button.setAttribute("aria-pressed",String(active));
}

function item(label, click, active) {
  const button = document.createElement("button");
  button.textContent = label;
  button.onclick = click;
  pressed(button,active);
  return button;
}

function updateList() {
  const text = byId("search").value.trim().toLowerCase();
  const role = byId("type").value;
  sequence = city.buildings.filter(b => (!role || role===b.role) &&
    [b.name,b.category,b.id,b.notes].some(v => v.includes(text)));
  const items = sequence.map(b => {
    const button = item(b.name, () => show(b,view,edition), b===house);
    const kind = document.createElement("small");
    kind.textContent = b.category;
    button.prepend(kind);
    return button;
  });
  if (!items.length) {
    const p = document.createElement("p");
    p.textContent = "没有匹配的建筑。";
    items.push(p);
  }
  byId("list").replaceChildren(...items);
  byId("total").textContent = sequence.length===city.buildings.length ? sequence.length+" 项" :
    sequence.length+" / "+city.buildings.length+" 项";
  for (const id of ["previous","next"]) byId(id).disabled = sequence.length<2;
}

function changeRegion(key) {
  region = key;
  city = BOOK.cities[key];
  const [province,title] = city.name.split("·");
  byId("city").textContent = title;
  byId("search").value = "";
  const types = new Map(city.buildings.map(b=>[b.role,b.category]));
  const filter = byId("type");
  filter.replaceChildren(new Option("全部用途",""));
  for (const role of groups) if (types.has(role)) filter.add(new Option(types.get(role),role));
  for (const b of byId("regions").children) pressed(b,b.textContent===province);
  byId("list").scrollTop=0;
}

function advance(dir) {
  if (!sequence.length) return;
  const index = sequence.indexOf(house);
  const next = index<0 ? 0 : (index+dir+sequence.length)%sequence.length;
  return show(sequence[next],view,edition);
}

function selection(block, coords) {
  byId("inspect").hidden = !block;
  if (block) {
    byId("block").textContent = block[1];
    byId("coords").textContent = coords.join(", ");
  }
}

function updateHeader() {
  document.title = house.name + " · 七州旧屋改造";
  byId("name").textContent = house.name;
  const floor = Math.max(floors.indexOf(view),rooms.indexOf(view));
  const use = house.uses[floor];
  const notes = use ? use[0]+"。"+use[1] : house.notes;
  byId("notes").textContent = edition==="before" ? "改造方案："+notes : notes;
  const site = document.createElement("small");
  site.textContent = "城内坐标  " + house.position.join("，");
  const material = edition==="before" ? house.originalMaterial : house.material;
  byId("facts").replaceChildren(house.size.join(" × ")+" 格　"+material,site);
  byId("origin").textContent = "原样 " + BOOK.version;
  byId("street").hidden = BOOK.towns===false;
  byId("street").href = "town.html#"+[region,house.id,edition,"near"].join("/");
  const raised = house.id === "npc_courtyard_stone_terrace";
  for (const b of byId("views").children) {
    const value = b.dataset.value;
    b.hidden = Math.max(floors.indexOf(value),rooms.indexOf(value))>=house.levels ||
      (!painter && value==="front");
    if (value==="floor") b.textContent=raised?"起居厅":"一层";
    if (value==="upstairs") b.textContent=raised?"高台卧房":"二层";
    if (value==="guest") b.textContent=raised?"卧房近景":house.levels===3?"二层近景":"楼上近景";
    if (value==="inside") b.textContent=house.id==="qianji"?"院门近景":house.levels===3?"一层近景":"屋内";
    pressed(b,b.dataset.value===view);
  }
  for (const b of byId("version").children) pressed(b,b.dataset.value===edition);
  const top = Math.max(...house.heights);
  byId("height").max = top;
  byId("height").value = level;
  byId("level").value = level===top ? "完整" : (level+1)+" 格";
  history.replaceState(null,"","#"+[region,house.id,view,edition].join("/"));
}

async function show(b,mode="outside",side="after",keep=false) {
  const step = ++revision;
  window.ready = false;
  if (region!==b.region) changeRegion(b.region);
  if (house!==b) {
    house=b;
    updateList();
    byId("list").querySelector("[aria-pressed=true]")?.scrollIntoView({block:"nearest"});
  }
  for (const choices of [floors,rooms]) {
    if (choices.indexOf(mode)>=house.levels) mode=choices[house.levels-1];
  }
  if (!painter && mode==="front") mode="outside";
  edition=side;
  view=mode;
  if (!keep) level = floors.includes(mode) ? house.floors[floors.indexOf(mode)]+1 : Math.max(...house.heights);
  updateHeader();
  if (painter) {
    // 两版共用取景范围。从原样打开时也能容下改高的屋脊和出檐。
    const [data,other] = await Promise.all([
      painter.rows(house,edition),
      painter.rows(house,edition==="after"?"before":"after")
    ]);
    if (step!==revision) return;
    rows=data;
    painter.build(house,rows,level,rooms.includes(view));
    if (!keep) painter.look(house,view,rows.concat(other),level);
  } else {
    const poster=byId("still");
    poster.src="stills/"+[region,b.id,edition,view].join("-")+".jpg";
    poster.alt=b.name;
    try {
      await poster.decode();
    } catch {
      if (step!==revision) return;
      byId("status").textContent="这张静态图暂时无法载入，请切换视角或重新打开。";
      byId("status").hidden=false;
      return;
    }
    if (step!==revision) return;
  }
  byId("status").hidden=true;
  window.ready = true;
}

function restore() {
  const [id,key,mode,side] = location.hash.slice(1).split("/");
  const current = Object.hasOwn(BOOK.cities,id) ? BOOK.cities[id] : Object.values(BOOK.cities)[0];
  const building = current.buildings.find(b=>b.id===key) || current.buildings[0];
  const viewKey = [...byId("views").children].some(b=>b.dataset.value===mode)?mode:"outside";
  return show(building,viewKey,side==="before"?"before":"after");
}

async function init() {
  try {
    painter = new ModelView(byId("model"),selection);
    await painter.load();
  } catch (error) {
    console.warn(error);
    painter=null;
    byId("cut").hidden=true;
    byId("model").hidden=true;
    byId("still").hidden=false;
    byId("hint").textContent="当前显示同一机位的静态图。";
  }
  for (const c of Object.values(BOOK.cities)) {
    c.buildings.sort((a,b)=>groups.indexOf(a.role)-groups.indexOf(b.role) || a.id.localeCompare(b.id));
    byId("regions").append(item(c.name.split("·")[0],()=>{
      const choice = c.buildings.find(b=>b.id===house?.id)
        || c.buildings.find(b=>b.role===house?.role) || c.buildings[0];
      return show(choice,view,edition);
    }));
  }
  byId("previous").onclick = () => advance(-1);
  byId("next").onclick = () => advance(1);
  byId("type").onchange = () => {
    updateList();
    if (sequence.length && !sequence.includes(house)) show(sequence[0],view,edition);
  };
  byId("search").oninput = updateList;
  byId("search").onkeydown = e => {
    if (e.key==="Enter" && sequence.length) show(sequence[0],view,edition);
  };
  byId("height").oninput = () => {
    if (!window.ready) return;
    level=Number(byId("height").value);
    updateHeader();
    painter.build(house,rows,level,rooms.includes(view));
  };
  byId("unpick").onclick = () => painter.clear();
  for (const b of byId("version").children) b.onclick = () => show(house,view,b.dataset.value,true);
  for (const b of byId("views").children) b.onclick = () => show(house,b.dataset.value,edition);
  window.addEventListener("hashchange",restore);
  if (painter) new ResizeObserver(()=>painter.resize()).observe(byId("stage"));
  window.addEventListener("keydown",e=>{
    if (["INPUT","SELECT"].includes(e.target.tagName) || e.altKey || e.ctrlKey || e.metaKey) return;
    if (e.key==="ArrowLeft" || e.key==="ArrowRight") advance(e.key==="ArrowLeft"?-1:1);
    if (e.key==="Escape") painter?.clear();
  });
  await restore();
}

init().catch(e=>{ byId("status").textContent="图纸未能载入："+e.message; console.error(e); });
