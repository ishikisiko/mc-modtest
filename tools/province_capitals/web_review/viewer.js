'use strict';
const canvas = document.querySelector('canvas'), statusText = document.querySelector('#status');
const select = document.querySelector('select'), nav = document.querySelector('nav');
const localFiles = document.querySelector('#local-files');
const assets = localFiles && JSON.parse(localFiles.textContent);
const assetUrl = path => assets ? assets[path] : path;
const scene = new THREE.Scene(), camera = new THREE.PerspectiveCamera(40, 1, .15, 4500);
let renderer, controls, model, manifest, surfaceRequest;
// 与 StreetModel 相同的六个外法向和逆时针角点。角点低三位依次选择 X、Y、Z 上界。
const corners = [[0,4,6,2],[5,1,3,7],[0,1,5,4],[6,7,3,2],[1,0,2,3],[4,5,7,6]];
const vertex = `
attribute float tileFace;
varying vec2 tileUV;
varying float tileID, shade;
#ifdef STREET
  attribute vec2 localUV;
#endif
void main(){
  float face=mod(tileFace,8.);
  tileID=floor(tileFace/8.);
  #ifdef STREET
    vec2 uv=localUV/(64.*255.);
    if(face==1. || face==4.)uv.x=1.-uv.x;
    vec2 origin=vec2(mod(tileID,16.),floor(tileID/16.))*40.;
    tileUV=(origin+4.+vec2(uv.x,1.-uv.y)*32.)/640.;
  #else
    if(face<2.)tileUV=position.zy;
    else if(face<4.)tileUV=vec2(position.x,-position.z);
    else tileUV=position.xy;
  #endif
  shade=face<1.?0.77:face<2.?0.87:face<3.?0.58:face<4.?1.03:face<5.?0.79:0.93;
  gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);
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

let preset, pendingFrame, drawFence;

// 慢设备上保留最新机位和门扇位置，上一帧未完成时不积压整城绘制。
function drawScene() {
  if(pendingFrame)return;
  const gl=renderer.getContext();
  if(gl.isContextLost())return;
  if(drawFence){
    if(gl.clientWaitSync(drawFence,0,0)===gl.TIMEOUT_EXPIRED){
      pendingFrame=requestAnimationFrame(()=>{
        pendingFrame=null;
        drawScene();
      });
      return;
    }
    gl.deleteSync(drawFence);
  }
  renderer.render(scene,camera);
  if(gl.fenceSync){
    drawFence=gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE,0);
    gl.flush();
  }
}

function resize(draw=true) {
  const {clientWidth:width,clientHeight:height}=canvas;
  if(!width || !height)return;
  const scale=renderer.getPixelRatio();
  if(canvas.width!==Math.floor(width*scale) || canvas.height!==Math.floor(height*scale)){
    renderer.setSize(width,height,false);
  }
  camera.aspect=width/height;
  camera.updateProjectionMatrix();
  if(!draw)return;
  if(preset)viewpoint(preset.city,preset.site);
  else drawScene();
}

function wholeCityOffset(direction) {
  // 从八个角点求透视投影的上下界和左右界，给近处的城墙也留出边距。
  const bounds=model.userData.bounds;
  const size=bounds.getSize(new THREE.Vector3());
  const center=bounds.getCenter(new THREE.Vector3());
  const sideView=(size.z>size.x)===(camera.aspect>1);
  canvas.classList.toggle('side-view',sideView && camera.aspect>1);
  const front=new THREE.Vector3(...(direction || (sideView?[1.14,1.38,.55]:[.6,1.18,1.14]))).normalize();
  const right=new THREE.Vector3().crossVectors(camera.up,front).normalize();
  const up=new THREE.Vector3().crossVectors(front,right);
  const points=[];
  for(const x of [bounds.min.x,bounds.max.x]){
    for(const y of [bounds.min.y,bounds.max.y]){
      for(const z of [bounds.min.z,bounds.max.z])points.push(new THREE.Vector3(x,y,z).sub(center));
    }
  }
  controls.target.copy(center);
  function fit(axis,slope) {
    const farEdge=sign=>Math.max(...points.map(p=>p.dot(front)+sign*p.dot(axis)/slope));
    const lo=farEdge(-1),hi=farEdge(1);
    controls.target.addScaledVector(axis,(hi-lo)*slope/2);
    return (lo+hi)/2;
  }
  const slope=Math.tan(camera.fov*Math.PI/360)*.91;
  return front.multiplyScalar(Math.max(fit(right,slope*camera.aspect),fit(up,slope)));
}

function viewpoint(city,site) {
  preset={city,site};
  camera.fov=site?.fov || 40;
  let offset;
  if(site){
    canvas.classList.remove('side-view');
    controls.target.fromArray(site.point);
    offset=new THREE.Vector3(...site.offset);
    // 窄屏扩大视野，保持机位，避免后退进屋檐和山壁。
    if(camera.aspect<1.15){
      const slope=Math.tan(camera.fov*Math.PI/360)*1.15/camera.aspect;
      camera.fov=Math.min(110,Math.atan(slope)*360/Math.PI);
    }
  }else offset=wholeCityOffset(city.front);
  controls.maxDistance=Math.max(2800,offset.length()*1.4);
  camera.far=controls.maxDistance+Math.hypot(...city.size);
  camera.updateProjectionMatrix();
  camera.position.copy(controls.target).add(offset);
  if(!controls.update())drawScene();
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
    preset=null;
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

async function get(path,signal) {
  const response=await fetch(assetUrl(path),{signal});
  if(!response.ok) throw Error(path+' '+response.status);
  return response;
}

async function unpack(path,signal) {
  const response=await get(path,signal);
  const stream=response.body.pipeThrough(new DecompressionStream('gzip'));
  return new Response(stream).arrayBuffer();
}

// 每批的顶点数不超过 16 位索引范围。同一材质共用索引，避免为每个小面发起实例绘制。
const quadsPerBatch = 16383;
const quadIndex = new Uint16Array(quadsPerBatch * 6);
for (let i = 0; i < quadsPerBatch; i++) {
  const v = i * 4;
  quadIndex.set([v, v+1, v+2, v, v+2, v+3], i * 6);
}

function batchQuads(vertices, material, layout, batchSize = quadsPerBatch) {
  const group = new THREE.Group();
  const index = new THREE.BufferAttribute(quadIndex, 1);
  const stride = Object.values(layout).reduce((sum, size) => sum + size, 0);
  const step = batchSize * 4 * stride;
  for (let first = 0; first < vertices.length; first += step) {
    const data = new THREE.InterleavedBuffer(vertices.subarray(first, first + step), stride);
    const geometry = new THREE.BufferGeometry();
    let offset = 0;
    for (const [name, size] of Object.entries(layout)) {
      geometry.setAttribute(name, new THREE.InterleavedBufferAttribute(data, size, offset));
      offset += size;
    }
    geometry.setIndex(index);
    geometry.setDrawRange(0, data.count / 4 * 6);
    group.add(new THREE.Mesh(geometry, material));
  }
  return group;
}

const detailFragment = `
uniform sampler2D atlas;
#ifdef FITTINGS
  uniform sampler2D colors;
  uniform float cols;
  varying vec2 tileCenter;
#endif
varying vec2 tileUV;
varying float shade;
void main(){
  #ifdef FITTINGS
    // 多重采样时边缘像素的中心可能落到相邻图块。以顶点所属的图块限制采样范围。
    vec2 delta=clamp((tileUV-tileCenter)*cols,vec2(-.498),vec2(.498));
    vec4 color=texture2D(atlas,tileCenter+delta/cols);
    // 远处换成贴图的平均色，瓦垄和木纹不会闪成噪点。
    vec4 average=texture2D(colors,tileCenter);
    float footprint=max(length(dFdx(tileUV)),length(dFdy(tileUV)))*cols;
    float far=smoothstep(.06,.6,footprint);
    if(mix(color.a,average.a,far)<.45)discard;
    color.rgb=mix(color.a<.45?average.rgb:color.rgb,average.rgb,far);
  #else
    vec4 color=texture2D(atlas,tileUV);
    if(color.a<.45)discard;
  #endif
  gl_FragColor=vec4(color.rgb*shade,1.);
}`;

function buildDetails(vertices, atlas, uniforms = {}, defines = {}) {
  for (const texture of [atlas, uniforms.colors?.value]) {
    if (!texture) continue;
    texture.flipY = false;
    texture.minFilter = THREE.NearestFilter;
    texture.magFilter = THREE.NearestFilter;
    texture.generateMipmaps = false;
  }
  const material = new THREE.ShaderMaterial({
    vertexShader: `
      attribute float light;
      #ifdef FITTINGS
        uniform float cols;
        varying vec2 tileCenter;
      #endif
      varying vec2 tileUV;
      varying float shade;
      void main(){
        tileUV=uv;
        #ifdef FITTINGS
          tileCenter=(floor(uv*cols)+.5)/cols;
        #endif
        shade=light;
        gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);
      }`,
    fragmentShader: detailFragment,
    side: THREE.DoubleSide,
    defines,
    uniforms: {atlas: {value: atlas}, ...uniforms}
  });
  return batchQuads(vertices, material, {position: 3, uv: 2, light: 1});
}

// 模型表里每个状态只有一份，按摆放表逐格平移。遮挡标记的六位依次为西、东、下、上、北、南。
function buildFittings(raw, atlas, colors, cols) {
  const [faces, states, cells] = new Uint32Array(raw, 0, 3);
  const shapes = new Float32Array(raw, 12, faces * 24);
  const first = new Uint32Array(raw, 12 + shapes.byteLength, states + 1);
  const start = 12 + shapes.byteLength + first.byteLength;
  const placed = new Uint16Array(raw, start, cells * 5);
  const sides = new Uint8Array(raw, start + placed.byteLength, faces);
  const visible = (face, mask) => !(mask >> sides[face] & 1);
  let count = 0;
  for (let i = 0; i < placed.length; i += 5) {
    for (let face = first[placed[i + 3]]; face < first[placed[i + 3] + 1]; face++) count += visible(face, placed[i + 4]);
  }
  const vertices = new Float32Array(count * 24);
  let offset = 0;
  for (let i = 0; i < placed.length; i += 5) {
    for (let face = first[placed[i + 3]]; face < first[placed[i + 3] + 1]; face++) {
      if (!visible(face, placed[i + 4])) continue;
      vertices.set(shapes.subarray(face * 24, face * 24 + 24), offset);
      for (let corner = 0; corner < 24; corner += 6) {
        vertices[offset + corner] += placed[i];
        vertices[offset + corner + 1] += placed[i + 1];
        vertices[offset + corner + 2] += placed[i + 2];
      }
      offset += 24;
    }
  }
  const group = buildDetails(vertices, atlas, {colors: {value: colors}, cols: {value: cols}}, {FITTINGS: 1});
  // 整城构件有一两百兆，传到显卡后不再保留内存里的副本。范围先算好，后面选景还要用。
  for (const mesh of group.children) {
    mesh.geometry.computeBoundingSphere();
    mesh.geometry.computeBoundingBox();
    mesh.geometry.getAttribute('position').data.onUpload(function () { this.array = new Float32Array(0); });
  }
  return group;
}

function buildStreet(raw, atlas, street) {
  atlas.flipY = false;
  atlas.magFilter = THREE.NearestFilter;
  const boxes = new Uint16Array(raw, 0, street.boxes * 14);
  let faces = 0;
  for (let i = 3; i < boxes.length; i += 14) {
    for (let mask = boxes[i] >> 10; mask; mask >>= 1) faces += mask & 1;
  }
  const vertices = new Uint16Array(faces * 4 * 6);
  let offset = 0;
  for (let i = 0; i < boxes.length; i += 14) {
    const flags = boxes[i + 3];
    for (let face = 0; face < 6; face++) {
      if (!(flags & (1024 << face))) continue;
      const letter = (flags & 512) && face !== 2 && face !== 3;
      for (const corner of corners[face]) {
        const highX = corner & 1, highY = (corner >> 1) & 1, highZ = corner >> 2;
        const x = boxes[i + 4 + 3 * highX];
        const y = boxes[i + 5 + 3 * highY];
        const z = boxes[i + 6 + 3 * highZ];
        vertices[offset++] = boxes[i] * 64 + x;
        vertices[offset++] = boxes[i + 1] * 64 + y;
        vertices[offset++] = boxes[i + 2] * 64 + z;
        vertices[offset++] = (flags & 511) * 8 + face;
        // 局部格距为 1/64，跨格招牌的字面坐标为 1/255，用同一分母保留两种精度。
        if (letter) {
          vertices[offset++] = boxes[i + 10 + (face < 2 ? highZ : highX)] * 64;
          vertices[offset++] = boxes[i + 12 + highY] * 64;
        } else {
          vertices[offset++] = (face < 2 ? z : x) * 255;
          vertices[offset++] = (face === 2 ? z : face === 3 ? 64 - z : y) * 255;
        }
      }
    }
  }
  const material = new THREE.ShaderMaterial({
    defines: {STREET: 1}, vertexShader: vertex, fragmentShader: detailFragment,
    uniforms: {atlas: {value: atlas}}
  });
  const layout = {position: 3, tileFace: 1, localUV: 2};
  const group = batchQuads(vertices, material, layout, 4096);
  if (street.slantedQuads) {
    // 直角构件之后是高精度斜面顶点，两者共用同一张游戏图集。
    const slants = new Float32Array(raw, boxes.byteLength);
    group.add(batchQuads(slants, material, layout, 4096));
  }
  group.scale.setScalar(1 / 64);
  return group;
}

function buildSurface(data,atlas,colors,medium,city) {
  colors.flipY=false;colors.minFilter=THREE.NearestFilter;colors.magFilter=THREE.NearestFilter;
  if(medium){medium.flipY=false;medium.minFilter=THREE.LinearFilter;medium.magFilter=THREE.LinearFilter;medium.generateMipmaps=false;}
  atlas.flipY=false;
  atlas.minFilter=THREE.LinearFilter;
  atlas.magFilter=THREE.NearestFilter;
  atlas.generateMipmaps=false;
  const rows = new Uint16Array(data);
  const vertices = new Uint16Array(rows.length / 6 * 4 * 4);
  let offset = 0;
  for (let i = 0; i < rows.length; i += 6) {
    const face = rows[i], plane = rows[i+1], row = rows[i+2], start = rows[i+3], len = rows[i+4];
    // visible_runs 在同一平面沿第二轴合并。这里展开四个角，贴图仍按每格重复。
    for (const corner of corners[face]) {
      const highX = corner & 1, highY = (corner >> 1) & 1, highZ = corner >> 2;
      vertices[offset++] = face < 2 ? plane : row + highX;
      if (face < 2) vertices[offset++] = row + highY;
      else if (face < 4) vertices[offset++] = plane;
      else vertices[offset++] = start + len * highY;
      vertices[offset++] = face < 4 ? start + len * highZ : plane;
      vertices[offset++] = rows[i+5] * 8 + face;
    }
  }
  const material = new THREE.ShaderMaterial({
    vertexShader: vertex, fragmentShader: fragment, extensions: {derivatives: true},
    uniforms: {
      atlas: {value: atlas}, mediumAtlas: {value: medium || atlas}, tilePixels: {value: city.tileSize || 16},
      colors: {value: colors}, cols: {value: city.cols}
    }
  });
  return batchQuads(vertices, material, {position: 3, tileFace: 1});
}

async function loadSurface(prefix,city) {
  surfaceRequest?.abort();
  surfaceRequest=new AbortController();
  const {signal}=surfaceRequest;
  statusText.textContent=city.name?'正在载入'+city.name+'…':'正在载入方块…';
  const image=suffix=>new THREE.TextureLoader().loadAsync(assetUrl(prefix+suffix));
  const files=await Promise.allSettled([
    unpack(prefix+'.faces.gz',signal),image('.png'),image('-colors.png'),
    city.tileSize>16?image('-medium.png'):null,
    city.parts?unpack(prefix+'.parts.gz',signal):null,city.parts?image('.parts.png'):null,
    city.fittings?unpack(prefix+'.fittings.gz',signal):null,city.fittings?image('.fittings.png'):null,
    city.fittings?image('.fittings-colors.png'):null,
    city.street?unpack(prefix+'.street.gz',signal):null,city.street?image('.street.png'):null
  ]);
  const values=files.map(file=>file.value);
  const textures=values.filter(value=>value?.isTexture);
  const error=files.find(file=>file.status==='rejected');
  if(signal.aborted || error){
    for(const texture of textures)texture.dispose();
    if(signal.aborted)return false;
    throw error.reason;
  }
  const [data,atlas,colors,medium,parts,partMap,fittings,fittingMap,fittingColors,street,streetMap]=values;
  if(street && street.byteLength!==city.street.boxes*28 + (city.street.slantedQuads || 0)*4*6*4){
    for(const texture of textures)texture.dispose();
    throw new Error('街坊模型与城镇数据不符');
  }
  const next=buildSurface(data,atlas,colors,medium,city);
  next.userData.textures=textures;
  if(parts)next.add(buildDetails(new Float32Array(parts),partMap));
  if(fittings)next.add(buildFittings(fittings,fittingMap,fittingColors,city.fittings.cols));
  if(street)next.add(buildStreet(street,streetMap,city.street));
  next.userData.bounds=new THREE.Box3().setFromObject(next);
  if(model){
    scene.remove(model);
    const materials=new Set();
    model.traverse(part=>{
      if(!part.isMesh)return;
      part.geometry.dispose();
      materials.add(part.material);
    });
    for(const material of materials)material.dispose();
    for(const texture of model.userData.textures)texture.dispose();
  }
  model=next;
  scene.add(model);
  return true;
}

async function loadCity() {
  const region=select.value, city=manifest.cities[region];
  location.hash=region;
  if (!await loadSurface(region,city)) return;
  document.title=city.name+(localFiles?' · 本地改稿':' · 游戏生成预览');
  document.querySelector('#info').textContent=city.review ||
    city.size[0]+' × '+city.size[2]+' 格 · '+city.tiles+' 个建筑切片 · '+manifest.jar.replace(/^yuanxian-|\.jar$/g,'');
  nav.replaceChildren();
  const initial=city.sights.find(site=>site.key===city.initialSite) || null;
  [null,...city.sights].forEach(site=>{
    const button=document.createElement('button');
    button.textContent=site?site.name:'整城';
    button.setAttribute('aria-pressed',String(site===initial));
    button.onclick=()=>{for(const b of nav.children)b.setAttribute('aria-pressed',String(b===button));viewpoint(city,site);};
    nav.append(button);
  });
  viewpoint(city,initial);statusText.textContent='';
}
function failed(e){statusText.textContent='预览加载失败：'+e.message;}
function initializeViewer() {
  renderer=new THREE.WebGLRenderer({canvas,antialias:true});
  renderer.setPixelRatio(Math.min(devicePixelRatio,1.7));
  scene.background=new THREE.Color(0xcbd8d4);
  controls=new THREE.OrbitControls(camera,canvas);
  controls.maxPolarAngle=Math.PI*.49;controls.minDistance=2;controls.maxDistance=2800;
  controls.addEventListener('start',()=>{preset=null;});
  controls.addEventListener('change',drawScene);
  canvas.addEventListener('webglcontextrestored',()=>{drawFence=null;drawScene();});
  enableKeyboardMovement();
  addEventListener('resize',resize);resize();
}
async function start() {
  initializeViewer();
  manifest=await (await get('manifest.json')).json();
  if(localFiles){
    select.hidden=true;
    document.querySelector('h1').textContent=manifest.title;
    document.querySelector('details small').textContent=manifest.scope;
  }
  for(const [key,c] of Object.entries(manifest.cities))select.add(new Option(c.name,key));
  const initial=location.hash.slice(1);
  if(Object.hasOwn(manifest.cities,initial))select.value=initial;
  select.onchange=()=>loadCity().catch(failed);
  await loadCity();
}
if (!canvas.hasAttribute('data-study')) start().catch(failed);
