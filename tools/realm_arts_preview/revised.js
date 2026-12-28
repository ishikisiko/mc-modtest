'use strict'

// Scene props provide readable examples of cover and gaps in selected designs.
const PREVIOUS_PREVIEW_NAMES = {
  jiaofeng_jianzhen: '交锋剑阵',
  dilong_liezhen: '地龙裂阵',
  guanchen_longji: '贯辰龙脊',
  wutong_zaichun: '梧桐载春',
  wudu: '雾渡',
  yupu_xingzhou: '玉瀑行舟',
}
const TERRAIN = {
  hetu_cangfeng: {walls:[[0,15,6.4,4.1,7.8]]},
  geshan_toujin: {walls:[[0,11,9.8,1.8,6.6]]},
  chilun_xunye: {walls:[[-4,20,5.2,4,6.4],[5,29,5,4.5,8]]},
  fentian_yizhu: {walls:[[5,18,10,3.9,10.4],[-10,27,5.5,5,6.5]]},
}
function terrainFor(id) { return TERRAIN[id] || {} }
function onObstacle(terrain, p) {
  return (terrain.walls || []).some(([x,z,w,d])=>Math.abs(p[0]-x)<w*.5 && Math.abs(p[2]-z)<d*.5)
}
function drawTerrain(p, terrain) {
  const faces=[]
  for(const [x,z,w,d,h] of terrain.walls || []) {
    const rows=Math.ceil(h/1.4)
    for(let i=0;i<rows;i++) for(let j=0;j<4;j++) {
      const row=h/rows
      p.faces(faces,[x+w*(j-1.5)/4,row*(i+.5),z],[w/4-.035,row-.04,d],
        tint([84,95,112],.78+noise(i*13+j)*.43),{edge:.5,grain:4})
    }
  }
  p.sorted(faces)
}
function mountainSites(e) {
  return Array.from({length:9},(_,i)=>ringPoint(e,i*TAU/9,e.a*(.56+.23*noise(i*4+2))))
}
function faultAreas(e) {
  return [{...e,fx:'stone',a:e.a*.41},
    {...e,fx:'stone',a:e.a*.46,x:position(e,e.a*.54)[0],z:position(e,e.a*.54)[2]}]
}
function distinctAreas(e) {
  if (e.fx==='longFault') return faultAreas(e)
  if (e.fx==='cityRain') return Array.from({length:5},(_,i)=>{
    const at=position(e,0,e.b*(i/5-.4))
    return {...e,fx:'rain',x:at[0],z:at[2],b:e.b*.156}
  })
  return mountainSites(e).map(at=>({...e,fx:'stone',a:e.a*.136,x:at[0],z:at[2]}))
}
function sightSource(e,u) {
  if(e.fx==='sunSweep') return position(e,e.a*(.18+.65*u),e.b*(.45-u*.9))
  return eventCenter(e)
}
function inCover(terrain,e,p,u) {
  if(!['sunSweep','incense'].includes(e.fx)) return false
  const [ax,,az]=sightSource(e,u)
  return terrain.walls?.some(([x,z,w,d])=>{
    let low=0,high=1
    for(const [from,to,min,max] of [[ax,p[0],x-w/2,x+w/2],[az,p[2],z-d/2,z+d/2]]) {
      const delta=to-from
      if(Math.abs(delta)<.001) { if(from<min || from>max) return false; continue }
      const a=(min-from)/delta,b=(max-from)/delta
      low=Math.max(low,Math.min(a,b)); high=Math.min(high,Math.max(a,b))
      if(high<low) return false
    }
    return true
  })
}
function castShadow(p,e,v) {
  const [ax,,az]=sightSource(e,v.u)
  for(const [x,z,w,d] of v.terrain.walls || []) {
    const a=[x-w*.5,.043,z-d*.5], b=[x+w*.5,.043,z+d*.5]
    const away=q=>{
      const d=Math.hypot(q[0]-ax,q[2]-az)||1
      return add(q,[(q[0]-ax)*e.a*.42/d,0,(q[2]-az)*e.a*.42/d])
    }
    const rim=[a,[b[0],.043,a[2]],b,[a[0],.043,b[2]]].sort((q,r)=>
      Math.atan2(q[0]-ax,q[2]-az)-Math.atan2(r[0]-ax,r[2]-az))
    p.poly([rim[0],rim[3],away(rim[3]),away(rim[0])],rgba([5,12,27],v.opacity*.72))
  }
}

function travellingPose(art,t) {
  const e=art.events[0], motion=art.motion
  if(!['gateRun','sailJump','waterRide','orbitStep'].includes(motion) || t<e.t) return null
  const f=clamp((t-e.t)/(e.d*.84)), q=smooth(f)
  const [ready,act]=POSES[motion]
  const pose=vectorMix(act,[-11,-7,6,-6,0,0,-4,3],smooth((f-.87)/.13))
  if(motion==='gateRun') {
    pose[6]=Math.sin(f*PI*12)*37;pose[7]=-pose[6]
    return {values:pose,at:[Math.sin(f*PI*8)*(.62*Math.sin(f*PI)),Math.abs(Math.sin(f*PI*5))*.52,35*q],
      twist:Math.sin(f*PI*10)*.42}
  }
  if(motion==='sailJump') return {values:vectorMix(ready,pose,q),at:[0,Math.sin(PI*f)*7.9,16*q],twist:Math.sin(PI*f)*.3}
  if(motion==='waterRide') return {values:pose,at:[0,Math.sin(f*PI)*.94,4.6*q],twist:Math.sin(PI*f)*.21}
  const eclipse=art.id==='rishi_jianlun'
  return {values:pose,at:[eclipse?Math.sin(q*PI)*2.3:7*Math.sin(q*PI/2),0,eclipse?12*q:4*q],
    twist:eclipse?Math.sin(f*PI)*.42:q*1.27}
}
function heldGesture(art,t,pose,twist) {
  const key={cangyu_chencheng:'cityRain',fuyue_hengdu:'movingMountain',guanchen_longji:'skyLance'}[art.id]
  if (!key) return {pose,twist}
  const e=art.events.find(e=>e.fx===key)
  const u=(t-e.t)/e.d
  if (u<0 || u>=.94) return {pose,twist}
  const strength=(1-smooth((u-.76)*5))*smooth(u*16+.1)
  if(key==='cityRain') {
    const press=Math.max(0,Math.sin((u-.08)*TAU*7.5))**2
    const arms=vectorMix([-149,-142,25,-22,-8,11,-16,12],[-59,-64,17,-20,29,27,-9,10],press)
    return {pose:vectorMix(pose,arms,strength),twist}
  }
  if(key==='movingMountain') {
    const turn=smooth(u*2.7)
    const arms=vectorMix([-152,-121,28,-30,-12,8,-11,14],[-92,-102,47,-25,17,23,-13,15],turn)
    return {pose:vectorMix(pose,arms,strength),twist:twist-1.42*turn*strength}
  }
  const lower=smooth((u-.09)*2.8)
  const arms=vectorMix([-172,-149,27,-33,-13,7,14,-14],[-104,-67,19,-26,22,16,-17,14],lower)
  return {pose:vectorMix(pose,arms,strength),twist}
}
function effectAt(art,event,pose) {
  if(art.id==='rishi_jianlun') return {...event,x:event.x+pose.at[0],z:event.z+pose.at[2]}
  return event
}
function demoHitTime(e,base) {
  if(e.fx==='cityRain') {
    const row=distinctAreas(e).findIndex(part=>inside(part,base[0],base[2]))
    return .16 + Math.max(0,row)*.132
  }
  if(e.fx==='pressure' || e.fx==='hangingRoof') return .62
  if(e.fx==='thunderBell') return .48
  if(e.form==='line') {
    const [,,along]=rotateY([base[0]-e.x,0,base[2]-e.z],-angle(e.turn))
    return .12+.37*clamp(along/e.a)
  }
  return .22
}
function demoMotion(base,e,u,impact,ally,index) {
  if(!e) return base
  if(e.mode==='air' && !ally) return add(base,[0,(3.3+index*.36)*(1-smooth(u*2.4)),0])
  if(e.mode==='leash' && !ally) return add(base,[Math.sin(u*TAU*1.25+index)*.94,0,Math.sin(u*PI)*.35])
  const lift=e.mode==='lift'?(e.fx==='updraft'||e.fx==='waterSiphon'?2.3:1)*impact:0
  if(e.fx==='movingMountain') return add(base,[4.2*impact,.62*impact,0])
  const nudge=!ally && ['pull','push'].includes(e.mode)?(e.mode==='pull'?-1:1)*.62*impact:0
  return add(base,[0,lift,nudge])
}
function statusSpark(p,e,at,u,ally,[color,,core]) {
  if(ally || !['silence','leash'].includes(e.mode)) return
  const base={x:at[0],z:at[2]}
  p.glow(ringPath(base,.93,.1,0,TAU,16),color,core,.58+.2*Math.sin(u*TAU*4),1)
}

function glowLine(p,points,v,factor=1,width=1.3) {
  p.glow(points,v.color,v.core,v.opacity*factor,width)
}
function segment(p,at,vertices,heading,v,alpha=.61) {
  const q=vertices.map(pt=>add(at,rotateY(pt,heading)))
  p.poly(q,rgba(v.color,v.opacity*alpha),rgba(v.core,v.opacity*.64),.9)
  return q
}
function block(p,center,size,rgb,v,{turn=0,grain=3,opacity=v.opacity}={}) {
  const faces=[]
  p.faces(faces,[0,0,0],size,rgb,{map:q=>add(center,rotateY(q,turn)),edge:.52,grain,opacity})
  p.sorted(faces)
}
function groundLight(p,e,v,amount=1) {
  const at=eventCenter(e)
  p.aura(at,Math.max(16,v.scale*radius(e)*1.48),v.color,v.opacity*.31*amount)
}
function traces(p,e,v,height,count=13) {
  for(let i=0;i<count;i++) {
    const q=(v.u*1.8+noise(i*7.4))%1
    const at=add(sample(e,i,80+e.z),[Math.sin(i)*q*e.h*.15,height*q,.22])
    p.bead(at,1.2+noise(i*3)*.92,i%4?v.core:v.accent,v.opacity*Math.sin(q*PI)*.81)
  }
}

function scabbard(p,e,v) {
  const rise=smooth(v.u*5.2), h=e.h*rise
  const lean=1-.68*smooth(v.u*2.1)+.14*Math.sin(v.u*PI*6)
  for(const s of [-1,1]) {
    for(let i=0;i<9;i++) {
      const z=(i+.56)*e.a/9
      const foot=position(e,z,s*e.b*.48,.04),tip=position(e,z-e.a*.028,s*e.b*.22*lean,h*(.7+.3*noise(i)))
      const heel=position(e,z+e.a*.056,s*e.b*.55,h*.16)
      swordModel(p,tip,heel,e.b*.117,angle(e.turn)+PI*.25,{...v,opacity:v.opacity*.9})
      glowLine(p,[foot,heel,tip],v,.58,1)
    }
    glowLine(p,[position(e,0,s*e.b*.47,.07),position(e,e.a,s*e.b*.47,.07)],v,.71,1.5)
  }
  groundLight(p,e,v)
}
function detour(p,e,v) {
  const {h,a,b}=e, sign=Math.sign(e.x), f=smooth(v.u*1.58)
  const edge=(t,y)=>position(e,a*t,sign*b*.44*Math.sin(t*PI)**1.45,y)
  const begin=Math.max(0,f-.58)
  for(let j=0;j<5;j++) {
    const path=Array.from({length:30},(_,i)=>{
      const t=mix(begin,f,i/29)
      return add(edge(t,h*(.07+j*.055+i/29*.025)),[sign*j*b*.091,0,0])
    })
    ribbon(p,path,()=>0,t=>h*(.13+.29*Math.sin(t*PI))*(1-.12*j),
      {...v,opacity:v.opacity*(.87-.14*j)})
  }
  const tip=edge(f,h*.21)
  swordModel(p,tip,edge(Math.max(0,f-.32),.8),b*.28,angle(e.turn),v)
  p.aura(tip,36,v.color,v.opacity*.55)
}
function gateways(p,e,v) {
  const open=smooth(v.u*4.2)
  for(let i=0;i<5;i++) {
    const d=4.3+i*7.35,z=position(e,d)[2]
    const active=Math.exp(-1.9*Math.abs(v.pose.at[2]-z))
    const hint=.36+.57*active
    const width=e.b*(.44+.035*Math.sin(i))
    const h=e.h*(.56+.31*noise(i*22))*open
    if(v.u*7<i*.46) continue
    const points=[position(e,d,-width,.13),position(e,d,-width,h*.68),position(e,d,-width*.61,h),
      position(e,d,width*.61,h),position(e,d,width,h*.68),position(e,d,width,.13)]
    glowLine(p,points,v,hint,1.25+active*2.3)
    p.poly(points,rgba(v.color,v.opacity*.065+active*.07))
    for(const s of [-1,1]) {
      swordModel(p,position(e,d,s*width*.9,h*.72),position(e,d,s*width*.26,h*.98),width*.135,PI/2,
        {...v,opacity:v.opacity*hint})
      p.aura(position(e,d,s*width,.18),17,v.color,v.opacity*hint*.6)
    }
  }
  for(let i=0;i<14;i++) {
    const d=v.pose.at[2]-i*.63
    if(d>0) p.bead(position(e,d,(i%2===0?1:-1)*.5,.14),1.6,v.core,v.opacity*(1-i/15))
  }
}
function swordwall(p,e,v) {
  const rise=smooth(v.u*4.4), close=smooth((v.u-.22)*3.25)
  const slabA=position(e,1,0,e.h*.8*rise),slabB=position(e,e.a*.98,0,e.h*.76*rise)
  swordModel(p,slabB,slabA,e.b*.63,angle(e.turn),v)
  for(let i=0;i<16;i++) {
    const f=(i+.5)/16
    const h=e.h*(.31+.31*noise(i*3.8))*rise
    const d=e.a*(.5+(f-.5)*mix(1.06,.88,close))
    const tip=position(e,d,0,.055),top=position(e,d+(f-.5)*e.a*.09,0,h)
    const pt=position(e,d,e.b*.5*mix(1,.4,close),h*.38)
    const back=position(e,d,-e.b*.5*mix(1,.4,close),h*.26)
    p.poly([tip,pt,top,back],rgba(i%2?v.color:v.accent,v.opacity*.46),rgba(v.core,v.opacity*.62))
    glowLine(p,[tip,top],v,.76,1.3)
  }
  for(let y=0;y<3;y++) glowLine(p,[position(e,e.a*.08,0,e.h*(.13+y*.14)*rise),
    position(e,e.a*.92,0,e.h*(.14+y*.14)*rise)],v,.55+y*.1,1.4)
}
function blackwheel(p,e,v) {
  fires(p,{...e,fx:'eclipse'},v)
  for(let i=0;i<2;i++) {
    const a=v.u*TAU*2+i*PI
    const path=ringPath(e,(e.a+e.b)*.5,2,a-1.1,a+.38,24)
    ribbon(p,path,f=>f*e.h*.18,f=>e.h*(.07+.23*Math.sin(f*PI)),v)
    const tip=ringPoint(e,a+.35,e.a*.93,e.h*.33)
    const tail=ringPoint(e,a-.34,e.a*.91,e.h*.15)
    swordModel(p,tip,tail,e.h*.084,a+PI/2,v)
  }
  glowLine(p,ringPath(e,(e.a+e.b)*.5,.065,0,TAU,44),v,.6,1.5)
  traces(p,e,v,e.h*.48,24)
}

function hookstep(p,e,v) {
  const a=-.75+v.u*2.44
  const pivot=position(e,3.9,1.3,.2)
  const vec={x:pivot[0],z:pivot[2]}
  const points=ringPath(vec,e.a*.59,e.h*.21,a-.98,a+.45,30)
  ribbon(p,points,()=>0,f=>e.h*.35*Math.sin(PI*f),v)
  glowLine(p,[pivot,add(v.pose.at,[0,.8,0]),ringPoint(vec,a+.44,e.a*.6,e.h*.45)],v,.74,2.1)
  glowLine(p,ringPath(vec,e.a*.59,.06,-.67,1.62,28),v,.48,1)
}
function ridge(p,e,v) {
  for(let i=0;i<13;i++) {
    const at=(i+.45)/13,travel=smooth(v.u*3.5-at*.64)
    if(travel<.01) continue
    const z=e.a*at,w=Math.sin(i*2)*e.b*.33,h=e.h*(.55+.37*noise(i*12))*travel
    const tip=position(e,z,w,.075+(1-travel)*h),butt=position(e,z-4.5,w,h)
    swordModel(p,tip,butt,e.b*.144,angle(e.turn)+.45,v,true)
    glowLine(p,ringPath({x:tip[0],z:tip[2]},e.b*.13,.07,0,TAU,13),v,.52,1)
  }
  groundLight(p,e,v,.67)
}
function stakes(p,e,v) {
  const q=smooth(v.u*5), posts=[]
  for(let i=0;i<3;i++) {
    if(e.only!==undefined && e.only!==i) continue
    const f=.12+i*.38
    const at=e.part?[e.part.x,0,e.part.z]:position(e,e.a*f)
    const tip=add(at,[0,e.h*q,0]),heel=add(at,[0,.1,0])
    swordModel(p,tip,heel,e.b*.28,angle(e.turn)+.13,v,true)
    posts[i]=add(heel,[0,e.h*.11,0])
  }
  for(let i=0;i<3;i++) {
    if(!posts[i]) continue
    const h=posts[i], q=smooth(v.u*2.4-i*.19)
    const tip=add(h,[0,e.h*(1-.91*q),e.b*q*.54])
    swordModel(p,tip,h,e.b*.24,PI/2,v,true)
    glowLine(p,[h,tip,add(h,[0,0,e.b*.5])],v,.77,1.8)
  }
}
function cloudSail(p,e,v) {
  const at=v.pose.at,h=e.h
  const supports=[add(at,[-e.b*.65,-.07,-2.1]),add(at,[0,.18,-2.4]),add(at,[e.b*.65,-.07,-2.1]),add(at,[0,1.1,3.7])]
  p.poly(supports,rgba(v.color,v.opacity*.38),rgba(v.core,v.opacity*.86),1.5)
  for(let i=0;i<6;i++) {
    const t=(i+.5)/6
    glowLine(p,[vectorMix(supports[0],supports[2],t),supports[3]],v,.46,1.1)
  }
  const path=Array.from({length:24},(_,i)=>[Math.sin(i*.46)*e.b*.105,Math.max(.06,at[1]*(1-i/24)),Math.max(0,at[2]-i*.51)])
  ribbon(p,path,()=>-.08,f=>h*.13*Math.sin(f*PI),v)
  p.aura(add(at,[0,.23,0]),24,v.core,v.opacity*.47)
}
function windScreen(p,e,v) {
  const center=v.pose.at
  for(let i=0;i<4;i++) {
    const a=v.u*TAU+i*1.3
    const path=Array.from({length:24},(_,j)=>add(center,polar(a+j*.073,e.b*(.29+i*.047),.87+j/24*1.57)))
    glowLine(p,path,v,.56+i*.091,1.4)
  }
  const f=smooth(v.u*1.93), land=position(e,e.a*f,0,.45)
  const side=Array.from({length:22},(_,i)=>add(land,[e.b*(i/21-.5),e.h*(.14+.45*(1-f)),-i*.19]))
  ribbon(p,side,()=>0,t=>e.h*.28*Math.sin(t*PI),v)
}
function skyLance(p,e,v) {
  const f=smooth(v.u*1.48), depth=e.a*(.25+.64*f)
  const tip=position(e,depth,0,e.h*(.85-.8*f))
  const shaft=position(e,depth-e.a*.81,0,e.h*(1.14-.24*f))
  const width=e.b*.69, yaw=angle(e.turn)+.54
  const metal={...v,color:[86,195,183],core:[237,250,203],accent:[145,183,143]}
  const side=(pt,r)=>add(pt,rotateY([r,0,0],yaw))
  const collar=vectorMix(tip,shaft,.32), grip=vectorMix(tip,shaft,.92)
  p.poly([side(collar,-width*.078),side(grip,-width*.067),side(grip,width*.067),side(collar,width*.078)],
    rgba([75,139,126],v.opacity*.93),rgba(metal.core,v.opacity*.59),1)
  for(let j=0;j<16;j++) {
    const a=vectorMix(collar,grip,j/16), b=vectorMix(collar,grip,(j+.42)/16)
    p.poly([side(a,-width*.075),side(b,-width*.075),side(b,width*.075),side(a,width*.075)],
      rgba(j%3?metal.accent:metal.core,v.opacity*.75))
  }
  swordModel(p,tip,shaft,width,yaw,metal,true)
  for(let i=1;i<=3;i++) {
    const center=vectorMix(tip,shaft,.12+i*.21), ring={x:center[0],z:center[2]}
    glowLine(p,ringPath(ring,e.b*(.19+i*.067),center[1],v.u*2+i,v.u*2+i+TAU*.94,30),metal,.85,1.5+i*.22)
  }
  glowLine(p,[position(e,e.a*.84,-e.b*.48,.12),tip,position(e,e.a*.84,e.b*.48,.12)],v,.41,1.25)
  p.aura(tip,Math.max(20,width*v.scale*1.29),v.core,v.opacity*.53)
}
function splitGuard(p,e,v) {
  const z=e.a*.57, at=position(e,z,0,e.h*.58)
  const breakTime=smooth(v.u*2.2)
  p.aura(at,e.b*v.scale*.98,v.core,v.opacity*.45)
  for(let i=0;i<8;i++) {
    const a=i*TAU/8+noise(i)*.31
    const r=e.b*(.39+.28*breakTime)
    const point=(angle,r)=>add(at,[Math.cos(angle)*r,Math.sin(angle)*r,breakTime*e.a*.17])
    const shard=[point(a,r*.18),point(a-.29,r*.78),point(a+.07,r),point(a+.24,r*.66)]
    p.poly(shard,rgba(i%3?v.color:v.accent,v.opacity*.39),rgba(v.core,v.opacity*.84),1.2)
  }
  glowLine(p,[position(e,0,0,1.5),at],v,.79,3)
}
function updraft(p,e,v) {
  const rise=smooth(v.u*3.4)
  for(let i=0;i<6;i++) {
    const f=i/5,r=e.a*(.28+f*.41)
    const at=add(v.center,[Math.sin(i*2+v.u)*e.a*.15,e.h*(.06+.72*f)*rise,Math.cos(i*2)*e.a*.17])
    block(p,at,[r*1.33,e.h*.048,r],vectorMix([109,116,135],v.core,.54),v,{turn:i*.37,opacity:v.opacity*.36})
    glowLine(p,ringPath({x:at[0],z:at[2]},r*.83,at[1]+.16,v.u*TAU+i,v.u*TAU+i+4.3,28),v,.68,1.23)
  }
  for(let i=0;i<9;i++) {
    const at=sample(e,i,22), h=e.h*rise*(.48+.41*noise(i))
    glowLine(p,[add(at,[0,.08,0]),add(at,[-.3,h,0])],v,.22,1.06)
  }
  traces(p,e,v,e.h*.78,24)
}
function armguard(p,e,v) {
  const q=smooth(v.u*1.73)
  for(const s of [-1,1]) {
    const pivot=add(v.pose.at,[s*e.a*.47*q,e.h*.26,e.a*.57*q])
    const yaw=s*(.4+v.u*.84), h=e.h
    segment(p,pivot,[[-h*.17,-h*.12,0],[-h*.34,h*.19,-h*.14],[0,h*.37,0],
      [h*.31,h*.18,h*.24],[h*.29,-h*.19,h*.05],[0,-h*.22,0]],yaw,v,.81)
    segment(p,pivot,[[-h*.27,-h*.03,.1],[-h*.2,h*.25,.07],[h*.21,h*.22,.05],[h*.27,-h*.036,.09]],yaw,v,.35)
    glowLine(p,[add(pivot,[s*h*.2,-h*.16,.04]),add(pivot,[0,h*.33,.13])],v,.97,2.3)
    p.aura(pivot,Math.max(24,h*v.scale*.5),v.color,v.opacity*.6)
  }
}
function throughWall(p,e,v) {
  const wall=v.terrain.walls?.[0], divider=wall?wall[1]:e.a*.37
  const at=position(e,divider-1,0,2.7)
  const wave=position(e,mix(divider+1.1,e.a,smooth((v.u-.3)*1.8)),0,e.h*.24)
  const fade=.55+.26*Math.sin(v.u*PI)
  for(let i=0;i<4;i++) {
    const r=e.b*(.13+i*.11), a=v.u*2+i*.7
    glowLine(p,Array.from({length:32},(_,j)=>add(at,[Math.cos(a+j*TAU/31)*r,Math.sin(a+j*TAU/31)*r,0])),v,fade,1)
  }
  if(v.u>.28) {
    p.aura(wave,e.b*v.scale*1.5,v.color,v.opacity*.6)
    const pth=Array.from({length:25},(_,j)=>add(wave,[-e.b*.5+e.b*j/24,0,-Math.abs(j/24-.5)*4]))
    ribbon(p,pth,()=>-.2,f=>e.h*.55*Math.sin(PI*f),v)
  }
}
function pressure(p,e,v) {
  const descend=smooth(v.u*1.52)
  const y=e.h*(.98-.95*descend)
  const r=e.a*.91
  const flat = ringPath(e,r,y,.31,TAU+.31,12)
  p.poly(flat,rgba(v.accent,v.opacity*.26),rgba(v.core,v.opacity*.67),1.25)
  for(let i=0;i<6;i++) {
    const f=i/6,a=f*TAU
    const he=ringPoint(e,a,r,y),ground=ringPoint(e,a+.08,e.a*.98,.09)
    const fl=ringPoint(e,a+.32,r,y)
    p.poly([he,fl,ringPoint(e,a+.32,e.a,.13),ground],rgba(v.color,v.opacity*.15))
    glowLine(p,[he,ground],v,.66,1.34)
  }
  glowLine(p,ringPath(e,e.a,.074),v,.8,1.3)
  for(let i=0;i<30;i++) {
    const at=sample(e,i,42),fall=(v.u*2.1+noise(i*5.8))%1
    glowLine(p,[add(at,[0,y*(1-fall),0]),add(at,[0,y*(1-fall+.14),0])],v,.2+.43*noise(i*12),.95)
  }
}

function tuningFork(p,e,v) {
  for(let i=0;i<3;i++) {
    const base=position(e,e.a*(.2+.31*i),i%2?e.b*.21:-e.b*.21)
    const h=e.h*(.73+.12*i)*smooth(v.u*6-i*.35)
    const points=[add(base,[-e.b*.17,h,.05]),add(base,[-e.b*.11,h*.37,0]),
      add(base,[0,h*.17,0]),add(base,[e.b*.11,h*.37,0]),add(base,[e.b*.17,h,.05])]
    glowLine(p,points,v,.93,2.9)
    block(p,add(base,[0,h*.12,0]),[e.b*.18,h*.18,e.b*.13],v.color,v)
    const wave=clamp(v.u*1.7-i*.21)
    const r=e.b*(.15+.48*wave)
    ribbon(p,ringPath({x:base[0],z:base[2]},r,.08,-1.1,2.4,28),()=>.06,
      f=>e.h*.33*Math.sin(f*PI),{...v,opacity:v.opacity*Math.sin(PI*wave)})
  }
}
function crucible(p,e,v) {
  const base=position(e,e.a*.2,0,e.h*.56)
  const r=e.b*.34, yaw=.23+smooth(v.u*1.65)*.49
  const hot={...v,color:[255,184,48],core:[255,247,167],accent:[124,56,116]}
  for(let i=0;i<8;i++) {
    const a=i*TAU/8+yaw,b=a+TAU/8
    p.poly([add(base,polar(a,r)),add(base,polar(b,r)),add(base,polar(b,r*.61,-e.h*.32)),
      add(base,polar(a,r*.61,-e.h*.32))],rgba(i%2?[111,74,47]:[169,115,54],v.opacity*.89),
      rgba(v.core,v.opacity*.55))
  }
  p.aura(base,r*v.scale*1.9,hot.color,v.opacity*.66)
  glowLine(p,ringPath({x:base[0],z:base[2]},r,base[1],yaw,yaw+TAU,28),hot,1,2.1)
  for(let i=-1;i<=1;i++) {
    const start=position(e,e.a*.19,i*r*.32,.3)
    const top=add(base,[i*r*.3,-.15,r*.64])
    const route=Array.from({length:29},(_,j)=>{
      const f=j/28*smooth(v.u*1.76)
      return add(start,[(i*(.58+.45*Math.sin(f*3+i))+.18*Math.sin(f*12))*r*f,
        e.h*.04+.21*Math.sin(f*4),e.a*.78*f])
    })
    glowLine(p,[top,vectorMix(top,start,.57),start,...route],hot,.93,3.5)
    for(let j=5;j<route.length;j+=6) {
      const at=route[j],h=e.h*.22*smooth(v.u*3.2-j*.037)
      if(h>.08) crystal(p,at,r*.17,h,hot,i*2.3+j*.15)
    }
  }
}
function mirrorPane(p,at,w,h,turn,v) {
  return segment(p,at,[[-w,0,0],[-w*.73,h*.92,0],[w*.42,h,0],[w,.22,0],
    [w*.41,0,0]],turn,v,.42)
}
function returnMirror(p,e,v) {
  for(let i=0;i<3;i++) {
    const at=position(e,e.a*(.16+i*.34),0,1.1)
    const yaw=angle([-43,0,44][i]),w=e.b*.32,h=e.h*(.54+i*.055)
    const pane=mirrorPane(p,at,w,h*smooth(v.u*3.54-i*.19),yaw,v)
    glowLine(p,[pane[0],pane[2]],v,.81,1.28)
    const f=clamp(v.u*1.34-i*.08), impact=add(at,[0,h*.43,0])
    const caster=[0,1.4,.4], remote=add(impact,polar(yaw,e.a*.52,.18))
    if(f<.49) {
      const tip=vectorMix(caster,impact,f/.49)
      swordModel(p,tip,vectorMix(caster,impact,Math.max(0,f-.17)/.49),.56,yaw,v)
    } else {
      const tip=vectorMix(impact,remote,(f-.49)/.51)
      glowLine(p,[impact,tip],v,.89,1.72)
      swordModel(p,tip,vectorMix(impact,tip,.44),.86,yaw,{...v,color:v.core})
      p.aura(impact,24,v.core,v.opacity*.42)
    }
  }
}
function mirrorFold(p,e,v) {
  const q=smooth(v.u*2.1)
  for(let i=0;i<15;i++) {
    const at=position(e,e.a*(i+.41)/15,Math.sin(i*1.13)*e.b*.29,e.h*(.55-.48*q)*(.73+.26*noise(i*14)))
    const yaw=i*.84+q*1.34,w=e.b*(.07+.055*noise(i*2)),h=e.h*(.24+.14*noise(i*9))
    const pane=mirrorPane(p,at,w,h,yaw,v)
    p.poly([pane[0],pane[1],pane[2]],rgba(i%3?v.core:v.accent,v.opacity*.36))
    glowLine(p,[pane[1],pane[2],pane[3]],v,.73,1.35)
    if(v.u>.22) {
      const fall=add(pane[3],[Math.sin(yaw)*w*.9,-pane[3][1]*q,Math.cos(yaw)*w*.9])
      glowLine(p,[pane[2],pane[3],fall],v,.49+noise(i)*.38,1.4)
    }
  }
}
function thunderBell(p,e,v) {
  metalwork(p,{...e,fx:'bell',b:e.a*.47},{...v,color:[222,172,91],accent:[122,70,55],core:[255,230,159]})
  const cue=Math.sin(PI*clamp((v.u-.11)*3.8))
  const fall=clamp((v.u-.31)*2.15)
  for(let i=0;i<5;i++) {
    const f=clamp(fall-i*.064), crossing=e.a*(.82-f*1.64)
    const path=Array.from({length:31},(_,j)=>{
      const m=j/30
      return position(e,crossing+Math.sin(m*PI)*e.a*.14,(m-.5)*e.a*1.58,e.h*(.04+.09*(1-f)))
    })
    ribbon(p,path,()=>0,t=>e.h*.28*Math.sin(t*PI)*(1-i*.11),{...v,opacity:v.opacity*(.84-i*.11)*Math.sin(f*PI)})
  }
  p.aura(add(v.center,[0,e.h*.76,0]),e.a*v.scale*.8,v.core,v.opacity*cue*.72)
}
function rootTether(p,e,v) {
  const victims=v.dummies.filter(d=>!d.ally && inside(e,d.p[0],d.p[2])).slice(0,6)
  const open=smooth(v.u*3.7)
  for(const [i,d] of victims.entries()) {
    const at=d.p, base=add(at,[Math.sin(i*2)*1.8,.07,-1.75])
    const end=add(at,[Math.sin(v.u*TAU*1.25+i)*.94,.91,.35*Math.sin(v.u*PI)])
    const foot=position(e,Math.hypot(at[0]-e.x,at[2]-e.z)*.7,0,.1)
    const tail=vectorMix(foot,end,open)
    const bends=Array.from({length:17},(_,j)=>{
      const f=j/16
      return add(vectorMix(foot,tail,f),[.67*Math.sin(f*6+i),.58*Math.sin(f*PI),0])
    })
    glowLine(p,bends,v,.79,1.65)
    p.stroke(bends,rgba([72,90,38],v.opacity*.66),.65)
    glowLine(p,ringPath({x:base[0],z:base[2]},1.85,.06,v.u,v.u+TAU*.93,23),v,.4,1)
    leaf(p,base,i,1.1,2.1,1.35,v)
  }
}
function graft(p,e,v) {
  const squeeze=smooth(v.u*2.1)
  const targets=v.dummies.filter(d=>!d.ally && inside(e,d.p[0],d.p[2])).slice(0,6)
  for (const [i,d] of targets.entries()) {
    const at=d.p,local={x:at[0],z:at[2]},r=e.a*.18,h=e.h*.51
    for(let j=0;j<3;j++) {
      const a=j*TAU/3+i*.45
      const path=[ringPoint(local,a,r*1.19,.08),ringPoint(local,a+.2,r*mix(.76,.21,squeeze),h*.44),
        ringPoint(local,a+.31,r*mix(.52,.13,squeeze),h*(.75+.14*Math.sin(j)))]
      glowLine(p,path,v,.85,Math.max(1,r*v.scale*.22))
      leaf(p,path[1],a+.4,r*.33,r*.49,h*.22,{...v,color:[101,152,73]})
    }
    glowLine(p,ringPath(local,r*(1-.41*squeeze),h*.23,0,TAU,20),v,.6,1.2)
  }
}
function woodHarp(p,e,v) {
  const height=e.h*.71*smooth(v.u*3.35)
  for(let i=0;i<7;i++) {
    const at=(i+.5)/7*e.a
    for(const side of [-1,1]) {
      const bottom=position(e,at,side*e.b*.49,.05), top=position(e,at+1.15,side*e.b*.44,height)
      glowLine(p,[bottom,position(e,at,side*e.b*.52,height*.38),top],v,.57,2.6)
      leaf(p,top,side*PI/2,.64,1.83,1.2,v)
    }
    for(let k=0;k<4;k++) {
      const path=Array.from({length:25},(_,j)=>position(e,at+Math.sin(j*.31+v.u*14+i)*.72,
        (j/24-.5)*e.b*.87,height*(.25+.155*k)+Math.sin(j*.23+v.u*13)*.27))
      glowLine(p,path,v,.54+.1*k,1.1)
    }
  }
}
function leafKites(p,e,v) {
  const f=clamp(v.u*1.43), h=e.h
  for(const side of [-1,1]) {
    const q=smooth(clamp(f+(side===1?-.14:.1))), d=e.a*(.19+.47*q)
    const c=position(e,d,side*e.b*.18,h*(.78-.56*q))
    const size=e.b*(.42+.12*q)
    const local=(x,y,z)=>add(c,rotateY(rotateZ([x*size,y*size,z*size],side*q*1.35),side*(.6+q*.4)))
    const spine=[local(0,0,-.86),local(0,.18,0),local(0,.13,.89)]
    p.poly([spine[0],local(-.62,.05,-.16),local(-.49,.18,.48),spine[2],spine[1]],
      rgba(v.accent,v.opacity*.76),rgba(v.core,v.opacity*.66),1.1)
    p.poly([spine[0],spine[1],spine[2],local(.51,.17,.43),local(.66,.09,-.23)],
      rgba(v.color,v.opacity*.79),rgba(v.core,v.opacity*.71),1.25)
    glowLine(p,spine,v,.84,1.5)
    for(let i=0;i<5;i++) for(const k of [-1,1]) {
      const f=i*.24
      p.stroke([local(0,.15,-.55+f),local(k*.25,.13,-.36+f),local(k*(.54-f*.24),.12,-.26+f)],
        rgba(v.core,v.opacity*.63),.95)
    }
    traces(p,e,v,h*.19,12)
  }
}
function rootCrown(p,e,v) {
  const count=e.part?6:v.large<=1?4:6
  for(let i=0;i<count;i++) {
    if(e.only!==undefined && e.only!==i) continue
    const c=e.part?[e.part.x,0,e.part.z]:ringPoint(e,i*TAU/count,e.a*(.43+.18*noise(i*17)))
    const q=smooth(v.u*3.65-i/count*.97),h=e.h*q*(.66+.34*noise(i*9)),w=e.a*.22
    if (h<.09) continue
    block(p,add(c,[0,h*.24,0]),[w*.61,h*.46,w*.53],[106,106,49],v,{turn:i*.6})
    for(let k=0;k<(v.large===0?4:7);k++) {
      const angle=k*TAU/7+i*.32
      const a=add(c,polar(angle,w*.28,h*.28)),b=add(c,polar(angle,w*.79,h*(.51+noise(k)*.21)))
      const tip=add(c,polar(angle+.2,w*.98,h*(.77+noise(k*4+i)*.31)))
      glowLine(p,[a,b,tip],{...v,color:tint(v.color,.7)},.71,1.6)
      leaf(p,b,angle,w*.36,w*.71,h*.18,v)
    }
    p.aura(add(c,[0,h*.26,0]),Math.max(8,w*v.scale*1.27),v.color,v.opacity*.34)
  }
}
function springThorn(p,e,v) {
  const bloom=smooth(v.u*2.6)
  const tip=add(v.center,[0,e.h*.79*bloom,0])
  const fire=e.a*bloom
  glowLine(p,[v.center,tip],v,.84,1.85)
  for(let i=0;i<12;i++) {
    const a=i*TAU/12+v.u*.19
    const p1=ringPoint(e,a,fire*.34,e.h*.51*bloom),p2=ringPoint(e,a-.18,fire*.74,e.h*.36*bloom)
    const barb=ringPoint(e,a+.09,fire*.99,e.h*.48*bloom)
    glowLine(p,[v.center,p1,p2,barb],v,.75,1.2)
    leaf(p,p2,a,e.h*.15,e.h*.27,e.h*.15,v)
  }
}
function woodenFlail(p,e,v) {
  const turn=angle(e.turn)-angle(e.b*.46)+angle(e.b*.92)*smooth(v.u*1.55)
  const r=e.a*.76, tip=ringPoint(e,turn,r,e.h*.21)
  const vine=Array.from({length:31},(_,i)=>{
    const f=i/30
    return ringPoint(e,turn-(1-f)*.86+Math.sin(f*9-v.u*8)*.1,r*f,.83+e.h*.3*Math.sin(f*PI))
  })
  glowLine(p,vine,v,.79,Math.max(2,v.scale*.78))
  for(let i=4;i<vine.length;i+=5) leaf(p,vine[i],turn+i*.37,1.2,2,1.2,v)
  for(let i=0;i<9;i++) {
    const at=add(tip,polar(i*TAU/9,e.h*.16,e.h*.09*noise(i*6)))
    block(p,at,[e.h*.18,e.h*.27,e.h*.16],vectorMix([83,63,40],v.color,.4),v,{turn:i*.83})
  }
  p.aura(tip,33,v.color,v.opacity*.43)
}

function fogCut(p,e,v) {
  waters(p,{...e,fx:'mist'},{...v,opacity:v.opacity*.72})
  const f=smooth(v.u*1.49), w=e.b*.51
  const lead=position(e,e.a*f,0,.85), tail=position(e,Math.max(0,e.a*(f-.37)),0,.27)
  p.poly([tail,add(lead,[-w,.078,-.7]),add(lead,[0,.19,1.32]),add(lead,[w,.078,-.7])],
    rgba(v.color,v.opacity*.62),rgba(v.core,v.opacity*.87),1.2)
  glowLine(p,[add(lead,[-w,.08,-.7]),lead,add(lead,[w,.08,-.7])],v,1,1.73)
}
function waterSkiff(p,e,v) {
  const u=smooth(v.u*1.47), z=e.a*u, h=e.h
  const bow=position(e,z,0,h*(.29+.53*Math.sin(PI*u)))
  const edge=side=>position(e,z-e.a*.17,side*e.b*.61,h*(.12+.22*Math.sin(PI*u)))
  const heel=position(e,z-e.a*.42,0,.26)
  for(const side of [-1,1]) {
    p.poly([bow,edge(side),heel],rgba(side===1?v.color:v.accent,v.opacity*.64),
      rgba(v.core,v.opacity*.71),1.13)
    const sheet=Array.from({length:27},(_,i)=>vectorMix(edge(side),heel,i/26))
    ribbon(p,sheet,()=>-.18,f=>h*(.15+.16*Math.sin(f*PI)),{...v,opacity:v.opacity*.84})
    glowLine(p,[bow,edge(side),heel],v,.79,1.6)
  }
}
function waterSiphon(p,e,v) {
  const q=smooth(v.u*4)
  const h=e.h*q
  for(let k=0;k<6;k++) {
    const all=Array.from({length:43},(_,i)=>{
      const f=i/42,a=f*TAU*.76+k*TAU/6-v.u*TAU*1.5
      const radius=e.a*(.24+f*.67)
      return ringPoint(e,a,radius,h*f)
    })
    ribbon(p,all,()=>-.08,f=>h*(.081+.13*Math.sin(f*PI)),{...v,opacity:v.opacity*(.74+noise(k)*.2)})
    glowLine(p,all,v,.74,1.65)
  }
  p.aura(add(v.center,[0,h*.75,0]),e.a*v.scale*.99,v.color,v.opacity*.36)
  for(let i=0;i<4;i++) glowLine(p,ringPath(e,e.a*(.5+i*.11),h*(.56+i*.082),v.u*-3+i,v.u*-3+i+5.76,32),
    v,.33+i*.1,1.2)
  traces(p,e,v,h*.96,32)
}
function seabed(p,e,v) {
  const q=smooth(v.u*1.86), center=v.center
  const dark=[12,26,43]
  p.poly([...ringPath(e,e.a,.044),...ringPath(e,e.b,.044,TAU,0)],rgba(dark,v.opacity*.7))
  for(let i=0;i<12;i++) {
    const a=i*TAU/12
    const trench=Array.from({length:23},(_,j)=>{
      const f=j/22
      return ringPoint(e,a+.4*Math.sin(f*3.5+i)*f,mix(e.b,e.a,f),.14+e.h*.12*Math.sin(f*PI))
    })
    ribbon(p,trench,()=>.015,t=>e.h*.37*q*Math.sin(t*PI)*(.62+.27*Math.sin(v.u*9-i*.2)),
      {...v,opacity:v.opacity*.76})
    const pebble=ringPoint(e,a-.13,e.a*(.5+.12*noise(i)),.15)
    block(p,pebble,[e.a*.08,e.h*.044,e.a*.056],tint([83,109,134],.8+.52*noise(i)),v,{turn:a,opacity:v.opacity*.84})
  }
  p.aura(center,e.b*v.scale*1.08,v.accent,v.opacity*.23)
}
function cityRain(p,e,v) {
  const streets=distinctAreas(e), weather={...v,color:[69,181,245],accent:[30,86,157],core:[224,253,255]}
  for(const [i,row] of streets.entries()) {
    const hit = v.strikeTimes?.[i]
    const down = hit === undefined ? clamp((v.u-.10-i*.132)*3.8)
      : v.u < hit ? .655*clamp((v.u-hit+.17)/.17) : .655+.345*clamp((v.u-hit)/.125)
    const height=e.h*(.8+.036*i)
    const roofs=5
    for(let j=0;j<roofs;j++) {
      const t=(j+.5)/roofs, h=height*(.81+.19*noise(j*6.3+i*12))
      const top=position(row,e.a*t,0,h)
      const dark=[43,66,98]
      block(p,top,[e.a*.093,e.h*.089,row.b*1.05],dark,weather,
        {turn:angle(row.turn),opacity:v.opacity*.70})
      const cap=add(top,[0,e.h*.06,0])
      block(p,cap,[e.a*.084,e.h*.037,row.b*.84],[65,96,133],weather,
        {turn:angle(row.turn),opacity:v.opacity*.68})
      const fade=1-smooth(down*4)
      for(let w=0;w<3;w++) {
        const window=position(row,e.a*t+(w-1)*e.a*.023,-row.b*.41,h+.12*noise(w))
        p.bead(window,1.25,weather.core,v.opacity*fade)
      }
    }
    const edge=Array.from({length:27},(_,j)=>position(row,e.a*j/26,Math.sin(j*.37)*row.b*.2,height*.82))
    glowLine(p,edge,weather,.33+.57*(1-down),1.27)
    if(down<=0 || down>=1) continue
    const head=height*(1-smooth(down*1.54))
    const rattle=Math.sin(PI*down)**.69
    const bottom=edge.map((q,j)=>[q[0],Math.max(.18,head-e.h*.12*noise(j*9)),q[2]+Math.sin(j*.33)*row.b*.41])
    const mid=Math.floor(edge.length/2),[x1,y1]=p.project(edge[mid]),[x2,y2]=p.project(bottom[mid])
    const grad=p.ctx.createLinearGradient(x1,y1,x2,y2+.01)
    grad.addColorStop(0,rgba(weather.accent,v.opacity*.17))
    grad.addColorStop(.53,rgba(weather.color,v.opacity*.39))
    grad.addColorStop(.96,rgba(weather.color,v.opacity*.70))
    grad.addColorStop(1,rgba(weather.core,v.opacity*.95*rattle))
    if(p.strip) p.strip(edge,bottom,grad)
    else p.poly([...edge,...bottom.slice().reverse()],grad)
    glowLine(p,bottom,weather,.97*rattle,2.85)
    for(let k=0;k<31;k++) {
      const pos=position(row,e.a*noise(i*91+k*7.3),row.b*(noise(k*12)-.5),head+e.h*.14*noise(k*25))
      const fill=e.h*(.1+.42*noise(k*2.9))*down
      glowLine(p,[pos,add(pos,[-e.h*.024,fill,.28])],weather,rattle*(.32+.44*noise(k)),.94+noise(k*4)*1.2)
      if(head<1.4) p.aura(add(pos,[0,-pos[1]+.13,0]),Math.max(10,row.b*v.scale*.67),weather.color,v.opacity*rattle*.45)
    }
  }
}
function skipEmber(p,e,v) {
  const f=smooth(v.u*1.16)
  const jump=Math.abs(Math.sin(f*PI*3.1))*e.h*(1-f*.43)
  const tip=position(e,e.a*f,0,.12+jump), dim=Math.max(5,e.h*v.scale*.16)
  p.aura(tip,dim*2.8,v.color,v.opacity*.72)
  p.aura(tip,dim,v.core,v.opacity*.92)
  const path=Array.from({length:14},(_,i)=>{
    const d=Math.max(0,f-i*.022)
    return position(e,e.a*d,.17*Math.cos(i),.1+Math.abs(Math.sin(d*PI*3.1))*e.h*(1-d*.43))
  })
  glowLine(p,path,v,.74,1.7)
}
function sunSweep(p,e,v) {
  castShadow(p,e,v)
  const base=sightSource(e,v.u),h=e.h*.72, sun=add(base,[0,h,0])
  const r=e.b*.21
  fires(p,{...e,form:'disc',fx:'eclipse',x:sun[0],z:sun[2],a:r,h:h/.7},{...v,center:base})
  p.aura(sun,r*v.scale*2.5,[255,117,78],v.opacity*.76)
  const halo=ringPath({x:sun[0],z:sun[2]},r*1.34,h,0,TAU,35)
  glowLine(p,halo,v,.89,2.2)
  for(let i=0;i<24;i++) {
    const foot=sample(e,i,51),shade=inCover(v.terrain,e,foot,v.u)
    if (shade) continue
    const phase=(v.u*2.7+noise(i*18.9))%1
    const stagger=Math.abs(foot[2]-base[2])<e.a*.37
    if(stagger) p.bead(add(foot,[0,e.h*.09*Math.sin(phase*PI),0]),.95+noise(i*34)*1.5,v.core,v.opacity*.82)
    if(i%4===0 && stagger) {
      p.poly([sun,add(foot,[-r*.68,.1,0]),add(foot,[r*.55,.1,0])],rgba(v.color,v.opacity*.11))
      glowLine(p,[sun,foot],v,.31,1)
    }
  }
}
function twinStove(p,e,v) {
  const left=e.mode==='pull',at=position(e,left?0:2,0,e.h*.47)
  const r=left?e.a*.36:e.b*.44
  for(const [i,f] of [.54,.86,1,.84,.56].entries()) {
    block(p,add(at,[0,(i-2)*e.h*.09,0]),[r*f*1.8,e.h*.091,r*f*1.53],
      tint([99,43,52],1.09+i*.16),v,{turn:i*.09,opacity:v.opacity*.83})
  }
  const core=add(at,[0,.12,left?0:r*.93])
  p.aura(core,Math.max(21,r*v.scale*1.96),v.color,v.opacity*.64)
  p.bead(core,2.35,v.core,v.opacity)
  if(left) {
    for(let i=0;i<8;i++) {
      const way=Array.from({length:19},(_,j)=>{
        const f=j/18
        return ringPoint(e,i*TAU/8+f*1.9-v.u*TAU,e.a*(.88-.83*f),.11+at[1]*f)
      })
      glowLine(p,way,v,.58+noise(i)*.37,1.35)
    }
    return
  }
  const path=Array.from({length:25},(_,i)=>position(e,e.a*i/24,Math.sin(i*.5-v.u*9)*e.b*.24,.64))
  ribbon(p,path,()=>0,t=>e.h*(.14+.35*Math.sin(t*PI/2)),v)
  fires(p,{...e,fx:'flame'},{...v,opacity:v.opacity*.65})
}
function fireBeacons(p,e,v) {
  for(let i=0;i<12;i++) {
    const f=(i+.45)/12,d=e.a*f, h=e.h*(.61+.31*noise(i*8))
    const side=(noise(i*14)-.5)*e.b*.75
    const q=smooth(v.u*2.1-noise(i)*.65)
    const tip=position(e,d+e.a*.09*q,side,h*(1-q)+.18)
    const base=position(e,d-e.a*.085,side*.89,h*(.9-.36*q)+1.12)
    const elbow=vectorMix(tip,base,.32)
    const w=e.b*(.05+.045*noise(i*5))
    p.poly([tip,add(elbow,[-w,.28,-.41]),base,add(elbow,[w,.67,.36])],
      rgba(i%3?v.color:v.core,v.opacity*.83),rgba(v.core,v.opacity*.72),1)
    for(let k=0;k<4;k++) glowLine(p,[vectorMix(tip,base,(k+1)/6),add(vectorMix(tip,base,(k+2)/6),
      [w*(k%2?1:-1),h*.055,0])],v,.53,1)
    if(q>.3) glowLine(p,[base,elbow,tip,add(tip,[0,-tip[1]+.1,0])],v,.86,1.6)
    if(q>.78) p.aura(add(tip,[0,-tip[1]+.07,0]),Math.max(10,w*v.scale*2.3),v.accent,v.opacity*.64)
  }
}
function incense(p,e,v) {
  castShadow(p,e,v)
  const shift=smooth(v.u*2.9), h=e.h*shift
  const c=v.center, foot=add(c,[0,.07,0]), tip=add(c,[0,h,0])
  const lean=.53+Math.sin(v.u*TAU)*.2
  for(let i=0;i<9;i++) {
    const a=i*TAU/9
    const r=e.a*(.105+.06*noise(i*.7))
    const side=add(c,polar(a,r,0))
    const path=Array.from({length:23},(_,j)=>add(side,polar(a+j*.15+v.u*4,r*.6*j/22,
      h*j/22*(.9+.1*Math.sin(j*.65+v.u*5)))))
    glowLine(p,path,{...v,color:i%4===0?v.accent:v.color},.65+.24*noise(i),1.95)
    traces(p,{...e,a:e.a*.18,x:side[0],z:side[2]},v,h,4)
  }
  p.aura(add(c,[0,h*.4,0]),v.scale*e.a*.93,v.color,v.opacity*.47)
  p.aura(tip,v.scale*e.a*1.15,v.accent,v.opacity*.36)
  glowLine(p,[foot,add(foot,[lean,h*.45,0]),tip],v,.9,4.1)
  for(let i=0;i<16;i++) {
    const at=sample(e,i,44)
    if(inCover(v.terrain,e,at,v.u)) continue
    const f=(v.u*3+noise(i))%1
    glowLine(p,[add(at,[0,.12,0]),add(at,[0,e.h*.043*f,0])],v,.6,1.1)
  }
}

function stoneBridge(p,e,v) {
  const paces=9
  const walls=[]
  for(let i=0;i<paces;i++) {
    const at=position(e,e.a*(i+.45)/paces,0,0)
    const q=clamp(v.u*2.24-i/paces*.79),h=e.h*(.39+.42*noise(i*4.9))
    if (q<=0) continue
    const lean=smooth(q*1.53)*PI*.48
    const center=add(at,[0,Math.max(.2,h*Math.cos(lean)*.55),0])
    const map=pt=>add(center,rotateY(rotateX(pt,lean),angle(e.turn)))
    p.faces(walls,[0,0,0],[e.b*.86,h, e.a/paces*.35],
      tint([127,111,103],.7+.43*noise(i*3)),{map,edge:.54,grain:6,opacity:v.opacity*.96})
    if(q>.53) p.aura(at,e.b*v.scale*.61,v.color,v.opacity*.39*Math.sin(q*PI))
  }
  p.sorted(walls)
}
function ridgeDoor(p,e,v) {
  const r=e.b*.49, q=smooth(v.u*1.54)
  const foot=position(e,e.a*.27,-r*.68), h=e.h*smooth(v.u*5)
  const turn=angle(e.turn)+q*1.6-1.2
  block(p,add(foot,[0,h*.49,0]),[r*.52,h,r*.42],[120,106,100],v)
  const joint=add(foot,rotateY([r*.91,h*.45,0],turn))
  block(p,joint,[r*1.84,h*.91,r*.35],[171,144,112],v,{turn,grain:10})
  glowLine(p,[add(joint,[0,h*.39,.13]),joint,add(joint,[0,-h*.43,.28])],v,.8,1.35)
  glowLine(p,ringPath({x:foot[0],z:foot[2]},r*2.08,.065,turn-1.52,turn+.3,20),v,.74,1.4)
}
function hangingRoof(p,e,v) {
  const down=smooth((v.u-.13)*1.68), h=e.h*(.86-.80*down)
  const cell=e.a*.29, at=add(v.center,[0,h,0]), stone=[118,115,130]
  const rim=e.a*.84
  for(const layer of [0,1,2]) {
    const y=h+e.h*(layer*.061-.018)
    const length=rim*(1-layer*.1)
    for(const s of [-1,1]) {
      const edge=[v.center[0],y,v.center[2]+s*length*.59]
      block(p,edge,[length*1.72,e.h*.055,cell*.49],tint(stone,1-layer*.11),v,{grain:8})
      const flank=[v.center[0]+s*length*.77,y,v.center[2]]
      block(p,flank,[cell*.52,e.h*.054,length*1.61],tint(stone,1.17-layer*.13),v,{grain:8})
    }
  }
  for(let x=-1;x<=1;x++) for(let z=-1;z<=1;z++) {
    const pivot=add(at,[x*cell,h*.081+e.h*.04,z*cell])
    block(p,pivot,[cell*.93,e.h*.055,cell*.9],[132,116,119],v,{grain:7})
    glowLine(p,[add(pivot,[-cell*.37,0,-cell*.24]),add(pivot,[cell*.37,0,-cell*.24])],v,.71,1.2)
  }
  const r=e.a*(.33+.49*smooth(down))
  p.poly(ringPath(e,r,.067,.3,TAU+.3,8),rgba([15,20,34],v.opacity*.64))
  if(down>.69) groundLight(p,e,v,down)
}
function longFault(p,e,v) {
  for(const part of faultAreas(e)) {
    const h=e.h
    const rise=smooth(v.u*2.33)
    const pth=Array.from({length:29},(_,i)=>position(part,part.a*i/28,
      Math.sin(i*.47+part.x)*part.b*.135,h*.32*(.6+.4*noise(i*4))*rise))
    ribbon(p,pth,()=>-h*.17*rise,f=>h*(.08+.4*noise(f*6+part.z))*rise,
      {...v,color:[172,142,123]})
    for(let i=0;i<11;i++) {
      const at=position(part,part.a*(i+.5)/11,(noise(i*4)-.5)*part.b*.76,
        h*(.05+.31*noise(i*7))*rise)
      block(p,at,[part.a*.105,h*.25*rise+ .11,part.b*.56],
        tint([126,108,106],.76+.52*noise(i*5)),v,{turn:angle(part.turn)+(i%2?.2:-.2),grain:5})
    }
    traces(p,part,v,h*.38,17)
  }
}
function mountainPosition(e,u) {
  return position(e,e.a*smooth(u*1.24),0,e.h*.058)
}
function movingMountain(p,e,v) {
  const at=mountainPosition(e,v.u), ridge=e.b*.82
  const foot=position(e,Math.min(e.a+e.b*.27,e.a*smooth(v.u*1.24)+e.b*.71),0,.106)
  const off=e.b*.94
  p.poly(ringPath({x:foot[0],z:foot[2]},off,.066,0,TAU,11),rgba([6,10,23],v.opacity*.83))
  p.aura(foot,e.b*v.scale*1.56,v.color,v.opacity*.51)
  const faces=[], veins=[]
  for(const [peak,[side,depth,height]] of [[-.45,.2,.75],[.06,-.07,1],[.55,.19,.62]].entries()) {
    const n=6+peak%2
    for (let i=0;i<n;i++) {
      const f=i/n, w=ridge*(.99-.66*f)
      const y=e.h*(.11+.75*f)*height
      const pt=add(at,rotateY([side*ridge+(noise(i*9+peak)-.5)*w*.25,y,depth*ridge],angle(e.turn)))
      const turn=angle(e.turn)+(peak-1)*.14-i*.025
      const shade=tint(i%2===0?[139,117,113]:[94,87,103],.96+.19*noise(i*5+peak))
      p.faces(faces,[0,0,0],[w,e.h*.148*height,w*(.79+.21*noise(i+12*peak))],shade,{
        map:q=>add(pt,rotateY(q,turn)),opacity:v.opacity*.99,edge:.53,grain:7})
      if(i%2===0) {
        const a=add(pt,rotateY([-w*.49,-.15,w*.44],turn))
        const b=add(pt,rotateY([w*.46,-.12,w*.44],turn))
        veins.push([a,b])
      }
    }
  }
  p.faces(faces,add(at,[0,e.h*.044,0]),[ridge*1.56,e.h*.108,ridge*1.94],
    [126,109,108],{opacity:v.opacity*.99,edge:.63,grain:9})
  p.sorted(faces)
  for(const [a,b] of veins) glowLine(p,[a,vectorMix(a,b,.35),add(vectorMix(a,b,.47),[0,.3,0]),b],v,.37,.9)
  for(let i=0;i<29;i++) {
    const f=noise(i*7), d=noise(i*2.4), x=i%2?1:-1
    const pt=add(at,[-ridge*(.37+f*.9),e.h*.29*d,x*ridge*noise(i*19)])
    const wh=.22+f*e.b*.042
    p.bead(pt,Math.max(.75,wh*v.scale*.19),i%3?v.color:v.core,v.opacity*(.34+.66*f))
  }
}
function splitMountain(p,e,v) {
  const sites=mountainSites(e)
  for(const [i,at] of sites.entries()) {
    const hit = v.strikeTimes?.[i]
    const f=hit===undefined?clamp(v.u*1.65-i*.055):clamp((v.u-hit+.52)/.52)
    if(f<=0) continue
    const fall=smooth(f)
    const base=vectorMix(v.center,at,smooth(f*2.4))
    const h=e.h*(1-fall)*(.63+.34*noise(i*9))
    const r=e.a*.136
    for(let k=0;k<4;k++) {
      const mass=r*(1.16-k*.22)
      block(p,add(base,[Math.sin(k+i)*r*.23,h+e.h*(.062*k-.04),.31*k]),
        [mass*1.55,e.h*.075,mass*1.35],tint([122,99,102],.81+.31*noise(i*3+k)),v,
        {turn:i*.43+k*.28,grain:7})
    }
    const shade={x:at[0],z:at[2]}
    p.poly(ringPath(shade,r,.068,0,TAU,12),rgba([16,20,33],v.opacity*.54))
    glowLine(p,ringPath(shade,r,.09,0,TAU,17),v,.6,1)
    if(f>.67) p.aura(at,Math.max(14,r*v.scale*2.4),v.color,v.opacity*.52)
  }
}

const REVISED_EFFECTS = {
  swordcase:['剑匣合锋',scabbard], detour:['绕墙剑气',detour], gateways:['五关连斩',gateways],
  swordwall:['剑关闭合',swordwall], blackwheel:['暗日转刃',blackwheel],
  hookstep:['绕枪回勾',hookstep], ridge:['地枪钉落',ridge], stakes:['三桩砸阵',stakes],
  cloudSail:['翻身挑枪',cloudSail], windScreen:['云下斜扫',windScreen], skyLance:['长枪破云',skyLance],
  splitGuard:['寸拳破势',splitGuard], updraft:['云壁掀天',updraft], armguard:['金肘翻打',armguard],
  throughWall:['拳劲透墙',throughWall], pressure:['掌印压落',pressure],
  tuningFork:['金叉共鸣',tuningFork], crucible:['熔金翻刃',crucible], returnMirror:['返光金刃',returnMirror],
  mirrorFold:['折镜断光',mirrorFold], thunderBell:['钟声压阵',thunderBell],
  rootTether:['藤索牵扯',rootTether], graft:['木茧绞合',graft], woodHarp:['木弦弹击',woodHarp],
  leafKites:['巨叶斜斩',leafKites], rootCrown:['根团翻起',rootCrown], springThorn:['枯枝翻刺',springThorn],
  woodenFlail:['长藤甩根',woodenFlail], fogCut:['雾下水剪',fogCut], waterSkiff:['水舟翻浪',waterSkiff],
  waterSiphon:['悬井逆流',waterSiphon], seabed:['浅海压沟',seabed], cityRain:['倒城坠雨',cityRain],
  skipEmber:['火炭弹地',skipEmber], sunSweep:['日轮扫野',sunSweep], twinStove:['双炉吞吐',twinStove],
  fireBeacons:['长羽落焰',fireBeacons], incense:['天柱贯云',incense],
  stoneBridge:['石阶倒落',stoneBridge], ridgeDoor:['岩门横拍',ridgeDoor], hangingRoof:['倒城压檐',hangingRoof],
  longFault:['地脊错断',longFault], movingMountain:['横山碾过',movingMountain], splitMountain:['九峰压落',splitMountain],
}
for (const [effect,[label]] of Object.entries(REVISED_EFFECTS)) EFFECT_NAMES[effect]=label
