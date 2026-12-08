'use strict';
const canvas = document.querySelector('canvas'), statusText = document.querySelector('#status');
const select = document.querySelector('select'), nav = document.querySelector('nav');
const scene = new THREE.Scene(), camera = new THREE.PerspectiveCamera(40, 1, .15, 4500);
let renderer, controls, model, manifest, revision = 0;
const vertex = `
attribute vec3 rowData, runData;
varying vec2 tileUV;
varying float tileID, shade;
void main(){
  float face=rowData.x, plane=rowData.y, row=rowData.z, start=runData.x, len=runData.y;
  float a=row+position.x, b=start+position.y*len;
  vec3 p;
  if(face<2.){p=vec3(plane,a,b);tileUV=vec2(b,a);}
  else if(face<4.){p=vec3(a,plane,b);tileUV=vec2(a,-b);}
  else{p=vec3(a,b,plane);tileUV=vec2(a,b);}
  shade=face<1.?0.77:face<2.?0.87:face<3.?0.58:face<4.?1.03:face<5.?0.79:0.93;
  tileID=runData.z;
  gl_Position=projectionMatrix*modelViewMatrix*vec4(p,1.);
}`;
const fragment = `
uniform sampler2D atlas, colors, mediumAtlas;
uniform float tilePixels;
uniform float cols;
varying vec2 tileUV;
varying float tileID, shade;
void main(){
  float id=floor(tileID+.5);
  vec2 origin=vec2(mod(id,cols),floor(id/cols));
  vec2 uv=vec2(fract(tileUV.x),1.-fract(tileUV.y));
  vec2 pixel=clamp(uv,.5/tilePixels,1.-.5/tilePixels);
  vec3 rgb=texture2D(atlas,(origin+pixel)/cols).rgb;
  float footprint=max(length(dFdx(tileUV)),length(dFdy(tileUV)));
  vec3 middle=texture2D(mediumAtlas,(origin+clamp(uv,.03125,.96875))/cols).rgb;
  rgb=mix(rgb,middle,smoothstep(1./tilePixels,.085,footprint));
  vec3 average=texture2D(colors,(origin+.5)/cols).rgb;
  gl_FragColor=vec4(mix(rgb,average,smoothstep(.12,.9,footprint))*shade,1.);
}`;

function resize() {
  renderer.setSize(innerWidth,innerHeight,false);
  camera.aspect=innerWidth/innerHeight;
  camera.updateProjectionMatrix();
  renderer.render(scene,camera);
}
function viewpoint(city, site) {
  const [w,h,d]=city.size;
  const point=site?site.point:[w/2,h*.25,d/2];
  controls.target.fromArray(point);
  const distance=site?47:Math.max(w,d)/Math.min(1,camera.aspect);
  const direction=site?(site.facing==='north'?[-.32,.39,-1]:[.32,.39,1]):[.64,.96,1.14];
  camera.position.copy(controls.target).addScaledVector(new THREE.Vector3(...direction),distance);
  controls.update();
}
function enableKeyboardMovement() {
  const bindings = new Set(['KeyW','KeyA','KeyS','KeyD']);
  const held = new Set();
  const offset = new THREE.Vector3();
  let frame = null, previous = 0;

  function move(now) {
    const elapsed = Math.min(Math.max(0, now - previous), 100) / 1000;
    previous = now;
    const forward = Number(held.has('KeyW')) - Number(held.has('KeyS'));
    const right = Number(held.has('KeyD')) - Number(held.has('KeyA'));
    if (!elapsed || (!forward && !right)) return;
    const angle = controls.getAzimuthalAngle();
    const sin = Math.sin(angle), cos = Math.cos(angle);
    const speed = Math.max(8, camera.position.distanceTo(controls.target) * .32);
    offset.set(right*cos - forward*sin, 0, -right*sin - forward*cos)
      .normalize().multiplyScalar(speed * elapsed);
    camera.position.add(offset);
    controls.target.add(offset);
    controls.update();
  }

  function tick() {
    move(performance.now());
    frame = requestAnimationFrame(tick);
  }
  function stop() {
    held.clear();
    cancelAnimationFrame(frame);
    frame = null;
  }
  canvas.addEventListener('keydown', event => {
    if (!bindings.has(event.code) || event.ctrlKey || event.metaKey || event.altKey || event.isComposing || !model) return;
    event.preventDefault();
    if (held.has(event.code)) return;
    const now = performance.now();
    if (frame === null) {
      previous = now;
      frame = requestAnimationFrame(tick);
    } else move(now);
    held.add(event.code);
  });
  canvas.addEventListener('keyup', event => {
    if (!held.has(event.code)) return;
    move(performance.now());
    held.delete(event.code);
    if (!held.size) stop();
  });
  canvas.addEventListener('blur', stop);
  window.addEventListener('blur', stop);
  document.addEventListener('visibilitychange', () => { if (document.hidden) stop(); });
}

async function get(path) {
  const response=await fetch(path);
  if(!response.ok) throw Error(path+' '+response.status);
  return response;
}
async function loadFittings(prefix){
  const [raw,map]=await Promise.all([
    get(prefix+'.parts.gz').then(r=>new Response(r.body.pipeThrough(new DecompressionStream('gzip'))).arrayBuffer()),
    new THREE.TextureLoader().loadAsync(prefix+'.parts.png')
  ]);
  map.flipY=false;map.minFilter=THREE.NearestFilter;map.magFilter=THREE.NearestFilter;
  const vertices=new Float32Array(raw),count=vertices.length/6;
  const colors=new Float32Array(count*3),index=[];
  for(let i=0;i<count;i++){
    colors.fill(vertices[i*6+5],i*3,i*3+3);
    if(i%4===0)index.push(i,i+1,i+2,i,i+2,i+3);
  }
  const geometry=new THREE.BufferGeometry(),buffer=new THREE.InterleavedBuffer(vertices,6);
  geometry.setAttribute('position',new THREE.InterleavedBufferAttribute(buffer,3,0));
  geometry.setAttribute('uv',new THREE.InterleavedBufferAttribute(buffer,2,3));
  geometry.setAttribute('color',new THREE.BufferAttribute(colors,3));
  geometry.setIndex(index);
  return new THREE.Mesh(geometry,new THREE.MeshBasicMaterial({map,vertexColors:true,alphaTest:.45,side:THREE.DoubleSide}));
}
function disposeFittings(mesh){
  if(mesh){mesh.geometry.dispose();mesh.material.map.dispose();mesh.material.dispose();}
}
async function loadSurface(region,city) {
  const active=++revision;
  statusText.textContent='正在载入方块…';
  const [data,atlas,colors,medium,parts]=await Promise.all([
    get(region+'.faces.gz').then(r=>new Response(r.body.pipeThrough(new DecompressionStream('gzip'))).arrayBuffer()),
    new THREE.TextureLoader().loadAsync(region+'.png'),
    new THREE.TextureLoader().loadAsync(region+'-colors.png'),
    city.tileSize>16?new THREE.TextureLoader().loadAsync(region+'-medium.png'):null,
    city.parts?loadFittings(region):null
  ]);
  if(active!==revision){atlas.dispose();colors.dispose();medium?.dispose();disposeFittings(parts);return;}
  colors.flipY=false;colors.minFilter=THREE.NearestFilter;colors.magFilter=THREE.NearestFilter;
  if(medium){medium.flipY=false;medium.minFilter=THREE.LinearFilter;medium.magFilter=THREE.LinearFilter;medium.generateMipmaps=false;}
  atlas.flipY=false;
  atlas.minFilter=THREE.LinearFilter;
  atlas.magFilter=THREE.NearestFilter;
  atlas.generateMipmaps=false;
  const rows=new Uint16Array(data);
  const buffer=new THREE.InstancedInterleavedBuffer(rows,6,1);
  const geometry=new THREE.InstancedBufferGeometry();
  geometry.setAttribute('position',new THREE.Float32BufferAttribute([0,0,0,1,0,0,1,1,0,0,1,0],3));
  geometry.setIndex([0,1,2,0,2,3]);
  geometry.setAttribute('rowData',new THREE.InterleavedBufferAttribute(buffer,3,0));
  geometry.setAttribute('runData',new THREE.InterleavedBufferAttribute(buffer,3,3));
  geometry.instanceCount=rows.length/6;
  const material=new THREE.ShaderMaterial({vertexShader:vertex,fragmentShader:fragment,side:THREE.DoubleSide,extensions:{derivatives:true},
    uniforms:{atlas:{value:atlas},mediumAtlas:{value:medium||atlas},tilePixels:{value:city.tileSize||16},colors:{value:colors},cols:{value:city.cols}}});
  if(model){disposeFittings(model.children[0]);const maps=model.material.uniforms;if(maps.mediumAtlas.value!==maps.atlas.value)maps.mediumAtlas.value.dispose();scene.remove(model);model.geometry.dispose();model.material.uniforms.atlas.value.dispose();model.material.uniforms.colors.value.dispose();model.material.dispose();}
  model=new THREE.Mesh(geometry,material);
  if(parts)model.add(parts);
  model.frustumCulled=false;scene.add(model);
  return true;
}
async function loadCity() {
  const region=select.value, city=manifest.cities[region];
  location.hash=region;
  if (!await loadSurface(region,city)) return;
  document.title=city.name+' · 游戏生成预览';
  document.querySelector('#info').textContent=city.size[0]+' × '+city.size[2]+' 格 · '+city.tiles+' 个建筑切片 · '+manifest.jar.replace(/^yuanxian-|\.jar$/g,'');
  nav.replaceChildren();
  [null,...city.sights].forEach(site=>{
    const button=document.createElement('button');
    button.textContent=site?site.name:'整城';
    button.setAttribute('aria-pressed',String(!site));
    button.onclick=()=>{for(const b of nav.children)b.setAttribute('aria-pressed',String(b===button));viewpoint(city,site);};
    nav.append(button);
  });
  viewpoint(city,null);renderer.render(scene,camera);statusText.textContent='';
}
function failed(e){statusText.textContent='预览加载失败：'+e.message;}
function initializeViewer() {
  renderer=new THREE.WebGLRenderer({canvas,antialias:true});
  renderer.setPixelRatio(Math.min(devicePixelRatio,1.7));
  scene.background=new THREE.Color(0xcbd8d4);
  controls=new THREE.OrbitControls(camera,canvas);
  controls.maxPolarAngle=Math.PI*.49;controls.minDistance=2;controls.maxDistance=2800;
  controls.addEventListener('change',()=>renderer.render(scene,camera));
  enableKeyboardMovement();
  addEventListener('resize',resize);resize();
}
async function start() {
  initializeViewer();
  manifest=await (await get('manifest.json')).json();
  for(const [key,c] of Object.entries(manifest.cities))select.add(new Option(c.name,key));
  const initial=location.hash.slice(1);
  if(Object.hasOwn(manifest.cities,initial))select.value=initial;
  select.onchange=()=>loadCity().catch(failed);
  await loadCity();
}
if (!canvas.hasAttribute('data-study')) start().catch(failed);
