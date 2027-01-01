'use strict'

// Capture the world-space primitives from the reviewed preview. Screen-only
// glows become billboards. Geometry is quantized in 1/128-block units.
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const zlib = require('node:zlib')
const {SCENES} = require('./scenes/arts.cjs')

const [, , source, output, posesOnly] = process.argv
const catalogue = JSON.parse(fs.readFileSync(0, 'utf8'))
const context = vm.createContext({})
for (const file of ['stage.js', 'revised.js']) {
  vm.runInContext(fs.readFileSync(path.join(source, file), 'utf8'), context, {filename:file})
}
vm.runInContext(`
const canvasFires = fires
fires = (p,e,v) => {
  if (e.fx !== 'solar' && e.fx !== 'eclipse') return canvasFires(p,e,v)
  const at=add(v.center,[0,e.h*(.49+.25*Math.sin(v.u*PI)),0])
  const r=Math.min(radius(e)*.64,e.h*.49)
  p.sprite(at,r*2.3,v.color,v.opacity*.36,'glow')
  p.sprite(at,r,v.core,v.opacity*.89,e.fx==='eclipse'?'eclipse':'orb')
  const theta=v.u*2.4, ro={x:at[0],z:at[2]}
  p.glow(ringPath(ro,r*1.3,at[1],theta,theta+TAU*.91,27),v.color,v.core,v.opacity*.81,1.7)
  if(e.fx==='solar') for (let i=0;i<9;i++) fireTongue(p,sample(e,i,80),e.h*.6,r*.25,v.u+i,v)
}
fireTongue=(p,at,height,width,time,v)=>{
  const alpha=v.opacity*.82
  if (height<.04 || width<.02) return
  for (let i=0;i<2;i++) {
    const w=polar(i*PI*.5,width,0), sway=polar(time*.36,Math.sin(time*10)*width*.43,height)
    p.poly([add(at,w),add(at,w.map(x=>-x)),add(at,sway)],
      p.ctx.vertical(at[1],at[1]+height,v.accent,v.core,alpha))
  }
}

const canvasRibbon = ribbon
ribbon=(p,points,low,height,v)=>{
  if(!p.triangle) return canvasRibbon(p,points,low,height,v)
  if(points.length<2 || v.opacity<=0) return
  const count=points.length-1
  const interval=Math.max(1,Math.floor(count/(v.large>=3?18:14)))
  const base=[],crest=[]
  for(let i=0;i<=count;i+=interval) {
    const u=i/count
    base.push(add(points[i],[0,low(u),0]))
    crest.push(add(points[i],[0,low(u)+height(u),0]))
  }
  const rgba1=rgba(v.accent,v.opacity*.1), rgba2=rgba(v.color,v.opacity*.69)
  for(let i=1;i<base.length;i++) {
    p.triangle(base[i-1],base[i],crest[i],rgba1,rgba1,rgba2)
    p.triangle(base[i-1],crest[i],crest[i-1],rgba1,rgba2,rgba2)
  }
  p.glow(crest,v.color,v.core,v.opacity*.76,1.36)
}

function capture(art, painter, event, progress, index) {
  const stage=Object.assign(Object.create(Stage.prototype), {
    art,colors:PALETTES[art.route],scale:18,terrain:{},dummies:[],
  })
  const pose=poseAt(art,event.t+event.d*progress)
  if (event.fx==='graft' || event.fx==='rootTether') {
    // The full-size local reaction will be attached to accepted hits in game.
    // A visible ground cast path still plays if every target dodges.
    if(event.fx==='graft')
      plants(painter,{...event,fx:'lotus'},{...effectTheme(art,event,progress),opacity:.43})
    else
      plants(painter,{...event,fx:'vine'},{...effectTheme(art,event,progress),opacity:.64})
  } else stage.effect(painter,event,progress,index,pose)
  if (art.id === 'tianhe_jianpu' && index===0) {
    const t=event.t+event.d*progress
    const q=smooth((t-.16)/.83), at=add(pose.at,[0,1.35+q*2.7,0])
    const fade=Math.min(1,progress*13,(1-progress)*5)
    painter.sprite(at,.85,[251,193,76],fade*.56,'glow')
    painter.sprite(at,.205,[255,219,133],fade*.95,'orb')
    painter.glow(ringPath({x:at[0],z:at[2]},.6,at[1],t*2,t*2+PI*1.8,19),[255,180,69],WHITE,fade*.7,1.2)
  }
}
function effectTheme(art,e,u) {
  const [color,accent,core]=PALETTES[art.route]
  return {color,accent,core,opacity:Math.min(1,u*15+.12,(1-u)*5),u,center:eventCenter(e),scale:18,large:art.realmIndex}
}
globalThis.samplePose=(art,t)=>{
  const motion=poseAt(art,t)
  // Additional phases get their own release pose. The wind-up and travel still follow the
  // reviewed motion. Long gestures keep their authored sustained section.
  const repeated = art.damage.steps.flatMap(step=>step.times)
  if (repeated.length<2 || ['cityRain','movingMountain','skyLance','gateways'].some(fx=>art.events.some(e=>e.fx===fx)))
    return motion
  const strikes=art.events.filter(e=>!['mark','guard','heal'].includes(e.mode))
  let frame=motion.values.slice(), twist=motion.twist
  repeated.forEach((at,i)=>{
    const release=t-at
    if (i===0 || release < -.26 || release > .32) return
    const w=Math.sin(PI*clamp((release+.26)/.58))**1.7
    const e=strikes.filter(s=>s.t<=at).at(-1) || strikes[0]
    if(!e) return
    const tilt = (i%2===1?1:-1)
    const hit = e.form==='line' && ['sword','spear'].includes(art.route)
      ? [-111,-68,tilt*14,-22,19,15,20,-19]
      : e.mode==='lift' ? [-139,-133,20,-21,-12,12,-24,18]
      : e.mode==='pull' ? [-67,-56,27,-30,-16,18,17,-13]
      : e.form==='ring' || e.form==='disc'
        ? [-79,-77,43,-43,17,19,-13,15]
        : [-104,-67,tilt*37,-18,18,16,13,-12]
    frame=vectorMix(frame,hit,w*.65)
    twist+=angle(Math.max(-70,Math.min(70,e.turn))*.36+tilt*14)*w
  })
  return {...motion,values:frame,twist}
}
globalThis.captureFrame=capture
globalThis.colors=PALETTES

function hitAreas(art) {
  return art.events.map(e=>{
    const part=(form,at,a,b=0,turn=e.turn)=>({form,x:at[0],z:at[2],a,b,turn})
    const line=(from,to,width)=>part('line',from,Math.hypot(to[0]-from[0],to[2]-from[2]),width,
      Math.atan2(to[0]-from[0],to[2]-from[2])*180/PI)
    const disc=(at,r)=>part('disc',at,r)
    const rows=(n,fn)=>Object.fromEntries(Array.from({length:n},(_,i)=>[i,fn(i)]))
    if(e.fx==='cityRain'||e.fx==='splitMountain') {
      const areas=distinctAreas(e)
      return rows(areas.length,i=>[areas[i]])
    }
    if(e.fx==='longFault') return {0:faultAreas(e)}
    if(e.fx==='gateways') return rows(5,i=>[line(position(e,4.3+i*7.35,-e.b*.5),position(e,4.3+i*7.35,e.b*.5),3.1)])
    if(e.fx==='stoneBridge') return rows(4,i=>[line(position(e,e.a*i/4),position(e,e.a*(i+1)/4),e.b)])
    if(e.fx==='stakes') return rows(3,i=>[disc(position(e,e.a*(i+.5)/3),e.b*.45)])
    if(e.fx==='tuningFork') return rows(3,i=>[disc(position(e,e.a*(i+.5)/3,Math.sin(i*2)*e.b*.16),e.b*.52)])
    if(e.fx==='crucible') return rows(3,i=>[line(position(e,0,(i-1)*e.b*.27),position(e,e.a,(i-1)*e.b*.37),e.b*.235)])
    if(e.fx==='returnMirror') return rows(3,i=>{
      const x=e.x+e.a*(i+.5)/3
      return [line([x,0,e.z],[x+(i-1)*6,0,e.z+e.b*1.65],e.b*.41)]
    })
    if(e.fx==='detour') return {0:Array.from({length:10},(_,i)=>{
      const path=s=>position(e,e.a*s,Math.sign(e.x)*e.b*.44*Math.sin(PI*s)**1.45)
      return line(path(i/10),path((i+1)/10),e.b*.52)
    })}
    if(e.fx==='fireBeacons') return rows(4,i=>Array.from({length:3},(_,j)=>{
      const k=i*3+j
      return disc(position(e,e.a*((k+.45)/12+.09),(noise(k*14)-.5)*e.b*.75),e.b*.125)
    }))
    if(e.fx==='meteor' && e.form==='disc' && art.id==='jiuyao_zhuitian')
      return rows(9,i=>[disc(sample(e,i,29),e.a*.18)])
    if(art.id==='baimu_chengchun' && e.fx==='rootCrown')
      return rows(6,i=>[disc(sample(e,i,17),e.a*.21)])
    if(e.fx==='seabed') {
      const bands = Array.from({length:12},(_,i)=>Array.from({length:5},(_,j)=>{
        const point=f=>ringPoint(e,i*TAU/12+.4*Math.sin(f*3.5+i)*f,mix(e.b,e.a,f))
        return line(point(j/5),point((j+1)/5),(e.a-e.b)*.14)
      })).flat()
      return {0:bands}
    }
    if(e.gaps) {
      const arc=2*Math.asin(.22)*180/PI
      return {gaps:[part('fan',position(e,0),e.a+1,arc,e.turn),
                    part('fan',position(e,0),e.a+1,arc,e.turn+180)]}
    }
    return {}
  })
}
globalThis.hitAreas=hitAreas
`, context, {filename:'realm-art-capture'})

const clamp = (n, lo, hi) => Math.max(lo,Math.min(hi,n))
const mix = (a,b,f) => a+(b-a)*f
const add = (a,b) => a.map((v,i)=>v+b[i])
const pack = (r,g,b,a) => ((r<<24)|(g<<16)|(b<<8)|a)>>>0
function color(style, point) {
  if (Number.isInteger(style)) return style
  if (style && style.sample) return style.sample(point)
  const m = /^rgba?\(([^)]+)\)$/.exec(style)
  if (!m) return 0
  const [r,g,b,a=1] = m[1].split(',').map(Number)
  return pack(r,g,b,Math.round(clamp(a,0,1)*255))
}
function rgbaBytes(rgb,a) {
  return pack(...rgb.map(c=>Math.round(clamp(c,0,255))),Math.round(clamp(a,0,1)*255))
}
function gradient(x,y,x2,y2) {
  const stops=[]
  const dx=x2-x,dy=y2-y, sq=dx*dx+dy*dy
  return {
    addColorStop(t,c) { stops.push([t,color(c)]) },
    sample([px,py]) {
      const t=sq>1e-6?clamp(((px-x)*dx+(py-y)*dy)/sq,0,1):.5
      for(let i=1;i<stops.length;i++) {
        const [next,b]=stops[i],[last,a]=stops[i-1]
        if(t<=next) {
          const f=clamp((t-last)/(next-last||1),0,1)
          return pack(...[24,16,8,0].map(k=>Math.round(mix((a>>>k)&255,(b>>>k)&255,f))))
        }
      }
      return stops.length?stops.at(-1)[1]:0
    }
  }
}

class Frame {
  constructor(effect) {
    this.triangles=[];this.beams=[];this.sprites=[]
    this.details=[]
    this.detail=false
    this.rock=effect==='movingMountain'
    this.ctx={
      createLinearGradient:gradient,
      vertical(y,end,lo,hi,opacity) {
        const g=gradient(0,y,0,end)
        g.addColorStop(0,rgbaBytes(lo,.09*opacity))
        g.addColorStop(.53,rgbaBytes(lo,opacity))
        g.addColorStop(.87,rgbaBytes(hi,opacity))
        g.addColorStop(1,rgbaBytes(hi,0))
        return g
      },
    }
  }
  project(p) { return p }
  triangle(a,b,c,ca,cb=ca,cc=ca) {
    const colors=[color(ca,a),color(cb,b),color(cc,c)]
    if(colors.some(v=>(v&255)>3)) (this.detail ? this.details : this.triangles).push([a,b,c,...colors])
  }
  poly(points, fill, edge=null, width=1) {
    if(fill && points.length>=3) {
      for(let i=1;i<points.length-1;i++) this.triangle(points[0],points[i],points[i+1],fill)
    }
    if(edge) this.stroke([...points,points[0]],edge,width)
  }
  strip(upper,lower,fill) {
    for(let i=1;i<upper.length;i++) {
      this.triangle(upper[i-1],upper[i],lower[i],fill)
      this.triangle(upper[i-1],lower[i],lower[i-1],fill)
    }
  }
  stroke(points,style,width=1) {
    if(!points.length) return
    const shade=color(style,points[0]), step=Math.max(1,Math.floor(points.length/20))
    if((shade&255)<=4) return
    for(let i=0;i<points.length-1;i+=step) {
      const a=points[i],b=points[Math.min(points.length-1,i+step)]
      if(Math.hypot(a[0]-b[0],a[1]-b[1],a[2]-b[2])>1/128)
        this.beams.push([a,b,clamp(width/18,.024,.65),shade,shade])
    }
  }
  glow(points,rgb,core,opacity,width=1) {
    if(!points.length || opacity<.018) return
    const a=rgbaBytes(rgb,opacity*.51), b=rgbaBytes(core,opacity*.94)
    const step=Math.max(1,Math.floor(points.length/22))
    for(let i=0;i<points.length-1;i+=step) {
      const start=points[i],end=points[Math.min(points.length-1,i+step)]
      if(Math.hypot(start[0]-end[0],start[1]-end[1],start[2]-end[2])>1/128)
        this.beams.push([start,end,clamp(width/16,.033,.78),a,b])
    }
  }
  sprite(at,size,rgb,opacity,kind) {
    if(size>.027 && opacity>.025)
      this.sprites.push([at,clamp(size,.03,36),rgbaBytes(rgb,opacity), ['bead','glow','orb','eclipse'].indexOf(kind)])
  }
  aura(at,radius,rgb,opacity) { this.sprite(at,radius/20,rgb,opacity,'glow') }
  bead(at,radius,rgb,opacity,halo=true) {
    if(halo && opacity>.68) this.sprite(at,radius/8,rgb,opacity*.17,'glow')
    this.sprite(at,radius/18,rgb,opacity,'bead')
  }
  faces(out,center,sizes,rgb,{map=p=>p,opacity=1,edge=0,grain=0}={}) {
    const points=Array.from({length:8},(_,i)=>map(add(center,
      [i&1?1:-1,i&2?1:-1,i&4?1:-1].map((v,j)=>v*sizes[j]/2))))
    const faces=[[0,2,3,1],[4,5,7,6],[0,4,6,2],[1,3,7,5],[2,6,7,3],[0,1,5,4]]
    const shade=[.59,.88,.72,.79,1.24,.54]
    faces.forEach((quad,i)=>{
      const v=quad.map(j=>points[j])
      const fill=rgbaBytes(rgb.map(c=>c*shade[i]),opacity)
      out.push([v,fill,edge>.3?rgbaBytes(rgb,opacity*.22):null])
      if(this.rock && grain && opacity>.15 && i<5) {
        this.rockFace(out,v,map(center),sizes,rgb,shade[i],opacity,i)
      } else if(grain && opacity>.4 && i<5) {
        // Small mineral/leaf pixels give the large solids readable faces.
        const patch=(u,w)=>v[0].map((c,k)=>mix(mix(c,v[1][k],u),mix(v[3][k],v[2][k],u),w))
        for(let j=0;j<Math.min(3,grain);j++) {
          const u=(j*.371+sizes[1]*.149+i*.139)% .79, w=(j*.285+sizes[0]*.13+i*.343)% .78
          const side=.055+(j%2)*.075
          out.push([[patch(u,w),patch(u+side,w),patch(u+side,w+side),patch(u,w+side)],
            rgbaBytes(rgb.map(c=>c*shade[i]*(j%2?.68:1.33)),opacity*.43),null])
        }
      }
    })
  }
  rockFace(out,vertices,center,sizes,rgb,shade,opacity,side) {
    const middle=center.map((_,i)=>vertices.reduce((sum,p)=>sum+p[i],0)/4)
    const outward=middle.map((n,i)=>n-center[i])
    const length=Math.hypot(...outward)||1
    const offset=outward.map(n=>n*.032/length)
    const vertical=Math.abs(vertices[1][1]-vertices[0][1])>.08
    const at=(x,y)=>{
      const [u,v]=vertical?[y,x]:[x,y]
      return vertices[0].map((n,i)=>mix(mix(n,vertices[1][i],u),
        mix(vertices[3][i],vertices[2][i],u),v)+offset[i])
    }
    const chip=(x,y,w,h,tint,alpha)=>out.push([
      [at(x,y),at(x+w,y),at(x+w,y+h),at(x,y+h)],rgbaBytes(tint,opacity*alpha),null,true
    ])
    const head=sizes[0]*.371+sizes[1]*.271+side*.239
    for(let row=0;row<3;row++) {
      const y=.12+row*.26+(head% .08)
      const x=(head+row*.315)% .26
      const wide=.49+(head+row*.239)% .22
      const tone=rgb.map(c=>c*shade*(row%2===0?.62:1.42))
      chip(x,y,wide,.025+(head+row*.19)% .05,tone,.67)
      chip(x+wide*.4,y+.065,wide*.44,.027,tone,.47)
    }
    for(let grain=0;grain<6;grain++) {
      const x=(head+grain*.302)% .86, y=(head*1.23+grain*.211)% .89
      const pale=grain%3===0
      const tint=pale?[210,152,99]:rgb.map(c=>c*shade*(grain%2===0?.56:1.29))
      chip(x,y,.023+(head+grain*.091)% .094,.037+grain%2*.044,tint,pale?.81:.53)
    }
  }
  sorted(faces) {
    for (const face of faces) {
      const [points,fill,edge,detail] = Array.isArray(face) ? face : [face.points,face.fill,face.line]
      this.detail=detail===true
      this.poly(points,fill,edge,.8)
      this.detail=false
    }
  }
  bytes() {
    const thin = (rows, max) => {
      if(rows.length<=max) return rows
      return Array.from({length:max},(_,i)=>rows[Math.floor(i*rows.length/max)])
    }
    const faces=thin(this.triangles,780)
    const triangles=faces.concat(thin(this.details,780-faces.length))
    const beams=thin(this.beams,1024),sprites=thin(this.sprites,180)
    const b=Buffer.allocUnsafe(6+triangles.length*30+beams.length*22+sprites.length*13)
    let i=0
    const u16=n=>{b.writeUInt16BE(n,i);i+=2}
    const u32=n=>{b.writeUInt32BE(n,i);i+=4}
    const xyz=point=>{
      for(const n of point) {
        if(!Number.isFinite(n) || Math.abs(n)>240) throw Error('Invalid FX coordinate '+point)
        b.writeInt16BE(Math.round(n*128),i);i+=2
      }
    }
    u16(triangles.length);u16(beams.length);u16(sprites.length)
    for(const [a,c,d,ca,cb,cc] of triangles){xyz(a);xyz(c);xyz(d);u32(ca);u32(cb);u32(cc)}
    for(const [a,b,w,glow,core] of beams){xyz(a);xyz(b);u16(Math.round(w*128));u32(glow);u32(core)}
    for(const [at,size,c,kind] of sprites){xyz(at);u16(Math.round(size*128));u32(c);b.writeUInt8(kind,i++)}
    return b
  }
}

const poseDoc={},areas={}
const stats={arts:0,effects:0,frames:0,bytes:0}
if (!posesOnly) fs.mkdirSync(output,{recursive:true})
for(const art of catalogue.arts) {
  const ticks=Math.round(art.length*20)
  poseDoc[art.id]=Array.from({length:ticks+1},(_,t)=>{
    const pose=context.samplePose(art,t/20)
    const rounded=(v)=>v.map(n=>Math.round(n*10000)/10000)
    return [...rounded(pose.values),...rounded(pose.at),Math.round(pose.twist*18000/Math.PI)/100]
  })
  areas[art.id]=context.hitAreas(art)
  // 有专门场景的招式由 scenes/bake.cjs 另外写出模型、动作和贴图
  if (posesOnly || SCENES.includes(art.id)) continue
  // 各颗落星、地桩和根团有独立终点。保留原事件下标和每一击的时刻。
  const tracks=art.events.flatMap((event,index)=>{
    if ((art.id==='jiuyao_zhuitian' && event.fx==='meteor') ||
        (art.id==='dingjun_sanzhuang' && event.fx==='stakes') ||
        (art.id==='baimu_chengchun' && event.fx==='rootCrown'))
      return Object.values(areas[art.id][index]).map(([part],only)=>[index,{...event,only,part}])
    return [[index,event]]
  })
  const blocks=[Buffer.from([0x59,0x58,0x52,0x32,tracks.length])]
  for(const [index,e] of tracks) {
    const samples=Math.max(6,Math.min(42,Math.ceil(e.d*12)+1))
    blocks.push(Buffer.from([samples]))
    for(let j=0;j<samples;j++) {
      const frame=new Frame(e.fx)
      context.captureFrame(art,frame,e,j/(samples-1),index)
      blocks.push(frame.bytes())
    }
    stats.effects++;stats.frames+=samples
  }
  const packed=zlib.gzipSync(Buffer.concat(blocks),{level:5})
  fs.writeFileSync(path.join(output,art.id+'.rfx'),packed)
  stats.bytes+=packed.length;stats.arts++
}
process.stderr.write(JSON.stringify(stats)+'\n')
process.stdout.write(JSON.stringify({poses:poseDoc,areas,colors:context.colors,stats}))
