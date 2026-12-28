'use strict'

// Coordinates use blocks, with Y up and positive Z along the caster's initial heading.
const PI = Math.PI, TAU = PI * 2
const clamp = (n, lo = 0, hi = 1) => Math.max(lo, Math.min(hi, n))
const mix = (a, b, t) => a + (b - a) * t
const smooth = t => { t = clamp(t); return t * t * (3 - 2 * t) }
const angle = degrees => degrees * PI / 180
const noise = i => { const v = Math.sin(i * 12.9898 + 2.141) * 43758.5453; return v - Math.floor(v) }
const polar = (a, r, h = 0) => [Math.sin(a) * r, h, Math.cos(a) * r]
const add = (a, b) => a.map((v, i) => v + b[i])
const vectorMix = (a, b, t) => a.map((v, i) => mix(v, b[i], t))
const rgba = (rgb, opacity = 1) => `rgba(${rgb.map(n => Math.round(clamp(n, 0, 255))).join(',')},${clamp(opacity)})`
const tint = (rgb, scale) => rgb.map(n => n * scale)
const WHITE = [253, 248, 225]
const PALETTES = {
  sword: [[104, 194, 255], [166, 140, 255], [226, 252, 255]],
  spear: [[41, 203, 180], [50, 129, 236], [210, 252, 198]],
  fist: [[243, 166, 77], [204, 91, 53], [255, 234, 173]],
  metal: [[238, 187, 67], [149, 112, 247], [255, 246, 184]],
  wood: [[105, 223, 111], [50, 171, 146], [239, 255, 165]],
  water: [[79, 190, 255], [43, 123, 219], [188, 251, 249]],
  fire: [[255, 117, 61], [245, 52, 94], [255, 225, 152]],
  earth: [[213, 161, 113], [128, 104, 167], [255, 219, 155]],
}
const OFFENSE = new Set(['hit', 'push', 'pull', 'lift', 'slow', 'burn', 'break',
  'parry', 'leash', 'air', 'silence'])
const SUPPORT = new Set(['heal', 'guard'])
const SHAPE_NAMES = {line: '长带', fan: '扇面', disc: '圆形', ring: '环带'}
const MODE_NAMES = {hit: '打击', push: '推击', pull: '牵引', lift: '顶击',
  slow: '减速', burn: '火击', heal: '治疗', guard: '护身', mark: '预警', break: '破势',
  parry: '拨打', leash: '牵住', air: '打落', silence: '震断蓄招'}
const EFFECT_NAMES = {
  cut: '剑弧', blade: '贯光', swords: '悬剑', spear: '枪锋', dragon: '龙影', tiger: '虎扑',
  hand: '拳掌', shock: '震浪', shield: '护片', dome: '护罩', echo: '身影',
  mirror: '金镜', chains: '锁链', shards: '飞片', bell: '鸣钟',
  vine: '藤根', tree: '长木', lotus: '青莲', petals: '飞叶',
  wave: '潮浪', river: '长流', rain: '天雨', ice: '冰棱', tide: '回潮', mist: '雾带',
  embers: '火种', flame: '火帘', lantern: '灯火', phoenix: '飞羽', nova: '爆发',
  eclipse: '天象', solar: '日焰', meteor: '坠星', comet: '飞星',
  stone: '升岩', terrace: '岩阶', mountain: '山影', seal: '大印', sigil: '符纹',
}
const POSES = {
  sidestep: [[-55,-38,12,-16,22,12,-32,28],[-100,-35,-48,-35,8,0,25,-18]],
  thrust: [[-26,-63,18,24,24,8,-14,20],[-113,-78,10,-8,24,22,21,-21]],
  brace: [[-67,-76,9,-36,2,22,-11,-11],[-94,-74,10,26,12,21,-23,12]],
  shoulder: [[-89,-26,15,3,22,15,-23,21],[-77,-41,-38,4,31,19,25,-26]],
  sweep: [[-39,-53,72,-22,13,4,-10,11],[-105,-47,-63,-25,12,13,17,-24]],
  retreat: [[-86,-65,-12,-25,14,9,16,-25],[-106,-51,36,16,-16,9,-22,18]],
  draw: [[18,-91,38,-30,8,14,-15,8],[-112,-47,-33,-25,9,4,12,-9]],
  palm: [[-31,-52,11,-30,14,6,-20,13],[-100,-38,-12,-20,18,10,18,-15]],
  stomp: [[-115,-88,21,-20,-8,8,-58,11],[-37,-31,17,-17,31,24,15,-12]],
  kneel: [[-36,-66,8,-9,43,44,-28,-17],[-89,-30,8,-9,40,42,-20,-14]],
  weave: [[-69,-103,43,-44,-6,4,0,0],[-109,-91,-33,39,9,6,-6,7]],
  raise: [[-66,-75,32,-34,5,6,0,0],[-167,-147,19,-17,-12,4,-9,10]],
  slam: [[-158,-149,16,-15,-17,4,-54,33],[-37,-44,13,-13,53,35,-27,-25]],
  overhead: [[-172,-145,34,-18,-10,7,-15,9],[-88,-78,-29,-1,21,21,22,-18]],
  spin: [[-89,-70,59,-62,2,5,-21,16],[-93,-87,65,-48,12,9,20,-13]],
  guard: [[-78,-79,54,-40,4,14,-17,8],[-87,-85,34,-33,15,22,-18,11]],
  press: [[-124,-144,31,-33,-12,6,0,0],[-51,-65,16,-21,24,21,-22,18]],
  pull: [[-108,-97,39,-37,-4,9,-14,15],[-58,-48,10,-5,-16,13,23,-23]],
  throw: [[-88,-99,40,-43,26,9,-20,14],[-128,-78,-44,38,11,25,15,-26]],
  double: [[-34,-95,22,-27,1,11,-21,16],[-107,-25,-8,-32,18,10,17,-21]],
  leap: [[-87,-60,16,-24,17,26,-36,30],[-121,-43,-44,-27,18,7,24,-43]],
  lunge: [[-30,-67,17,-19,19,21,-34,29],[-106,-65,18,-16,34,8,36,-38]],
  seal: [[-136,-137,35,-35,-10,3,-4,3],[-66,-59,19,-20,13,11,-9,8]],
  shape: [[-67,-103,41,-48,1,4,-6,8],[-95,-65,-15,1,15,11,10,-13]],
  gateRun: [[-55,-28,27,-16,14,12,-33,18],[-97,-61,34,-20,28,13,38,-37]],
  orbitStep: [[-105,-70,18,-18,0,8,-24,18],[-91,-53,58,-24,22,12,23,-29]],
  sailJump: [[-159,-141,22,-24,-5,24,-34,23],[-121,-119,38,-28,9,10,24,-29]],
  waterRide: [[-44,-84,12,-28,21,24,-58,8],[-66,-72,48,-38,31,29,9,-19]],
}
const BODY = {
  player: [[196, 208, 222], [49, 67, 91], [216, 165, 86], [216, 175, 143]],
  enemy: [[111, 89, 87], [66, 52, 69], [207, 109, 96], [182, 142, 119]],
  ally: [[97, 146, 138], [40, 74, 78], [115, 235, 197], [181, 158, 126]],
}
const CORNERS = [[-1,-1,-1], [1,-1,-1], [1,1,-1], [-1,1,-1],
  [-1,-1,1], [1,-1,1], [1,1,1], [-1,1,1]]
const SIDES = [[0,3,2,1], [4,5,6,7], [0,4,7,3], [1,2,6,5], [3,7,6,2], [0,1,5,4]]
const SHADE = [.62, .93, .7, .78, 1.18, .5]
const rotateY = ([x,y,z], r) => [x*Math.cos(r)+z*Math.sin(r), y, z*Math.cos(r)-x*Math.sin(r)]
const rotateX = ([x,y,z], r) => [x, y*Math.cos(r)-z*Math.sin(r), y*Math.sin(r)+z*Math.cos(r)]
const rotateZ = ([x,y,z], r) => [x*Math.cos(r)-y*Math.sin(r), y*Math.cos(r)+x*Math.sin(r), z]
const position = (e, along, across = 0, height = 0) =>
  add([e.x, height, e.z], rotateY([across, 0, along], angle(e.turn)))
const eventCenter = e => position(e, e.form === 'line' ? e.a / 2 : 0)
const radius = e => e.form === 'line' ? Math.min(e.a * .5, e.b * .76) : e.a
const ringPoint = (e, a, r, h = 0) => add([e.x, h, e.z], polar(a, r))
const gap = (e, a) => e.gaps && Math.abs(Math.sin(a - angle(e.turn))) < .22

function ringPath(e, r, height, start = 0, end = TAU, count = 40) {
  return Array.from({length: count + 1}, (_, i) => ringPoint(e, mix(start, end, i / count), r, height))
}
function outline(e, height = .025) {
  if (e.form === 'line') {
    return [[0,-e.b/2], [e.a,-e.b/2], [e.a,e.b/2], [0,e.b/2]].map(([d,w]) => position(e,d,w,height))
  }
  if (e.form === 'fan') {
    const half = angle(e.b / 2), yaw = angle(e.turn)
    return [[e.x,height,e.z], ...ringPath(e,e.a,height,yaw-half,yaw+half,26)]
  }
  return ringPath(e,e.a,height)
}
function inside(e, x, z) {
  if (e.fx==='splitMountain') return mountainSites(e).some(s=>Math.hypot(x-s[0],z-s[2])<=e.a*.136)
  if (e.fx==='longFault' || e.fx==='cityRain') return distinctAreas(e).some(part=>inside(part,x,z))
  const [w,,d] = rotateY([x-e.x,0,z-e.z], -angle(e.turn))
  if (e.form === 'line') return d >= 0 && d <= e.a && Math.abs(w) <= e.b / 2
  const r = Math.hypot(w,d), a = Math.atan2(w,d)
  if (e.form === 'fan') return r <= e.a && Math.abs(a) <= angle(e.b / 2)
  return r <= e.a && (e.form !== 'ring' || r >= e.b && !gap(e, Math.atan2(x-e.x,z-e.z)))
}
function sample(e, i, salt = 0) {
  const u = .06 + .88 * noise(i * 2.23 + salt), v = noise(i * 7.57 + salt + 54)
  if (e.form === 'line') return position(e, e.a*u, (v-.5)*e.b*.93)
  const r = e.form === 'ring' ? mix(e.b,e.a,u) : e.a*Math.sqrt(u)
  const a = angle(e.turn) + (v-.5)*(e.form === 'fan' ? angle(e.b) : TAU)
  return ringPoint(e, gap(e,a) ? a+.28 : a, r)
}

class Painter {
  constructor(ctx, project) { this.ctx = ctx; this.project = project }
  path(points, close = false) {
    if (!points.length) return
    this.ctx.beginPath()
    points.forEach((p,i) => {
      const [x,y] = this.project(p)
      if (i) this.ctx.lineTo(x,y)
      else this.ctx.moveTo(x,y)
    })
    if (close) this.ctx.closePath()
  }
  poly(points, fill, line = null, width = 1) {
    this.path(points, true)
    if (fill) { this.ctx.fillStyle = fill; this.ctx.fill() }
    if (line) { this.ctx.strokeStyle = line; this.ctx.lineWidth = width; this.ctx.stroke() }
  }
  stroke(points, color, width = 1) {
    this.path(points)
    this.ctx.strokeStyle = color
    this.ctx.lineWidth = width
    this.ctx.stroke()
  }
  glow(points, color, core, alpha, width) {
    this.stroke(points, rgba(color, alpha*.08), width*6)
    this.stroke(points, rgba(color, alpha*.24), width*2.8)
    this.stroke(points, rgba(core, alpha), width)
  }
  bead(p, pixels, color, opacity, halo = true) {
    const [x,y] = this.project(p), r = Math.max(.6,pixels)
    if (halo) {
      this.ctx.fillStyle = rgba(color, opacity*.12)
      this.ctx.fillRect(x-r*2.3,y-r*2.3,r*4.6,r*4.6)
    }
    this.ctx.fillStyle = rgba(color, opacity)
    this.ctx.fillRect(x-r,y-r,r*2,r*2)
  }
  aura(p, radiusPx, color, alpha) {
    if (radiusPx < 1) return
    const [x,y] = this.project(p), gradient = this.ctx.createRadialGradient(x,y,0,x,y,radiusPx)
    gradient.addColorStop(0,rgba(color,alpha))
    gradient.addColorStop(.28,rgba(color,alpha*.44))
    gradient.addColorStop(1,rgba(color,0))
    this.ctx.fillStyle = gradient
    this.ctx.fillRect(x-radiusPx,y-radiusPx,2*radiusPx,2*radiusPx)
  }
  faces(out, center, sizes, rgb, {map = p => p, opacity = 1, edge = 0, grain = 0} = {}) {
    const corners = CORNERS.map(p => map(add(center,p.map((n,i)=>n*sizes[i]/2))))
    SIDES.forEach((side,i) => {
      const points = side.map(j => corners[j])
      const screen = points.map(p => this.project(p))
      const cross = (screen[1][0]-screen[0][0])*(screen[2][1]-screen[1][1]) -
        (screen[1][1]-screen[0][1])*(screen[2][0]-screen[1][0])
      if (cross < 0) return
      out.push({points, depth: screen.reduce((sum,p)=>sum+p[2],0)/4,
        fill: rgba(tint(rgb,SHADE[i]),opacity), line: edge ? rgba(rgb,edge*opacity) : null,
        grain, rgb:tint(rgb,SHADE[i]), opacity})
    })
  }
  sorted(faces) {
    faces.sort((a,b)=>b.depth-a.depth)
    for (const f of faces) {
      this.poly(f.points,f.fill,f.line,.6)
      for (let i=0;i<(f.grain || 0);i++) {
        const seed=f.depth*.22+i*23.81
        const x=noise(seed)*.86, y=noise(seed+2)*.86, d=.04+noise(seed+3)*.09
        const point=(u,v)=>vectorMix(vectorMix(f.points[0],f.points[1],u),
          vectorMix(f.points[3],f.points[2],u),v)
        this.poly([point(x,y),point(x+d,y),point(x+d,y+d),point(x,y+d)],
          rgba(tint(f.rgb,i%2===0?1.28:.51),f.opacity*.28))
      }
    }
  }
}

function poseAt(art, t) {
  const ride = travellingPose(art,t)
  if (ride) return ride
  const [ready, impact] = POSES[art.motion]
  const release = art.events.find(e=>e.mode !== 'mark')?.t ?? art.events[0].t
  const first = Math.min(release, art.events[0].t + .58)
  const neutral = [-11,-7,6,-6,0,0,-4,3]
  let pose
  if (t < first*.7) pose = vectorMix(neutral,ready,smooth(t/(first*.7)))
  else if (t < first+.13) pose = vectorMix(ready,impact,smooth((t-first*.7)/(first*.3+.13)))
  else {
    const follow = art.events.slice(1).reduce((m,e)=>Math.max(m,Math.exp(-65*(t-e.t)**2)),0)
    const weight = Math.max(.69*(1-smooth((t-first-.13)/.9)), .48*follow)
    pose = vectorMix(neutral,impact,weight)
    if (art.motion === 'double') [pose[0],pose[1]] = [mix(pose[0],-45,follow),mix(pose[1],-113,follow)]
  }
  const step = smooth((t-first*.25)/(first*.75+.1))
  const stride = {
    sidestep:[1,1.65], shoulder:[0,1.5], retreat:[art.id==='tafeng_huanwei' ? -1 : 0,
      -(art.id==='baoshi_huishen' ? 1.5 : art.realmIndex === 1 ? 2.5 : art.realmIndex === 2 ? 4 : 6)],
    lunge:[0,art.realmIndex === 4 ? 7 : 4], leap:[0,art.realmIndex === 1 ? 4 : 6],
    slam:[0,art.id === 'tayun_zhuiyue' ? 11 : 1],
  }[art.motion] || [0,0]
  const airborne = art.motion === 'leap' || art.motion === 'slam'
  const jump = airborne ? Math.sin(PI*clamp((t-first*.2)/(first+ .34))) * (1.4+art.realmIndex*.58) : 0
  const twist = art.motion === 'spin' ? TAU*smooth(t/(first+.28)) : (
    art.motion === 'sweep' || art.motion === 'throw' ? angle(mix(-42,52,step)) : angle(mix(-10,13,step)))
  const gesture=heldGesture(art,t,pose,twist)
  return {values:gesture.pose, at:[stride[0]*step,jump,stride[1]*step], twist:gesture.twist}
}

function figure(painter, base, heading, pose, colors, route = '', scale = 1, alpha = 1, isDummy = false) {
  const [coat, shadow, trim, skin] = colors
  const [r,l,ra,la,lean,crouch,legR,legL] = pose
  const root = p => add(base,rotateY(p.map(v=>v*scale),heading))
  const chestY = 1.18-crouch*.006
  const upper = p => root(add([0,chestY,0],rotateX(p,angle(lean))))
  const faces = []
  const box = (at,size,color,map=root) => painter.faces(faces,at,size,color,{map,opacity:alpha,edge:alpha<1?.48:0})
  box([0,.03,0],[.52,.68,.28],coat,upper)
  box([0,-.28,0],[.537,.09,.3],trim,upper)
  box([-.12,.11,.15],[.105,.52,.027],shadow,upper)
  box([.08,.17,.162],[.09,.31,.035],trim,upper)
  box([0,.01,-.158],[.44,.65,.054],shadow,upper)
  box([0,.59,0],[.49,.49,.49],skin,upper)
  box([0,.8,-.009],[.515,.11,.52],shadow,upper)
  box([0,.65,-.24],[.515,.28,.06],shadow,upper)
  box([-.229,.68,0],[.07,.25,.49],shadow,upper)
  box([.231,.66,0],[.067,.25,.5],shadow,upper)
  box([0,.724,.252],[.505,.053,.026],trim,upper)
  if (!isDummy) {
    box([-.103,.608,.252],[.09,.04,.02],[22,31,43],upper)
    box([.103,.608,.252],[.09,.04,.02],[22,31,43],upper)
    box([0,.493,.256],[.114,.04,.025],tint(skin,.7),upper)
  }
  for (const [side,armSwing,roll,legSwing] of [[1,r,ra,legR],[-1,l,la,legL]]) {
    const arm = p=>upper(add([side*.39,.29,0],rotateZ(rotateX(p,angle(armSwing)),angle(roll))))
    box([0,-.23,0],[.24,.54,.255],coat,arm)
    box([0,-.45,0],[.247,.082,.27],trim,arm)
    box([0,-.56,0],[.227,.18,.23],skin,arm)
    const leg = p=>root(add([side*.133,.85-crouch*.003,0],rotateX(p,angle(legSwing))))
    box([0,-.293,0],[.254,.61,.26],shadow,leg)
    box([0,-.68,.035],[.27,.19,.36],tint(shadow,.63),leg)
    box([0,-.48,.128],[.153,.16,.021],tint(coat,.8),leg)
    if (side === 1 && (route==='sword' || route==='spear')) {
      const long = route==='spear', shaft = [-.03,-.61,long?.52:.39]
      box(shaft,[.085,.073,long?2.58:.9],long?shadow:trim,arm)
      box([-.03,-.61,long?1.79:.88],[long?.21:.19,.079,long?.45:.67],WHITE,arm)
      box([-.03,-.61,long?1.58:.54],[.31,.105,.091],trim,arm)
      if (!long) box([-.03,-.61,1.24],[.11,.066,.13],WHITE,arm)
    }
  }
  painter.sorted(faces)
}

class Stage {
  constructor(canvas, inset) {
    this.canvas = canvas
    this.inset = inset
    this.ctx = canvas.getContext('2d', {alpha:false})
    this.cache = document.createElement('canvas')
    this.yaw = .64
    this.pitch = .51
    this.zoom = 1
    this.sameScale = false
    this.coverage = false
    this.dpr = 1
    this.dirty = true
  }
  setArt(art) {
    this.art = art
    this.colors = PALETTES[art.route]
    this.terrain = terrainFor(art.id)
    this.zoom = 1
    this.bounds = [[-3,0,-4],[3,0,3]]
    for (const e of art.events) {
      const ending = effectAt(art,e,poseAt(art,art.length))
      this.bounds.push(...outline(e,0))
      if (ending!==e) this.bounds.push(...outline(ending,0))
      // Long flying paths get several height anchors. A circle's center may
      // rise much higher than its physical hit area at the edge.
      this.bounds.push(add(eventCenter(e),[0,e.h*1.22,0]))
      if (e.form==='line') this.bounds.push(position(e,e.a*.84,0,e.h*.86))
      if (e.form==='disc' && ['swords','meteor','rain'].includes(e.fx)) {
        for(let i=0;i<6;i++) this.bounds.push(ringPoint(e,i*TAU/6,e.a*.58,e.h*.99))
      }
    }
    this.dummies = this.makeDummies()
    this.dirty = true
  }
  resize() {
    const rect = this.canvas.getBoundingClientRect()
    const dpr = Math.min(2,window.devicePixelRatio || 1)
    const w = Math.max(1,Math.round(rect.width*dpr)), h = Math.max(1,Math.round(rect.height*dpr))
    if (w !== this.canvas.width || h !== this.canvas.height || this.dpr !== dpr) {
      this.canvas.width = this.cache.width = w
      this.canvas.height = this.cache.height = h
      this.w = w/dpr
      this.h = h/dpr
      this.dpr = dpr
      this.dirty = true
    }
    const closeRect = this.inset.getBoundingClientRect(), close = Math.max(1,Math.round(closeRect.width*dpr))
    const high = Math.max(1,Math.round(closeRect.height*dpr))
    if (this.inset.width !== close || this.inset.height !== high) {
      this.inset.width = close
      this.inset.height = high
    }
  }
  makeDummies() {
    const hostile = this.art.events.filter(e=>OFFENSE.has(e.mode))
    const friendly = this.art.events.filter(e=>SUPPORT.has(e.mode))
    const out = []
    const seed = this.art.id.length * 77
    const place = (events, count, ally) => {
      for (let i=0; events.length && i<count; i++) {
        const e = events[i%events.length]
        for (let j=0; j<36; j++) {
          const p = sample(e,(i+1)*14+j,seed)
          if (!inside(e,p[0],p[2]) || onObstacle(this.terrain,p) || Math.hypot(p[0],p[2])<2 ||
            out.some(d=>Math.hypot(d.p[0]-p[0],d.p[2]-p[2])<1.85)) continue
          out.push({p,ally,index:i})
          break
        }
      }
    }
    const strikeCrossings = {duifeng_qiang:20.2, yunbeng_erzhi:31.55}
    if (strikeCrossings[this.art.id]) {
      out.push({p:[0,0,strikeCrossings[this.art.id]],ally:false,index:0})
    } else {
      place(hostile,Math.min(this.art.damage.targets,9,3+this.art.realmIndex*2),false)
    }
    place(friendly,Math.min(4,2+this.art.realmIndex),true)
    if (!out.some(d=>!d.ally)) out.push({p:[0,0,3.5],ally:false,index:1})
    return out
  }
  camera() {
    const yaw = this.yaw, pitch = this.pitch
    const rotated = p => rotateY(p,-yaw)
    const axes = (p) => {
      const [x,y,z] = rotated(p)
      return [x,-z*Math.sin(pitch)-y*Math.cos(pitch),z*Math.cos(pitch)-y*Math.sin(pitch)]
    }
    const view = this.bounds.map(axes)
    const span = k => [Math.min(...view.map(p=>p[k])),Math.max(...view.map(p=>p[k]))]
    const [left,right] = span(0), [top,bottom] = span(1)
    const fit = Math.min((this.w*.86)/(right-left+3), (this.h*.82)/(bottom-top+2), 46)
    this.scale = (this.sameScale ? Math.min(this.w/72,this.h/45) : fit) * this.zoom
    this.project = p => {
      const [x,y,z] = axes(p)
      return [this.w*.52+(x-(right+left)/2)*this.scale, this.h*.49+(y-(top+bottom)/2)*this.scale,z]
    }
  }
  backdrop() {
    this.camera()
    const ctx = this.cache.getContext('2d', {alpha:false})
    ctx.setTransform(this.dpr,0,0,this.dpr,0,0)
    const {w,h} = this
    const sky = ctx.createLinearGradient(0,0,0,h)
    sky.addColorStop(0,'#080e23')
    sky.addColorStop(.54,'#192a42')
    sky.addColorStop(1,'#0d1729')
    ctx.fillStyle=sky
    ctx.fillRect(0,0,w,h)
    const moon = [w*.81,h*.18]
    const halo = ctx.createRadialGradient(...moon,0,...moon,h*.22)
    halo.addColorStop(0,'#f3d7a459')
    halo.addColorStop(1,'#ebc78b00')
    ctx.fillStyle=halo
    ctx.fillRect(0,0,w,h*.5)
    ctx.fillStyle='#f1dabb'
    const unit = h*.009
    for (let y=-4; y<=4; y++) {
      const x = Math.floor(Math.sqrt(20-y*y))
      ctx.fillRect(moon[0]-x*unit,moon[1]+y*unit,(2*x+1)*unit,unit+.35)
    }
    ctx.fillStyle='#56617b60'
    for (let i=0; i<8; i++) ctx.fillRect(moon[0]+(noise(i*12)-.5)*unit*6,moon[1]+(noise(i*27)-.5)*unit*6,unit,unit)
    for (let i=0;i<95;i++) {
      const tw = noise(i*17.2)
      ctx.fillStyle=rgba([207,223,240],.13+tw*.42)
      const s = tw>.91 ? 1.65 : .8
      ctx.fillRect(noise(i*3.13)*w,noise(i*7.74)*h*.53,s,s)
    }
    for (let layer=0; layer<4; layer++) {
      ctx.fillStyle=['#24344b','#1b2a41','#142338','#111c30'][layer]
      ctx.beginPath()
      ctx.moveTo(0,h)
      for (let i=0; i<=25; i++) {
        const x = i*w/25
        const y = h*(.51+layer*.071-(.065+layer*.018)*noise(i*1.12+layer*45))
        ctx.lineTo(x,y)
        ctx.lineTo(x+w/25,y)
      }
      ctx.lineTo(w,h)
      ctx.fill()
    }
    const ground = new Painter(ctx,this.project)
    const step = this.art.realmIndex < 2 ? 2 : 4
    const onFloor = this.bounds.filter(p=>p[1]===0)
    const minX = Math.floor((Math.min(...onFloor.map(p=>p[0]))-step)/step)*step
    const maxX = Math.ceil((Math.max(...onFloor.map(p=>p[0]))+step)/step)*step
    const minZ = Math.floor((Math.min(...onFloor.map(p=>p[2]))-step)/step)*step
    const maxZ = Math.ceil((Math.max(...onFloor.map(p=>p[2]))+step)/step)*step
    const slabs = []
    for (let x=minX; x<maxX; x+=step) for (let z=minZ; z<maxZ; z+=step) {
      const edge = x===minX || x===maxX-step || z===minZ || z===maxZ-step
      const n = noise(x*2.5+z*8.52)
      const c = edge ? [65+13*n,81+11*n,101+8*n] : [43+13*n,58+13*n,77+13*n]
      const p = [[x,0,z],[x+step,0,z],[x+step,0,z+step],[x,0,z+step]]
      ground.poly(p,rgba(c,.96),rgba([13,23,40],.56),.6)
      const seam = n>.63 ? .35 : .78
      ground.stroke([[x+step*seam,.004,z],[x+step*seam,.004,z+step]],rgba([12,25,42],.25),.65)
      if (n>.35) {
        const d=step*(.13+.64*n)
        ground.poly([[x+d,0,z+step*.2],[x+d+step*.16,0,z+step*.2],[x+d+step*.16,0,z+step*.28],[x+d,0,z+step*.28]],
          rgba([144,166,186],.11))
      }
      if (edge) ground.faces(slabs,[x+step/2,-step*.29,z+step/2],[step,step*.56,step],tint(c,.79))
    }
    ground.sorted(slabs.filter(f=>f.points.some(p=>p[1]<-.01)))
    const marks = {x:0,z:0}
    for (const rr of [1,2.1]) ground.stroke(ringPath(marks,rr,.023),rgba([151,201,222],rr===1?.11:.25),1)
    ground.stroke([[0,.024,-2.3],[0,.024,Math.min(7,maxZ)]],rgba([157,207,222],.16),1)
    for (const [x,z] of [[minX+step*.5,minZ+step*.5],[maxX-step*.5,minZ+step*.5],
      [minX+step*.5,maxZ-step*.5],[maxX-step*.5,maxZ-step*.5]]) {
      const boxes = []
      ground.faces(boxes,[x,step*.36,z],[step*.37,step*.72,step*.37],[68,78,97])
      ground.faces(boxes,[x,step*.79,z],[step*.33,step*.21,step*.33],[216,170,112])
      ground.faces(boxes,[x,step*.94,z],[step*.49,step*.12,step*.49],[48,58,76])
      ground.sorted(boxes)
      ground.aura([x,step*.78,z],Math.max(12,this.scale*step*.72),[252,174,76],.22)
    }
    drawTerrain(ground,this.terrain)
    if (this.art.id === 'zhelang_shu') {
      const wall = []
      for (let i=0; i<6; i++) for (let j=0; j<3; j++) {
        ground.faces(wall,[-4+i*1.35,j+.5,12.2],[1.3,.98,.42],[75+j*7,91+j*7,111+j*7])
      }
      ground.sorted(wall)
    }
    this.dirty = false
  }
  boundary(p, e, color, alpha, fill = true) {
    const c = p.ctx
    c.save()
    c.setLineDash([4,4])
    if (e.fx==='splitMountain' || e.fx==='longFault' || e.fx==='cityRain') {
      for(const part of distinctAreas(e)) p.poly(outline(part),fill?rgba(color,alpha*.12):null,rgba(color,alpha),1.1)
    } else if (e.form === 'ring') {
      const zones = e.gaps ? [[.225,PI-.225],[PI+.225,TAU-.225]] : [[0,TAU]]
      for (const [a,b] of zones) p.poly([...ringPath(e,e.a,.027,a,b),...ringPath(e,e.b,.027,b,a)],
        fill ? rgba(color,alpha*.11) : null,rgba(color,alpha),1.1)
    } else p.poly(outline(e),fill ? rgba(color,alpha*.1) : null,rgba(color,alpha),1.1)
    c.restore()
  }
  dummy(p, dummy, t, events) {
    const {p:base, ally, index} = dummy
    const e = events.findLast(effect=>inside(effect,base[0],base[2]) &&
      (ally ? SUPPORT.has(effect.mode) : OFFENSE.has(effect.mode)) &&
      t>=effect.t+.15 && t-effect.t<(this.art.revised?effect.d:.82) &&
      !inCover(this.terrain,effect,base,(t-effect.t)/effect.d))
    const progress = e ? clamp((t-e.t)/e.d) : 0
    const peak = e && this.art.revised ? demoHitTime(e,base)*e.d : .15
    const impact = e ? Math.sin(PI*clamp((t-e.t-peak)/.63)) : 0
    const at = demoMotion(base,e,progress,impact,ally,index)
    const armor = ally?BODY.ally:BODY.enemy
    p.poly(ringPath({x:at[0],z:at[2]},.53,.035,0,TAU,16),rgba([5,12,26],.48))
    p.stroke(ringPath({x:at[0],z:at[2]},.62,.04,0,TAU,18),rgba(armor[2],.38),.9)
    figure(p,at,PI+.1*(index-2),[-8,-11,4,-7,-impact*23,impact*10,-5,5],
      impact>.34 ? [vectorMix(armor[0],ally?[161,255,203]:[255,170,139],impact),...armor.slice(1)] : armor, '',
      1.02,1,true)
    if (e && this.art.revised) statusSpark(p,e,at,progress,ally,this.colors)
    if (impact) {
      p.aura(add(at,[0,1,0]),Math.max(5,this.scale*1.15),ally?[138,255,190]:[255,164,126],.28*impact)
      for (let i=0;i<7;i++) {
        const a=i*TAU/7+noise(i),r=.4+impact*.9
        p.bead(add(at,polar(a,r,1.35+impact*noise(i*8))),.85,ally?[161,255,186]:WHITE,impact)
      }
    }
  }
  draw(t) {
    if (!this.art) return
    this.resize()
    if (this.dirty) this.backdrop()
    const ctx = this.ctx
    ctx.setTransform(this.dpr,0,0,this.dpr,0,0)
    ctx.drawImage(this.cache,0,0,this.w,this.h)
    const p = new Painter(ctx,this.project)
    const [color,,core] = this.colors
    const pose = poseAt(this.art,t)
    const events = this.art.events.map(e=>effectAt(this.art,e,pose))
    const first = events[0].t
    for (const e of events) {
      const phase=(t-e.t)/e.d
      if (phase<0 || phase>1 || e.mode==='mark') continue
      const center=eventCenter(e)
      p.aura(center,Math.max(12,radius(e)*this.scale*1.75),color,.215*Math.sin(PI*phase)**.56)
    }
    if (t<first+.12 && t>.02) {
      const q = smooth(t/(first+.12)), at=pose.at
      p.aura(add(at,[0,1,0]),Math.max(15,this.scale*2.9),color,.5*q)
      for(let i=0;i<11;i++) {
        p.bead(add(at,polar(i*TAU/11+t*3,.85+noise(i)*.5,.2+q*noise(i*32)*2.1)),
          Math.max(.8,this.scale*.035),core,q*.85)
      }
    }
    for (const e of events) {
      const preview = t >= Math.max(0,e.t-.53) && t < e.t
      if (preview || this.coverage) {
        if (preview && e.fx==='meteor' && e.form!=='line' && e.mode==='hit') {
          for(let i=0;i<9;i++) {
            const at=sample(e,i,29)
            p.glow(ringPath({x:at[0],z:at[2]},e.a*.079,.052,0,TAU,17),
              color,core,.72,1.3)
          }
        }
        const edge = SUPPORT.has(e.mode)?[118,242,204]:e.mode==='mark'?[236,221,177]:[252,185,122]
        this.boundary(p,e,edge,preview?.63:this.coverage?(t>=e.t&&t<=e.t+e.d?.64:.25):0)
      }
    }
    const prior = []
    const after = []
    const mountain=events.find(e=>e.fx==='movingMountain' && t>=e.t && t<=e.t+e.d)
    const center=mountain && mountainPosition(mountain,(t-mountain.t)/mountain.d)
    for (const d of [...this.dummies].sort((a,b)=>this.project(b.p)[2]-this.project(a.p)[2])) {
      const under=center && Math.hypot(d.p[0]-center[0],d.p[2]-center[2])<mountain.b*.84
      ;(under?prior:after).push(d)
    }
    prior.forEach(d=>this.dummy(p,d,t,events))
    events.forEach((e,i) => {
      const progress=(t-e.t)/e.d
      if (progress>=0&&progress<=1) this.effect(p,e,progress,i,pose)
    })
    after.forEach(d=>this.dummy(p,d,t,events))
    p.poly(ringPath({x:pose.at[0],z:pose.at[2]},.65,.036,0,TAU,16),rgba([0,8,18],.69))
    p.stroke(ringPath({x:pose.at[0],z:pose.at[2]},.76,.045,0,TAU,20),rgba(WHITE,.6),1)
    figure(p,pose.at,pose.twist,pose.values,BODY.player,this.art.route)
    if (this.art.id === 'tianhe_jianpu' && t>.16 && t<1.48) {
      const q=smooth((t-.16)/.83), set=add(pose.at,[0,1.35+q*2.7,0])
      p.aura(set,Math.max(13,this.scale*1.8),[251,193,76],.6)
      p.bead(set,Math.max(2,this.scale*.13),[255,219,133],.96)
      p.glow(ringPath({x:set[0],z:set[2]},.58,set[1],t*2,t*2+PI*1.8,19),[255,180,69],WHITE,.7,1)
    }
    const vignette=ctx.createRadialGradient(this.w*.53,this.h*.49,this.h*.22,this.w*.53,this.h*.49,this.w*.62)
    vignette.addColorStop(0,'#00000000')
    vignette.addColorStop(1,'#050a17a9')
    ctx.fillStyle=vignette
    ctx.fillRect(0,0,this.w,this.h)
    this.closeup(pose,t)
  }
  closeup(pose,t) {
    const ctx=this.inset.getContext('2d'),d=this.dpr
    const w=this.inset.width/d,h=this.inset.height/d
    ctx.setTransform(d,0,0,d,0,0)
    const sky=ctx.createLinearGradient(0,0,0,h)
    sky.addColorStop(0,'#15233b'); sky.addColorStop(1,'#25304a')
    ctx.fillStyle=sky;ctx.fillRect(0,0,w,h)
    const scale=Math.min(w*.29,h*.31)
    const proj=p=>{
      const [x,y,z]=rotateY(p,-2.63)
      return [w*.51+x*scale,h*.83-y*scale-z*scale*.25,z-y*.24]
    }
    const p=new Painter(ctx,proj)
    const ring={x:0,z:0}
    p.poly(ringPath(ring,1.32,0),rgba([128,161,196],.1))
    p.stroke(ringPath(ring,1.32,0),rgba([158,181,214],.37),.7)
    p.aura([.15,1.35,.1],w*.62,this.colors[0],.18)
    const height=Math.min(.62,pose.at[1]*.2)
    if (t>.05 && t<this.art.events[0].t+.6) {
      for(let i=0;i<6;i++) p.bead(polar(i+t*5,.65+noise(i)*.4,.3+noise(i*17)*1.9),1.15,this.colors[2],.68)
    }
    figure(p,[0,height,0],pose.twist,pose.values,BODY.player,this.art.route)
  }
  effect(p,e,u,index,pose) {
    const [base,accent,core]=this.colors
    const color=index%3===2?vectorMix(base,accent,.38):base
    const opacity=Math.min(1,u*15+.12,(1-u)*5)
    const center=eventCenter(e)
    const first=this.art.damage?.steps[0]
    const staggered=e.fx==='cityRain'||e.fx==='splitMountain'||(e.fx==='meteor'&&this.art.id==='jiuyao_zhuitian')
    const strikeTimes=staggered ? first?.times.map(t=>(t-e.t)/e.d) : undefined
    const theme={color,accent,core,opacity,u,center,scale:this.scale,large:this.art.realmIndex,strikeTimes}
    const band=['cut','blade','swords','spear']
    const rocks=['stone','terrace','mountain','seal','ice']
    if (REVISED_EFFECTS[e.fx]) {
      REVISED_EFFECTS[e.fx][1](p,e,{...theme,pose,terrain:this.terrain,dummies:this.dummies})
      return
    }
    if (band.includes(e.fx)) edges(p,e,theme)
    else if (rocks.includes(e.fx)) rocksFx(p,e,theme)
    else if (['wave','river','rain','tide','mist'].includes(e.fx)) waters(p,e,theme)
    else if (['tree','lotus','vine','petals'].includes(e.fx)) plants(p,e,theme)
    else if (['flame','embers','lantern','solar','eclipse','meteor','comet'].includes(e.fx)) fires(p,e,theme)
    else if (['shield','dome','mirror','chains','bell'].includes(e.fx)) metalwork(p,e,theme)
    else if (['dragon','phoenix','tiger'].includes(e.fx)) animal(p,e,theme)
    else if (e.fx==='hand') palm(p,e,theme)
    else if (e.fx==='echo') this.echo(p,e,theme)
    else if (e.fx==='shards') fragments(p,e,theme)
    else if (e.fx==='nova' || e.fx==='shock') rupture(p,e,theme)
    else if (e.fx==='sigil') sigil(p,e,theme)
    else throw new Error('缺少特效绘制 '+ e.fx)
    if (e.only!==undefined) return
    const count=e.mode==='mark' ? 15 : 21+this.art.realmIndex*9
    for (let i=0;i<count;i++) {
      const basePoint=sample(e,i,index*8.5), drift=(u*(.6+noise(i*3.7))+noise(i*.7))%1
      const h=e.h*(.04+.28*drift)*noise(i*23.6)
      const at=add(basePoint,[Math.sin(e.t+drift*2.4+i)*drift*e.h*.1,h,.08])
      p.bead(at,Math.min(2.5,Math.max(.68,this.scale*.046))*(.4+noise(i)*.85),
        i%4===0?accent:core,opacity*(.16+.7*Math.sin(PI*drift)),i%5===0)
    }
  }
  echo(p,e,v) {
    const {color,core,accent,opacity,u,scale}=v
    const stride=e.form==='line'?smooth(u)*.75:0
    const point=position(e,e.a*stride,0)
    const amount=e.h/2.1*Math.min(1,u*4+.06)
    p.aura(add(point,[0,e.h*.5,0]),e.h*scale*.72,color,opacity*.47)
    const off=e.form==='line'?Math.sin(u*PI*6+PI)*5:0
    const pose=e.form==='line'?[-75+off,-67-off,12,-33,8,7,-off*6,off*6]:
      vectorMix(POSES.brace[0],POSES.brace[1],smooth(u*2.3))
    figure(p,point,angle(e.turn)+.1,pose,[color,accent,core,tint(color,1.15)],'',amount,opacity*.66)
    for (let i=0;i<3;i++) {
      const h=.08+i*e.h*.09
      p.glow(ringPath({x:point[0],z:point[2]},e.h*(.4-i*.045),h,u*2+i,u*2+i+5.9),
        color,core,opacity*(.7-i*.14),1.25)
    }
  }
}

function ribbon(p, path, low, height, v) {
  const {color,core,accent,opacity}=v
  if (path.length<2 || opacity<=0) return
  const base=path.map((q,i)=>add(q,[0,low(i/(path.length-1)),0]))
  const edge=path.map((q,i)=>add(q,[0,low(i/(path.length-1))+height(i/(path.length-1)),0]))
  const [x1,y1]=p.project(base[Math.floor(path.length/2)]),[x2,y2]=p.project(edge[Math.floor(path.length/2)])
  const g=p.ctx.createLinearGradient(x1,y1,x2,y2+.001)
  g.addColorStop(0,rgba(accent,opacity*.03))
  g.addColorStop(.54,rgba(color,opacity*.46))
  g.addColorStop(.89,rgba(color,opacity*.87))
  g.addColorStop(1,rgba(core,opacity*.98))
  p.poly([...base,...edge.slice().reverse()],g)
  p.glow(edge,color,core,opacity*.84,Math.max(1,v.scale*.065))
}

function swordModel(p, tip, base, width, yaw, v, spear = false) {
  const dx=Math.cos(yaw), dz=-Math.sin(yaw)
  const side=(pt,w)=>add(pt,[dx*w,0,dz*w])
  const heel=vectorMix(tip,base,spear?.32:.68)
  const shoulder=vectorMix(tip,base,.18)
  const hilt=vectorMix(tip,base,spear?.91:.78)
  const c=v.core, alpha=v.opacity, edge=side(shoulder,width*.5)
  p.aura(shoulder, Math.max(7,width*v.scale*3),v.color,alpha*.21)
  p.poly([tip,edge,side(heel,width*.58),heel],rgba(c,alpha*.88))
  p.poly([tip,heel,side(heel,-width*.58),side(shoulder,-width*.5)],rgba(v.color,alpha*.84))
  p.glow([tip,heel],v.color,c,alpha,.9+width*v.scale*.14)
  p.stroke([heel,hilt,base],rgba(spear?v.color:c,alpha*.7),Math.max(1,width*v.scale*.25))
  p.glow([side(heel,-width*(spear?.78:1.16)),side(heel,width*(spear?.78:1.16))],v.accent,v.color,alpha,.95+width*v.scale*.1)
}
function curveFor(e,start,end,n,height = () => 0) {
  if (e.form==='line') {
    return Array.from({length:n+1},(_,i)=>{
      const f=i/n
      return position(e,mix(start,end,f)*e.a,(f-.5)*e.b*.61,height(f))
    })
  }
  const heading=angle(e.turn), span=e.form==='fan'?angle(e.b):TAU
  return Array.from({length:n+1},(_,i)=>{
    const f=i/n
    return ringPoint(e,heading+(mix(start,end,f)-.5)*span,e.a*.89,height(f))
  })
}
function edges(p,e,v) {
  const {u,opacity,color,accent,core,scale,large}=v
  if (e.fx==='swords' || e.fx==='spear' && e.form==='disc') {
    const count=(e.fx==='spear'?6:8)+large*6
    if (e.form==='disc' && e.fx==='swords' && e.mode==='hit') {
      for(let i=0;i<5;i++) {
        const arc=u*2.5+i*.42
        const cloud=ringPath(e,e.a*(.57+i*.085),e.h*(.81-i*.024),arc,arc+PI*1.75,38)
        ribbon(p,cloud,()=>0,f=>e.h*(.026+.068*Math.sin(f*PI)),{...v,color:i%2?accent:color,
          opacity:opacity*(.45-i*.037)})
      }
      const at=add(v.center,[0,e.h*.83,0])
      p.aura(at,e.a*scale*1.04,color,opacity*.27)
      for(let i=0;i<20;i++) {
        const a=i*TAU/20+u*.75, r=e.a*(.55+noise(i*6)*.34)
        p.bead(ringPoint(e,a,r,e.h*(.85+.026*noise(i*3))),1.25,i%3?core:accent,opacity*.88)
      }
    }
    for(let i=0;i<count;i++) {
      const layout=e.form==='line'?position(e,e.a*(i+.4)/count,Math.sin(i*1.5)*e.b*.22):sample(e,i,e.z+5)
      const phase=(u*1.65+noise(i*4.6)*.68)%1
      const fall=e.mode==='guard'||e.mode==='mark'?.34+.19*smooth(u):smooth(phase)
      const lift=e.h*(1-fall)*(.7+.3*noise(i))
      const tip=add(layout,[.2,lift,0]), tail=add(tip,[-e.h*.035,e.h*(.13+.13*noise(i*2.2)),e.h*.03])
      const fade=e.mode==='mark'?.68:Math.min(1,(1-phase)*7+.2)
      swordModel(p,tip,tail,e.h*(.042+.024*noise(i*5.7)),angle(e.turn)+i*.43,
        {...v,opacity:opacity*fade},e.fx==='spear')
      if (lift<e.h*.15 && e.mode==='hit') {
        const m={x:layout[0],z:layout[2]}
        p.glow(ringPath(m,e.h*.073*(1+phase),.055,0,TAU,12),color,core,opacity*.8*fade,1)
        p.aura(layout,Math.max(7,scale*e.h*.17),color,opacity*.54*fade)
        if (i%3===0) p.glow([layout,add(layout,[0,e.h*.11,0])],color,core,opacity*fade,1.2)
      }
    }
    return
  }
  if (e.fx==='cut' || e.form!=='line') {
    const tail=Math.max(0,u*1.62-.78),head=Math.min(1,u*1.95+.08)
    if(head<=tail) return
    for(let layer=0;layer<3;layer++) {
      const path=curveFor(e,tail,head,34,f=>e.h*(.075*layer+.11*Math.sin(f*PI)))
      ribbon(p,path,f=>0,f=>e.h*(.09+ .47*Math.sin(f*PI))*(1-layer*.18),
        {...v,color:layer%2?accent:color,opacity:opacity*(1-layer*.24)})
    }
    return
  }
  const lead=smooth(u*1.42)
  for (let i=0;i<(large>=3?5:3);i++) {
    const side=(i%2===0?1:-1)*Math.ceil(i/2)*e.b*.17
    const top=.53+Math.abs(i-1)*.25
    const y=.5+e.h*(i===0?.22:.08)
    const tip=position(e,lead*e.a,side,y+e.h*.16*Math.sin(PI*u))
    const tail=position(e,Math.max(-e.a*.08,(lead-top)*e.a),side+e.b*.08*Math.sin(i),y*.7)
    swordModel(p,tip,tail,e.b*(i===0?.53:.19),angle(e.turn),{...v,opacity:opacity*(1-i*.125)},e.fx==='spear')
    if (i===0) p.glow([position(e,0,0,.29),tip],color,core,opacity*.65,Math.min(8,scale*e.b*.15))
  }
}

function sigil(p,e,v) {
  const {color,core,opacity,u}=v
  if(e.form==='line') {
    p.poly(outline(e,.07),rgba(color,.075*opacity))
    for(const side of [-1,1]) {
      p.glow([position(e,0,side*e.b*.5,.08),position(e,e.a*smooth(u*1.8),side*e.b*.5,.08)],color,core,opacity*.62,1.25)
    }
    const count=Math.max(4,Math.round(e.a/3))
    for(let i=0;i<count;i++) {
      const z=e.a*(i+.5)/count
      p.stroke([position(e,z-e.b*.16,-e.b*.22,.087),position(e,z,0,.087),position(e,z-e.b*.16,e.b*.22,.087)],rgba(core,opacity*.58),1)
    }
    return
  }
  const r=e.a
  p.poly(outline(e,.06),rgba(color,opacity*.07))
  for (const scale of [1,.94,.68,.46]) p.glow(ringPath(e,r*scale,.065),color,core,opacity*(scale===1?.75:.29),1)
  const N=16+v.large*4
  for(let i=0;i<N;i++) {
    const a=i*TAU/N+u*.12
    p.stroke([ringPoint(e,a-.019,r*.85,.07),ringPoint(e,a,r*.94,.07),ringPoint(e,a+.019,r*.85,.07)],rgba(core,opacity*.72),1)
  }
  for(let i=0;i<4;i++) {
    const a=i*PI/2+u
    p.poly([ringPoint(e,a,r*.66,.07),ringPoint(e,a+.51,r*.29,.07),ringPoint(e,a+PI,r*.66,.07),
      ringPoint(e,a-PI+.51,r*.29,.07)],null,rgba(color,opacity*.29),.9)
  }
}

function crystal(p, at, width, height, v, rotation=0) {
  const top=add(at,rotateY([width*.46,height,.22*width],rotation))
  const corners=[0,1,2,3,4].map(i=>add(at,polar(i*TAU/5+rotation,width,0)))
  const [color,accent,core,opacity]=[v.color,v.accent,v.core,v.opacity]
  for (let i=0;i<corners.length;i++) {
    const hue=i%2===0?color:vectorMix(color,accent,.44)
    p.poly([corners[i],corners[(i+1)%corners.length],top],rgba(hue,opacity*.56),
      rgba(core,opacity*.25),.65)
  }
  p.glow([corners[1],top],color,core,opacity*.78,.9)
}
function rocksFx(p,e,v) {
  const {u,opacity,color,accent,core,scale,center,large}=v
  if(e.fx==='ice') {
    const n=7+large*5
    for(let i=0;i<n;i++) {
      const at=sample(e,i,37), h=e.h*(.25+.72*noise(i*6))*smooth(u*4-i/n*.95)
      if (h>.01) crystal(p,at,radius(e)*(.1+.12*noise(i*4)),h,v,i*.52)
    }
    return
  }
  const boxes=[]
  const mineral=vectorMix([61,57,69],color,.56)
  const lifted=e.fx==='mountain' || e.fx==='seal'
  if(lifted) {
    const rise=e.fx==='seal'?1-smooth((u-.07)*2.25):smooth(u*2.2)
    const altitude=e.h*(e.fx==='seal'?.77*rise:.48*rise)
    const rows=e.fx==='seal'?5:8
    const sites=e.form==='line'?Array.from({length:3},(_,i)=>position(e,e.a*(.19+.31*i))):[center]
    const b=radius(e)*(e.form==='ring'?.61:1)
    for (const [j,at] of sites.entries()) for(let i=0;i<rows;i++) {
      const f=i/(rows-1), height=e.h/rows*(.8+.12*noise(i*5))
      const size=b*(e.fx==='seal'?(1.36-.58*f):(.3+1.23*f))
      const y=altitude+e.h*(f*.55-.19)
      p.faces(boxes,add(at,[e.h*.09*(noise(i*7+j)-.5),Math.max(.12,y),0]),
        [size,height,size*(.7+noise(i*8)*.34)],tint(mineral,.77+.45*noise(i*7.4)),{opacity:opacity*.93,edge:.48,grain:5})
      if (i%2===0) {
        const dot=add(at,[-size*.28,Math.max(.17,y+height*.51),-size*.37])
        p.aura(dot,Math.max(9,scale*size*.48),color,opacity*.17)
      }
    }
    p.sorted(boxes)
    const r=radius(e)*(.78+.19*Math.sin(u*PI))
    p.glow(ringPath({x:center[0],z:center[2]},r,.05),color,core,opacity*.5,1.1)
    return
  }
  const count=e.form==='line'?10+large*4:14+large*5
  for(let i=0;i<count;i++) {
    const at=e.form==='line'?position(e,e.a*(i+.5)/count,(noise(i*7)-.5)*e.b*.7):sample(e,i,11+e.t)
    const lineWall=e.mode==='guard' && e.fx==='stone'
    const q=smooth(u*3.55-i/count*.96)
    const rowH=e.h*(lineWall?.63+.24*noise(i):.19+.68*noise(i*17))
    const h=rowH*q
    if(h<.04) continue
    const w=e.form==='line'?Math.max(e.a/count*1.14,e.b*(lineWall?.67:.26)):e.a*(.1+.09*noise(i*12))
    const turn=angle(e.turn)+(noise(i*11)-.5)*.68
    const local=[at[0],at[1]+h*.46,at[2]]
    const slope=(e.fx==='terrace'?.66:.2)*(1-q*.62)
    const map=pt=>add(local,rotateY(rotateX(pt,slope),turn))
    p.faces(boxes,[0,0,0],[w,h,w*(.72+.4*noise(i*5.1))],tint(mineral,.78+.48*noise(i*2.9)),{map,opacity:opacity*.94,edge:.44,grain:2})
    if(i%3===0) p.glow([add(at,[-w*.45,.074,0]),add(at,[w*.43,.075,.2])],color,core,opacity*.69,1.05)
  }
  p.sorted(boxes)
  if (e.mode!=='guard') p.aura(add(center,[0,.25,0]),Math.max(14,scale*radius(e)),accent,opacity*.1)
}

function waters(p,e,v) {
  const {color,accent,core,opacity,u,scale,large,center}=v
  if(e.fx==='rain') {
    if (e.form==='disc') {
      const flow=smooth(u*3)
      for(let i=0;i<(e.h>=32?7:4);i++) {
        const direction=i*.99+u*.7
        const down=.16+.41*smooth(u*2-i*.065)
        const r=e.a*(.27+i*.077)
        const top=ringPath(e,r,e.h*(.87+.023*noise(i*8)),direction,direction+1.94,23)
        const bottom=top.map((q,j)=>[q[0]*.98+e.x*.02,
          (e.h*(.65-down)-.21*e.h*Math.sin(j/22*PI))*flow,q[2]*.98+e.z*.02])
        const middle=top[Math.floor(top.length/2)]
        const [x1,y1]=p.project(middle),[x2,y2]=p.project(bottom[Math.floor(bottom.length/2)])
        const g=p.ctx.createLinearGradient(x1,y1,x2,y2+.001)
        g.addColorStop(0,rgba(core,opacity*.62))
        g.addColorStop(.29,rgba(color,opacity*.32))
        g.addColorStop(.71,rgba(accent,opacity*.46))
        g.addColorStop(1,rgba(color,0))
        p.poly([...top,...bottom.slice().reverse()],g)
        p.glow(top,color,core,opacity*.74,1.3)
        for(let j=4;j<top.length;j+=7) {
          const mid=vectorMix(top[j],bottom[j],.7)
          p.glow([top[j],mid],color,core,opacity*.71,Math.max(1.1,scale*.14))
        }
      }
      const pool={x:center[0],z:center[2]}
      for(let i=0;i<4;i++) {
        const r=e.a*(.29+i*.16)*(.83+.16*Math.sin(PI*u+i))
        p.glow(ringPath(pool,r,.14+i*.075,i+u*2,i+u*2+5.36,37),color,core,opacity*.62,1.3)
      }
    }
    for(let i=0;i<24+large*13;i++) {
      const at=sample(e,i,45), f=(noise(i*13.5)+2.4*u)%1
      const head=add(at,[.17,(1-f)*e.h,0]),tail=add(at,[-.8,Math.min(e.h,(1-f+.22)*e.h),-.22])
      p.glow([tail,head],color,core,opacity*(.35+.48*noise(i)),Math.max(.8,scale*.039))
      if(f>.85) p.stroke(ringPath({x:at[0],z:at[2]},e.h*(f-.85)*.28,.08,0,TAU,12),
        rgba(core,opacity*.45),.7)
    }
    p.aura(add(center,[0,e.h*.7,0]),Math.max(12,radius(e)*scale*.91),color,opacity*.25)
    return
  }
  if(e.fx==='mist') {
    for(let i=0;i<14+large*6;i++) {
      const pt=sample(e,i,24)
      p.aura(add(pt,[e.h*.14*Math.sin(u*2+i),e.h*(.08+.4*noise(i*8)),0]),
        Math.max(8,scale*radius(e)*(.18+.28*noise(i*4.3))), i%3?color:core,opacity*(.06+.13*noise(i*8)))
    }
    return
  }
  if(e.fx==='tide') {
    const r=e.a
    const outer=e.form==='ring'?e.a:Math.min(e.a,radius(e)), inner=e.form==='ring'?e.b:.4
    for(let i=0;i<8+large;i++) {
      const path=Array.from({length:32},(_,j)=>{
        const f=j/31, a=(i+f*1.8)*TAU/(8+large)-u*2.8
        const pitch=e.mode==='pull' ? mix(outer,inner,smooth(u)*.6+f*.4):mix(inner,outer,clamp(u*.82+f*.4))
        return ringPoint(e,a,pitch,e.h*(f*.43+.11*Math.sin(a*3+u*5)))
      })
      ribbon(p,path,()=>0,f=>e.h*(.14+.34*Math.sin(PI*f)),{...v,opacity:opacity*.78})
    }
    p.aura(add(center,[0,e.h*.29,0]),Math.max(8,scale*r*.85),color,opacity*.26)
    return
  }
  if(e.fx==='river') {
    p.poly(outline(e,.06),rgba(accent,opacity*.3),rgba(color,opacity*.7),1)
    for(let i=0;i<11;i++) {
      const w=(i/10-.5)*e.b
      const path=Array.from({length:33},(_,j)=>position(e,e.a*j/32,w+Math.sin(j*.39+u*11+i)*e.b*.042,
        e.h*(.068+.17*Math.abs(w)*2/e.b)))
      p.glow(path,color,i%3?color:core,opacity*(i%3?.38:.72),i%3?.8:1.5)
    }
  }
  for(let i=0;i<4;i++) {
    const f=clamp(u*1.38-i*.14,.05,.98)
    let path
    if(e.form==='line') path=Array.from({length:31},(_,j)=>position(e,e.a*f-e.b*.23*Math.cos(j/30*PI*2),
      e.b*(j/30-.5),e.h*.11*(3-i)*.19))
    else path=ringPath(e,mix(e.b||.7,e.a,f),0,angle(e.turn)-PI,angle(e.turn)+PI,38)
    ribbon(p,path,()=>0,t=>e.h*(.045+.66*(1-i*.18)*Math.sin(t*PI)**.65+ .09*Math.sin(t*PI*6+u*9)),
      {...v,opacity:opacity*(.91-i*.18)})
    for(let j=0;j<8;j++) {
      const at=path[Math.round((path.length-1)*(j+.4)/8)],y=e.h*(.2+.56*noise(i*3+j))
      p.bead(add(at,[Math.sin(j)*.3,y,0]),Math.max(.75,scale*.041),core,opacity*.6)
    }
  }
}

function leaf(p, at, heading, width, length, lift, v) {
  const pt=(x,y,z)=>add(at,rotateY([x,y,z],heading))
  const tip=pt(0,lift,length), heel=pt(0,0,0), joint=pt(0,lift*.74,length*.5)
  p.poly([heel,pt(-width,lift*.34,length*.41),tip,joint],rgba(v.accent,v.opacity*.68))
  p.poly([heel,joint,tip,pt(width,lift*.34,length*.41)],rgba(v.color,v.opacity*.79),rgba(v.core,v.opacity*.3),.8)
  p.stroke([heel,joint,tip],rgba(v.core,v.opacity*.72),.65)
}
function plants(p,e,v) {
  const {u,opacity,color,accent,core,center,scale,large}=v
  if(e.fx==='petals') {
    for(let i=0;i<16+large*9;i++) {
      const phase=(u*1.8+noise(i*17))%1
      const at=add(sample(e,i,9),[Math.sin(u*5+i)*e.h*.15,e.h*(1-phase)*(.19+noise(i)*.67),0])
      leaf(p,at,u*7+i*2,e.h*.048,e.h*(.11+.08*noise(i*4.5)),e.h*.035,{...v,opacity:opacity*.85})
    }
    return
  }
  if(e.fx==='lotus') {
    const r=radius(e), open=smooth(u*3.6)
    p.aura(add(center,[0,e.h*.24,0]),Math.max(12,scale*r*1.43),color,opacity*.35)
    for(let row=0;row<3;row++) {
      for(let i=0;i<9+row*2;i++) {
        const a=i*TAU/(9+row*2)+row*.4
        const at=add(center,polar(a,r*(.07+row*.12)*open,.12+e.h*(.15-row*.047)))
        leaf(p,at,a,r*(.23-row*.034)*open,r*(.4+row*.12)*open,e.h*(.41-row*.081)*open,
          {...v,color:vectorMix(color,core,row===0?.28:.05),opacity:opacity*(.87-row*.12)})
      }
    }
    p.aura(add(center,[0,e.h*(.25+open*.25),0]),Math.max(7,scale*r*.44),core,opacity*.7)
    p.glow(ringPath(e,r*.87,.062,u*1.9,u*1.9+5.6),color,core,opacity*.52,1.25)
    return
  }
  if(e.fx==='vine') {
    const count=e.form==='line'?7+large:13+large*2
    for(let i=0;i<count;i++) {
      const f=i/(count-1)
      const length=clamp(u*2.9-f*.58)
      const a=f*TAU+u*.45
      const path=Array.from({length:28},(_,j)=>{
        const q=j/27*length
        if(e.form==='line') return position(e,e.a*(.05+.88*q),(f-.5)*e.b*.92+Math.sin(q*13+i)*e.b*.17,
          e.h*(.07+.63*Math.sin(q*3+i*.71)**2)*q)
        return ringPoint(e,a+q*.56*Math.sin(i),mix(e.b||e.a*.13,e.a,q),e.h*(.04+.71*Math.sin(q*PI)**2))
      })
      p.glow(path,accent,color,opacity*.91,Math.min(5.5,Math.max(1.2,scale*e.h*.105)))
      for(let j=6;j<path.length;j+=5) leaf(p,path[j],a+j*.61,e.h*.06,e.h*.16,e.h*.1,{...v,opacity:opacity*.77})
    }
    return
  }
  const count=e.form==='disc'?1:Math.min(10,Math.round(e.a/3.5))
  const growth=smooth(u*3.2)
  for(let i=0;i<count;i++) {
    const at=count===1?center:e.form==='line'?position(e,e.a*(i+.5)/count,(noise(i*2)-.5)*e.b*.5):sample(e,i,72)
    const h=e.h*(count===1?.96:.46+noise(i*31)*.47)*growth
    const w=radius(e)*(count===1?.72:.29)
    const boxes=[]
    const bark=vectorMix([103,74,51],color,.27)
    p.faces(boxes,add(at,[0,h*.257,0]),[w*.26,h*.51,w*.27],bark,{opacity,edge:.44})
    p.faces(boxes,add(at,[w*.05,h*.55,0]),[w*.18,h*.31,w*.2],tint(bark,1.24),{opacity,edge:.44})
    for(let j=0;j<7;j++) {
      const a=j*TAU/7+i, branch=polar(a,w*(.44+.23*noise(j*4)),h*(.64+.25*noise(j*6)))
      const peak=add(at,branch)
      p.stroke([add(at,[0,h*.35,0]),add(at,[branch[0]*.57,h*.56,branch[2]*.57]),peak],rgba(bark,opacity),Math.max(1,scale*w*.08))
      const s=w*(.46+.4*noise(j*6.3))
      p.faces(boxes,peak,[s,s*.52,s*.82],vectorMix([36,94,60],color,.33+.42*noise(j*7)),{opacity:opacity*.95,edge:.48,grain:8})
      p.faces(boxes,add(peak,[s*.18,s*.28,-s*.1]),[s*.7,s*.47,s*.67],vectorMix([41,108,75],core,.26+.26*noise(j*9)),{opacity:opacity*.92,edge:.38,grain:7})
      p.bead(add(peak,[0,-s*.39,0]),Math.max(.85,scale*.052),core,opacity)
    }
    p.sorted(boxes)
    p.aura(add(at,[0,h*.69,0]),Math.max(11,w*scale*1.05),color,opacity*.22)
    if(count===1 && large>=3) {
      for(let j=0;j<6;j++) {
        const dir=j*TAU/6+.2+u*.4
        const origin=add(at,polar(dir,w*.38,h*.78))
        const end=add(at,polar(dir,w*.96,.15))
        p.poly([origin,add(end,polar(dir+PI/2,w*.15)),add(end,polar(dir-PI/2,w*.17))],rgba(core,opacity*.11))
        p.glow([origin,end],color,core,opacity*.28,.95)
      }
    }
  }
}

function fireTongue(p,at,height,width,time,v) {
  const [x,y]=p.project(at)
  const h=height*v.scale*.82, w=width*v.scale
  if(h<1) return
  const c=p.ctx, swirl=Math.sin(time*10)*w*.42
  const g=c.createLinearGradient(x,y,x+swirl,y-h)
  g.addColorStop(0,rgba(v.accent,v.opacity*.13))
  g.addColorStop(.31,rgba(v.accent,v.opacity*.8))
  g.addColorStop(.66,rgba(v.color,v.opacity*.93))
  g.addColorStop(.91,rgba(v.core,v.opacity*.88))
  g.addColorStop(1,rgba(v.color,0))
  c.beginPath()
  c.moveTo(x-w*.77,y)
  c.quadraticCurveTo(x-w*.96,y-h*.24,x-w*.38,y-h*.52)
  c.quadraticCurveTo(x+swirl-w*.2,y-h*.66,x+swirl,y-h)
  c.quadraticCurveTo(x+w*.38+swirl,y-h*.64,x+w*.29,y-h*.46)
  c.quadraticCurveTo(x+w*1.04,y-h*.22,x+w*.67,y)
  c.closePath();c.fillStyle=g;c.fill()
  if(h>16) {
    c.beginPath()
    c.moveTo(x-w*.28,y)
    c.lineTo(x+swirl*.5,y-h*.53)
    c.lineTo(x+w*.27,y)
    c.fillStyle=rgba(v.core,v.opacity*.39);c.fill()
  }
}
function fires(p,e,v) {
  const {u,opacity,color,accent,core,center,scale,large}=v
  const r=radius(e)
  if(e.fx==='meteor'||e.fx==='comet') {
    const count=e.form==='line' ? 3 : 9
    for(let i=0;i<count;i++) {
      if(e.only!==undefined && e.only!==i) continue
      const ground=e.form==='line'?position(e,e.a*smooth(u*1.62),i===0?0:(i-1.5)*e.b*.4):sample(e,i,29)
      const marker=v.strikeTimes?.[i]
      const f=e.form==='line' ? u : marker===undefined?clamp(u*1.7-i*.077):clamp((u-marker+.51)/.51)
      if (f <= .006) continue
      const head=add(ground,[0,e.h*(e.form==='line'?.18+.28*Math.sin(f*PI):(1-f)*.9),0])
      const tail=e.form==='line'?position(e,Math.max(-e.a*.09,e.a*(smooth(u*1.62)-.49)),(i-1.5)*e.b*.25,e.h*.78):
        add(head,[-e.h*.15,e.h*.46,-e.h*.12])
      const plume=vectorMix(head,tail,.46)
      const width=e.h*(i===0?.125:.064)*(.6+noise(i*3)*.6)
      const wing=(at,w)=>add(at,[w,.08*w,.13*w])
      p.poly([tail,wing(plume,-width*.72),wing(head,-width*.55),wing(head,width*.55),wing(plume,width*.84)],
        rgba(accent,opacity*.29))
      p.poly([vectorMix(tail,plume,.57),wing(plume,-width*.33),wing(head,-width*.26),head,wing(plume,width*.21)],
        rgba(color,opacity*.67))
      p.glow([vectorMix(tail,plume,.68),plume,head],color,core,opacity*.94,Math.max(1,scale*width*.41))
      p.aura(head,Math.max(9,scale*width*3.3),color,opacity*.67)
      p.aura(head,Math.max(5,scale*width),core,opacity*.92)
      for (let j=0;j<5;j++) p.bead(add(vectorMix(head,tail,j/5),polar(j*1.53,width*.65,width*.45)),
        Math.max(.9,width*scale*.17),j%2?color:core,opacity*(1-j*.13))
      if(f>.79 && e.form!=='line') fireTongue(p,ground,e.h*.36*(f-.7)*2.6,width*1.65,u+i,v)
    }
    return
  }
  if(e.fx==='solar'||e.fx==='eclipse') {
    const orb=add(center,[0,e.h*(.49+.25*Math.sin(u*PI)),0]), point=p.project(orb),c=p.ctx
    const size=Math.max(6,Math.min(r*.64,e.h*.49)*scale)
    p.aura(orb,size*2.54,color,opacity*.65)
    const g=c.createRadialGradient(point[0]-size*.2,point[1]-size*.25,size*.06,point[0],point[1],size)
    g.addColorStop(0,rgba(e.fx==='eclipse'?[15,22,36]:core,opacity))
    g.addColorStop(.81,rgba(e.fx==='eclipse'?[12,16,31]:color,opacity))
    g.addColorStop(.96,rgba(e.fx==='eclipse'?accent:core,opacity))
    g.addColorStop(1,rgba(core,opacity*.79))
    c.beginPath();c.arc(point[0],point[1],size,0,TAU)
    c.fillStyle=g;c.fill()
    c.lineWidth=2;c.strokeStyle=rgba(core,opacity*.9);c.stroke()
    for(let i=0;i<8+large*2;i++) {
      const a=u*2.4+i*TAU/(8+large*2)
      const lo=size*.99,hi=size*(1.16+.24*noise(i))
      c.beginPath();c.moveTo(point[0]+Math.sin(a)*lo,point[1]+Math.cos(a)*lo)
      c.lineTo(point[0]+Math.sin(a+.07)*hi,point[1]+Math.cos(a+.07)*hi)
      c.strokeStyle=rgba(i%3===0?core:color,opacity*.76);c.lineWidth=i%3===0?1.4:.85;c.stroke()
    }
    if(e.fx==='solar') {
      for(let i=0;i<10;i++) fireTongue(p,sample(e,i,80),e.h*(.39+.52*noise(i*4)),r*.15,u+i,
        {...v,opacity:opacity*.67})
    }
    return
  }
  if(e.fx==='lantern') {
    const count=e.form==='ring'?9:7+large
    const boxes=[]
    for(let i=0;i<count;i++) {
      const a=i*TAU/count
      const at=e.form==='ring'?ringPoint(e,a,(e.a+e.b)/2):e.form==='line'?position(e,e.a*(i+.5)/count):sample(e,i,13)
      const y=e.h*(.25+.5*smooth(u*2-.28*noise(i))+ .08*Math.sin(i+u*4))
      const p3=add(at,[0,y,0])
      const s=e.h*.123
      p.faces(boxes,p3,[s,s*1.25,s],color,{opacity:opacity*.84,edge:.8})
      p.faces(boxes,add(p3,[0,s*.69,0]),[s*1.42,s*.18,s*1.42],tint(accent,.8),{opacity,edge:.7})
      p.aura(p3,Math.max(12,s*scale*5),color,opacity*.79)
      p.bead(p3,Math.max(1,s*scale*.19),core,opacity*.87)
      p.stroke([at,p3],rgba(core,opacity*.17),.9)
    }
    p.sorted(boxes)
    return
  }
  const count=12+large*7
  if(e.fx==='embers') sigil(p,e,{...v,opacity:opacity*.67})
  const origins=Array.from({length:count},(_,i)=>e.form==='ring'
    ? ringPoint(e,i*TAU/count,(e.a+e.b)/2)
    : e.form==='line'
      ? position(e,e.a*(i+.35)/count,(noise(i*7.4)-.5)*e.b*.89)
      : sample(e,i,17))
  origins.sort((a,b)=>p.project(b)[2]-p.project(a)[2])
  for (const [i,at] of origins.entries()) {
    if(gap(e,Math.atan2(at[0]-e.x,at[2]-e.z))) continue
    const spread=e.form==='line'?.45+noise(i*3.2)*.55:1
    const flame=e.h*(.21+.49*noise(i*24.8))*smooth(u*4-.4*noise(i))*spread
    p.aura(at,Math.max(4,r*scale*.29),color,opacity*.18)
    if(e.fx==='embers') p.bead(add(at,[0,flame,0]),1+noise(i)*1.25,core,opacity*.86)
    else fireTongue(p,at,flame,e.h*(.04+.1*noise(i*7.8)),u+i,v)
  }
}

function metalwork(p,e,v) {
  const {color,accent,core,opacity,u,scale,center,large}=v
  const r=radius(e)
  if(e.fx==='dome'||e.fx==='bell') {
    const rise=smooth(u*4), cx={x:center[0],z:center[2]}, bell=e.fx==='bell'
    const skirt=bell?(e.a+e.b)*.48:r
    const horizontal=(i)=>{
      const f=i/8
      return bell?skirt*(1-.66*f**.53+.09*Math.sin(f*TAU)):r*Math.sqrt(Math.max(.002,1-f*f))
    }
    const height=i=>e.h*i/8*.97*rise
    const faces=[]
    for(let i=0;i<8;i++) for(let j=0;j<20;j++) {
      const a=j*TAU/20, b=(j+1)*TAU/20
      const points=[ringPoint(cx,a,horizontal(i),height(i)),ringPoint(cx,b,horizontal(i),height(i)),
        ringPoint(cx,b,horizontal(i+1),height(i+1)),ringPoint(cx,a,horizontal(i+1),height(i+1))]
      const flicker=.32+.68*noise(i*23+j)
      faces.push({points,depth:points.reduce((s,q)=>s+p.project(q)[2],0)/4,
        fill:rgba(i%2?color:accent,opacity*flicker*(bell?.59:.15)),
        line:rgba(core,opacity*flicker*(bell?.24:.23))})
    }
    p.sorted(faces)
    for(const i of [0,1,3,6,8]) p.glow(ringPath(cx,horizontal(i),height(i)),color,core,opacity*(i===0?.95:.49),i===0?1.8:1)
    if(bell) {
      const tongue=add(center,[Math.sin(u*14)*skirt*.31,e.h*.31*rise,0])
      p.glow([add(center,[0,e.h*.74*rise,0]),tongue],color,core,opacity*.78,3.5)
      p.aura(tongue,Math.max(6,r*scale*.42),core,opacity*.4)
    }
    return
  }
  const count=e.fx==='chains'?10+large*5:7+large*2
  const row=Array.from({length:count},(_,i)=>{
    const f=(i+.5)/count
    if(e.form==='line') return position(e,e.a*f,Math.sin(i*.95+u*2)*e.b*.21)
    return ringPoint(e,angle(e.turn)+(f-.5)*(e.form==='fan'?angle(e.b):TAU)+u*.48,
      e.form==='ring'?(e.a+e.b)*.5:e.a*.83)
  }).sort((a,b)=>p.project(b)[2]-p.project(a)[2])
  for(const [i,at] of row.entries()) {
    const h=e.h*smooth(u*3.75-i/count*.45)
    const w=e.fx==='chains'?r*.16:e.form==='line'?e.a/count*.55:r*.31
    const a=angle(e.turn)+i*.2+u*.65
    const pt=(x,y,z)=>add(at,rotateY([x,y,z],a))
    if(e.fx==='chains') {
      const y=h*(.52+.2*Math.sin(i*.65+u*5))
      const oval=Array.from({length:19},(_,j)=>pt(w*Math.cos(j*TAU/18),y+w*1.23*Math.sin(j*TAU/18),0))
      p.glow(oval,color,core,opacity*.84,1.55)
    } else {
      const dome=e.fx!=='mirror'
      const shape=[pt(-w,.12*h,.02),pt(-w*.97,.72*h,-w*.21),pt(0,h,0),
        pt(w*.97,.72*h,w*.21),pt(w,.12*h,-.02),pt(0,.02*h,0)]
      p.poly(shape,rgba(accent,opacity*(dome?.35:.64)),rgba(core,opacity*.7),1)
      p.poly([shape[1],shape[2],shape[4],shape[5]],rgba(color,opacity*.46))
      p.glow([shape[5],shape[2]],color,core,opacity*.76,Math.max(1,scale*.076))
      p.stroke([shape[1],shape[3]],rgba(WHITE,opacity*.53),1)
    }
  }
}

function animal(p,e,v) {
  const {u,opacity,color,accent,core,scale}=v
  const a=angle(e.turn)
  const point=(f,side=0,height=0)=>{
    if(e.form==='line') return position(e,e.a*f,side,height)
    const arc=e.form==='fan'?angle(e.b):TAU
    return ringPoint(e,a+(f-.5)*arc,e.a*.79+side,height)
  }
  const f=e.form==='line'?smooth(u*1.48):u
  const size=e.h
  const facing=e.form==='line'?a:a+(f-.5)*(e.form==='fan'?angle(e.b):TAU)+PI/2
  const head=point(f,Math.sin(u*8)*size*.085,size*(.46+.22*Math.sin(u*PI)))
  p.aura(head,Math.max(9,size*scale*.73),color,opacity*.61)
  const joint=(x,y,z)=>add(head,rotateY([x*size,y*size,z*size],facing))
  if(e.fx==='dragon') {
    let last=head
    for(let i=1;i<=23;i++) {
      const t=Math.max(0,f-i*.022), s=1-i/25
      const at=point(t,Math.sin(t*19)*size*.17*s,size*(.27+.29*Math.sin(t*PI+ i*.12)**2))
      const w=size*.11*s
      p.poly([add(last,[-w*.6,.17*w,0]),add(at,[-w,.06*w,0]),add(at,[0,w,0]),add(last,[.15*w,w,0])],
        rgba(accent,opacity*(.37+s*.46)))
      p.poly([add(last,[0,w,0]),add(at,[0,w,0]),add(at,[w,-w*.08,0]),add(last,[w*.83,w*.15,0])],
        rgba(color,opacity*(.43+s*.52)),rgba(core,opacity*.24),.75)
      if(i%2===0) p.stroke([add(at,[-w,.12*w,0]),add(at,[0,w,0]),add(at,[w,-w*.08,0])],rgba(core,opacity*.68),1.2)
      last=at
    }
    p.poly([joint(-.17,.04,-.12),joint(-.12,.16,.03),joint(.11,.12,.057),
      joint(.165,.02,-.1),joint(.11,-.03,.28),joint(-.11,-.02,.28)],rgba(color,opacity*.97),rgba(core,opacity*.8),1)
    for(const s of [-1,1]) {
      p.glow([joint(s*.11,.08,.26),joint(s*.25,.02,.41),joint(s*.36,-.03,.61)],color,core,opacity*.92,1.05)
      p.glow([joint(s*.09,.105,-.06),joint(s*.18,.26,-.18),joint(s*.24,.23,-.31)],color,core,opacity*.86,1.4)
      p.bead(joint(s*.113,.091,.121),Math.max(1,scale*size*.033),core,opacity*.93)
    }
  } else if(e.fx==='phoenix') {
    const flap=Math.sin(f*11)*.15
    for (const s of [-1,1]) {
      const wing=[joint(s*.06,.02,-.11),joint(s*.26,.14+flap,-.02),joint(s*.56,.08+flap,.04),joint(s*.82,.13+flap,-.075),
        joint(s*.64,.04+flap,-.23),joint(s*.36,-.02,-.29),joint(s*.11,-.04,-.36)]
      p.poly(wing,rgba(color,opacity*.83),rgba(core,opacity*.81),1.05)
      for(let i=0;i<8;i++) {
        const x=.18+i*.068
        p.poly([joint(s*x,.1+flap*(i/8),-.06),joint(s*(x+.084),.04+flap*(i/8),-.31-i*.014),
          joint(s*(x+.05),-.04+flap*(i/8),-.29),joint(s*(x-.047),-.07,-.17)],rgba(i%3?accent:core,opacity*.72))
      }
      p.glow([joint(s*.07,0,-.19),joint(s*.18,-.14,-.58),joint(s*.12,-.2,-.94)],color,core,opacity*.72,1.45)
    }
    p.poly([joint(0,.11,.26),joint(-.087,.075,.045),joint(-.067,0,-.35),joint(.062,-.03,-.32),joint(.1,.086,.012)],
      rgba(core,opacity*.91),rgba(color,opacity*.83),1)
    p.glow([joint(0,.075,.22),joint(0,.15,.39)],color,core,opacity*.95,1.3)
  } else {
    p.poly([joint(-.17,.1,-.12),joint(-.23,.29,-.11),joint(-.12,.22,.04),joint(.13,.22,.04),joint(.23,.28,-.13),
      joint(.19,.11,-.12),joint(.133,-.06,.19),joint(-.13,-.06,.19)],rgba(core,opacity*.93),rgba(accent,opacity*.72),1.3)
    for(const s of [-1,1]) for(let i=0;i<5;i++) {
      p.glow([joint(s*(.06+i*.095),.07+i*.032,-.32),joint(s*(.09+i*.12),-.14-i*.04,.31)],
        color,i%2?core:accent,opacity*.79,Math.max(1,size*scale*.043))
    }
  }
}

function palm(p,e,v) {
  const {u,opacity,center,scale,color,core}=v
  const to=e.form==='line'?position(e,e.a*smooth(u*1.48)):e.form==='fan'?
    position(e,e.a*.73*smooth(u*1.47)):center
  const width=e.form==='line'?e.b*.91:Math.min(e.a*.83,e.h*.68)
  const height=e.h*(e.form==='disc'?.62*(1-smooth(u*1.4)):.18+.11*Math.sin(u*PI))
  const top=add(to,[0,height,0]), yaw=angle(e.turn)
  const boxes=[]
  const flat=e.form==='disc', fist=e.form==='line', curled=e.mode==='pull'
  const unit=Math.max(.42,width)
  const map=pt=>add(top,rotateY(rotateX(pt,flat?.57:-.69),yaw))
  const size=(x,y,z)=>[x*unit,y*unit,z*unit]
  p.faces(boxes,[0,unit*.38,0],size(.73,.73,.26),color,{map,opacity:opacity*.77,edge:.66})
  p.faces(boxes,[0,unit*.05,0],size(.42,.65,.28),tint(color,.62),{map,opacity:opacity*.72,edge:.55})
  for(let i=0;i<4;i++) {
    const x=(i-1.5)*unit*.193
    const tall=fist||curled?.22:.38+.15*noise(i*4.2)
    p.faces(boxes,[x,unit*(.72+tall*.37),fist?-.09:0],size(.166,tall,.23),tint(color,.82+noise(i)*.32),
      {map,opacity:opacity*.89,edge:.78})
    p.faces(boxes,[x,unit*(.72+tall*.75),.075*unit],size(.125,.077,.115),core,{map,opacity:opacity*.75})
  }
  p.faces(boxes,[unit*.452,unit*.36,-.024*unit],size(.187,.38,.24),tint(color,.95),{map,opacity:opacity*.83,edge:.58})
  p.aura(map([0,unit*.41,0]),Math.max(8,scale*width*1.45),color,opacity*.61)
  p.sorted(boxes)
  p.glow([map([unit*.28,unit*.25,.144*unit]),map([-.06*unit,unit*.47,.151*unit]),
    map([-.28*unit,unit*.42,.145*unit])],color,core,opacity*.78,1.4)
  if (e.form!=='disc') {
    const ground=add(to,[0,.07,0])
    p.glow(ringPath({x:ground[0],z:ground[2]},width*.72,.075,u*TAU,u*TAU+PI*1.53,27),color,core,opacity*.67,1.2)
  }
}

function fragments(p,e,v) {
  const {u,opacity,scale,color,accent,core,large}=v
  for(let i=0;i<15+large*8;i++) {
    const at=sample(e,i,41)
    const flight=(u*1.32+noise(i*4.3)*.62)%1
    const h=e.h*(.16+.57*noise(i*7))*Math.sin(flight*PI)
    const dir=noise(i*9)*TAU+u*2
    const tip=add(at,[h*.22,h,h*.12])
    const length=e.h*(.05+.14*noise(i*1.5))
    const q=add(tip,polar(dir,length,.27*length)),b=add(tip,polar(dir+.58,length*.73,-length*.36)),
      c=add(tip,polar(dir-1.1,length*.52,-length*.11))
    p.poly([tip,q,b],rgba(core,opacity*.77),rgba(color,opacity*.6),.7)
    p.poly([tip,b,c],rgba(i%3?color:accent,opacity*.71))
    if(i%5===0) p.aura(tip,Math.max(6,length*scale*2.2),color,opacity*.36)
  }
}

function rupture(p,e,v) {
  const {u,opacity,scale,color,accent,core,center,large}=v
  const q=smooth(u*1.32)
  const r=radius(e), h=e.h
  if(e.fx==='nova') {
    const base=add(center,[0,.35,0]), top=add(center,[0,h*(.31+.7*Math.sin(PI*u)**.65),0])
    p.aura(base,Math.max(11,r*scale*1.7),color,opacity*.53)
    p.glow([base,top],color,core,opacity*.9,Math.max(1.6,scale*r*.16*(1-.52*q)))
    for(let i=0;i<15;i++) {
      const a=i*TAU/15, reach=r*(.27+.73*noise(i*21))*q
      p.glow([base,add(base,polar(a,reach*.53,h*.29*(1-q))),add(base,polar(a,reach,h*.56*noise(i)))],
        i%3?color:accent,core,opacity*.8,1.1+(i%3===0?1.1:0))
    }
  }
  for(let i=0;i<4;i++) {
    const rad=clamp(q-i*.137,0,1)
    if(rad===0) continue
    let path
    if(e.form==='line') {
      path=Array.from({length:24},(_,j)=>position(e,e.a*rad- Math.sin(j*PI/23)*e.b*.29,
        e.b*(j/23-.5),.12+e.h*.08*noise(j+i)))
    } else if(e.form==='fan') {
      const yaw=angle(e.turn), spread=angle(e.b/2)
      path=ringPath(e,e.a*rad,.08,yaw-spread,yaw+spread,22)
    } else {
      path=ringPath(e,mix(e.b||.24,e.a,rad),.06)
    }
    ribbon(p,path,t=>Math.sin(t*PI*4)*.06,t=>h*(.05+.35*Math.sin(PI*u)*noise(i*9+t*4)),
      {...v,opacity:opacity*(1-i*.16),color:i%2?accent:color})
  }
  const faces=[]
  for(let i=0;i<14+large*6;i++) {
    const at=sample(e,i,68)
    const x=clamp(u*1.5-noise(i*3.8)*.51),y=Math.sin(x*PI)*h*(.12+.48*noise(i*9.1))
    const d=r*(.026+.06*noise(i*33))
    if(y>0) p.faces(faces,add(at,[Math.sin(i)*x*r*.18,y,0]),[d,d*.71,d],i%3?color:core,{opacity:opacity*.8,edge:.39})
  }
  p.sorted(faces)
}
