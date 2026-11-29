'use strict';

(() => {
  const byId = name => document.getElementById(name)
  const data = JSON.parse(byId('arts-data').textContent)
  const arts = new Map(data.arts.map(art=>[art.id,art]))
  const realmById = new Map(data.realms.map(realm=>[realm.id,realm]))
  const status = {kept:'保留打法',redone:'重做',new:'新增'}
  const sources = {
    黄: '同境界商铺或师授',
    玄: '同境界宗门功勋或委托',
    地: '同境界首领或遗迹',
    天: '同境界完整传承挑战',
  }
  const stage = new Stage(byId('battle'), byId('inset'))
  const search=byId('search'), route=byId('route'), grade=byId('grade'), state=byId('state')
  const damageRole=byId('damage-role'), damageSort=byId('damage-sort')
  const scrub=byId('scrub'), play=byId('play'), speed=byId('speed'), loop=byId('loop')
  const list=byId('arts-list')
  const reduced=matchMedia('(prefers-reduced-motion: reduce)').matches
  const fontNumber=new Intl.NumberFormat('zh-CN',{maximumFractionDigits:2})
  const fmt=v=>fontNumber.format(v)
  const timesX=n=>`${fmt(n/100)}X`
  const featured = {qi:'yijing_fenliu',foundation:'jiuzhu_zhaoye',golden:'chilun_xunye',
    nascent:'jiandu_wuguan',spirit:'cangyu_chencheng'}
  const initial = arts.get(location.hash.slice(1)) || arts.get(featured.spirit)
  let active=initial, realm=initial.realm, matches=[]
  let time=0, rate=1, playing=false, last=0, activeEvents=[]
  let dirty=true, raf=0, drag=null, lastPhase=''

  function el(tag,text = '',className = '') {
    const node=document.createElement(tag)
    if (text) node.textContent=text
    if (className) node.className=className
    return node
  }
  function btn(text,label = '') {
    const n=el('button',text)
    n.type='button'
    if(label) n.setAttribute('aria-label',label)
    return n
  }
  function opt(select,value,label) {
    const o=el('option',label); o.value=value; select.append(o)
  }
  function size(e) {
    if(e.fx==='cityRain') return `${fmt(e.a)} × ${fmt(e.b)} 格 · 五排雨幕`
    if(e.fx==='splitMountain') return `外缘半径 ${fmt(e.a)} 格 · 九处落区`
    if(e.form==='line') return `${fmt(e.a)} × ${fmt(e.b)} 格`
    if(e.form==='fan') return `半径 ${fmt(e.a)} 格 · ${fmt(e.b)}°`
    if(e.form==='ring') return `内外半径 ${fmt(e.b)}–${fmt(e.a)} 格${e.gaps?' · 两处缺口':''}`
    return `半径 ${fmt(e.a)} 格`
  }
  function area(e) {
    if(e.form==='line') return e.a*e.b
    if(e.form==='fan') return PI*e.a**2*e.b/360
    return PI*(e.a**2-(e.form==='ring'?e.b**2:0))
  }
  function offset(e) {
    const z=e.z===0?'起手处':e.z>0?`前方 ${fmt(e.z)} 格`:`后方 ${fmt(-e.z)} 格`
    return e.x===0?z:`${z}偏${e.x>0?'右':'左'} ${fmt(Math.abs(e.x))} 格`
  }
  const realmButtons = new Map(data.realms.map(r=>{
    const b=btn('',`${r.name}，${r.count} 招`)
    b.dataset.realm=r.id
    b.append(el('strong',r.name),el('small',`${r.count} 招`))
    b.addEventListener('click',()=>{
      realm=r.id
      renderList(featured[realm],true)
    })
    byId('realms').append(b)
    return [r.id,b]
  }))
  for (const [id,label] of Object.entries(data.routes)) opt(route,id,label)
  for (const g of data.grades) opt(grade,g,`${g}阶`)
  for (const role of data.damageRoles) opt(damageRole,role,role)
  damageSort.addEventListener('change',renderDamageOverview)

  function canVisit(art) { return art.realm===realm && (!route.value || route.value===art.route) &&
    (!grade.value || grade.value===art.grade) && (!damageRole.value || damageRole.value===art.damage.role) &&
    (!state.value || (state.value==='revised' ? art.revised : state.value===art.state)) }
  function renderList(preferred = active.id, autoplay = false, keepTime = false, scroll = true) {
    const query=search.value.trim().toLowerCase()
    matches=data.arts.filter(art=>canVisit(art) &&
      (!query || [art.name,art.old?.name,PREVIOUS_PREVIEW_NAMES[art.id],art.id].some(v=>v?.toLowerCase().includes(query))))
    byId('results').textContent=`${matches.length} 招`
    realmButtons.forEach((b,id)=>b.setAttribute('aria-pressed',String(id===realm)))
    const choice=matches.find(art=>art.id===preferred) || matches[0]
    const fragment=document.createDocumentFragment()
    if (!choice) fragment.append(el('p','没有符合筛选条件的招式。','empty'))
    for(const art of matches) {
      const b=btn('',`${art.name}，${art.grade}阶，${status[art.state]}${art.revised ? " · 本轮调整" : ""}`)
      b.className='art-choice'
      b.dataset.art=art.id
      b.style.setProperty('--route-color',rgba(PALETTES[art.route][0]))
      b.append(el('strong',art.name),el('small',`${art.grade}阶`))
      b.setAttribute('aria-current',String(choice?.id===art.id))
      if (art.old && art.old.name!==art.name) b.title=`${art.name}，原称${art.old.name}`
      b.addEventListener('click',()=>choose(art,true,0,true))
      fragment.append(b)
    }
    list.replaceChildren(fragment)
    if (choice) {
      if(!keepTime || active.id!==choice.id) choose(choice,autoplay)
      else markList(choice)
    } else updateArrows()
    if (scroll && choice) revealChoice(choice.id)
    renderDamageOverview()
  }
  function renderDamageOverview() {
    const sorted=[...matches]
    if(damageSort.value) sorted.sort((a,b)=>b.damage[damageSort.value]-a.damage[damageSort.value])
    byId('overview-count').textContent=`${realmById.get(realm).name} · 当前筛选 ${matches.length} 招`
    const rows=sorted.map(art=>{
      const d=art.damage, row=el('tr'), title=el('td')
      const open=btn(art.name,`预览${art.name}`)
      open.className='text-button'
      open.addEventListener('click',()=>{
        choose(art,true,0,true)
        byId('damage-title').scrollIntoView({behavior:reduced?'instant':'smooth',block:'center'})
      })
      title.append(open,el('small',`${art.grade}阶 · ${d.role}`))
      row.append(title,el('td',String(d.count)),el('td',String(d.perEnemy)),el('td',String(d.targets)),
        el('td',timesX(d.single)),el('td',timesX(d.crowd)))
      return row
    })
    if(!rows.length) {
      const row=el('tr'), cell=el('td','没有符合筛选的招式。')
      cell.colSpan=6;row.append(cell);rows.push(row)
    }
    byId('damage-rows').replaceChildren(...rows)
  }
  function seek(at) {
    time=clamp(at,0,active.length)
    setPlaying(false)
  }
  function renderDamage(art) {
    const d=art.damage
    byId('damage-tag').textContent=d.role
    const facts=[
      ['全招伤害段',`${d.count} 段`],
      ['每名敌人最多',`${d.perEnemy} 段`],
      ['全招最多敌人',`${d.targets} 名`],
      ['对单直击上限',timesX(d.single),d.ordinary<d.single?`无重击时 ${timesX(d.ordinary)}`:''],
      ['全场直击上限',timesX(d.crowd)],
    ]
    byId('damage-summary').replaceChildren(...facts.map(([label,value,note])=>{
      const cell=el('div')
      cell.append(el('dt',label),el('dd',value))
      if(note) cell.append(el('small',note))
      return cell
    }))
    const basis=['sword','spear','fist'].includes(art.route)?'物理攻击力':`${data.routes[art.route]}系法术攻击基础`
    byId('damage-basis').textContent=`1X 等于 1 倍${basis}。表内是减伤前的设计倍率。`
    const steps=d.steps.map(step=>{
      const row=el('article','','damage-step'), head=el('header')
      const name=el('strong',step.count>1?`${step.label} · ${step.count} 段`:step.label)
      const rates=el('span',timesX(step.base),'damage-rates')
      if(step.peak) rates.append(el('span',` ／ 重击 ${timesX(step.peak)}`,'heavy'))
      head.append(name,rates)
      const measure=el('div','','damage-measure')
      measure.setAttribute('aria-hidden','true')
      measure.style.setProperty('--normal',`${step.base/6}%`)
      measure.style.setProperty('--heavy',`${(step.peak||step.base)/6}%`)
      const hitInfo=[`每段最多 ${step.targets} 敌`]
      if(step.peak && step.peakTargets<step.targets) hitInfo.push(`重击最多 ${step.peakTargets} 敌`)
      if(step.perEnemy<step.count) hitInfo.push(`同敌在这组最多 ${step.perEnemy} 段`)
      row.append(head,measure,el('p',hitInfo.join(' · '),'damage-hit-info'))
      if(step.note) row.append(el('p',step.note,'damage-note'))
      const timing=el('div','','damage-times')
      if(step.times.length) {
        for(const [i,t] of step.times.entries()) {
          const b=btn(`${fmt(t)} 秒`,`跳到${step.label}第 ${i+1} 段，${fmt(t)} 秒`)
          b.addEventListener('click',()=>seek(t))
          timing.append(b)
        }
      } else timing.append(el('span','碰到目标时结算'))
      row.append(timing)
      return row
    })
    byId('damage-steps').replaceChildren(...steps)
    const dot=byId('damage-dot')
    dot.hidden=!d.dot
    dot.replaceChildren()
    if(d.dot) {
      dot.append(el('strong',`${d.dot.name} · 每敌 ${d.dot.ticks} 跳`),
        el('p',`每隔 ${fmt(d.dot.interval)} 秒一跳，每跳 ${timesX(d.dot.multiplier)}，吃满另计 ${timesX(d.dot.total)}。`),
        el('p',d.dot.note))
    }
  }
  function revealChoice(id) {
    const node=list.querySelector(`[data-art="${id}"]`)
    if (!node) return
    const outer=list.getBoundingClientRect(), inner=node.getBoundingClientRect()
    if (inner.top<outer.top || inner.bottom>outer.bottom) {
      list.scrollTop += inner.top-outer.top-(outer.height-inner.height)/2
    }
  }
  function markList(art) {
    for(const b of list.querySelectorAll('button')) b.setAttribute('aria-current',String(b.dataset.art===art.id))
    updateArrows()
  }
  function updateArrows() {
    const i=matches.findIndex(art=>art.id===active.id)
    byId('previous').disabled=i<=0
    byId('next').disabled=i<0 || i>=matches.length-1
  }
  function putHash(value) {
    if(location.hash===`#${value}`) return
    try { history.replaceState(null,'',`#${value}`) } catch { /* sandboxed inline preview */ }
  }
  function choose(art, autoplay = true, start = 0, scroll = false) {
    active=art
    stage.setArt(art)
    byId('art-name').textContent=art.name
    byId('art-meta').textContent=`${realmById.get(art.realm).name} · ${data.routes[art.route]} · ${art.grade}阶 · ${status[art.state]}${art.revised ? " · 本轮调整" : ""}`
    byId('art-qi').textContent=String(art.qi)
    byId('art-cooldown').textContent=`${art.cooldown} 秒`
    const main=art.events.filter(e=>e.mode!=='mark').reduce((a,b)=>area(a)>=area(b)?a:b)
    byId('art-area').textContent=`${SHAPE_NAMES[main.form]} ${size(main)}`
    renderDamage(art)
    for(const key of ['action','visual','gameplay']) byId(key).textContent=art[key]
    byId('acquire').textContent=`秘籍来源拟定为${sources[art.grade]}。`
    byId('old').hidden=!art.old
    byId('old').open=false
    if(art.old) {
      byId('old-title').textContent=`现有招式 · ${art.old.name}`
      byId('old-description').textContent=art.old.description
    }
    byId('grid-size').textContent=`网格每边 ${art.realmIndex<2?2:4} 格 · 拖动旋转 · 滚轮缩放`
    scrub.max=String(art.length)
    const vfxTicks=art.events.map(e=>[e.t,'vfx'])
    const hitTicks=art.damage.steps.flatMap(step=>step.times.map(at=>[at,'hit']))
    byId('ticks').replaceChildren(...[...vfxTicks,...hitTicks].map(([at,kind])=>{
      const n=el('i','',kind)
      n.style.left=`${at/art.length*100}%`
      return n
    }))
    activeEvents=art.events.map(e=>{
      const title=`${fmt(e.t)} 秒 ${EFFECT_NAMES[e.fx]}，${MODE_NAMES[e.mode]}，${offset(e)}，${size(e)}`
      const b=btn('',title)
      b.className='event'
      b.title=`${offset(e)}，持续 ${fmt(e.d)} 秒。朝向偏转 ${fmt(e.turn)}°。`
      b.append(el('time',`${fmt(e.t)} 秒`),el('strong',`${EFFECT_NAMES[e.fx]} · ${MODE_NAMES[e.mode]}`),
        el('small',`${size(e)} · ${offset(e)}`))
      b.addEventListener('click',()=>seek(e.t+e.d*.36))
      return b
    })
    byId('events').replaceChildren(...activeEvents)
    time=start
    setPlaying(autoplay&&!reduced)
    markList(art)
    if(scroll) revealChoice(art.id)
    putHash(art.id)
    invalidate()
  }
  function setPlaying(value) {
    playing=value
    last=0
    play.textContent=playing?'暂停':'播放'
    play.setAttribute('aria-label',playing?'暂停动画':'播放动画')
    invalidate()
  }
  function transportUI() {
    const newest=active.events.findLast(e=>time>=e.t && time<=e.t+e.d)
    const anyFuture=active.events.some(e=>time<e.t)
    const phase=newest?`${EFFECT_NAMES[newest.fx]} · ${MODE_NAMES[newest.mode]}`
      :time<active.events[0].t?'起手':anyFuture?'换势':'收势'
    if (phase!==lastPhase) { byId('phase').textContent=phase; lastPhase=phase }
    byId('time').textContent=`${time.toFixed(2)} / ${active.length.toFixed(2)} 秒`
    scrub.value=String(time)
    activeEvents.forEach((b,i)=>{
      const e=active.events[i]
      b.classList.toggle('on',time>=e.t && time<=e.t+e.d)
    })
  }
  function invalidate() {
    dirty=true
    if (!raf) raf=requestAnimationFrame(frame)
  }
  function frame(now) {
    raf=0
    if (playing) {
      if (last) time += Math.min((now-last)/1000,.12)*rate
      if (time>=active.length) {
        if (loop.checked) time %= active.length
        else { time=active.length; setPlaying(false) }
      }
      last=now
    }
    if (playing || dirty) {
      transportUI()
      stage.draw(time)
      dirty=false
    }
    if (playing && !raf) raf=requestAnimationFrame(frame)
  }
  function go(id) {
    const art=arts.get(id)
    if(!art) return
    realm=art.realm
    search.value=route.value=grade.value=state.value=damageRole.value=''
    renderList(art.id,true)
  }
  for (const n of [route,grade,state,damageRole]) n.addEventListener('change',()=>renderList(active.id,true,true))
  search.addEventListener('input',()=>renderList(active.id,false,true,false))
  const step = direction => {
    const next=matches[matches.findIndex(art=>art.id===active.id)+direction]
    if (next) choose(next,true,0,true)
  }
  byId('previous').addEventListener('click',()=>step(-1))
  byId('next').addEventListener('click',()=>step(1))
  function toggle() {
    if (time>=active.length-.005) time=0
    setPlaying(!playing)
  }
  play.addEventListener('click',toggle)
  byId('replay').addEventListener('click',()=>{ time=0;setPlaying(true) })
  scrub.addEventListener('input',()=>seek(Number(scrub.value)))
  speed.addEventListener('change',()=>{rate=Number(speed.value)})
  window.addEventListener('keydown',e=>{
    if(e.code==='Space' && e.target===document.body) { e.preventDefault();toggle() }
  })
  document.querySelectorAll('.rules [data-art]').forEach(b=>b.addEventListener('click',()=>{
    go(b.dataset.art)
    byId('battle').scrollIntoView({behavior:reduced?'instant':'smooth',block:'center'})
  }))
  const matrix=el('table','','grade-matrix'), head=el('thead'), body=el('tbody')
  const hr=el('tr')
  for(const title of ['境界',...data.grades.map(g=>`${g}阶`),'合计']) hr.append(el('th',title))
  head.append(hr)
  for(const r of data.realms) {
    const row=el('tr')
    row.append(el('th',r.name))
    for (const g of data.grades) row.append(el('td',String(data.arts.filter(a=>a.realm===r.id&&a.grade===g).length)))
    row.append(el('td',String(r.count)))
    body.append(row)
  }
  matrix.append(head,body)
  byId('grade-matrix').append(matrix)

  const top=byId('top'), same=byId('same'), coverage=byId('coverage'), canvas=byId('battle')
  function cameraChanged() { stage.dirty=true;invalidate() }
  top.addEventListener('click',()=>{
    const toTop=top.getAttribute('aria-pressed')!=='true'
    top.setAttribute('aria-pressed',String(toTop))
    stage.pitch=toTop?1.54:.51;stage.yaw=toTop?0:.64;stage.zoom=1
    cameraChanged()
  })
  same.addEventListener('click',()=>{
    stage.sameScale=!stage.sameScale
    stage.zoom=1
    same.setAttribute('aria-pressed',String(stage.sameScale))
    cameraChanged()
  })
  coverage.addEventListener('click',()=>{
    stage.coverage=!stage.coverage
    coverage.setAttribute('aria-pressed',String(stage.coverage))
    invalidate()
  })
  canvas.addEventListener('pointerdown',e=>{
    drag={id:e.pointerId,x:e.clientX,y:e.clientY}
    canvas.setPointerCapture(e.pointerId)
    canvas.classList.add('dragging')
  })
  canvas.addEventListener('pointermove',e=>{
    if (drag?.id!==e.pointerId) return
    const dx=e.clientX-drag.x,dy=e.clientY-drag.y
    stage.yaw+=dx*.012;stage.pitch=clamp(stage.pitch+dy*.009,.15,1.54)
    drag.x=e.clientX;drag.y=e.clientY
    top.setAttribute('aria-pressed',String(stage.pitch>1.5))
    cameraChanged()
  })
  for(const name of ['pointerup','pointercancel','lostpointercapture']) canvas.addEventListener(name,()=>{
    drag=null;canvas.classList.remove('dragging')
  })
  canvas.addEventListener('wheel',e=>{
    e.preventDefault()
    stage.zoom=clamp(stage.zoom*Math.exp(-e.deltaY*.0011),.46,2.8)
    cameraChanged()
  },{passive:false})
  new ResizeObserver(invalidate).observe(canvas)
  window.addEventListener('hashchange',()=>go(location.hash.slice(1)))

  renderList(initial.id,false)
  const centerpiece=initial.events.find(e=>e.mode==='hit') || initial.events[0]
  time=centerpiece.t+centerpiece.d*.36
  setPlaying(!reduced)
})()
