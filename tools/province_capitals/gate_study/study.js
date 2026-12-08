'use strict';
let gates, version='study';
let door;
function aim(mode){
  const shot=gates[select.value][version], sign=shot.facing==='north'?-1:1;
  const [x,y,z]=shot.point;
  if(mode==='road'){
    controls.target.set(x+.5,shot.door[1]+12,z+sign*4);
    camera.position.set(x-sign*6,shot.door[1]+2.2,z+sign*72/Math.min(1,camera.aspect));
    controls.update();
    return;
  }
  if(mode==='masonry'){
    // 镜头靠近门洞侧肩，仍可用鼠标和 WASD 环视墙面。
    controls.target.set(x+sign*(shot.span/2+2),shot.door[1]+4,z+sign*9);
    camera.position.copy(controls.target).add(new THREE.Vector3(sign*3,1,sign*7));
    controls.update();
    return;
  }
  const offsets={front:[.3,.23,1],inside:[-.51,.48,-1],wide:[.85,.92,.74]};
  const [dx,dy,dz]=offsets[mode];
  const dist=(mode==='wide'?83:64)/Math.min(1,camera.aspect);
  controls.target.set(x+.5,y+1,z+.5);
  camera.position.copy(controls.target).add(new THREE.Vector3(sign*dx*dist,dy*dist,sign*dz*dist));
  controls.update();
}
async function display(reset){
  const key=select.value;
  if(!gates[key][version])version='study';
  for(const b of nav.children){
    b.disabled=!gates[key][b.dataset.version];
    b.setAttribute('aria-pressed',String(b.dataset.version===version));
  }
  const shot=gates[key][version];
  if(!await loadSurface(key+'-'+version,shot))return;
  door?.dispose();
  door=createDoor(shot,version==='study');
  document.getElementById('shut').textContent='关门';
  document.getElementById('shut').disabled=false;
  if(reset)aim('front');
  renderer.render(scene,camera);
  document.title=gates[key].name+' · 城门改稿';
  statusText.textContent='';
}
async function study(){
  initializeViewer();
  await prepareDoors();
  document.getElementById('shut').onclick=event=>{
    door.toggle();
    event.currentTarget.textContent=door.closed?'开门':'关门';
  };
  gates=(await (await get('study.json')).json()).gates;
  for(const [key,row] of Object.entries(gates))select.add(new Option(row.name,key));
  if(Object.hasOwn(gates,location.hash.slice(1)))select.value=location.hash.slice(1);
  select.onchange=()=>{history.replaceState(null,'',location.pathname+location.search+'#'+select.value);display(true).catch(failed);};
  for(const b of nav.children)b.onclick=()=>{
    version=b.dataset.version;
    for(const other of nav.children)other.setAttribute('aria-pressed',String(other===b));
    display(false).catch(failed);
  };
  for(const id of ['front','inside','wide','masonry','road'])document.getElementById(id).onclick=()=>aim(id);
  await display(true);
}
study().catch(failed);
