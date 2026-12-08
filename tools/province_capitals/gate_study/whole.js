'use strict';

const edition=document.querySelector('#version'), shut=document.querySelector('#shut');
let cities, regionShown, cityShown, siteIndex=-1, doors=[];

function updateShutter(){
  const door=doors[siteIndex];
  shut.hidden=!door;
  if(door)shut.textContent=door.closed?'开门':'关门';
}

function focusSite(index){
  siteIndex=index;
  const site=cityShown.sights[index];
  if(site?.facing){
    const sign=site.facing==='north'?-1:1;
    controls.target.fromArray(site.point);
    controls.target.y+=12;
    camera.position.copy(controls.target).addScaledVector(new THREE.Vector3(sign*.31,.27,sign),67/Math.min(1,camera.aspect));
    controls.update();
  }else if(site?.offset){
    controls.target.fromArray(site.point);
    camera.position.copy(controls.target).addScaledVector(new THREE.Vector3(...site.offset),1/Math.min(1,camera.aspect));
    controls.update();
  }else viewpoint(cityShown,site);
  for(const [i,button] of Array.from(nav.children).entries())button.setAttribute('aria-pressed',String(i===index+1));
  updateShutter();
}

async function displayCity(){
  const region=select.value, version=edition.value, city=cities[region][version];
  if(!await loadSurface(version+'/'+region,city))return;
  for(const door of doors)door.dispose();
  doors=city.gates.map(g=>{
    const [x,y,z]=g.door;
    return createDoor({...g,door:[x+.5,y,z+.5]},version==='study');
  });
  const changedRegion=region!==regionShown;
  const previous=cityShown?.sights[siteIndex]?.name;
  cityShown=city;
  regionShown=region;
  nav.replaceChildren();
  for(const [i,name] of ['整城',...city.sights.map(s=>s.name)].entries()){
    const button=document.createElement('button');
    button.textContent=name;
    button.onclick=()=>focusSite(i-1);
    nav.append(button);
  }
  if(changedRegion){
    const key=new URLSearchParams(location.search).get('site');
    focusSite(city.sights.findIndex(site=>site.key===key));
  }
  else {
    siteIndex=city.sights.findIndex(site=>site.name===previous);
    nav.children[siteIndex+1].setAttribute('aria-pressed','true');
  }
  history.replaceState(null,'',location.pathname+location.search+'#'+region);
  updateShutter();
  document.title=city.name+' · 整城预览';
  document.querySelector('#info').textContent=city.size[0]+' × '+city.size[2]+' 格';
  renderer.render(scene,camera);
  statusText.textContent='';
}

async function startWholeCity(){
  initializeViewer();
  await prepareDoors();
  cities=await (await get('cities.json')).json();
  for(const [region,versions] of Object.entries(cities))select.add(new Option(versions.study.name,region));
  const region=location.hash.slice(1);
  if(Object.hasOwn(cities,region))select.value=region;
  select.onchange=edition.onchange=()=>displayCity().catch(failed);
  shut.onclick=()=>{doors[siteIndex].toggle();updateShutter();};
  await displayCity();
}
startWholeCity().catch(failed);
