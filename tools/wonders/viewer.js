'use strict';
const $=s=>document.querySelector(s),T=THREE;
const LAND=256,ROOF=512,PEOPLE=1024,CLOUD=2048;
const palettes=DATA.palette;
const matIndex=Object.fromEntries(palettes.slice(1).map((p,i)=>[p[0],i+1]));
const waterSet=new Set(['water','deepwater','foam','stream','pond','aqua'].map(k=>matIndex[k]));
const glyphSet=new Set(palettes.map((p,i)=>p&&p[0].startsWith('glyph_')?i:0).filter(Boolean));
const glossSet=new Set(['gilt','jade','jade2','jade3','bronze','copper','brass','patina','tile','glaze','edge'].map(k=>matIndex[k]));
const clamp=(x,a,b)=>Math.max(a,Math.min(x,b));
const NEAR=.12,FAR=1500;

async function unzip(text,binary=false){
  const packed=Uint8Array.from(atob(text),c=>c.charCodeAt(0));
  const bytes=new Response(new Blob([packed]).stream().pipeThrough(new DecompressionStream('gzip')));
  return binary?new Uint16Array(await bytes.arrayBuffer()):bytes.text();
}

async function createAtlas(){
  const samples={};
  const sheet=document.createElement('canvas');
  sheet.width=sheet.height=1024;
  const ctx=sheet.getContext('2d',{willReadFrequently:true});
  ctx.imageSmoothingEnabled=false;
  for(const [name,source] of Object.entries(DATA.textures)){
    const image=new Image();image.src=source;await image.decode();
    ctx.clearRect(0,0,32,32);ctx.drawImage(image,0,0,32,32);
    const px=ctx.getImageData(0,0,32,32).data;
    const values=new Float32Array(1024);
    let sum=0;
    for(let j=0;j<1024;j++){values[j]=.25*px[j*4]+.6*px[j*4+1]+.15*px[j*4+2];sum+=values[j]}
    samples[name]=values.map(x=>x/(sum/1024));
  }
  ctx.clearRect(0,0,1024,1024);
  let state=27133;
  const rand=()=>{state=(Math.imul(state,1664525)+1013904223)>>>0;return state/4294967296};
  const toRGB=color=>[0,2,4].map(j=>parseInt(color.slice(j,j+2),16));
  const ink=toRGB('432018'),dark=toRGB('322b26'),gold=toRGB('efb462');
  for(let i=1;i<palettes.length;i++){
    const [name,tint,tex]=palettes[i];
    const base=toRGB(tint);
    const pixel=ctx.createImageData(64,64);
    const noise=Array.from({length:1024},()=>rand()-.5);
    const n=(x,y)=>noise[(x&31)+32*(y&31)];
    for(let j=0;j<4096;j++){
      const x=((j%64)+16)%32,y=((j>>6)+16)%32,a=x>>1,b=y>>1,coarse=n(a,b);
      let col=base,v=1+coarse*.08;
      if(samples[tex]){
        const grain=tex.includes('wood')||tex==='qianji_floor';
        const contrast=grain?.48:tex==='qianji_red'?.7:1.1;
        v=1+clamp((samples[tex][x+y*32]-1)*contrast,-.3,.31)+coarse*.055;
        if(grain)v+=.055*n(a,b>>3)+.026*n(a>>1,b);
      }else if(tex==='earth'||tex==='grass'||tex==='leaves'){
        v=1+.22*coarse+.13*n(a>>1,b>>1)+.13*n(a>>2,b>>2);
        if(tex==='leaves'){v+=.27*n((a+2)>>1,b>>1)+.14*coarse;if(n(a,b)<-.38)v*=.71}
      }else if(tex==='rock'){
        v=1+.135*coarse+.13*n(a>>1,b>>1)+.098*n((a+2)>>2,b>>2);
        if((b===0||b===8)&&n(a>>2,b)<-.11)v*=.86;
      }else if(tex==='stone'){
        v=1+.092*coarse+.08*n(a>>2,b>>1);
        if(a===0||b===0)v*=.85;else if(x===2||y===2)v*=1.11;
      }else if(tex==='bark'||tex==='ridge'){
        v=1+.128*n(a,b>>3)+.09*coarse+.086*n(a>>1,0);
      }else if(tex==='tile'||tex==='shingle'){
        const X=tex==='tile'?x%8:(x+(y>>3)*5)%16;
        v=1+coarse*.1+.08*n(a>>2,b>>2);
        if(tex==='tile')v*=[.62,.82,1.17,1.28,1.14,1,.9,.78][X];else v*=X<2?.68:1;
        if(y%8===7)v*=.66;
        if(y%8===0)v*=1.11;
      }else if(tex==='lattice'){
        const line=x%16,yline=y%16;
        const frame=line<2||yline<2||((line===8||line===9)&&(yline<6||yline>11))||
          ((yline===8||yline===9)&&(line<6||line>11))||((line===5||line===12)&&yline>=5&&yline<=12)||
          ((yline===5||yline===12)&&line>=5&&line<=12);
        col=frame?(name==='panel'?dark:ink):name==='lattice'?toRGB('d79e60'):name==='panel'?toRGB('88785c'):base;
        v+=.09*n(a>>2,b>>2);
      }else if(tex==='slats'){
        v=1+n(a,b)*.11+n(a,0)*.15;if(b%4===0)v*=.57;
      }else if(tex==='books'){
        col=[toRGB('ab5e36'),toRGB('d6ba7e'),toRGB('5c7572'),toRGB('736050')][(a>>1)%4];
        if(b===3||b===13)col=gold;
        if(x%4<1)v*=.55;
      }else if(tex==='frieze'){
        const X=x%16,Y=y%16,q=Math.max(Math.abs(X-7.5),Math.abs(Y-7.5));
        if(q>6||q>2&&q<5&&!(X<10&&Y<6&&X>7))col=ink;
        if(q<2)col=gold;
      }else if(tex==='engrave'){
        if((a%4===1||b%4===1)&&n(a>>1,b>>1)>.03)v*=.52;
        if(a===0||b===0||a===15||b===15)v*=.62;
      }else if(tex==='water'){
        v=1+.056*n(a>>2,b>>1)+.023*coarse;if(n(a>>2,b)>.411)v*=1.12;
      }else if(tex==='cloud')v=1;
      for(let k=0;k<3;k++)pixel.data[4*j+k]=col[k]*v;
      pixel.data[j*4+3]=255;
    }
    const tx=(i%16)*64,ty=Math.floor(i/16)*64;
    ctx.putImageData(pixel,tx,ty);
    if(tex==='sign'){
      ctx.font='bold 28px "Kaiti SC","STKaiti","KaiTi","Noto Serif CJK SC","WenQuanYi Zen Hei",serif';
      ctx.textAlign='center';ctx.textBaseline='middle';
      const glyph=name.slice(6);
      ctx.fillStyle='#926538';ctx.fillText(glyph,tx+32,ty+33,29);
      ctx.fillStyle='#f0cc78';ctx.fillText(glyph,tx+32,ty+31.7,29);
    }
  }
  const atlas=new T.CanvasTexture(sheet);
  atlas.flipY=false;atlas.magFilter=T.NearestFilter;atlas.minFilter=T.NearestMipmapLinearFilter;
  return atlas;
}

// 天色与远雾共用一个函数，山体淡出时直接融进背后的天空。
const skyChunk=`
vec3 skyColor(vec3 dir){
  float h=clamp(dir.y,-.35,1.);
  vec3 low=vec3(.875,.905,.90),mid=vec3(.70,.815,.875),high=vec3(.42,.61,.765);
  vec3 c=mix(low,mid,smoothstep(-.02,.24,h));
  c=mix(c,high,smoothstep(.16,.95,h));
  return mix(c,vec3(.83,.865,.865),smoothstep(0.,-.3,h));
}`;
const vs=`
attribute vec4 tag;
varying vec4 vData;varying vec3 vNormal;varying vec2 vUv;varying vec3 vWorld;varying vec3 vShadow;
uniform mat4 lightMatrix;
void main(){
  vData=tag*vec4(.125,.00025,.00025,.00025);
  vUv=uv;
  vNormal=normalize(mat3(modelMatrix)*normal);
  vec4 world=modelMatrix*vec4(position,1.);
  vWorld=world.xyz;
  vec4 sh=lightMatrix*vec4(world.xyz+vNormal*.11,1.);
  vShadow=sh.xyz*.5+.5;
  gl_Position=projectionMatrix*viewMatrix*world;
}`;
const fs=skyChunk+`
varying vec4 vData;varying vec3 vNormal;varying vec2 vUv;varying vec3 vWorld;varying vec3 vShadow;
uniform sampler2D atlas;uniform sampler2D depthMap;uniform sampler2D nearDepth;
uniform vec2 inverseSize;uniform vec2 viewSize;uniform bool contact;
uniform vec3 lightDir;uniform float stepSize;uniform float shadowBias;uniform float sight;uniform float haze;
float linearZ(float q){return ${(NEAR*FAR).toFixed(3)}/(${FAR.toFixed(1)}-q*${(FAR-NEAR).toFixed(3)});}
float proximity(vec3 n){
  vec3 p=(viewMatrix*vec4(vWorld,1.)).xyz;
  vec3 norm=mat3(viewMatrix)*n;
  vec2 uv=gl_FragCoord.xy*inverseSize,axis=vec2(.991,.135);
  float effect=0.,size=clamp(1.75/(-p.z),.003,.19);
  mat2 rot=mat2(-.7374,.6755,-.6755,-.7374);
  for(int j=0;j<16;j++){
    float w=(float(j)+1.)/16.;
    vec2 loc=uv+axis*(w*size)/viewSize;
    float depth=linearZ(texture2D(nearDepth,loc).r);
    vec3 delta=vec3((loc-.5)*viewSize,-1.)*depth-p;
    float dist=length(delta);
    float facing=(dot(delta,norm)-.028)/max(.035,dist);
    effect+=max(0.,facing-.048)*(1.-smoothstep(.23,3.1,dist));
    axis=rot*axis;
  }
  return max(.57,1.-effect*.114);
}
float compareDepth(vec2 delta){
  vec2 d=texture2D(depthMap,vShadow.xy+delta*stepSize).rg;
  return smoothstep(-shadowBias,shadowBias*.35,d.r+d.g/255.-vShadow.z+shadowBias*.9);
}
float shade(){
  if(vShadow.x<0.||vShadow.y<0.||vShadow.x>1.||vShadow.y>1.)return 1.;
  float s=compareDepth(vec2(0.))*2.;
  s+=compareDepth(vec2(.32,1.17))+compareDepth(vec2(-.32,-1.17))+compareDepth(vec2(1.17,-.32))+compareDepth(vec2(-1.17,.32));
  s+=compareDepth(vec2(.8,.55))+compareDepth(vec2(-.8,-.55))+compareDepth(vec2(.55,-.8))+compareDepth(vec2(-.55,.8));
  return s*.1;
}
void main(){
  float id=floor(vData.x+.001),special=fract(vData.x+.001);
  vec3 away=vWorld-cameraPosition;
  float flat_=length(away.xz);
  if(sight>0.&&flat_>sight)discard;
  vec2 loc=(vec2(mod(id,16.),floor(id/16.))+.25+fract(vUv)*.5)/16.;
  vec3 base=textureGrad(atlas,loc,dFdx(vUv)*.03125,dFdy(vUv)*.03125).rgb;
  vec3 N=normalize(vNormal),V=-normalize(away);
  float up=max(N.y,0.),NdotL=dot(N,lightDir),sun=NdotL>0.?shade():0.;
  float direct=max(0.,NdotL)*sun,occlusion=vData.y;
  if(contact)occlusion*=proximity(N);
  vec3 hemi=mix(vec3(.41,.43,.50),vec3(.63,.71,.83),.5+.5*N.y)+vec3(.03,.035,.039)*N.x;
  vec3 ambient=hemi+vec3(.98,.83,.62)*direct;
  float warm=vData.z,cool=vData.w;
  vec3 color=base*(ambient+vec3(.76,.392,.103)*warm+vec3(.07,.565,.515)*cool)*occlusion;
  color+=vec3(.11,.047,.008)*warm+vec3(.002,.045,.042)*cool;
  if(special>.73)color=mix(color,base*(1.06+.13*up),.92);
  else if(special>.49)color=mix(color,base*1.03,.42);
  else if(special>.24){
    float refl=pow(1.-max(dot(N,V),0.),3.);
    color=mix(color,vec3(.75,.9,.91),(.045+.24*refl)*up);
    color+=vec3(.15,.27,.29)*pow(max(dot(V,reflect(-lightDir,N)),0.),42.)*sun;
  }else color+=(special>.10?.18:.035)*pow(max(dot(N,normalize(lightDir+V)),0.),24.)*sun;
  color=min(color,vec3(.885))+max(color-.885,0.)*.44;
  color=mix(color,vec3(dot(color,vec3(.255,.66,.085))),.05);
  color=(color-.34)*1.064+.34;
  vec3 air=skyColor(normalize(away));
  float d=length(away);
  color=mix(color,air,haze*(1.-exp(-max(0.,d-40.)/620.)));
  if(sight>0.)color=mix(color,air,smoothstep(sight*.74,sight*.985,flat_));
  gl_FragColor=vec4(color,1.);
}`;
const cloudFs=skyChunk+`
varying vec4 vData;varying vec3 vNormal;varying vec2 vUv;varying vec3 vWorld;varying vec3 vShadow;
uniform vec3 lightDir;uniform float sight;
void main(){
  vec3 away=vWorld-cameraPosition;float flat_=length(away.xz);
  if(sight>0.&&flat_>sight)discard;
  vec3 N=normalize(vNormal);
  vec3 c=N.y>.5?vec3(.985,.985,.975):N.y<-.5?vec3(.80,.845,.88):mix(vec3(.87,.90,.925),vec3(.95,.955,.955),max(0.,dot(N,lightDir)));
  float a=.86;
  if(sight>0.)a*=1.-smoothstep(sight*.74,sight*.985,flat_);
  a*=1.-smoothstep(165.,225.,length(vWorld.xz-vec2(0.,-40.)));
  a*=smoothstep(3.,16.,length(away));
  gl_FragColor=vec4(mix(c,skyColor(normalize(away)),.12),a);
}`;

const faceInfo=[[0,1,1,2],[0,-1,2,1],[1,1,2,0],[1,-1,0,2],[2,1,0,1],[2,-1,1,0]];
const basicVectors=[[1,0,0],[0,1,0],[0,0,1]];
const ab=[[-1,-1],[1,-1],[1,1],[-1,1]];
const idTags=palettes.map((p,i)=>!p?0:i*8+(p[3]>=1?6:p[3]>.25?4:waterSet.has(i)?2:glossSet.has(i)?1:0));
const grainFrom=matIndex.cedar,grainTo=matIndex.lacquer,BLOCK=24576;

class Builder{
  constructor(site,groups){
    this.groups=groups;
    const [sx,sy,sz]=site.size,[x0,z0]=site.origin,plane=sx*sz;
    Object.assign(this,{sx,sy,sz,x0,z0,plane,cells:site.raw});
    const cells=site.raw,top=this.top=new Uint8Array(plane);
    this.warm=new Uint8Array(cells.length);this.cool=new Uint8Array(cells.length);
    this.off=[1,plane,sx];this.count=0;this.num=0;
    this.pos=new Float32Array(BLOCK*12);this.uv=new Float32Array(BLOCK*8);
    this.nrm=new Int8Array(BLOCK*16);this.tag=new Uint16Array(BLOCK*16);this.idx=new Uint32Array(BLOCK*6);
    for(let k=0;k<plane;k++){let y=sy-1;while(y>0&&!cells[y*plane+k])y--;top[k]=y}
    for(const [x,y,z,r,p] of site.lights){
      const dest=p>=0?this.warm:this.cool;
      for(let dy=Math.max(0,Math.floor(y-r));dy<=Math.min(sy-1,y+r);dy++)
        for(let dz=Math.max(z0,Math.floor(z-r));dz<=Math.min(sz+z0-1,z+r);dz++)
          for(let dx=Math.max(x0,Math.floor(x-r));dx<=Math.min(sx+x0-1,x+r);dx++){
            const d=(dx-x)**2+(dy+.5-y)**2+(dz-z)**2;
            if(d>=r*r)continue;
            const k=dy*plane+(dz-z0)*sx+dx-x0;
            dest[k]=Math.min(255,dest[k]+Math.abs(p)*(1-Math.sqrt(d)/r)**2*170);
          }
    }
    this.target=groups.solid;this.grid();
    const people=[],cloud=[];
    for(const p of site.detail)(p[0]&CLOUD?cloud:p[0]&PEOPLE?people:null)?.push(p)??this.part(p);
    this.flush();
    this.target=groups.people;people.forEach(p=>this.part(p));this.flush();
    this.target=groups.cloud;this.clouds(cloud);this.flush();
  }
  flush(){
    if(!this.num)return;
    const n=this.num,geom=new T.BufferGeometry();
    geom.setAttribute('position',new T.BufferAttribute(this.pos.slice(0,n*12),3));
    geom.setAttribute('uv',new T.BufferAttribute(this.uv.slice(0,n*8),2));
    geom.setAttribute('normal',new T.BufferAttribute(this.nrm.slice(0,n*16),4,true));
    geom.setAttribute('tag',new T.BufferAttribute(this.tag.slice(0,n*16),4));
    geom.setIndex(new T.BufferAttribute(this.idx.slice(0,n*6),1));
    geom.computeBoundingSphere();
    const mesh=new T.Mesh(geom,this.target.userData.material);
    mesh.scale.z=-1;
    this.target.add(mesh);this.count+=n;this.num=0;
  }
  face(center,size,id,basis,info,k=-1,random=1){
    const [axis,side,u,v]=info,N=basis[axis],U=basis[u],V=basis[v],cells=this.cells;
    const h=size[axis]*.5*side,cx=center[0]+N[0]*h,cy=center[1]+N[1]*h,cz=center[2]+N[2]*h;
    const aMul=size[u]*.5,bMul=size[v]*.5,di=this.off[u],dj=this.off[v],vertical=axis!==1,flip=vertical&&u===1;
    const grain=(id>=grainFrom&&id<=grainTo)||id===matIndex.bark||id===matIndex.cap;
    const horizontal=grain&&(vertical?size[flip?v:u]>size[1]:size[0]>size[2]);
    const glyph=glyphSet.has(id)&&axis===2;
    let p=this.num*12,t=this.num*8,q=this.num*16,diag=0;
    for(let i=0;i<4;i++){
      const sa=ab[i][0],sb=ab[i][1],a=aMul*sa,b=bMul*sb;
      const px=cx+U[0]*a+V[0]*b,py=cy+U[1]*a+V[1]*b,pz=cz+U[2]*a+V[2]*b;
      this.pos[p++]=px;this.pos[p++]=py;this.pos[p++]=pz;
      const au=a+aMul,bv=b+bMul,u1=flip?bv:au,v1=vertical?(flip?size[u]-au:size[v]-bv):bv;
      this.uv[t++]=glyph?u1/size[0]:horizontal?v1:u1;
      this.uv[t++]=glyph?v1/size[1]:horizontal?u1:v1;
      let ao=random;
      if(k>=0){
        const s1=cells[k+sa*di]?1:0,s2=cells[k+sb*dj]?1:0,c=cells[k+sa*di+sb*dj]?1:0,n=s1&&s2?3:s1+s2+c;
        ao*=[1,.887,.754,.628][n];
        diag+=(i===0||i===2)?n:-n;
      }
      const ix=Math.floor(px+.5+N[0]*side*.18-U[0]*sa*.16-V[0]*sb*.16)-this.x0;
      const iz=Math.floor(pz+.5+N[2]*side*.18-U[2]*sa*.16-V[2]*sb*.16)-this.z0;
      const iy=Math.floor(py+N[1]*side*.15-U[1]*sa*.16-V[1]*sb*.16);
      const cell=ix+iz*this.sx,at=cell+iy*this.plane;
      if(this.top[cell]>iy+1)ao*=.93;
      this.nrm[q]=N[0]*side*127;this.nrm[q+1]=N[1]*side*127;this.nrm[q+2]=N[2]*side*127;
      this.tag[q]=idTags[id];this.tag[q+1]=ao*4000;
      this.tag[q+2]=(this.warm[at]||0)/170*4000;this.tag[q+3]=(this.cool[at]||0)/170*4000;
      q+=4;
    }
    const i=this.num*4;let c=this.num*6;
    for(const o of diag>0?[0,1,3,1,2,3]:[0,1,2,0,2,3])this.idx[c++]=i+o;
    if(++this.num===BLOCK)this.flush();
  }
  grid(){
    const {cells,sx,sy,sz,x0,z0,plane}=this,deltas=[1,-1,plane,-plane,sx,-sx],size=[1,1,1],c=[0,0,0];
    for(let y=0;y<sy;y++)for(let z=0;z<sz;z++){
      let k=y*plane+z*sx;
      for(let x=0;x<sx;x++,k++){
        const val=cells[k];if(!val)continue;
        const id=val&255;
        let variation=0;
        for(let f=0;f<6;f++){
          const nb=k+deltas[f];
          if(cells[nb]||f===3&&y<3)continue;
          if(!variation){
            variation=1+(val&LAND?.116:.045)*((Math.imul(k+5,2750159)>>>8)%317/317-.5);
            c[0]=x+x0;c[1]=y+.5;c[2]=z+z0;
          }
          this.face(c,size,id,basicVectors,faceInfo[f],nb,variation);
        }
      }
    }
  }
  part(p){
    const [flags,x,y,z,w,h,d]=p,id=flags&255;
    if(p.length===7){
      const bias=.0017+(id%7)*.00045,c=[x,y+h*.5,z],s=[w+bias,h+bias,d+bias];
      for(const f of faceInfo)this.face(c,s,id,basicVectors,f);
      return;
    }
    const a=new T.Vector3(x,y,z),e=new T.Vector3(w,h,d);
    if(a.distanceToSquared(e)<.0001)return;
    const along=e.clone().sub(a).normalize();
    const tmp=Math.abs(along.y)>.98?new T.Vector3(1,0,0):new T.Vector3(0,1,0);
    const bin=new T.Vector3().crossVectors(along,tmp).normalize(),up=new T.Vector3().crossVectors(bin,along);
    const b=[along.toArray(),up.toArray(),bin.toArray()];
    const c=a.clone().lerp(e,.5).toArray(),s=[a.distanceTo(e)+.015,p[7],p[8]];
    for(const f of faceInfo)this.face(c,s,id,b,f);
  }
  clouds(list){
    // 相邻云块之间的夹面不画，避免半透明叠出格线。
    const seen=new Map(list.map(p=>[[p[1],p[2],p[3]].join(),p[5]]));
    for(const p of list){
      const [flags,x,y,z,w,h,d]=p,c=[x,y+h*.5,z],s=[w,h,d];
      faceInfo.forEach((f,i)=>{
        if(i!==2&&i!==3){
          const n=seen.get([x+(f[0]===0?f[1]*w:0),y,z+(f[0]===2?f[1]*d:0)].join());
          if(n>=h)return;
        }
        this.face(c,s,flags&255,basicVectors,f);
      });
    }
  }
}

(async()=>{
const canvas=$('canvas');
const renderer=new T.WebGLRenderer({canvas,antialias:true,preserveDrawingBuffer:true,powerPreference:'high-performance'});
if(!renderer.capabilities.isWebGL2)throw new Error('需要 WebGL 2');
renderer.setPixelRatio(Math.min(2,Math.max(1,devicePixelRatio)));
const scene=new T.Scene();
const camera=new T.PerspectiveCamera(38,1,NEAR,FAR);
const orbit=new T.OrbitControls(camera,canvas);
orbit.minDistance=1.2;orbit.maxDistance=760;orbit.maxPolarAngle=Math.PI*.95;orbit.screenSpacePanning=true;
orbit.zoomSpeed=.88;orbit.rotateSpeed=.8;
const shadowSize=Math.min(renderer.capabilities.maxTextureSize,4096);
const depthTarget=new T.WebGLRenderTarget(shadowSize,shadowSize,{minFilter:T.NearestFilter,magFilter:T.NearestFilter,depthBuffer:true,stencilBuffer:false});
const buffer=new T.WebGLRenderTarget(8,8,{depthBuffer:true,stencilBuffer:false});
buffer.depthTexture=new T.DepthTexture(8,8,T.UnsignedIntType);
const hidden=new T.MeshDepthMaterial({colorWrite:false});
const shadowMaterial=new T.ShaderMaterial({
  vertexShader:'void main(){gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
  fragmentShader:'void main(){float z=gl_FragCoord.z*255.;gl_FragColor=vec4(floor(z)/255.,fract(z),0.,1.);}'});
const light=new T.OrthographicCamera(-1,1,1,-1,1,900);
const lightDir=new T.Vector3(-.82,.78,.42).normalize();
const uniforms={
  atlas:{value:await createAtlas()},depthMap:{value:depthTarget.texture},nearDepth:{value:buffer.depthTexture},
  inverseSize:{value:new T.Vector2()},viewSize:{value:new T.Vector2()},contact:{value:false},
  lightMatrix:{value:new T.Matrix4()},lightDir:{value:lightDir},stepSize:{value:1/shadowSize},shadowBias:{value:.0003},
  sight:{value:0},haze:{value:.42}};
const material=new T.ShaderMaterial({vertexShader:vs,fragmentShader:fs,uniforms});
const cloudMaterial=new T.ShaderMaterial({vertexShader:vs,fragmentShader:cloudFs,uniforms,transparent:true});
const groups={solid:new T.Group(),people:new T.Group(),cloud:new T.Group()};
groups.solid.userData.material=groups.people.userData.material=material;
groups.cloud.userData.material=cloudMaterial;
scene.add(groups.solid,groups.people,groups.cloud);
const sky=new T.Mesh(new T.SphereGeometry(1000,32,24),new T.ShaderMaterial({
  side:T.BackSide,depthWrite:false,depthTest:false,
  vertexShader:'varying vec3 d;void main(){d=position;vec4 p=projectionMatrix*mat4(mat3(viewMatrix))*vec4(position,1.);gl_Position=p.xyww;}',
  fragmentShader:skyChunk+'varying vec3 d;void main(){gl_FragColor=vec4(skyColor(normalize(d)),1.);}'}));
sky.renderOrder=-10;sky.frustumCulled=false;scene.add(sky);

const site=DATA.scene;
[site.raw,site.detail]=await Promise.all([unzip(site.vox,true),unzip(site.parts).then(JSON.parse)]);
const builder=new Builder(site,groups);
window.faceCount=builder.count;

const point=p=>new T.Vector3(p[0],p[1],-p[2]);
let shadowKey='';
function shadow(){
  const d=camera.position.distanceTo(orbit.target),near=d<130||walking;
  const c=near?(walking?camera.position:orbit.target).clone().divideScalar(12).round().multiplyScalar(12):new T.Vector3(0,95,-site.origin[1]-site.size[2]/2);
  const r=near?96:site.size[2]/2+50,key=[...c.toArray(),r,groups.people.visible].join();
  if(key===shadowKey)return;
  shadowKey=key;
  Object.assign(light,{left:-r,right:r,top:r,bottom:-r});
  light.position.copy(c).addScaledVector(lightDir,440);light.lookAt(c);
  light.updateProjectionMatrix();light.updateMatrixWorld();
  uniforms.lightMatrix.value.multiplyMatrices(light.projectionMatrix,light.matrixWorldInverse);
  uniforms.shadowBias.value=near?.00022:.00056;
  scene.overrideMaterial=shadowMaterial;sky.visible=false;
  const cloud=groups.cloud.visible;groups.cloud.visible=false;
  renderer.setRenderTarget(depthTarget);renderer.setClearColor(0xffffff,1);renderer.clear();
  renderer.render(scene,light);
  renderer.setRenderTarget(null);scene.overrideMaterial=null;sky.visible=true;groups.cloud.visible=cloud;
}
let moving=false,walking=false,current=site.views[0];
function render(quick=false){
  shadow();
  const contact=!moving&&!quick;
  uniforms.contact.value=contact;
  if(contact){
    const w=canvas.width,h=canvas.height,view=2*Math.tan(camera.fov*Math.PI/360);
    uniforms.inverseSize.value.set(1/w,1/h);uniforms.viewSize.value.set(view*camera.aspect,view);
    buffer.setSize(w,h);
    const cloud=groups.cloud.visible;
    scene.overrideMaterial=hidden;sky.visible=groups.cloud.visible=false;
    renderer.setRenderTarget(buffer);renderer.clear();renderer.render(scene,camera);renderer.setRenderTarget(null);
    scene.overrideMaterial=null;sky.visible=true;groups.cloud.visible=cloud;
  }
  renderer.render(scene,camera);
}
function resize(){
  const w=canvas.clientWidth,h=canvas.clientHeight;
  if(!w||!h)return;
  renderer.setSize(w,h,false);camera.aspect=w/h;camera.updateProjectionMatrix();
}
function caption(name,meta,note){
  $('#caption b').textContent=name;$('#caption span').textContent=meta;$('#caption p').textContent=note;
  $('#caption p').hidden=!note;
}
function mark(){
  for(const b of $('#views').children)b.classList.toggle('active',!walking&&b.dataset.key===current.key);
  $('#cloud').classList.toggle('active',groups.cloud.visible);
  $('#people').classList.toggle('active',groups.people.visible);
}
function apply(v){
  stop();walking=false;orbit.enabled=true;current=v;
  orbit.target.copy(point(v.target));camera.position.copy(point(v.eye));camera.fov=v.fov;
  resize();orbit.update();caption(v.name,v.meta,v.note);mark();
  try{history.replaceState(null,'','#'+v.key)}catch{}
  $('#where').textContent='';
  $('#views .active')?.scrollIntoView({block:'nearest',inline:'nearest'});
  render();
}

// 沿阶行走：视线取前方一小段路的平均方向。
const path=site.route.map(p=>new T.Vector3(...p)),miles=[0];
for(let i=1;i<path.length;i++)miles.push(miles[i-1]+path[i].distanceTo(path[i-1]));
const total=miles[miles.length-1];
function along(m){
  m=clamp(m,0,total);
  let i=1;while(i<path.length-1&&miles[i]<m)i++;
  return path[i-1].clone().lerp(path[i],clamp((m-miles[i-1])/(miles[i]-miles[i-1]||1),0,1));
}
function stand(m,quick){
  walking=true;orbit.enabled=false;
  const feet=new T.Vector3(),look=new T.Vector3();
  for(const k of [-1.2,-.4,.4,1.2])feet.add(along(m+k));
  feet.multiplyScalar(.25);
  for(const k of [7,10,13,16])look.add(along(Math.min(total,m+k)));
  look.multiplyScalar(.25);
  if(m>total-12)look.lerp(new T.Vector3(66,look.y+3,150),clamp((m-total+12)/12,0,1));
  // 陡处不跟着石阶一路仰头，视线压低一些。
  look.y=feet.y+(look.y-feet.y)*.62;
  feet.y+=1.62;look.y+=2.1;
  camera.position.copy(point(feet.toArray()));camera.lookAt(point(look.toArray()));
  camera.fov=70;camera.updateProjectionMatrix();
  const h=Math.max(0,Math.round(feet.y-1.62-site.ground));
  let zone=null;
  for(const s of site.marks)if(m>=miles[s.at]-.1)zone=s;
  const next=site.marks.find(s=>miles[s.at]>m+.1);
  $('#where').textContent='离地 '+h+' 格　'+(next?'下一处 '+next.name:'最后一段');
  caption(zone?zone.name:'山脚',zone?'第'+'一二三四五六七八九'[zone.n-1]+'台　'+zone.realm:'','');
  $('#walk').value=Math.round(m/total*1000);
  mark();render(quick);
}
let timer=0,last=0,mile=0;
function stop(){cancelAnimationFrame(timer);timer=0;$('#play').textContent='沿阶登山';$('#play').classList.remove('active')}
function step(now){
  mile+=Math.min(.1,(now-last)/1000)*9;last=now;
  if(mile>=total){stop();stand(total);return}
  stand(mile,true);timer=requestAnimationFrame(step);
}
$('#play').onclick=()=>{
  if(timer){stop();stand(mile);return}
  if(!walking||mile>=total-1)mile=walking||Number($('#walk').value)>=999?0:Number($('#walk').value)/1000*total;
  $('#play').textContent='停下';$('#play').classList.add('active');
  last=performance.now();timer=requestAnimationFrame(step);
};
$('#walk').oninput=e=>{stop();mile=Number(e.target.value)/1000*total;stand(mile,true)};
$('#walk').onchange=()=>stand(mile);
$('#cloud').onclick=()=>{groups.cloud.visible=!groups.cloud.visible;mark();render()};
$('#people').onclick=()=>{groups.people.visible=!groups.people.visible;mark();render()};
$('#sight').onchange=e=>{uniforms.sight.value=Number(e.target.value);render()};
$('#reset').onclick=()=>apply(current);
const focusView=on=>{document.body.classList.toggle('focus',on);$('#back').hidden=!on};
$('#focus').onclick=()=>focusView(true);$('#back').onclick=()=>focusView(false);
canvas.ondblclick=()=>focusView(!document.body.classList.contains('focus'));
addEventListener('keydown',e=>{
  if(e.key==='Escape')focusView(false);
  if(/^Arrow(Left|Right)$/.test(e.key)&&e.target.tagName!=='INPUT'){
    const n=site.views.length;apply(site.views[(site.views.indexOf(current)+(e.key==='ArrowLeft'?n-1:1))%n]);
  }
});
for(const v of site.views){
  const b=document.createElement('button'),img=new Image(),name=document.createElement('span');
  img.src='views/'+v.key+'.webp';img.alt='';img.draggable=false;name.textContent=v.name;
  b.dataset.key=v.key;b.append(img,name);b.onclick=()=>apply(v);$('#views').append(b);
}
new ResizeObserver(()=>{resize();render()}).observe($('#stage'));
let frame,settle;
orbit.addEventListener('start',()=>{moving=true;clearTimeout(settle)});
orbit.addEventListener('change',()=>{if(moving){cancelAnimationFrame(frame);frame=requestAnimationFrame(()=>render(true))}});
orbit.addEventListener('end',()=>{moving=false;clearTimeout(settle);settle=setTimeout(()=>render(),100)});
window.preview={apply:k=>apply(site.views.find(v=>v.key===k)),stand:f=>stand(f*total),camera:(eye,target,fov)=>apply({...current,eye,target,fov}),
  sight:n=>{uniforms.sight.value=n;render()},cloud:on=>{groups.cloud.visible=on;render()}};
apply(site.views.find(v=>v.key===location.hash.slice(1))||site.views[0]);
$('#status').hidden=true;
window.__ready=true;
})().catch(err=>{
  console.error(err);
  $('#status').textContent='这个浏览器无法显示三维模型，请换用支持 WebGL 2 的电脑浏览器。';
});
