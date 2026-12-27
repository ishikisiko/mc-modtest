// Compile the material traces and derive their attachment points from the item meshes.
import { readFileSync, mkdirSync, writeFileSync } from "node:fs";
import { gzipSync } from "node:zlib";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { ACTIONS, STAGES, SIGNATURES, RELEASE_AT, drawSignature } from "./motion.mjs";
const root=resolve(dirname(fileURLToPath(import.meta.url)),"../..");
const base=resolve(root,"src/main/resources");
const check=process.argv.includes("--check");
const content=JSON.parse(readFileSync(resolve(base,"data/yuanxian/immortal_equipment/catalogue.json")));
const entries=Object.entries(SIGNATURES);
const rows=[];
const LEAD=.13;
// The first value selects the working end of the mesh along its +Y axis.
const ATTACHMENT={
  sword:[.66,.36], spear:[.79,.38], gauntlet:[.61,.26], pickaxe:[.76,.31],
  axe:[.67,.31], shovel:[.69,.29], hoe:[.75,.30],
};
const alphaByte=a=>Math.max(0,Math.min(221,Math.round(a*221)));
const color=(hex,alpha)=>(Number.parseInt(hex.slice(1),16)*256+alphaByte(alpha))>>>0;

class Capture {
  constructor(){
    this.ctx={save(){},restore(){},globalCompositeOperation:""};
    this.triangles=[];
    this.beams=[];
    this.sprites=[];
  }
  sheet(p,hex,alpha){
    const rgba=color(hex,alpha);
    for(let i=1;i+1<p.length;i++)this.triangles.push([p[0],p[i],p[i+1],rgba]);
  }
  beam(points,width,glow,core){
    for(let i=1;i<points.length;i++)this.beams.push([points[i-1],points[i],width,glow,core]);
  }
  trace(points,hex,alpha,width){
    this.beam(points,width*1.4,color(hex,alpha*.42),color(hex,alpha));
  }
  lit(points,tone,alpha,width=.35,core=1){
    this.beam(points,width*2.15,color(tone.primary,alpha*.71),color(tone.bright,Math.max(core,.35)*alpha));
  }
  glow(pos,hex,alpha,radius){
    this.sprites.push([pos,radius*.58,color(hex,alpha*.62),1]);
  }
  pixel(pos,radius,hex,alpha){
    this.sprites.push([pos,radius*.61,color(hex,alpha),0]);
  }
}

function frame(c){
  if(c.triangles.length>780 || c.beams.length>1024 || c.sprites.length>180)throw Error("FX frame exceeds renderer budget");
  const out=Buffer.alloc(6+c.triangles.length*30+c.beams.length*22+c.sprites.length*13);
  let i=0;
  const amount=v=>{out.writeUInt16BE(v,i);i+=2;};
  const rgba=v=>{out.writeUInt32BE(v,i);i+=4;};
  const position=p=>{for(const axis of p){out.writeInt16BE(Math.round(axis*8),i);i+=2;}};
  amount(c.triangles.length);amount(c.beams.length);amount(c.sprites.length);
  for(const [a,b,tip,hex] of c.triangles){
    position(a);position(b);position(tip);rgba(hex);rgba(hex);rgba(hex);
  }
  for(const [a,b,width,outer,inner] of c.beams){
    position(a);position(b);amount(Math.max(1,Math.round(width*8)));rgba(outer);rgba(inner);
  }
  for(const [p,size,hex,kind] of c.sprites){
    position(p);amount(Math.max(1,Math.round(size*8)));rgba(hex);out[i++]=kind;
  }
  if(i!==out.length)throw Error("FX frame length");
  return out;
}

function write(path,bytes){
  const target=resolve(base,path);
  const payload=Buffer.isBuffer(bytes)?bytes:Buffer.from(bytes);
  if(check){
    if(!readFileSync(target).equals(payload))throw Error("Outdated effect: "+path);
    return;
  }
  mkdirSync(dirname(target),{recursive:true});
  writeFileSync(target,payload);
}

function readAsset(ref,suffix=""){
  const [namespace,path]=ref.split(":");
  return readFileSync(resolve(base,"assets",namespace,path+suffix),"utf8");
}

function anchor(id,kind,headStart){
  let model=JSON.parse(readAsset("yuanxian:models/item/"+id,".json"));
  if(model.loader==="neoforge:separate_transforms"){
    const [namespace,path]=model.base.parent.split(":");
    model=JSON.parse(readAsset(namespace+":models/"+path,".json"));
  }
  if(model.loader!=="neoforge:obj")throw Error("Expected an item mesh for "+id);
  const vertices=readAsset(model.model).split("\n").filter(line=>line.startsWith("v "))
    .map(line=>line.trim().split(/\s+/).slice(1,4).map(Number));
  if(!vertices.length||vertices.some(p=>p.length!==3||p.some(v=>!Number.isFinite(v))))
    throw Error("Invalid item vertices for "+id);
  const bounds=(points,axis)=>{
    const values=points.map(p=>p[axis]);
    return [Math.min(...values),Math.max(...values)];
  };
  const [low,tip]=bounds(vertices,1);
  const cut=low+(tip-low)*headStart;
  const edge=vertices.filter(p=>p[1]>=cut);
  // 拳套掌心沿 +X，纹章在手背的 -X 面。
  const [back,front]=bounds(edge,0);
  const face=kind==="gauntlet" ? back-.04 : front+.04;
  const [near,far]=bounds(edge,2);
  return [face,cut+(tip-cut)*.32,(near+far)/2].map(value=>Number(value.toFixed(4)));
}

for(const [set] of entries){
  const suite=content.sets.find(row=>row.id===set);
  if(!suite || suite.level<3)throw Error("Unexpected effect set "+set);
  const rank=suite.level-3;
  const stage=STAGES[rank];
  const ticks=Math.ceil((stage.life+LEAD)*20);
  const frames=Math.min(42,ticks+1);
  for(const [kind,action] of Object.entries(ACTIONS)){
    const id=set+"_"+kind;
    const head=Buffer.alloc(6);
    head.writeUInt32BE(0x59585232,0);
    head[4]=1;head[5]=frames;
    const tracks=[head];
    for(let i=0;i<frames;i++){
      const capture=new Capture();
      const age=i/(frames-1)*ticks/20;
      drawSignature(capture,{id:set},rank,action,[0,0,0],[0,0,0],RELEASE_AT-LEAD+age);
      tracks.push(frame(capture));
    }
    write("assets/yuanxian/implement_fx/"+id+".rfx",gzipSync(Buffer.concat(tracks),{level:8}));
    const [headStart,scale]=ATTACHMENT[kind];
    rows.push({item:"yuanxian:"+id,kind,ticks,anchor:anchor(id,kind,headStart),scale});
  }
}
if(rows.length!==63)throw Error("Expected nine materials with all seven forms");
write("data/yuanxian/forging/implement_motion.json",JSON.stringify(rows,null,2)+"\n");
console.log(rows.length+" implement motion assets");
