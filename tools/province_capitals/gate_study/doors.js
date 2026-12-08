'use strict';
const doorMaterials={};

async function prepareDoors(){
  for(const id of ['study-iron','study-plank','current-iron','current-plank']){
    const map=await new THREE.TextureLoader().loadAsync(id+'.png');
    map.magFilter=THREE.NearestFilter;
    doorMaterials[id]=new THREE.MeshLambertMaterial({map});
  }
  scene.add(new THREE.AmbientLight(0xffffff,.75));
  const light=new THREE.DirectionalLight(0xfff3db,.5);light.position.set(-4,10,7);scene.add(light);
}

function createDoor(shot,study){
  const leaves=new THREE.Group();
  leaves.position.fromArray(shot.door);
  leaves.rotation.y=shot.facing==='north'?Math.PI:0;
  const span=shot.span;
  const half=span/2,h=shot.height;
  for(const side of [-1,1]){
    const leaf=new THREE.Group();leaf.userData.side=side;leaves.add(leaf);
    const box=(mat,x,y,z,w,height,d)=>{
      const mesh=new THREE.Mesh(new THREE.BoxGeometry(w,height,d),doorMaterials[(study?'study-':'current-')+mat]);
      mesh.position.set(x,y+height/2,z);leaf.add(mesh);
    };
    const n=Math.ceil(half),pitch=half/n;
    for(let i=0;i<n;i++)box('plank',(i+.5-n/2)*pitch,0,0,pitch-.018,h,.53);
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
  scene.add(leaves);
  let travel=0,closed=false,animation=null;
  function position(){
    for(const leaf of leaves.children)leaf.position.x=leaf.userData.side*(span/4+(span/2+.3)*(1-travel));
  }
  position();
  function tick(now,prev){
    travel=Math.min(1,Math.max(0,travel+(closed?1:-1)*(now-prev)/2100));
    position();
    renderer.render(scene,camera);
    animation=travel===(closed?1:0)?null:requestAnimationFrame(t=>tick(t,now));
  }
  return {
    get closed(){return closed;},
    toggle(){
      closed=!closed;
      cancelAnimationFrame(animation);
      const prev=performance.now();
      animation=requestAnimationFrame(t=>tick(t,prev));
    },
    dispose(){
      cancelAnimationFrame(animation);
      scene.remove(leaves);
      leaves.traverse(part=>part.geometry?.dispose());
    }
  };
}
