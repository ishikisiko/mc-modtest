// 独立样件与整城场景共用同一份构件。正 Z 为迎客面。
(function () {
  const T = window.THREE;
  const vertex = `varying vec3 point, face, shade; varying float kind;
    attribute vec3 tint; attribute float surface;
    void main(){vec4 p=instanceMatrix*vec4(position,1.0);point=p.xyz;face=normalize(mat3(instanceMatrix)*normal);shade=tint;kind=surface;
    gl_Position=projectionMatrix*modelViewMatrix*p;}`;
  const fragment = `varying vec3 point,face,shade; varying float kind;
    float rand(vec2 p){return fract(sin(dot(p,vec2(24.57,53.81)))*4375.31);}
    void main(){vec2 p=abs(face.y)>.5?point.xz:abs(face.x)>.5?vec2(point.z,point.y):point.xy;
    float grain=rand(floor(p*10.)); float tone=1.;
    if(kind<1.5){float row=floor(p.y*1.30);vec2 grid=vec2(p.x*.52+.5*mod(row,2.),p.y*1.30);
    vec2 e=min(fract(grid),1.-fract(grid));float seam=min(e.x/.027,e.y/.055);
    tone=.94+.11*rand(floor(grid))-.18*(1.-smoothstep(.15,1.,seam))+.055*(grain-.5);}
    else if(kind<2.5){tone=.91+.10*rand(vec2(floor(p.x*5.),floor(p.y*.35)))+.06*grain;}
    else if(kind<3.5){tone=.90+.13*cos(p.x*13.)+.06*grain;}
    else{tone=.96+.06*grain;}
    float light=.80+dot(face,normalize(vec3(-.36,.90,.53)))*.20;
    gl_FragColor=vec4(shade*tone*light,1.);}`;
  const rowNames=['stone','cut','wood','tile','trim','accent','metal','lamp','plaster','soil','grass','road','flag','copper','plank'];
  function gateFlag(palette){return ({'986b53':'8b4839','89634e':'594c58','554c50':'824037','657680':'475b68','738786':'375e65'})[palette[0]]||'796144'}
  function parts(group,boxes,palette) {
    const geometry=new T.BoxGeometry(1,1,1);
    const material=new T.ShaderMaterial({vertexShader:vertex,fragmentShader:fragment});
    const mesh=new T.InstancedMesh(geometry,material,boxes.length);
    const tint=[],kinds=[],m=new T.Matrix4(),scale=new T.Vector3(),rotation=new T.Quaternion(),pos=new T.Vector3();
    const colors=[...palette,palette[4],'60574d','f1bc71','cab99e','857862','818763','b2a087',gateFlag(palette),'ba8a57','71503a'];
    const zAxis=new T.Vector3(0,0,1);
    for(let i=0;i<boxes.length;i++){
      const [x,y,z,w,h,d,role,angle=0]=boxes[i],id=rowNames.indexOf(role),hex=parseInt(colors[id],16);
      tint.push((hex>>16)/255,((hex>>8)&255)/255,(hex&255)/255);
      kinds.push(role==='plank'?2:id<4?id:4);pos.set(x,y+h/2,z);scale.set(w,h,d);rotation.setFromAxisAngle(zAxis,angle);m.compose(pos,rotation,scale);mesh.setMatrixAt(i,m);
    }
    geometry.setAttribute('tint',new T.InstancedBufferAttribute(new Float32Array(tint),3));
    geometry.setAttribute('surface',new T.InstancedBufferAttribute(new Float32Array(kinds),1));
    mesh.frustumCulled=false;group.add(mesh);return mesh;
  }
  function plaque(group,gate) {
    const c=document.createElement('canvas');c.width=512;c.height=112;const pen=c.getContext('2d');
    pen.font='bold 76px "Noto Serif CJK SC","WenQuanYi Zen Hei",serif';pen.fillStyle='#f4dba0';
    pen.textAlign='center';pen.textBaseline='middle';pen.fillText(gate.name,256,58,475);
    const tex=new T.CanvasTexture(c);const m=new T.Mesh(new T.PlaneGeometry(7.22,1.52),new T.MeshBasicMaterial({map:tex,transparent:true,depthWrite:false}));
    m.position.fromArray(gate.plaque);group.add(m);
  }
  function hut(x,y,z) {
    const b=[[x,y-1.0,z,7.2,1.06,5.2,'cut'],[x,y,z-2.1,6.4,3.2,.45,'plaster']];
    for(const s of [-1,1]){
      b.push([x+s*3.05,y,z,.5,3.2,4.5,'plaster'],[x+s*2.1,y,z+1.95,1.85,2.7,.45,'plaster']);
      for(const t of [-1,1]) b.push([x+s*3.15,y,z+t*2.13,.45,3.45,.45,'wood']);
      b.push([x+s*1.04,y,z+2.16,.34,3.05,.38,'wood']);}
    b.push([x,y+2.85,z+2.13,6.5,.46,.4,'wood']);
    for(let j=0;j<4;j++){b.push([x,y+3.22+j*.47,z,7.9-j*.3,.52,6.3-j*1.55,'tile']);}
    return b;
  }
  const placements={
    'donghuang-south':{x:124.5,y:4,z:441,turn:0,hut:[3.5,-1.4,-18],edge:6,apron:27,grade:[[-13,-1.5],[-8,-1.5],[-3,0],[5,0],[30,-2.5]]},
    'donghuang-north':{x:149.5,y:14,z:11,turn:Math.PI,hut:[-6,-3.5,-27],edge:11,apron:27,grade:[[-20,-4],[-15,-3.5],[-7,-2],[-3,0],[3,0],[13,-4],[30,-5]]},
    'lingyue':{x:157,y:25,z:374,turn:0,hut:[10,0,-13],apron:22,grade:[[-13,-.22],[5,-.22],[10,-2.75],[15,-2.75],[18,-6.75],[22,-10]]}
  };
  function assembly(scene,gate,site={},sample=false){
    const group=new T.Group();group.position.set(site.x||0,site.y||0,site.z||0);group.rotation.y=site.turn||0;
    const b=gate.boxes.slice(), h=site.hut||[gate.span/2+5,0,-16];
    b.push(...hut(...h));
    if(sample){
      b.push([0,-4.85,0,gate.width+26,4.82,57,'grass'],[0,-.08,0,gate.span+.8,.15,57,'road']);
      for(const s of [-1,1]){
        b.push([s*(gate.width/2+5.5),-.1,0,12,6.05,3.0,'stone'],[s*(gate.width/2+5.5),5.9,0,12.1,.52,3.35,'cut']);
        for(let j=1;j<=11;j+=3)b.push([s*(gate.width/2+j),6.4,1,1.4,1,.75,'cut']);
      }
    }else{
      // 外侧道路在预览裁边处续到门前，台基分层收坡。
      const grade=site.grade;
      for(let j=grade[0][0];j<site.apron;j++){
        const k=grade.findIndex(pt=>pt[0]>j);
        const [az,ay]=grade[k-1], [bz,by]=grade[k];
        const top=Math.ceil((ay+(by-ay)*(j-az)/(bz-az))*2)/2;
        const roadWidth=gate.span-.9;
        b.push([0,Math.min(-12,top-1),j+.5,roadWidth,top-Math.min(-12,top-1)+.13,1.01,'road']);
        if(site.edge!==undefined && j>=site.edge-1){
          // 顺着城外道路续上裁边处的草坡，路肩逐格降低。
          const width=Math.ceil(gate.width/2+6-j*.23+Math.sin(j*.27)*1.4);
          for(const sign of [-1,1]){
            for(let i=Math.floor(roadWidth/2);i<width;i+=2){
              const sideTop=top-.35-Math.floor((i-roadWidth/2+2)*.32+Math.sin(j*.22+sign*i*.3)*.58)*.5;
              b.push([sign*(i+1),-12,j+.5,2,sideTop+12,1.02,'soil'],
                     [sign*(i+1),sideTop,j+.5,2,.17,1.02,i>roadWidth/2+2?'grass':'soil']);
            }
          }
        }
      }
      if(gate.id==='lingyue'){
        for(const sign of [-1,1]){
          for(let j=0;j<5;j++){
            const x=sign*(gate.width/2+1.1+j*2), z=3.45+j*.52;
            b.push([x,-4,z,2.1,9-j*.35,2.5,'stone'],[x,5-j*.35,z,2.3,.45,2.75,'cut'],
                   [x,5.45-j*.35,z+.78,1.12,.9,.77,'cut']);
          }
        }
      }
    }
    parts(group,b,gate.palette);ProvinceGateDrive.install(group,gate,(node,boxes)=>parts(node,boxes,gate.palette));plaque(group,gate);scene.add(group);return group;
  }
  let pending;
  function load(url){if(!pending)pending=fetch(url).then(r=>{if(!r.ok)throw Error('城门数据 '+r.status);return r.json()});return pending;}
  async function place(scene,ids,url){const gates=await load(url);return ids.map(id=>assembly(scene,gates.find(g=>g.id===id),placements[id]));}
  window.ProvinceGates={load,assembly,place};
})();
