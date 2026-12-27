"use strict";

// 方块模型和街坊预览共用同一图集与格坐标。查找建材时返回方块实例对应的城内位置。
async function inflate(text, Type) {
  const bytes = Uint8Array.from(atob(text), c => c.charCodeAt(0));
  const stream = new Blob([bytes]).stream().pipeThrough(new DecompressionStream("gzip"));
  return new Type(await new Response(stream).arrayBuffer());
}

function turnPoint(x,z,turn) {
  return [[x,z],[-z,x],[-x,-z],[z,-x]][turn];
}

class ModelView {
  constructor(canvas, selectBlock) {
    const T = THREE;
    this.canvas = canvas;
    this.select = selectBlock;
    this.renderer = new T.WebGLRenderer({canvas,alpha:true,antialias:true,preserveDrawingBuffer:true});
    this.renderer.setPixelRatio(Math.min(devicePixelRatio,2));
    this.renderer.outputEncoding = T.sRGBEncoding;
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = T.PCFSoftShadowMap;
    this.renderer.shadowMap.autoUpdate = false;
    this.camera = new T.PerspectiveCamera(33,1,.05,1200);
    this.controls = new T.OrbitControls(this.camera,canvas);
    this.controls.screenSpacePanning = true;
    this.controls.minDistance = .25;
    this.controls.maxDistance = 160;
    this.controls.maxPolarAngle = Math.PI * .54;
    this.controls.addEventListener("change", () => this.draw());
    this.scene = new T.Scene();
    this.building = new T.Group();
    this.sun = new T.DirectionalLight(0xffecd0,1.03);
    this.fill = new T.HemisphereLight(0xfff8e9,0xbfcada,.77);
    this.sun.castShadow = true;
    this.sun.shadow.mapSize.set(2048,2048);
    this.sun.shadow.bias = -.00015;
    this.sun.shadow.normalBias = .035;
    this.ground = new T.Mesh(new T.PlaneGeometry(220,220),new T.ShadowMaterial({opacity:.18}));
    this.ground.rotation.x = -Math.PI/2;
    this.ground.receiveShadow = true;
    this.focus = new T.LineSegments(new T.EdgesGeometry(new T.BoxGeometry(1.015,1.015,1.015)),
      new T.LineBasicMaterial({color:0xffc53f,transparent:true,depthTest:false}));
    this.focus.visible = false;
    this.focus.renderOrder = 5;
    this.scene.add(this.sun,this.sun.target,this.fill,this.building,this.ground,this.focus);
    this.ray = new T.Raycaster();
    this.geometries = new Map();
    this.drawn = new Map();
    let pointer;
    canvas.addEventListener("pointerdown", e => { pointer = [e.clientX,e.clientY]; });
    canvas.addEventListener("click", e => {
      if (pointer && Math.hypot(e.clientX-pointer[0],e.clientY-pointer[1])<4) this.pick(e);
    });
    this.resize();
  }

  async load() {
    const image = new Image();
    image.src = "data:image/png;base64,"+BOOK.atlas;
    [this.xyz,this.uv,this.tags] = await Promise.all([inflate(BOOK.xyz,Int16Array),
      inflate(BOOK.uv,Uint16Array),inflate(BOOK.tags,Int8Array),image.decode()]);
    const T = THREE;
    const texture = new T.Texture(image);
    texture.flipY = false;
    texture.encoding = T.sRGBEncoding;
    texture.magFilter = T.NearestFilter;
    texture.minFilter = T.LinearMipmapLinearFilter;
    texture.needsUpdate = true;
    this.solid = new T.MeshLambertMaterial({map:texture,alphaTest:.39});
    this.glass = new T.MeshLambertMaterial({map:texture,transparent:true,side:T.DoubleSide,
      depthWrite:false,opacity:.88});
    this.depth = new T.MeshDepthMaterial({map:texture,alphaTest:.39,depthPacking:T.RGBADepthPacking});
  }

  resize() {
    const {clientWidth:w,clientHeight:h} = this.canvas;
    this.renderer.setSize(w,h,false);
    this.camera.aspect = w/h;
    this.camera.updateProjectionMatrix();
    this.draw();
  }

  draw() {
    if (this.pending) return;
    this.pending = requestAnimationFrame(() => {
      this.pending = 0;
      this.renderer.render(this.scene,this.camera);
    });
  }

  shape(id,clear) {
    const k = 2*id+clear;
    if (this.geometries.has(k)) return this.geometries.get(k);
    const points = [], pixels = [], indices = [];
    for (let face=BOOK.offsets[id];face<BOOK.offsets[id+1];face++) {
      if (this.tags[face*2+1]!==clear) continue;
      const base = points.length/3;
      for (let i=0;i<12;i++) points.push(this.xyz[12*face+i]/512);
      for (let i=0;i<8;i++) pixels.push(this.uv[8*face+i]/65535);
      indices.push(base,base+1,base+2,base,base+2,base+3);
    }
    let geometry = null;
    if (points.length) {
      geometry = new THREE.BufferGeometry();
      geometry.setIndex(indices);
      geometry.setAttribute("position",new THREE.Float32BufferAttribute(points,3));
      geometry.setAttribute("uv",new THREE.Float32BufferAttribute(pixels,2));
      geometry.computeVertexNormals();
    }
    this.geometries.set(k,geometry);
    return geometry;
  }

  async rows(house,edition) {
    const key = house.region+"/"+house.id+"/"+edition;
    if (this.drawn.has(key)) return this.drawn.get(key);
    const raw = await inflate(house[edition], Int16Array);
    const rows = [];
    for (let i=0;i<raw.length;i+=5) rows.push(raw.subarray(i,i+5));
    if (this.drawn.size>=12) this.drawn.delete(this.drawn.keys().next().value);
    this.drawn.set(key,rows);
    return rows;
  }

  clear() {
    this.focus.visible = false;
    this.select(null);
    this.draw();
  }

  pick(e) {
    const bounds = this.canvas.getBoundingClientRect();
    this.ray.setFromCamera(new THREE.Vector2(2*(e.clientX-bounds.left)/bounds.width-1,
      1-2*(e.clientY-bounds.top)/bounds.height),this.camera);
    const hit = this.ray.intersectObjects(this.building.children)[0];
    if (!hit) return this.clear();
    const [x,y,z,id] = hit.object.userData.rows[hit.instanceId];
    this.focus.position.set(x+.5,y+.5,z+.5);
    this.focus.visible = true;
    const house = this.house;
    const [dx,dz] = turnPoint(x-Math.floor(house.size[0]/2),z-Math.floor(house.size[1]/2),house.turn);
    const [a,b,c] = house.position;
    this.select(BOOK.states[id],[a+dx,b+y,c+dz]);
    this.draw();
  }

  build(house,rows,limit,inside) {
    this.clear();
    this.house = house;
    const T = THREE, groups = new Map(), filled = new Set();
    // 围院的实心高台有数万格。按当前剖切高度保留可见外壳，避免反复绘制台基内部。
    const width = house.size[0]+2;
    const plane = width*(house.size[1]+2);
    const key = (x,y,z) => x+z*width+y*plane;
    const neighbours = [1,-1,width,-width,plane,-plane];
    for (const [x,y,z,id] of rows) {
      if (y<=limit && BOOK.full[id]===1) filled.add(key(x,y,z));
    }
    for (const row of rows) {
      const [x,y,z,id] = row;
      if (y>limit) continue;
      const k = key(x,y,z);
      if (filled.has(k) && neighbours.every(d=>filled.has(k+d))) continue;
      if (!groups.has(id)) groups.set(id,[]);
      groups.get(id).push(row);
    }
    for (const mesh of [...this.building.children]) {
      this.building.remove(mesh);
      mesh.dispose();
    }
    const m = new T.Matrix4(), tint = new T.Color();
    for (const [id,batch] of groups) {
      for (const clear of [0,1]) {
        const geometry = this.shape(id,clear);
        if (!geometry) continue;
        const mesh = new T.InstancedMesh(geometry,clear?this.glass:this.solid,batch.length);
        mesh.castShadow = !clear;
        mesh.receiveShadow = true;
        mesh.frustumCulled = false;
        mesh.customDepthMaterial = this.depth;
        mesh.userData.rows = batch;
        batch.forEach(([x,y,z],i) => {
          mesh.setMatrixAt(i,m.makeTranslation(x,y,z));
          const top = key(x,y+1,z);
          const shade = [1,-1,width,-width].filter(d => filled.has(top+d)).length;
          const brightness = 1-shade*.074;
          const lamp = BOOK.glow[id]/15;
          mesh.setColorAt(i,tint.setRGB(brightness+lamp*.8,brightness+lamp*.43,brightness+lamp*.12));
        });
        mesh.instanceColor.needsUpdate = true;
        mesh.instanceMatrix.needsUpdate = true;
        this.building.add(mesh);
      }
    }
    const [w,d] = house.size;
    this.ground.position.set(w/2,-1.012,d/2);
    this.ground.visible = !inside;
    const span = Math.hypot(w,d)*.65+4;
    this.sun.target.position.set(w/2,2,d/2);
    const [u,v] = turnPoint(54,38,house.face);
    this.sun.position.copy(this.sun.target.position).add(new T.Vector3(u,77,v));
    Object.assign(this.sun.shadow.camera,{left:-span,right:span,top:span,bottom:-span,near:1,far:180});
    this.sun.shadow.camera.updateProjectionMatrix();
    this.fill.intensity = inside ? 1.02 : .76;
    this.renderer.shadowMap.needsUpdate = true;
    this.draw();
  }

  look(house,mode,rows,limit) {
    const T = THREE, [w,d] = house.size;
    const eye = this.camera.position, center = this.controls.target;
    this.controls.maxDistance = Math.max(160,Math.max(w,d)*6);
    if (rooms.includes(mode)) {
      const [from,to] = house.rooms[rooms.indexOf(mode)];
      eye.fromArray(from);
      center.fromArray(to);
      this.camera.fov = 73;
    } else {
      const plan = floors.includes(mode);
      this.camera.fov = plan ? 27 : 32;
      const [x,z] = turnPoint(mode==="front"?0:.64,1,house.face);
      const forward = new T.Vector3(x,plan?2.85:mode==="front"?.17:.67,z).normalize();
      const right = new T.Vector3().crossVectors(this.camera.up,forward).normalize();
      const up = new T.Vector3().crossVectors(forward,right);
      const y = Math.min(Math.max(...house.heights),limit);
      center.set(w/2,plan?y*.49:y*.39,d/2);
      const slope = Math.tan(this.camera.fov*Math.PI/360);
      let distance = 0;
      const delta = new T.Vector3();
      for (const [a,b,c] of rows) {
        if (b>limit) continue;
        delta.set(a+.5,b+.5,c+.5).sub(center);
        const side = (Math.abs(delta.dot(right))+.76)/(.89*this.camera.aspect);
        const high = (Math.abs(delta.dot(up))+.8)/.8;
        distance = Math.max(distance,Math.max(side,high)/slope+delta.dot(forward)+.65);
      }
      eye.copy(center).addScaledVector(forward,distance);
    }
    this.camera.updateProjectionMatrix();
    this.controls.update();
    this.draw();
  }
}
