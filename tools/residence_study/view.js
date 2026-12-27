"use strict";
const T = THREE;
const $ = id => document.getElementById(id);
const {houses, towns, states, offsets, full} = STUDY;
// 图册近景与页面共用机位，按名字对应，调整浏览顺序不影响链接。
const insideViews = {
  water_courts: "亭中看月洞",
  library_bridge: "长窗书案",
  workshop_courts: "作坊气窗",
  shanlang: "杉木长廊",
  chitao: "前院看桥",
  yantai: "栈道望亭",
  donghuang: "折街集场",
  lingyue: "临渠小梯",
  beiyuan: "炉院",
  donghai: "船架与网棚",
  ximo: "汲水院",
  nanjiang: "干栏民居",
  moyu: "街坊钟亭"
};
const stage = $("stage");
const selected = (button, yes) => button.setAttribute("aria-pressed", String(yes));
const key = (x, y, z) => x + (y+64)*256 + (z+64)*65536;
const geometry = new Map();
const sky = new T.Scene();
const camera = new T.PerspectiveCamera(35, 1, .08, 500);
const world = new T.Group();
const sun = new T.DirectionalLight(0xffecd4, 1.02);
const outline = new T.LineSegments(
  new T.EdgesGeometry(new T.BoxGeometry(1.025,1.025,1.025)),
  new T.LineBasicMaterial({color:0xffdb63, depthTest:false, transparent:true})
);
let renderer, controls, solid, glass, depth, positions, uv, tags;
let ground = "gravel";
let house = houses[0], town = towns[0], tab, edition, cut, currentView, frame;
const cloud = new T.HemisphereLight(0xfffcf5, 0xc4ced9, .6);
const ray = new T.Raycaster();
const drawing = () => tab==="street" ? town.ward : house;
const isCity = mode => mode==="street" || mode==="town";
const withSurroundings = () => tab==="street" && $("nearby").getAttribute("aria-pressed")==="true";
const reserved = new T.Mesh(new T.PlaneGeometry(1,1), new T.MeshBasicMaterial({
  color:0x27cfaf, transparent:true, opacity:.36, depthWrite:false
}));
reserved.add(new T.LineSegments(new T.EdgesGeometry(reserved.geometry),
  new T.LineBasicMaterial({color:0xfffada})));
reserved.rotation.x=-Math.PI/2;
reserved.visible=false;

function markPlot() {
  const [x,z,w,d]=town.reserve;
  const level=cut==="lower" ? Math.min(0,Number($("level").value)+1) : 0;
  reserved.position.set(x+w/2,level+.035,z+d/2);
  reserved.scale.set(w,d,1);
  reserved.visible=tab==="street" && $("boundary").getAttribute("aria-pressed")==="true";
  render();
}

function button(label, action, active=false) {
  const item = document.createElement("button");
  item.textContent = label;
  item.onclick = action;
  selected(item, active);
  return item;
}

async function unpack(text, Kind) {
  const bytes = Uint8Array.from(atob(text), c => c.charCodeAt(0));
  const stream = new Blob([bytes]).stream().pipeThrough(new DecompressionStream("gzip"));
  return new Kind(await new Response(stream).arrayBuffer());
}

async function cells(packed) {
  const data = await unpack(packed, Int16Array);
  const rows = [];
  for (let i=0; i<data.length; i+=5) rows.push(data.subarray(i, i+5));
  return rows;
}

function shape(index, transparent) {
  const id = index*2 + transparent;
  if (geometry.has(id)) return geometry.get(id);
  const vertices=[], tex=[], indices=[];
  for (let face=offsets[index]; face<offsets[index+1]; face++) {
    if (tags[face*2+1] !== transparent) continue;
    const base = vertices.length/3;
    for (let i=0; i<12; i++) vertices.push(positions[12*face+i]/512);
    for (let i=0; i<8; i++) tex.push(uv[8*face+i]/65535);
    indices.push(base,base+1,base+2,base,base+2,base+3);
  }
  let mesh = null;
  if (indices.length) {
    mesh = new T.BufferGeometry();
    mesh.setIndex(indices);
    mesh.setAttribute("position", new T.Float32BufferAttribute(vertices,3));
    mesh.setAttribute("uv", new T.Float32BufferAttribute(tex,2));
    mesh.computeVertexNormals();
  }
  geometry.set(id,mesh);
  return mesh;
}

function terrain() {
  const dx = (64-house.size[0])/2, dz = 14;
  const gate = dx + house.entry;
  const result = [];
  for (const row of STUDY.island) {
    const [x,y,z] = row;
    if (edition === "after") {
      if (x>=dx && x<dx+house.size[0] && z>=dz && z<dz+house.size[1] && y>=-2) continue;
      if (y===-1 && z>=9 && z<dz) {
        const join = z>=10 && z<=12 && x>=Math.min(31,gate)-1 && x<=Math.max(32,gate)+1;
        if (join || (z<11 && Math.abs(x-31.5)<2) || (z>=11 && Math.abs(x-gate)<=1)) {
          result.push([x,y,z,STUDY.pathBlock,0]);
          continue;
        }
      }
    }
    result.push(row);
  }
  if (edition === "after") {
    for (const [x,y,z,m,f] of house.after) result.push([x+dx,y,z+dz,m,f]);
  }
  return result;
}

function clearPicked() {
  outline.visible = false;
  $("picked").hidden = true;
}

function render() {
  if (!renderer || frame || tab==="town") return;
  frame = requestAnimationFrame(()=>{
    frame = null;
    if (tab!=="town") renderer.render(sky,camera);
  });
}

function build() {
  clearPicked();
  markPlot();
  const isIsland = tab === "island";
  const nearby=withSurroundings();
  let source = isIsland ? terrain() : drawing()[edition];
  if (nearby) source=source.concat(town.ward.surroundings);
  const occupied = new Set();
  const batches = new Map();
  for (const row of source) {
    const [x,y,z,m,f] = row;
    // 灵岳摊边有两棵树长在地界外，单看地块时一起隐去伸进来的树梢。
    if (tab==="street" && !nearby && !(f&2) && states[m][0].includes("_leaves[")) continue;
    if (cut==="roof" && (f&1)) continue;
    if (cut==="lower" && y>Number($("level").value)) continue;
    if (full[m]===1) occupied.add(key(x,y,z));
    if (!batches.has(m)) batches.set(m,[]);
    batches.get(m).push(row);
  }
  for (const mesh of [...world.children]) {
    world.remove(mesh);
    mesh.dispose();
  }
  const matrix = new T.Matrix4();
  const tint = new T.Color();
  for (const [m, rows] of batches) {
    for (const transparent of [0,1]) {
      const geo = shape(m,transparent);
      if (!geo) continue;
      const mesh = new T.InstancedMesh(geo, transparent ? glass : solid, rows.length);
      mesh.frustumCulled = false;
      mesh.castShadow = !transparent;
      mesh.receiveShadow = true;
      mesh.customDepthMaterial = depth;
      mesh.userData.rows = rows;
      rows.forEach(([x,y,z],i) => {
        mesh.setMatrixAt(i,matrix.makeTranslation(x,y,z));
        const at = key(x,y,z);
        const shade = [1,-1,65536,-65536].filter(d=>occupied.has(at+d+256)).length;
        const ao = 1 - shade*.078;
        const lamp = STUDY.glow[m]/15;
        mesh.setColorAt(i,tint.setRGB(ao+lamp*.8,ao+lamp*.52,ao+lamp*.23));
      });
      mesh.instanceMatrix.needsUpdate = true;
      mesh.instanceColor.needsUpdate = true;
      world.add(mesh);
    }
  }
  const span = isIsland ? 83 : nearby ? 76 : tab==="street" ? 56 : 44;
  sun.target.position.set(isIsland?32:drawing().size[0]/2, 0, isIsland?36:drawing().size[1]/2);
  sun.position.copy(sun.target.position).add(new T.Vector3(66,77,-36));
  Object.assign(sun.shadow.camera,{left:-span,right:span,top:span,bottom:-span,near:1,far:200});
  sun.shadow.camera.updateProjectionMatrix();
  renderer.shadowMap.needsUpdate = true;
  render();
}

function look(eye,target,fov) {
  camera.fov=fov;
  camera.updateProjectionMatrix();
  camera.position.fromArray(eye);
  controls.target.fromArray(target);
  controls.update();
  render();
}

// 用实际占地取景，避免矮屋的前角出画或高楼的脊头顶住工具条。
function overview(fromAbove) {
  const island = tab==="island";
  const [w,d] = island ? [64,72] : drawing().size;
  const front = {
    water_courts: [-.5,.82,-1], library_bridge: [-.44,.78,-1],
    workshop_courts: [.53,.87,-1], shanlang: [-.54,1,-1],
    chitao: [-.36,.58,-1], yantai: [.57,.77,-1],
    donghuang:[.44,1.25,-1], lingyue:[-.65,1.04,1], beiyuan:[-.7,1.08,-1],
    donghai:[.67,1.08,1], ximo:[.64,1.05,1], nanjiang:[-.55,1.06,1], moyu:[.65,1.16,-1]
  };
  const direction = island ? [-.52,.27,-1] : front[drawing().id];
  const top = [0,1,tab==="street" ? .0001 : -.0001];
  const dir = new T.Vector3(...(fromAbove ? top : direction)).normalize();
  const right = new T.Vector3().crossVectors(camera.up,dir).normalize();
  const up = new T.Vector3().crossVectors(dir,right);
  const aim = new T.Vector3(w/2,0,d/2);
  const point = new T.Vector3();
  const fov = 29;
  const slope = Math.tan(fov*Math.PI/360);
  let left=-Infinity, high=-Infinity, low=-Infinity, east=-Infinity;
  let viewRows = island ? terrain() : drawing()[tab==="street" ? "after" : edition];
  if (withSurroundings()) viewRows = viewRows.concat(town.ward.surroundings);
  for (const [x,y,z] of viewRows) {
    if (cut==="lower" && y>Number($("level").value)) continue;
    point.set(x+.5,y+.5,z+.5).sub(aim);
    const near=point.dot(dir)*slope;
    const v=point.dot(up), u=point.dot(right);
    high=Math.max(high,v+near);
    low=Math.max(low,-v+near);
    left=Math.max(left,-u+near*camera.aspect);
    east=Math.max(east,u+near*camera.aspect);
  }
  const dist=Math.max((high+low+2.3)/.89,(left+east+2.3)/(.91*camera.aspect))/(2*slope);
  aim.addScaledVector(up,(high-low)/2+.36).addScaledVector(right,(east-left)/2);
  look(aim.clone().addScaledVector(dir,dist).toArray(),aim.toArray(),fov);
}

function changeView(n) {
  if (!renderer) return;
  if (currentView===-1 && cut==="lower") {
    $("level").value = $("level").defaultValue;
    setCut("");
  }
  currentView=n;
  clearPicked();
  const isIsland=tab==="island";
  if (n<2) {
    overview(n===1);
  } else {
    const [,eye,target] = views()[n];
    look(eye,target,isIsland ? 58 : 65);
  }
  [...$("views").children].forEach((b,i)=>selected(b,n===i));
  save();
}

function inspect(row) {
  const [x,y,z,m] = row;
  const [id,name,soil] = states[m];
  const group = id.startsWith("minecraft:") ? "原版方块" :
    id.startsWith("yuanxian:building_") ? "七府营造" :
    id.startsWith("yuanxian:courtyard_") ? "庭院门窗与瓦件" :
    id.startsWith("yuanxian:quarter_") || id.startsWith("yuanxian:capital_street_") ? "州城街坊" :
    id.startsWith("yuanxian:housing_details_") ? "旧宅细部" : "州城建材";
  const surface = soil.length ? (soil.includes("gravel")?"含沙砾贴图":"含泥土贴图") : group;
  $("block").textContent = name;
  $("type").textContent = surface+" · "+[x,y,z].join(", ");
  $("state").textContent = id;
  $("picked").hidden = false;
  outline.position.set(x+.5,y+.5,z+.5);
  outline.visible = true;
  outline.renderOrder = 2;
  render();
}

function pick(e) {
  const bounds=renderer.domElement.getBoundingClientRect();
  ray.setFromCamera(new T.Vector2(
    2*(e.clientX-bounds.left)/bounds.width-1, 1-2*(e.clientY-bounds.top)/bounds.height
  ),camera);
  const hit=ray.intersectObjects(world.children,false)[0];
  if (!hit) {
    clearPicked();
    render();
    return;
  }
  const row=hit.object.userData.rows[hit.instanceId];
  if (row[4]&4) {
    // 原有街铺按页合批，取样时还原光标点中的那一格。
    const p=hit.point.clone().addScaledVector(hit.face.normal,-.001).floor();
    inspect([p.x,p.y,p.z,row[3]]);
  } else inspect(row);
}

function hasOriginalSample() {
  const {actual,soil}=house.current;
  return Boolean(actual[ground] || soil[ground]);
}

function compare(side, locate) {
  const available = !locate || side==="after" || hasOriginalSample();
  version(side, locate && !available);
  if (locate && available) sample(ground);
}

function sample(material="gravel") {
  const rows=house[edition];
  const occupied=new Set(rows.filter(r=>offsets[r[3]]<offsets[r[3]+1]).map(([x,y,z])=>key(x,y,z)));
  const mixed = edition==="before" && house.current.soil[material];
  const possible=rows.filter(([x,y,z,m])=>{
    const [id,,soil]=states[m];
    return mixed ? soil.includes(material) : id.split("[")[0]==="minecraft:"+material;
  });
  const score=([x,y,z])=>Math.abs(house.entry-x)*.3 + Math.abs(z-8) - y;
  possible.sort((a,b)=>score(a)-score(b));
  // 优先挑院中露天的方块。底土埋在地面下时，剖到实际所在的那层。
  const exposed=possible.find(([x,y,z])=>{
    for (let i=1;i<=28;i++) if (occupied.has(key(x,y+i,z))) return false;
    return true;
  });
  const row = exposed || possible[0];
  if (!row) return;
  const [x,y,z]=row;
  if (!exposed) {
    $("level").value = y;
    setCut("lower");
  } else if (cut) {
    setCut("");
  }
  look([x-2.5,y+7,z-3.5],[x+.5,y+.75,z+.5],52);
  [...$("views").children].forEach(b=>selected(b,false));
  inspect(row);
  currentView=-1;
  save();
}

function views() {
  const close = tab==="island" ?
    [["上岛", [31.5,3,-6],[31.5,2,15]],["岛底", [102,-51,-60],[28,-9,34]]] :
    (edition==="after" || tab==="street" ? drawing().views : []);
  return [["全貌"], ["俯视"], ...close];
}

function insideView() {
  return views().findIndex(([title])=>title===insideViews[drawing().id]);
}

function setCut(mode) {
  const isolate=mode && withSurroundings();
  if (isolate) selected($("nearby"),false);
  cut=mode;
  selected($("roof"),cut==="roof");
  selected($("lower"),cut==="lower");
  $("slicer").hidden = cut!=="lower";
  $("height").textContent = "显示至 Y = "+$("level").value;
  build();
  if (isolate) {
    if (currentView<2) changeView(currentView);
    else save();
  }
}

function stillName() {
  if (tab==="island") return edition==="after" ? house.id+"-island" : "empty";
  const side=edition==="after" ? "" : "-old";
  return drawing().id+side+(withSurroundings() ? "-nearby" : "");
}

function addStillView(el, label) {
  if (renderer || edition!=="after") return;
  const toggle = button(label,()=>{
    const inside = currentView!==insideView();
    currentView = inside ? insideView() : 0;
    $("poster").src = (inside ? drawing().id+"-inside" : stillName())+".jpg";
    toggle.textContent = inside ? "全貌" : label;
    save();
  });
  toggle.id="inside";
  el.append(toggle);
}

function showNote() {
  const el=$("notes");
  el.replaceChildren();
  const p=document.createElement("p");
  const lead=document.createElement("strong");
  el.append(p);
  p.append(lead);
  if (tab==="street") {
    const [,,w,d]=town.reserve;
    lead.textContent="玩家留地 "+w+" × "+d+" 格";
    p.append("这片地占原宅地的四分之一，具体用途以后再定。巷道和屋檐都在地界外。");
    el.append(button("查看分区图",()=>show("town",town)));
    if (!renderer) {
      el.append(button(withSurroundings() ? "只看原地块" : "周边街景",()=>{
        selected($("nearby"),!withSurroundings());
        version(edition,true);
      }));
    }
    addStillView(el,"街坊近景");
    return;
  }
  if (tab==="island") {
    lead.textContent="回洞天的设想";
    p.append("野外使用一张归府符，到岛后才扣符。从石坪离开可以返回出发地，闪回符原有的标记照常保留。");
    return;
  }
  const {current} = house;
  if (current.mixed) {
    lead.textContent="现版地面";
    p.append("有 "+current.soil.gravel+" 格沙砾和 "+current.soil.dirt+" 格泥土用了住宅细部模型。新稿改用原版地面，花池另砌池边。");
  } else {
    lead.textContent="现版地面";
    p.append("现版的沙砾和草地已经是原版方块。新稿重新安排院落，并用七府营造的梁柱、窗扇和筒瓦搭建房屋。");
  }
  if (renderer) {
    const choose=document.createElement("select");
    choose.setAttribute("aria-label","选择要查看的地面材料");
    choose.id="ground";
    for (const [name,id] of [["沙砾","gravel"],["泥土","dirt"],["草方块","grass_block"]]) {
      choose.add(new Option(name,id));
    }
    choose.value=ground;
    const original = button("查看现版",()=>compare("before",true));
    original.id="detail";
    function updateOriginal() {
      original.disabled=!hasOriginalSample();
      original.textContent=original.disabled ? "现版无"+choose.selectedOptions[0].text : "查看现版";
    }
    updateOriginal();
    choose.onchange=()=>{
      ground=choose.value;
      updateOriginal();
      if (edition==="before" && original.disabled) version("after");
      sample(ground);
    };
    const inspectGround = button("查看新稿",()=>compare("after",true));
    inspectGround.id="sample";
    el.append(choose,original,inspectGround);
  }
  addStillView(el,"院内近景");
}

function version(which, reset=false) {
  const isIsland=tab==="island";
  const form=drawing();
  edition=which;
  $("boundary").hidden=tab!=="street";
  $("nearby").hidden=tab!=="street";
  $("after").textContent=isIsland ? "放入住宅" : tab==="street" ? "街坊新稿" : "新稿";
  $("before").textContent=isIsland ? "空岛" : tab==="street" ? "现版宅地" : "现版";
  selected($("after"),edition==="after");
  selected($("before"),edition==="before");
  $("roof").hidden = isIsland || edition==="before";
  $("lower").hidden = isIsland;
  $("title").textContent=isIsland?"洞天浮岛":form.name;
  $("size").textContent=(isIsland?"中央平地 64 × 72":form.size.join(" × "))+" 格";
  let idea=form.idea;
  if (isIsland) {
    idea="几位朋友共用一片虚空，每人一座浮岛。正面石坪是落脚处，后面的整片草地可以选房，也可以自己盖。";
  } else if (tab==="street") {
    if (edition==="after") {
      $("size").textContent+="　"+form.homes+" 户民居";
    } else {
      idea="按 "+STUDY.version+" 分包里的原宅地和入口铺面还原。";
      if (town.id==="lingyue") idea+="东南侧的果菜摊在原址上，新稿保留了摊位和摊间通道。";
    }
  } else if (edition==="before") {
    idea="按 "+STUDY.version+" 分包的住宅施工单还原。切换新稿可以在相同位置比较。";
  }
  $("idea").textContent=idea;
  $("views").replaceChildren(...views().map(([title],i)=>button(title,()=>changeView(i),currentView===i)));
  showNote();
  if (renderer) {
    $("level").max = form[edition].reduce((h,r)=>Math.max(h,r[1]),0);
    $("level").value = $("level").defaultValue;
    setCut("");
    if (reset) changeView(0);
  } else {
    currentView=0;
    $("poster").src = stillName()+".jpg";
    $("poster").alt = $("title").textContent;
  }
  save();
}

function save() {
  let hash = tab==="home" ? house.id : tab+"/"+(isCity(tab)?town:house).id;
  if (edition==="before" && tab!=="town") hash+="/before";
  let mark="";
  if (tab==="home" && currentView===-1) mark="/ground/"+ground;
  if ((tab==="street" || (tab==="home" && edition==="after")) && currentView>0) {
    mark = edition==="after" && currentView===insideView() ? "/inside" : "/view/"+currentView;
  }
  if (withSurroundings()) mark+="/nearby";
  history.replaceState(null,"","#"+hash+mark);
}

function show(mode, item, side="after") {
  tab=mode;
  const city=isCity(tab);
  $("parcel").hidden=tab!=="town";
  $("model").hidden=tab==="town";
  stage.dataset.kind=tab;
  for (const b of $("tabs").children) selected(b,b.dataset.tab===tab);
  if (city) town=item;
  else house=item;
  const options=(city?towns:houses).map(h=>{
    const b=button("",()=>show(tab,h,tab==="street" ? edition : "after"),item===h);
    b.dataset.id=h.id;
    if (city) b.className="district";
    const img = document.createElement("img");
    img.src=h.id+".jpg";
    img.alt="";
    b.append(img);
    const title=document.createElement("span");
    title.textContent=h.name;
    const size=document.createElement("small");
    size.textContent=city ? h.city.split("·").at(-1) : h.size.join(" × ")+" 格";
    b.append(title);
    title.append(size);
    return b;
  });
  $("list").replaceChildren(...options);
  if (tab==="town") {
    drawPlan(town);
    save();
  } else {
    resize();
    version(side,true);
  }
}

function resize() {
  if (!renderer || tab==="town") return;
  const {clientWidth:w,clientHeight:h}=stage;
  renderer.setSize(w,h,false);
  camera.aspect=w/h;
  camera.updateProjectionMatrix();
  render();
}

async function setup() {
  renderer=new T.WebGLRenderer({antialias:true,alpha:true,preserveDrawingBuffer:true});
  renderer.setPixelRatio(Math.min(devicePixelRatio,2));
  renderer.outputEncoding=T.sRGBEncoding;
  renderer.shadowMap.enabled=true;
  renderer.shadowMap.type=T.PCFSoftShadowMap;
  renderer.shadowMap.autoUpdate=false;
  $("world").append(renderer.domElement);
  controls=new T.OrbitControls(camera,renderer.domElement);
  controls.addEventListener("change",render);
  controls.minDistance=.45;
  controls.maxDistance=375;
  controls.screenSpacePanning=true;
  sun.castShadow=true;
  sun.shadow.mapSize.set(2048,2048);
  sun.shadow.bias=-.00014;
  sun.shadow.normalBias=.04;
  sky.add(world,cloud,sun,sun.target,outline,reserved);
  const pixels=new Image();
  pixels.src="data:image/png;base64,"+STUDY.atlas;
  const drawings=[...houses,...towns.map(t=>t.ward)];
  [positions,uv,tags,STUDY.island] = await Promise.all([
    unpack(STUDY.xyz,Int16Array),unpack(STUDY.uv,Uint16Array),unpack(STUDY.tags,Int8Array),
    cells(STUDY.island),pixels.decode(),
    ...drawings.map(async h=>{[h.before,h.after]=await Promise.all([cells(h.before),cells(h.after)])}),
    ...towns.map(async t=>{t.ward.surroundings=await cells(t.ward.surroundings)})
  ]);
  STUDY.pathBlock=states.findIndex(s=>s[0]==="minecraft:smooth_stone");
  const texture=new T.Texture(pixels);
  texture.flipY=false;
  texture.encoding=T.sRGBEncoding;
  texture.magFilter=T.NearestFilter;
  texture.minFilter=T.LinearMipmapLinearFilter;
  texture.needsUpdate=true;
  solid=new T.MeshLambertMaterial({map:texture,alphaTest:.39});
  glass=new T.MeshLambertMaterial({map:texture,transparent:true,side:T.DoubleSide,depthWrite:false,opacity:.88});
  depth=new T.MeshDepthMaterial({map:texture,alphaTest:.39,depthPacking:T.RGBADepthPacking});
  let origin;
  const canvas=renderer.domElement;
  canvas.addEventListener("pointerdown", e=>{ origin=[e.clientX,e.clientY]; });
  canvas.addEventListener("click", e=>{
    if (origin && Math.hypot(origin[0]-e.clientX, origin[1]-e.clientY)<4) pick(e);
  });
  $("clear").onclick=()=>{clearPicked();render()};
  $("nearby").onclick=()=>{
    selected($("nearby"),!withSurroundings());
    setCut("");
    if (currentView<2) changeView(currentView);
    else save();
  };
  $("boundary").onclick=()=>{
    selected($("boundary"), !reserved.visible);
    markPlot();
  };
  $("roof").onclick=()=>setCut(cut==="roof"?"":"roof");
  $("lower").onclick=()=>setCut(cut==="lower"?"":"lower");
  $("level").oninput=()=>setCut("lower");
  $("reset").onclick=()=>{
    selected($("boundary"),false);
    $("level").value = $("level").defaultValue;
    setCut("");
    changeView(0);
  };
  addEventListener("keydown", e=>{
    if (tab==="town" || e.altKey || e.metaKey || e.ctrlKey) return;
    const move={KeyW:[1,0],KeyA:[0,-1],KeyS:[-1,0],KeyD:[0,1]}[e.code];
    if (!move) return;
    const dir=controls.target.clone().sub(camera.position);
    dir.y=0;
    dir.normalize();
    const side=new T.Vector3().crossVectors(dir,camera.up);
    dir.multiplyScalar(move[0]).addScaledVector(side,move[1]).multiplyScalar(e.shiftKey?1.5:.45);
    controls.target.add(dir);
    camera.position.add(dir);
    controls.update();
    render();
  });
  addEventListener("resize",resize);
}

function restore() {
  const hash=location.hash.slice(1).split("/");
  const mode = isCity(hash[0]) || hash[0]==="island" ? hash.shift() : "home";
  const options=isCity(mode) ? towns : houses;
  selected($("nearby"), mode==="street" && hash.includes("nearby"));
  const requested=hash.at(-1);
  ground = ["gravel","dirt","grass_block"].includes(requested) ? requested : "gravel";
  show(mode,options.find(x=>x.id===hash[0])||options[0],hash[1]==="before"?"before":"after");
  if (mode!=="home" && mode!=="street") return;
  if (renderer && mode==="home" && hash.includes("ground")) sample(ground);
  const viewStart=hash[1]==="before" ? 2 : 1;
  if (hash[1]==="inside") {
    if (renderer) changeView(insideView());
    else $("inside").click();
  } else if (renderer && hash[viewStart]==="view") {
    const index=Number(hash[viewStart+1]);
    if (Number.isInteger(index) && index>0 && index<views().length) changeView(index);
  }
}

async function start() {
  $("edition").textContent="设计预览　·　对照 "+STUDY.version;
  try {
    await setup();
  } catch (error) {
    console.warn("三维不可用，展示同一图纸的静态全貌。",error);
    renderer=null;
    $("poster").hidden=false;
    $("world").hidden=$("views").hidden=$("cuts").hidden=true;
    $("help").textContent="当前环境显示静态图。";
  }
  $("loading").hidden=true;
  $("after").onclick=()=>compare("after",currentView===-1);
  $("before").onclick=()=>compare("before",currentView===-1);
  $("street").onclick=()=>show("street",town);
  for (const b of $("tabs").children) {
    b.onclick=()=>show(b.dataset.tab,isCity(b.dataset.tab)?town:house);
  }
  addEventListener("hashchange",restore);
  restore();
  window.ready=true;
}

function drawPlan(plan) {
  $("street").textContent="查看"+plan.name+"立体街坊";
  const [w,d]=plan.size;
  const [u,v,a,b]=plan.reserve;
  $("city").textContent=plan.name;
  $("ideaCity").textContent=plan.idea;
  $("lot").textContent=w+" × "+d+" 格，共 "+(w*d).toLocaleString("zh-CN")+" 格";
  $("limit").textContent=a+" × "+b+" 格，共 "+(a*b).toLocaleString("zh-CN")+" 格（25%）";
  $("public").textContent=(w*d-a*b).toLocaleString("zh-CN")+" 格（75%）";
  $("location").textContent="预留区西北角在城内坐标 X "+(plan.origin[0]+u)+"、Z "+(plan.origin[1]+v)+"。";
  const map=$("map"), g=map.getContext("2d");
  g.setTransform(1,0,0,1,0,0);
  g.clearRect(0,0,map.width,map.height);
  const step=map.width/102;
  g.setTransform(step,0,0,step,step*(102-w)/2,step*(102-d)/2);
  function box(x,z,width,height,fill,border,line=.16) {
    g.fillStyle=fill;
    g.fillRect(x,z,width,height);
    g.lineWidth=line;
    g.strokeStyle=border;
    g.strokeRect(x,z,width,height);
  }
  function road(pts,width,stroke) {
    g.strokeStyle=stroke;
    g.lineWidth=width;
    g.beginPath();
    g.moveTo(pts[0][0]+.5,pts[0][1]+.5);
    for(const [i,j] of pts.slice(1)) g.lineTo(i+.5,j+.5);
    g.stroke();
  }
  function label(str,x,z,color="#33443a",size=2.55) {
    g.fillStyle=color;
    g.textAlign="center";
    g.textBaseline="middle";
    g.font="600 "+size+"px Microsoft YaHei, Noto Sans CJK SC, sans-serif";
    g.fillText(str,x,z);
  }
  for(const [width,pts] of plan.roads) road(pts,width,"#b9bdb7");
  for(const bounds of plan.buildings) box(...bounds,"#dadbd0","#a3afa9");
  box(0,0,w,d,"#f8f1dc","#695941",.32);
  for(const [name,x,z,width,height] of plan.uses) {
    const homes=/民居|宅|坊屋|居住/.test(name);
    box(x,z,width,height,homes?"#dbc39d":"#ead9b4","#ad8f60");
  }
  g.fillStyle="#c7a97d";
  for(const [x,z] of plan.roof) g.fillRect(x,z,1.04,1.04);
  for(const [name,x,z,width,height] of plan.uses) {
    const centerX=x+width/2,centerZ=z+height/2;
    const span=name.length*2.4+1.6;
    g.fillStyle="#f5e3c5";
    g.fillRect(centerX-span/2,centerZ-2.25,span,4.5);
    label(name,centerX,centerZ,"#654724",2.4);
  }
  box(u,v,a,b,"#4c796a","#31594d",.26);
  g.strokeStyle="#91b3a0";
  g.lineWidth=.12;
  for (let i=4;i<a;i+=4) g.strokeRect(u+i,v,.01,b);
  for (let j=4;j<b;j+=4) g.strokeRect(u,v+j,a,.01);
  g.fillStyle="#4c796a";
  g.fillRect(u+1,v+b/2-5,a-2,10);
  label("玩家留地",u+a/2,v+b/2-1.75,"#fff9e8",3.1);
  label(a+" × "+b+" 格",u+a/2,v+b/2+2.4,"#ecf6e5",2.35);
  g.lineCap="square";
  road(plan.path,3,"#e1c497");
  g.setLineDash([.9,1.6]);
  road(plan.path,.34,"#926035");
  g.setLineDash([]);
  const [startX,startZ]=plan.path[0];
  g.fillStyle="#a74931";
  g.beginPath();
  g.arc(startX+.5,startZ+.5,1.1,0,Math.PI*2);
  g.fill();
  const x=w/2-43,z=d/2-43;
  g.fillStyle="#f2f1e9";
  g.fillRect(x-3,z-5,6,11);
  label("北",x,z-2.3,"#294139",2.5);
  g.beginPath();
  g.moveTo(x,z-.4);
  g.lineTo(x-1.6,z+4.5);
  g.lineTo(x,z+3.4);
  g.lineTo(x+1.6,z+4.5);
  g.fill();
}

start();
