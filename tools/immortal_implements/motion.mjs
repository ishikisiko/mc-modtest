"use strict";

const RELEASE_AT=.43;
const STAGES=[
  {name:"金丹",radius:12,life:.78,expand:.27,particles:13},
  {name:"元婴",radius:22,life:1.34,expand:.38,particles:21},
  {name:"化神",radius:35,life:2.18,expand:.49,particles:33},
];

const ACTIONS={
  gauntlet:{name:"出拳",angle:[.87,1.68,1.41],x:0,spread:1,stretch:[1,1,1],kick:3.4},
  sword:{name:"挥剑",angle:[-.44,.87,1.38],x:0,spread:1.04,stretch:[1.08,1.04,.89],kick:1.3},
  spear:{name:"刺枪",angle:[1.24,1.68,1.53],x:0,spread:1.13,stretch:[1.19,.71,.85],kick:4.1},
  pickaxe:{name:"落镐",angle:[.19,1.27,1.63],x:.38,spread:.92,stretch:[.96,1,.9],kick:1.3},
  axe:{name:"挥斧",angle:[-.11,1.05,1.47],x:.45,spread:.96,stretch:[1,.96,.96],kick:1.2},
  shovel:{name:"推铲",angle:[.44,1.45,1.31],x:0,spread:.94,stretch:[1.03,.66,1.13],kick:2.4},
  hoe:{name:"落锄",angle:[-.05,1.37,1.56],x:.43,spread:.91,stretch:[1.05,.68,1.18],kick:1.8},
};

const SIGNATURES={
  jindan_jinwu:{primary:"#fe8942",bright:"#ffdc8b",dim:"#ac4025",form:"sparks",
    seed:82,note:"器面先有一线蓄热，触发时沿前缘迸出短扇形火星。"},
  jindan_taiyin:{primary:"#83dcf7",bright:"#effbff",dim:"#367da8",form:"frost",
    seed:44,note:"刃沿凝成薄霜，触发后在接触面上划出一片短弧，碎冰随后落下。"},
  jindan_zixiao:{primary:"#bb91ff",bright:"#f3e6ff",dim:"#6240ba",form:"lightning",
    seed:132,note:"紫电从器面跳到接触点，打出一主两支的短折线，亮起后很快收回。"},
  yuanying_xinghe:{primary:"#70baf8",bright:"#ecf6ff",dim:"#4268c9",form:"starline",
    seed:61,note:"离开器物的第一束星光点亮远侧星位，细光线随后接上第二处。"},
  yuanying_jiuse:{primary:"#83ded5",bright:"#edfff1",dim:"#396e95",form:"prism",
    seed:226,note:"浅青光先向外展开，再折成三片错位的琉璃面，边缘露出嵌色。"},
  yuanying_qingdi:{primary:"#95cb6c",bright:"#d3f1a7",dim:"#3d8056",form:"branches",
    seed:110,note:"灵光从接触点贴着地面长出主枝，两边的枝叶晚半拍亮起。"},
  huashen_taixu:{primary:"#c4bde7",bright:"#f9f3e9",dim:"#60699d",form:"fold",
    seed:33,note:"两道方折光面从近到远展开，其间留出一道看得见的空间缝。"},
  huashen_xuanji:{primary:"#d9b465",bright:"#ffe3a0",dim:"#527461",form:"seal",
    seed:77,note:"光沿四角先后立起，在更远处接成方形边界，再由外向内暗下去。"},
  huashen_dari:{primary:"#ff9b46",bright:"#ffe69a",dim:"#ae4325",form:"sun",
    seed:207,note:"日珀芯先亮，第一道弧光掠过，第二道从更远的边界升起。"},
};

const clamp=(value,min=0,max=1)=>Math.min(max,Math.max(min,value));
const lerp=(a,b,v)=>a+(b-a)*v;
const smooth=(start,end,x)=>{const t=clamp((x-start)/(end-start));return t*t*(3-2*t);};
const ease=x=>1-(1-clamp(x))**3;
const plus=(a,b)=>a.map((v,i)=>v+b[i]);
const minus=(a,b)=>a.map((v,i)=>v-b[i]);
const times=(v,s)=>v.map(a=>a*s);
const rotate=(v,a)=>[v[0]*Math.cos(a)+v[1]*Math.sin(a),v[1]*Math.cos(a)-v[0]*Math.sin(a),v[2]];
const random=(seed,i)=>{const r=Math.sin(seed*127.1+i*311.7)*43758.5453123;return r-Math.floor(r);};

function arcIn(point,start,end,count,rx,ry,z=0) {
  return Array.from({length:count+1},(_,i)=>{
    const t=lerp(start,end,i/count);
    return point(rx*Math.cos(t),ry*Math.sin(t),z);
  });
}
function imprint(p,start,end,n,rx,rz,y) {
  return Array.from({length:n+1},(_,i)=>{
    const t=lerp(start,end,i/n);
    return p(rx*Math.cos(t),y,rz*Math.sin(t));
  });
}
function star(field,point,scale,alpha) {
  const {ink,tone}=field;
  const pos=field.point(...point);
  const unit=field.r*scale;
  const starShape=[[0,1],[.17,.18],[.8,0],[.14,-.15],[0,-1],[-.17,-.16],[-.8,0],[-.17,.17]];
  const projected=starShape.map(([x,y])=>plus(pos,[x*unit,y*unit,0]));
  ink.glow(pos,tone.primary,alpha*.39,unit*3.5);
  ink.sheet(projected,tone.bright,alpha*.9);
}

function flame(f) {
  const {ink,point,tone,a,t,seed}=f;
  const wave=arcIn(point,-1.01,1.11,9,.77,.70);
  const rim=[point(.18,-.16,.04),...wave,point(.14,.12,-.03)];
  ink.sheet(rim,tone.dim,a*.45);
  ink.lit(wave,tone,a*.83,.51);
  ink.lit(arcIn((x,y,z)=>point(x-.05,y+.025,z),-.82,.68,7,.64,.43,.05),tone,a*.55,.35);
  for (let i=0;i<8;i++){
    const angle=lerp(-1.10,1.13,(i+.16*random(seed,i))/7);
    const reach=.44+.42*random(seed,i)+smooth(.17,.54,t)*.10;
    const x=Math.cos(angle)*reach,y=Math.sin(angle)*reach;
    const length=.13+.17*random(seed,i+14);
    const tail=point(x-length,y*.62,-.05),head=point(x+.04,y*1.09,.06);
    ink.sheet([tail,point(x-.06,y+.045,.13),head],tone.primary,a*.56);
    ink.lit([tail,point(x-.07,y,.08),head],tone,a*(.39+.57*random(seed,i+34)),.24,.65);
  }
}

function frost(f) {
  const {ink,point,tone,a}=f;
  const op=arcIn(point,-1.26,.98,9,.94,.71);
  const ip=arcIn((x,y,z)=>point(x+.17,y-.026,z+.07),.98,-1.26,9,.70,.51);
  ink.sheet([...op,...ip],tone.primary,a*.36);
  ink.lit(op,tone,a*.88,.35);
  ink.trace(ip,tone.bright,a*.69,.22);
  for(let i=0;i<7;i++){
    const t=-1.15+i*.31;
    const x=Math.cos(t),y=Math.sin(t);
    const shard=[point(.64*x,.55*y,0),point(.80*x,.62*y,.035),point(.99*x,.73*y,.115)];
    ink.sheet(shard,tone.bright,a*(i%2 ? .7:.98));
  }
}

function lightning(f) {
  const {ink,point,tone,a,t}=f;
  const n=Math.floor(t*36);
  const tremble=i=>(random(36+n,i)-.5)*.17;
  const bolt=[point(-.09,.03,0),point(.16,.20,.04),point(.29,.07+tremble(2),0),
    point(.51,.34,.08),point(.55,.12+tremble(1),-.03),point(.95,.21,0)];
  ink.lit(bolt,tone,a,.62);
  [
    [bolt[2],point(.37,-.28,.14),point(.64,-.35,.09),point(.59,-.52,.1)],
    [bolt[3],point(.60,.45,-.16),point(.53,.64,-.24),point(.76,.75,-.11)],
    [bolt[4],point(.72,-.12,-.18),point(.83,-.29,-.07)],
  ].forEach((p,i)=>ink.lit(p,tone,a*(.91-i*.14),.32));
  ink.pixel(bolt[0],.66,tone.bright,a);
}

function starline(f) {
  const {ink,point,tone,a,t}=f;
  const first=[.37,.41,-.13],far=[.78,.58,.18],third=[.79,-.37,.42];
  const early=smooth(0,.19,t);
  const late=smooth(.17,.36,t);
  ink.lit([point(0,0,0),point(.16,.21,-.02),point(...first),point(...far)],tone,a*early,.36);
  ink.trace([point(...first),point(.63,.09,.21),point(...third)],tone.bright,a*late*.77,.23);
  ink.lit(imprint(point,-.65,1.76,13,.87,.53,-.39),tone,a*late*.59,.27);
  star(f,first,.105,a*early);
  star(f,far,.095,a*early);
  star(f,third,.073,a*late);
}

function prism(f) {
  const {ink,point,tone,a,t}=f;
  const colors=["#b9ecdc","#a9bcf4","#edd2b5"];
  for(let i=0;i<3;i++){
    const step=smooth(i*.071,.25+i*.071,t);
    const x=.32+i*.20,y=(i-1)*.34,z=(i-1)*.28;
    const q=[point(x-.14,y-.11,z),point(x+.06,y-.25,z+.12),
      point(x+.20,y+.10,z+.04),point(x+.02,y+.36,z-.14)];
    ink.sheet(q,colors[i],a*step*.27);
    ink.lit([...q,q[0]],tone,a*step*.78,.30,.50);
    ink.trace([q[0],q[2]],colors[i],a*step*.77,.34);
    ink.lit([point(0,0,0),point(x*.63,y*.62,z+.12),q[0]],tone,a*step*.48,.32,.70);
  }
}

function branches(f) {
  const {ink,point,tone,a,t}=f;
  const root=point(0,-.20,0);
  const branchShapes=[
    [[.16,-.32,.18],[.37,-.36,.34],[.57,-.34,.52],[.84,-.21,.57]],
    [[.20,-.31,-.20],[.43,-.28,-.42],[.66,-.19,-.62],[.83,-.06,-.66]],
    [[.14,-.30,.04],[.36,-.44,.03],[.62,-.42,-.18],[.91,-.18,-.11]],
  ];
  branchShapes.forEach((branch,i)=>{
    const beat=smooth(i*.07,.29+i*.12,t);
    const points=branch.map(v=>point(...v));
    ink.lit([root,...points],tone,a*beat,.43);
    for(let j=1;j<branch.length;j++){
      const [x,y,z]=branch[j];
      const direction=(i%2===0 ? 1:-1)*(j%2===0 ? 1:-1);
      const twigs=[points[j-1],point(x-.05,y+.10,z+.13*direction),point(x+.07,y+.31,z+.27*direction)];
      ink.lit(twigs,tone,a*beat*.70,.29,.68);
      ink.sheet([twigs[2],point(x+.13,y+.27,z+.20*direction),
        point(x+.04,y+.39,z+.34*direction)],tone.bright,a*beat*.83);
    }
  });
}

function fold(f) {
  const {ink,point,tone,a,t}=f;
  for(let i=0;i<2;i++){
    const reveal=smooth(i*.16,.26+i*.16,t);
    const sign=i===0?1:-1;
    const z=.49*sign;
    const contour=[
      point(-.27,.14*sign,z),point(-.08,.58*sign,z+.06),point(.36,.70*sign,z-.04),
      point(.87,.49*sign,z-.09),point(.83,.22*sign,z-.14),point(.17,.14*sign,z-.06),
    ];
    ink.sheet(contour,tone.dim,a*reveal*.25);
    ink.lit([...contour,contour[0]],tone,a*reveal*.78,.46);
    const turn=[contour[1],point(.18,.41*sign,z-.09),contour[4]];
    ink.lit(turn,tone,a*reveal*.82,.30);
  }
  const halo=smooth(.10,.39,t);
  ink.lit([point(-.18,-.03,-.52),point(.17,.035,-.21),point(.46,0,.01),
    point(.64,.06,.33),point(.98,.09,.64)],tone,a*halo,.57);
  ink.lit(imprint(point,-.99,2.16,10,.93,.68,-.56),tone,a*halo*.54,.26);
}

function seal(f) {
  const {ink,point,tone,a,t}=f;
  const corners=[[-.44,-.51],[.61,-.60],[.91,.49],[-.16,.69]];
  function contour(inset,y){
    return corners.map(([x,z])=>point(.25+(x-.25)*inset,y,z*inset));
  }
  const between=(a,b,t)=>a.map((v,k)=>lerp(v,b[k],t));
  const floor=contour(1,-.52);
  const top=contour(.91,.25);
  const inner=contour(.70,-.49);
  ink.sheet(floor,tone.dim,a*.15);
  ink.trace([...floor,floor[0]],tone.primary,a*.52,.30);
  ink.trace([...inner,inner[0]],tone.bright,a*.48,.22);
  for(let i=0;i<4;i++){
    const lift=smooth(.12+i*.06,.31+i*.07,t);
    const [x,z]=corners[i],next=(i+1)%4,prev=(i+3)%4;
    const at=point(x,lerp(-.40,.105,lift),z);
    const crown=between(at,top[i],lift);
    const foot=[between(floor[i],floor[prev],.24),floor[i],between(floor[i],floor[next],.24)];
    const cap=[between(crown,top[prev],.13*lift),crown,between(crown,top[next],.13*lift)];
    ink.lit(foot,tone,a*(.72+lift*.20),.40);
    ink.lit([floor[i],at,crown],tone,a*lift*.85,.54);
    ink.lit(cap,tone,a*lift*.92,.36);
    ink.sheet([foot[1],foot[2],cap[2],cap[1]],tone.dim,a*lift*.26);
    ink.trace([between(floor[i],floor[next],.29),
               between(floor[i],floor[next],.71)],tone.bright,a*lift*.57,.22);
    star(f,[x,-.51,z],.048,a*lift*.91);
    const mark=between(at,crown,.50);
    ink.pixel(mark,.57,tone.bright,a*lift*.93);
    ink.pixel(plus(mark,[0,1.02,0]),.35,tone.primary,a*lift*.77);
  }
  const mark=[point(-.18,-.46,.04),point(.04,-.46,.23),point(.29,-.46,.22),
    point(.61,-.46,.11),point(.45,-.46,-.12),point(.23,-.46,-.24),point(.0,-.46,-.16),
    point(-.18,-.46,.04)];
  ink.lit(mark,tone,a*.59,.31);
  ink.trace([point(.02,-.46,.01),point(.24,-.46,.14),point(.42,-.46,.045),
    point(.24,-.46,-.10),point(.24,-.46,.14)],tone.bright,a*.66,.24);
}

function sun(f) {
  const {ink,point,tone,a,t}=f;
  for(let i=0;i<2;i++){
    const beat=smooth(i*.19,.31+i*.18,t);
    const x=i===0?.025:.24;
    const wave=arcIn((a,b,z)=>point(a+x,b-.09,z),-.14,Math.PI*.86,16,.76-i*.08,.41+i*.32,i*.11);
    ink.sheet([point(x,-.17,i*.11),...wave],tone.dim,a*beat*.17);
    ink.lit(wave,tone,a*beat,.56+i*.08);
    for(let j=1;j<wave.length;j+=3){
      const v=wave[j];
      const vec=minus(v,point(x,-.09,i*.11));
      ink.lit([v,plus(v,times(vec,.13+i*.07))],tone,a*beat*.73,.30);
    }
  }
  ink.lit(imprint(point,-1.42,1.88,14,.98,.66,-.57),tone,a*.76,.38);
}

const PATTERNS={sparks:flame,frost,lightning,starline,prism,branches,fold,seal,sun};

function contactLines(ink, position, tone, action, progress) {
  const amount=smooth(0,.85,progress);
  const magnitude=1.3+2.8*amount;
  const alpha=.12+.60*amount;
  const p=position;
  const core=[plus(p,[-magnitude*.58,-.2,0]),plus(p,[-magnitude*.25,.64,.28]),p,
    plus(p,[magnitude*.51,.21,.17])];
  ink.glow(p,tone.primary,alpha*.69,magnitude*1.66);
  ink.lit(core,tone,alpha,.39);
  for(let i=0;i<8;i++){
    const age=(progress+i*.15)%1;
    const phase=2.4*i;
    const dist=(1-age)*(1.6+2.3*amount);
    const v=plus(p,[-dist*(1+.13*action.kick),Math.sin(phase)*dist*.49,Math.cos(phase)*dist*.49]);
    ink.pixel(v,.36,tone.bright,alpha*age);
  }
}

function drawSignature(ink, kit, rank, action, localPos, impact, second) {
  const ctx=ink.ctx;
  const tone=SIGNATURES[kit.id];
  const rule=STAGES[rank];
  ctx.save();
  ctx.globalCompositeOperation="lighter";
  if(second<=RELEASE_AT+.13){
    const charge=second<=RELEASE_AT ? second/RELEASE_AT : 1-ease((second-RELEASE_AT)/.13);
    contactLines(ink,localPos,tone,action,charge);
  }
  const t=second-RELEASE_AT;
  if(t>0 && t<rule.life){
    const grown=.11+.89*ease(t/rule.expand);
    const fade=1-smooth(rule.life*.45,rule.life,t);
    const a=smooth(0,.085,t)*fade;
    const r=rule.radius*action.spread*grown;
    const [sx,sy,sz]=action.stretch;
    const point=(x,y,z)=>plus(impact,[x*sx*r,y*sy*r,z*sz*r]);
    ink.glow(impact,tone.primary,a*.58,r*.29+.8);
    ink.glow(point(.16,.14,.08),tone.dim,a*.22,r*.62);
    const field={ink,tone,point,a,r,t,seed:tone.seed};
    PATTERNS[tone.form](field);
    for(let i=0;i<rule.particles;i++){
      const n=random(tone.seed,i);
      const angle=lerp(-1.35,1.39,random(tone.seed+24,i));
      const reach=lerp(.30,.98,n)*grown;
      const rise=Math.sin(angle)*reach*.69;
      const v=point(Math.cos(angle)*reach,rise-(t/rule.life)**2*.16,(random(tone.seed+1,i)-.5)*.84);
      const pulse=(.47+.53*Math.sin(i*1.7+t*4.4)**2)*a;
      const bright=i%5===0;
      ink.pixel(v,bright?.58:.32,bright?tone.bright:tone.primary,pulse*.73);
      if(bright && pulse>.25)ink.glow(v,tone.primary,pulse*.19,1.7);
    }
  }
  ctx.restore();
}

export {ACTIONS, STAGES, SIGNATURES, RELEASE_AT, drawSignature};
