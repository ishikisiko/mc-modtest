'use strict';
const T=THREE,$=s=>document.querySelector(s);
const NEAR=[[0,-1,0],[0,1,0],[0,0,-1],[0,0,1],[-1,0,0],[1,0,0]];
let xyz,uv,tag,renderer,scene,camera,controls,world,sun,materials={},active,version='new',light='game',trees=false,person=true;

async function unzip(text,Kind){
  const packed=Uint8Array.from(atob(text),c=>c.charCodeAt(0));
  return new Kind(await new Response(new Blob([packed]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
}

// 方块光按游戏规则逐格递减：整格挡光，细构件和水只减一级。
function glow(blocks,key,full){
  const level=new Map(),queue=[];
  let x0=99,y0=99,z0=99,x1=-99,y1=-99,z1=-99;
  for(const [x,y,z,m] of blocks){
    x0=Math.min(x0,x-3);y0=Math.min(y0,y);z0=Math.min(z0,z-3);x1=Math.max(x1,x+3);y1=Math.max(y1,y+3);z1=Math.max(z1,z+3);
    const g=DATA.glow?.[m]||0,k=key(x,y,z);
    if(g>(level.get(k)||0)){level.set(k,g);queue.push([x,y,z,g])}
  }
  for(let i=0;i<queue.length;i++){
    const [x,y,z,g]=queue[i];
    if(g<2||level.get(key(x,y,z))>g)continue;
    for(const [a,b,c] of NEAR){
      const u=x+a,v=y+b,w=z+c;
      if(u<x0||v<y0||w<z0||u>x1||v>y1||w>z1)continue;
      const k=key(u,v,w);
      if(full.has(k)||(level.get(k)||0)>=g-1)continue;
      level.set(k,g-1);queue.push([u,v,w,g-1]);
    }
  }
  return level;
}

function build(form){
  const blocks=form.blocks.filter(b=>(trees||b[4]!==2)&&(person||b[4]!==3));
  const full=new Set(),same=new Map(),wet=new Set(),key=(x,y,z)=>(x+64)+(y+64)*256+(z+64)*65536;
  for(const [x,y,z,m] of blocks){const k=key(x,y,z);same.set(k,m);if(DATA.full[m]===1)full.add(k);if(DATA.full[m]===2)wet.add(k)}
  const lit=glow(blocks,key,full);
  const out=[0,1].map(()=>({p:[],t:[],n:[],c:[],i:[]}));
  const a=new T.Vector3(),b=new T.Vector3(),c=new T.Vector3();
  for(const [x,y,z,m,land] of blocks){
    for(let f=DATA.offsets[m];f<DATA.offsets[m+1];f++){
      const cull=tag[f*2],clear=tag[f*2+1];
      if(cull>=0){
        const d=NEAR[cull],k=key(x+d[0],y+d[1],z+d[2]);
        if(full.has(k)||(DATA.full[m]===2?wet.has(k):clear&&same.get(k)===m))continue;
        if(land&&cull===0)continue;
      }
      const g=out[clear],v=f*12,base=g.p.length/3;
      const q=i=>[xyz[v+i*3]/512,xyz[v+i*3+1]/512,xyz[v+i*3+2]/512];
      const P=[q(0),q(1),q(2),q(3)];
      a.set(...P[1]).sub(b.set(...P[0]));c.set(...P[2]).sub(b);c.crossVectors(a,c);
      if(c.lengthSq()<1e-12){a.set(...P[2]).sub(b);c.set(...P[3]).sub(b);c.crossVectors(a,c)}
      const n=c.normalize();
      const face=Math.abs(n.y)*(n.y>0?1:.5)+Math.abs(n.z)*.8+Math.abs(n.x)*.6;
      const ax=Math.abs(n.x)>.5?0:Math.abs(n.y)>.5?1:2,u=(ax+1)%3,w=(ax+2)%3,s=n.getComponent(ax)>0?1:-1;
      for(let i=0;i<4;i++){
        g.p.push(P[i][0]+x,P[i][1]+y,P[i][2]+z);g.n.push(n.x,n.y,n.z);
        g.t.push(uv[f*8+i*2]/65535,uv[f*8+i*2+1]/65535);
        // 平滑光照只看周围的整格方块，和游戏一致。
        const at=[x,y,z],outer=s>0?P[i][ax]>.99:P[i][ax]<.01;
        if(outer)at[ax]+=s;
        const su=P[i][u]>.5?1:-1,sw=P[i][w]>.5?1:-1;
        const occ=(du,dw)=>{const o=[...at];o[u]+=du*su;o[w]+=dw*sw;return full.has(key(...o))?1:0};
        const e=Math.min(1,Math.abs(P[i][u]-.5)*2)*Math.min(1,Math.abs(P[i][w]-.5)*2);
        const s1=occ(1,0),s2=occ(0,1),dark=s1&&s2?3:s1+s2+occ(1,1);
        let sum=0,count=0;
        for(const [du,dw] of [[0,0],[1,0],[0,1],[1,1]]){
          const o=[...at];if(e){o[u]+=du*su;o[w]+=dw*sw}
          const k=key(...o);if(full.has(k)&&!DATA.glow?.[same.get(k)])continue;
          sum+=lit.get(k)||0;count++;
        }
        const own=DATA.glow?.[m]||0;
        g.c.push(face,1-.2*dark*e*(clear?0:1),Math.max(count?sum/count:0,own)/15);
      }
      g.i.push(base,base+1,base+2,base,base+2,base+3);
    }
  }
  const group=new T.Group();
  out.forEach((g,i)=>{
    if(!g.i.length)return;
    const geo=new T.BufferGeometry();
    geo.setAttribute('position',new T.Float32BufferAttribute(g.p,3));
    geo.setAttribute('normal',new T.Float32BufferAttribute(g.n,3));
    geo.setAttribute('uv',new T.Float32BufferAttribute(g.t,2));
    geo.setAttribute('shade',new T.Float32BufferAttribute(g.c,3));
    geo.setIndex(g.i);
    const mesh=new T.Mesh(geo,i?materials.clear:materials.solid);
    mesh.renderOrder=i;mesh.castShadow=!i;mesh.receiveShadow=true;
    group.add(mesh);
  });
  window.faceCount=(out[0].i.length+out[1].i.length)/6;
  return group;
}

function material(map,clear){
  const mat=new T.MeshLambertMaterial({map,alphaTest:clear?.02:.4,transparent:!!clear,depthWrite:!clear,side:clear?T.DoubleSide:T.FrontSide});
  mat.onBeforeCompile=s=>{
    s.uniforms.game={value:light==='sun'?0:1};s.uniforms.night={value:light==='night'?1:0};mat.userData.game=s.uniforms;
    s.vertexShader='attribute vec3 shade;varying vec3 vShade;\n'+s.vertexShader.replace('#include <begin_vertex>','#include <begin_vertex>\nvShade=shade;');
    s.fragmentShader='varying vec3 vShade;uniform float game;uniform float night;\n'+s.fragmentShader.replace('gl_FragColor = vec4( outgoingLight, diffuseColor.a );',
      'gl_FragColor=vec4(mix(outgoingLight*mix(1.,vShade.y,.6),diffuseColor.rgb*vShade.x*vShade.y*mix(vec3(1.),max(vec3(.25,.29,.43),vec3(1.06,.96,.80)*pow(vShade.z/(2.2-1.2*vShade.z),.85)),night),game),diffuseColor.a);');
  };
  return mat;
}

const pick=id=>(version!=='new'&&DATA[version][id])||DATA.forms.find(f=>f.id===id);
function show(id,reframe=true){
  active=id;
  const form=pick(id);
  if(world){scene.remove(world);world.traverse(o=>o.geometry&&o.geometry.dispose())}
  world=build(form);scene.add(world);
  $('#name').textContent=form.name;
  $('#meta').textContent=form.region+'　占地 '+form.size.join(' × ')+' 格'+(form.place?'　'+form.place:'');
  $('#note').textContent=form.note||'';
  const views=form.views||[];
  $('#views').hidden=!views.length;$('#views').replaceChildren(...(views.length?[['全景'],...views]:[]).map(v=>{
    const b=document.createElement('button');b.textContent=v[0];b.setAttribute('aria-pressed',v.length<2);
    b.onclick=()=>{for(const o of $('#views').children)o.setAttribute('aria-pressed',o===b);
      if(v.length<2)frame(form);else{camera.position.set(...v[1]);controls.target.set(...v[2]);controls.update()}draw()};
    return b}));
  for(const b of document.querySelectorAll('#list button'))b.setAttribute('aria-pressed',b.dataset.id===id);
  if(reframe)frame(form);
  draw();
}

function frame(form,yaw=form.frame?.[0]??.62,pitch=form.frame?.[1]??.5,near=form.frame?.[2]??1,lift=0){
  const own=form.blocks.filter(b=>!b[4]),top=Math.max(...own.map(b=>b[1]))+1,low=Math.min(0,...own.map(b=>b[1]));
  const box=[form.size[0],top-low,form.size[1]];
  const target=new T.Vector3(form.size[0]/2,low+box[1]*(.4+lift),form.size[1]/2);
  const r=Math.hypot(...box)*.5,dist=r/Math.sin(camera.fov*Math.PI/360)*1.02*near;
  const dir=new T.Vector3(Math.sin(yaw)*Math.cos(pitch),Math.sin(pitch),Math.cos(yaw)*Math.cos(pitch));
  camera.position.copy(target).addScaledVector(dir,dist);controls.target.copy(target);controls.update();
}

function draw(){renderer.render(scene,camera)}
function resize(){
  const m=$('main');renderer.setSize(m.clientWidth,m.clientHeight,false);
  camera.aspect=m.clientWidth/m.clientHeight;camera.updateProjectionMatrix();draw();
}
function choose(box,value){for(const b of box.children)b.setAttribute('aria-pressed',b.dataset.v===value)}
function setLight(v){
  light=v;choose($('#light'),v);
  scene.background.set(v==='night'?'#0c1220':'#a9c4d3');
  for(const m of Object.values(materials))if(m.userData.game){m.userData.game.game.value=v==='sun'?0:1;m.userData.game.night.value=v==='night'?1:0}
  draw();
}
function setVersion(v){const turned=version==='field'||v==='field';version=v;$('#trees').hidden=v!=='field';choose($('#version'),v);show(active,turned)}
function setTrees(v){trees=v;$('#trees button').setAttribute('aria-pressed',v);show(active,false)}
function setPerson(v){person=v;$('#person button').setAttribute('aria-pressed',v);show(active,false)}
window.preview={setTrees,setPerson,view:n=>[...$('#views').children].find(b=>b.textContent===n).click(),apply(k){show(k)},frame:(...a)=>{frame(pick(active),...a);draw()},setLight,setVersion,
  look(eye,target){camera.position.set(...eye);controls.target.set(...target);controls.update();draw()}};

(async()=>{
  [xyz,uv,tag]=await Promise.all([unzip(DATA.xyz,Int16Array),unzip(DATA.uv,Uint16Array),unzip(DATA.tag,Int8Array)]);
  DATA.scene={views:DATA.forms.map(f=>({key:f.id}))};
  renderer=new T.WebGLRenderer({antialias:true,preserveDrawingBuffer:true});
  renderer.setPixelRatio(Math.min(devicePixelRatio||1,2));
  renderer.shadowMap.enabled=true;renderer.shadowMap.type=T.PCFSoftShadowMap;
  $('main').append(renderer.domElement);
  scene=new T.Scene();scene.background=new T.Color('#a9c4d3');
  camera=new T.PerspectiveCamera(36,1.6,.1,300);
  controls=new T.OrbitControls(camera,renderer.domElement);controls.addEventListener('change',draw);
  scene.add(new T.HemisphereLight(0xdfe9f5,0x8f8678,.72));
  sun=new T.DirectionalLight(0xfff0d6,.78);sun.position.set(-13,30,27);sun.target.position.set(7,3,6);
  sun.castShadow=true;sun.shadow.mapSize.set(2048,2048);sun.shadow.bias=-.0006;sun.shadow.normalBias=.03;
  Object.assign(sun.shadow.camera,{left:-19,right:19,top:21,bottom:-19,near:1,far:90});
  scene.add(sun,sun.target);
  const image=new Image();image.src='data:image/png;base64,'+DATA.atlas;await image.decode();
  const map=new T.Texture(image);map.flipY=false;map.magFilter=map.minFilter=T.NearestFilter;map.generateMipmaps=false;map.needsUpdate=true;
  materials={solid:material(map,0),clear:material(map,1)};
  const groups=new Map();
  for(const f of DATA.forms){
    if(!groups.has(f.region)){const h=document.createElement('h2');h.textContent=f.region;const d=document.createElement('div');d.append(h);groups.set(f.region,d);$('#list').append(d)}
    const b=document.createElement('button');b.textContent=f.name;b.dataset.id=f.id;b.onclick=()=>show(f.id);groups.get(f.region).append(b);
  }
  for(const b of [...$('#version').children])if(b.dataset.v!=='new'&&!Object.keys(DATA[b.dataset.v]).length)b.remove();
  if($('#version').children.length<2)$('#version').remove();
  for(const b of $('#light').children)b.onclick=()=>setLight(b.dataset.v);
  for(const b of $('#version')?.children||[])b.onclick=()=>setVersion(b.dataset.v);
  $('#trees button').onclick=()=>setTrees(!trees);
  $('#person').hidden=!DATA.forms.some(f=>f.note);$('#person button').onclick=()=>setPerson(!person);
  if(DATA.title){$('#title').textContent=document.title=DATA.title}
  addEventListener('resize',resize);
  const wanted=location.hash.slice(1);
  resize();show(DATA.forms.some(f=>f.id===wanted)?wanted:DATA.forms[0].id);
  window.__ready=true;
})();
