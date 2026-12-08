'use strict';
let gates, version='study';
const leaves=new THREE.Group();
const doorMaterials={};
let travel=0, closed=false, animation=null, span=0;
function positionLeaves(){
  for(const leaf of leaves.children)leaf.position.x=leaf.userData.side*(span/4+(span/2+.3)*(1-travel));
  renderer.render(scene,camera);
}
function installLeaves(shot){
  for(const group of [...leaves.children]){
    group.traverse(m=>{if(m.geometry)m.geometry.dispose();});
    leaves.remove(group);
  }
  leaves.position.fromArray(shot.door);
  leaves.rotation.y=shot.facing==='north'?Math.PI:0;
  span=shot.span;
  const half=span/2,h=shot.height;
  for(const side of [-1,1]){
    const leaf=new THREE.Group();leaf.userData.side=side;leaves.add(leaf);
    const box=(mat,x,y,z,w,height,d)=>{
      const mesh=new THREE.Mesh(new THREE.BoxGeometry(w,height,d),doorMaterials[mat]);
      mesh.position.set(x,y+height/2,z);leaf.add(mesh);
    };
    const n=Math.ceil(half),pitch=half/n;
    for(let i=0;i<n;i++)box('plank',(i+.5-n/2)*pitch,0,0,pitch-.018,h,.53);
    const study=version==='study';
    for(const y of (study?[1.2,6.8]:[1,4,8])){
      box('iron',0,y,0,half+.04,study?.23:.34,.65);
      for(let i=0;i<n;i++)box('iron',(i+.5-n/2)*pitch,y+.04,0,.13,.14,.76);
    }
    box('iron',-side*(half/2-.12),0,0,study?.14:.22,h,.68);
    if(study){
      // 中缝两半合成一枚八角门钉盘，分扇后随各自门叶收入石槽。
      for(const [dy,width] of [[0,.33],[.21,.55],[.53,.33]])
        box('iron',-side*(half/2-width/2),3.9+dy,0,width,.24,.78);
    }
  }
  if(!leaves.parent)scene.add(leaves);
  positionLeaves();
}
function toggleDoor(){
  closed=!closed;
  document.getElementById('shut').textContent=closed?'开门':'关门';
  if(animation!==null)cancelAnimationFrame(animation);
  let prev=performance.now();
  function tick(now){
    travel=Math.min(1,Math.max(0,travel+(closed?1:-1)*(now-prev)/2100));prev=now;
    positionLeaves();
    animation=travel===(closed?1:0)?null:requestAnimationFrame(tick);
  }
  animation=requestAnimationFrame(tick);
}
function aim(mode){
  const shot=gates[select.value][version], sign=shot.facing==='north'?-1:1;
  const [x,y,z]=shot.point;
  const offsets={front:[.3,.23,1],inside:[-.51,.48,-1],wide:[.85,.92,.74]};
  const [dx,dy,dz]=offsets[mode];
  const dist=(mode==='wide'?83:64)/Math.min(1,camera.aspect);
  controls.target.set(x+.5,y+1,z+.5);
  camera.position.copy(controls.target).add(new THREE.Vector3(sign*dx*dist,dy*dist,sign*dz*dist));
  controls.update();
}
async function display(reset){
  const key=select.value, shot=gates[key][version];
  if(!await loadSurface(key+'-'+version,shot))return;
  installLeaves(shot);
  document.getElementById('shut').disabled=false;
  if(reset)aim('front');
  renderer.render(scene,camera);
  document.title=gates[key].name+' · 城门改稿';
  statusText.textContent='';
}
async function study(){
  initializeViewer();
  for(const id of ['iron','plank']){
    const map=await new THREE.TextureLoader().loadAsync(id+'.png');
    map.magFilter=THREE.NearestFilter;
    doorMaterials[id]=new THREE.MeshLambertMaterial({map});
  }
  scene.add(new THREE.AmbientLight(0xffffff,.75));
  const light=new THREE.DirectionalLight(0xfff3db,.5);light.position.set(-4,10,7);scene.add(light);
  document.getElementById('shut').onclick=toggleDoor;
  gates=(await (await get('study.json')).json()).gates;
  for(const [key,row] of Object.entries(gates))select.add(new Option(row.name,key));
  if(Object.hasOwn(gates,location.hash.slice(1)))select.value=location.hash.slice(1);
  select.onchange=()=>{history.replaceState(null,'','#'+select.value);display(true).catch(failed);};
  for(const b of nav.children)b.onclick=()=>{
    version=b.dataset.version;
    for(const other of nav.children)other.setAttribute('aria-pressed',String(other===b));
    display(false).catch(failed);
  };
  for(const id of ['front','inside','wide'])document.getElementById(id).onclick=()=>aim(id);
  await display(true);
}
study().catch(failed);
