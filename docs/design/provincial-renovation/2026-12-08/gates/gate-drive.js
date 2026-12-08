// 门扇、绞盘和两道链条共用同一个以格为单位的行程。
(function () {
  const T = window.THREE;
  const turnAxis = new T.Vector3(0, 0, 1);
  const duration = 2100;
  const menus = new WeakMap();

  function makeWheel(parent, parts, x, y, z, radius, handwheel) {
    const pivot = new T.Group();
    pivot.position.set(x, y, z);
    parent.add(pivot);
    const boxes = [[0, -.24, 0, .48, .48, .65, 'trim']];
    for (let i = 0; i < 12; i++) {
      const angle = i * Math.PI / 6;
      const cx = radius * Math.sin(angle), cy = -radius * Math.cos(angle);
      boxes.push([cx, cy-.09, 0, radius*.55, .18, .24, handwheel?'copper':'metal', angle]);
      if (!handwheel) boxes.push([cx*1.09, cy*1.09-.09, 0, .16, .18, .19, 'trim', angle]);
      if (i % 3 === 0) boxes.push([cx*.50, cy*.50-radius*.47, 0, .14, radius*.94, .22, 'trim', angle]);
    }
    if (handwheel) boxes.push([radius, -.10, -.22, .22, .23, .56, 'wood']);
    parts(pivot, boxes);
    return pivot;
  }

  // 在一对相同半径的链轮上绕出两段直边和两个半圆。竖链复用同一条轨迹。
  function makeChain(parent, parts, x, y, z, halfLength, radius, vertical) {
    const group = new T.Group();
    group.position.set(x,y,z);
    group.rotation.z = vertical ? Math.PI/2 : 0;
    parent.add(group);
    const straight = 2*halfLength, arc = Math.PI*radius;
    const perimeter = 2*(straight+arc), count = Math.ceil(perimeter/.31);
    const mesh = parts(group, Array.from({length:count},(_,i)=>[0,0,0,1,1,1,i%2?'metal':'copper']));
    const pos = new T.Vector3(), rot = new T.Quaternion(), size = new T.Vector3(), matrix = new T.Matrix4();
    return distance => {
      for (let i=0; i<count; i++) {
        const t=(perimeter+i*perimeter/count+distance)%perimeter;
        let angle=0;
        if(t<straight) pos.set(-halfLength+t,radius,0);
        else if(t<straight+arc) {
          angle=-(t-straight)/radius;
          pos.set(halfLength-radius*Math.sin(angle),radius*Math.cos(angle),0);
        } else if(t<2*straight+arc) {
          angle=-Math.PI;
          pos.set(halfLength-(t-straight-arc),-radius,0);
        } else {
          angle=-Math.PI-(t-2*straight-arc)/radius;
          pos.set(-halfLength-radius*Math.sin(angle),radius*Math.cos(angle),0);
        }
        size.set(perimeter/count*1.10,i%2?.17:.12,i%2?.14:.22);
        rot.setFromAxisAngle(turnAxis,angle);matrix.compose(pos,rot,size);mesh.setMatrixAt(i,matrix);
      }
      mesh.instanceMatrix.needsUpdate=true;
    };
  }

  function install(group, gate, parts) {
    const half=gate.span/2, travel=half+.38, top=gate.spring+3.2;
    const z=-gate.depth/2-1.22, sill=-2.0, axle=top+1.08, radius=.57;
    const end=half*.5+travel+.96, wheelY=2.35, wheelZ=z-2.0, sideZ=z-1.46;
    const fixed=[];
    for (const s of [-1,1]) {
      const x=s*(half+travel/2+.25), w=travel+.55;
      fixed.push([x,sill,z-.80,w,top-sill+.32,.32,'stone'],
        [x,top-.06,z-.81,w+.24,.45,.58,'cut'],
        [s*(half+travel+.5),sill,z,.55,top-sill+.4,1.8,'cut'],
        [s*end,top-.1,z,.55,1.67,.54,'metal'],
        [s*end,axle-.17,z-.35,.35,.34,1,'trim']);
      for (let j=1;j<=2;j++) fixed.push([x,(top-sill)*j/3+sill,z-.99,w+.06,.32,.20,'cut']);
    }
    fixed.push([0,top+.03,z+.31,2*end+1.2,.28,.43,'metal'],
      [0,axle+radius+.28,z+.19,2*end+1.7,.23,.94,'cut'],
      [-end,wheelY-.45,wheelZ+.85,1.15,.98,1.2,'cut'],
      [-end,wheelY-.18,wheelZ+.38,.37,.36,1.44,'metal'],
      [-end,axle-.22,z-.74,.44,.44,1.8,'metal']);
    parts(group,fixed);
    const leaves=[];
    for(const s of [-1,1]){
      const node=new T.Group();node.position.z=z+s*.024;group.add(node);
      const w=half+.18, panels=Math.ceil(w/.79), pw=w/panels, face=[];
      // 榫口在门中线交叠，墨铁包边和门钉在门内外各做一面。
      for(let j=0;j<panels;j++) face.push([-w/2+(j+.5)*pw,sill,0,pw+.003,top-sill,.62,j%3===1?'plank':'wood']);
      for(const front of [-1,1]){
        for(const height of [1.12,gate.spring*.72,top-1.04]){
          face.push([0,height,front*.34,w,.35,.10,'metal']);
          for(let j=0;j<panels;j++)face.push([-w/2+(j+.5)*pw,height+.09,front*.41,.15,.15,.1,'copper']);
        }
        face.push([-s*(w/2-.14),sill,front*(s<0?.36:.39),.26,top-sill,.09,'copper']);
      }
      const attach=s<0?axle+radius:axle-radius;
      face.push([0,top-.04,0,.32,attach-top+.13,.40,'metal'],[0,attach-.12,0,.53,.24,.37,'trim']);
      parts(node,face);leaves.push(node);
    }
    const hoists=[makeWheel(group,parts,-end,axle,z,radius,false),makeWheel(group,parts,end,axle,z,radius,false),
      makeWheel(group,parts,-end,axle,sideZ,radius,false),makeWheel(group,parts,-end,wheelY,sideZ,radius,false)];
    const handle=makeWheel(group,parts,-end,wheelY,wheelZ,1.1,true);
    const topChain=makeChain(group,parts,0,axle,z,end,radius,false);
    const sideChain=makeChain(group,parts,-end,(axle+wheelY)/2,sideZ,(axle-wheelY)/2,radius,true);
    let amount=0,target=0,frame=0,start=0,from=0,draw=()=>{};
    function pose(){
      const shift=travel*amount;
      for(let i=0;i<2;i++) leaves[i].position.x=(i?1:-1)*(half/2+travel-shift);
      for(const wheel of [...hoists,handle])wheel.rotation.z=-shift/radius;
      topChain(shift);sideChain(shift);
    }
    function advance(now){
      const t=Math.min(1,(now-start)/(duration*Math.max(.001,Math.abs(target-from))));
      amount=from+(target-from)*t*t*(3-2*t);pose();draw();
      frame=t<1?requestAnimationFrame(advance):0;
    }
    pose();
    const drive={id:gate.id,span:gate.span,handle,z,sill,top,halfOpening:()=>Math.max(0,travel*(1-amount)-.09),
      get closing(){return !!target}, get progress(){return amount},
      toggle(render){
        cancelAnimationFrame(frame);draw=render;from=amount;target=1-target;start=performance.now();frame=requestAnimationFrame(advance);
      }};
    group.userData.gateDrive=drive;
    return drive;
  }

  // 同一座门的按钮和模型上的手轮都操作该门的机关。
  function controls(scene,camera,canvas,button,render){
    const ray=new T.Raycaster(),point=new T.Vector2();
    let active,down;
    function select(id){
      active=id ? scene.children.find(node=>node.userData.gateDrive?.id===id) : null;
      button.hidden=!active;button.style.display=active?'':'none';
      if(active){button.textContent=active.userData.gateDrive.closing?'开门':'关门';button.setAttribute('aria-label',button.textContent);}
    }
    function toggle(){
      if(!active)return;
      active.userData.gateDrive.toggle(render);select(active.userData.gateDrive.id);
    }
    button.onclick=toggle;
    canvas.addEventListener('pointerdown',e=>{down=[e.clientX,e.clientY]});
    canvas.addEventListener('pointerup',e=>{
      if(!down||!active||Math.hypot(e.clientX-down[0],e.clientY-down[1])>5)return;
      down=null;const drive=active.userData.gateDrive;
      if(active.worldToLocal(camera.getWorldPosition(new T.Vector3())).z>=drive.z)return;
      const r=canvas.getBoundingClientRect();
      point.set((e.clientX-r.left)*2/r.width-1,1-(e.clientY-r.top)*2/r.height);
      ray.setFromCamera(point,camera);
      if(ray.intersectObject(drive.handle,true).length)toggle();
    });
    menus.set(scene,select);select(null);
    return select;
  }

  // 由路线与门扇平面的交点换算成滑条里程。两座门相继经过时停在先遇到的门口。
  const crossings=new WeakMap();
  function limitWalk(scene,points,previous,wanted,flat=false){
    let records=crossings.get(points);
    if(!records){
      records=[];let total=0;
      const gates=scene.children.filter(n=>n.userData.gateDrive);
      for(let j=1;j<points.length;j++){
        const a=new T.Vector3(...points[j-1]),b=new T.Vector3(...points[j]);
        const len=flat?Math.hypot(b.x-a.x,b.z-a.z):a.distanceTo(b);
        for(const node of gates){
          const drive=node.userData.gateDrive;
          const p=node.worldToLocal(a.clone()),q=node.worldToLocal(b.clone()),dz=q.z-p.z;
          if(Math.abs(dz)<1e-7)continue;
          const t=(drive.z-p.z)/dz;
          if(t<0||t>=1)continue;
          const x=p.x+(q.x-p.x)*t,y=p.y+(q.y-p.y)*t;
          if(Math.abs(x)>drive.span/2||y<drive.sill-.2||y>drive.top)continue;
          records.push({drive,x,at:total+t*len,margin:.8*len/Math.abs(dz)});
        }
        total+=len;
      }
      for(const r of records){r.at/=total;r.margin/=total}
      crossings.set(points,records);
    }
    let stop=wanted,hit;
    for(const r of records){
      if(Math.abs(r.x)+.32<r.drive.halfOpening())continue;
      const n=wanted>previous?r.at-r.margin:r.at+r.margin;
      if(wanted>previous && previous<=r.at && stop>n){stop=Math.max(previous,n);hit=r.drive.id}
      if(wanted<previous && previous>=r.at && stop<n){stop=Math.min(previous,n);hit=r.drive.id}
    }
    menus.get(scene)?.(hit);
    return stop;
  }
  window.ProvinceGateDrive={install,controls,limitWalk};
})();
