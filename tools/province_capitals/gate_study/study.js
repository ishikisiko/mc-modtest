'use strict';
let gates, version=new URLSearchParams(location.search).get('version')==='study'?'study':'current';
let door, angle='front';
function aim(mode){
  angle=mode;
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
  document.getElementById('shut').disabled=true;
  if(!gates[key][version])version='current';
  for(const b of nav.children){
    b.hidden=!gates[key][b.dataset.version];
    b.setAttribute('aria-pressed',String(b.dataset.version===version));
  }
  const shot=gates[key][version];
  if(!await loadSurface(key+'-'+version,shot))return;
  door?.dispose();
  door=createDoor(shot,version==='study');
  document.getElementById('shut').textContent='关门';
  document.getElementById('shut').disabled=false;
  if(reset)aim(angle);
  drawScene();
  const url=new URL(location.href);
  url.hash=key;
  if(version==='study')url.searchParams.set('version','study');
  else url.searchParams.delete('version');
  history.replaceState(null,'',url);
  document.title=select.selectedOptions[0].text+' · 城门近景';
  statusText.textContent='';
}
async function study(){
  initializeViewer();
  // 整城镜头只允许俯视；来路机位在门槛上方 2.2 格，需要能抬头看门楼。
  controls.maxPolarAngle=Math.PI*.56;
  await prepareDoors();
  document.getElementById('shut').onclick=event=>{
    door.toggle();
    event.currentTarget.textContent=door.closed?'开门':'关门';
  };
  const meta=await (await get('study.json')).json();
  gates=meta.gates;
  nav.querySelector('[data-version="current"]').textContent='游戏 '+meta.jar.replace(/^yuanxian-|\.jar$/g,'');
  for(const [key,row] of Object.entries(gates))select.add(new Option(row.region+' · '+row.name,key));
  function openLinkedGate(){
    const id=location.hash.slice(1);
    select.value=Object.hasOwn(gates,id)?id:select.options[0].value;
    return display(true);
  }
  window.addEventListener('hashchange',()=>openLinkedGate().catch(failed));
  select.onchange=()=>display(true).catch(failed);
  for(const b of nav.children)b.onclick=()=>{
    version=b.dataset.version;
    display(false).catch(failed);
  };
  for(const id of ['front','inside','wide','masonry','road'])document.getElementById(id).onclick=()=>aim(id);
  await openLinkedGate();
}
study().catch(failed);
