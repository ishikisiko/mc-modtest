"""把城门装入既有七州预览目录。可对同一份预览重复运行。"""
import argparse
import json
from pathlib import Path
from shutil import copyfile

HERE = Path(__file__).resolve().parent

def replace(text, old, new):
    if new in text:
        return text
    if old not in text:
        raise ValueError('预览缺少插入位置 ' + old[:80])
    return text.replace(old,new,1)

def apply(root):
    out=root/'gates';out.mkdir(exist_ok=True)
    for n in ('gates.json','gate-drive.js','gate-drive.webp','gate-model.js','index.html','gallery.html'):
        if (HERE/n).resolve()!=(out/n).resolve():
            copyfile(HERE/n,out/n)
    for folder,html,script in [('city','index.html','view.js'),('donghuang-walls','model.html','study.js'),('lingyue','index.html','viewer.js')]:
        f=root/folder/html;h=f.read_text();i=h.rindex('<script src=')
        if 'gate-model.js' not in h:
            h=h[:i]+'<script src="../gates/gate-model.js"></script>'+h[i:]
        h=replace(h,'<script src="../gates/gate-model.js">','<script src="../gates/gate-drive.js"></script><script src="../gates/gate-model.js">')
        anchor='<button id="oldbi"' if folder=='lingyue' else '<button id="roads"'
        h=replace(h,anchor,'<button type="button" id="gate-toggle" hidden>关门</button> '+anchor)
        f.write_text(h)
        f=root/folder/script;s=f.read_text()
        if folder=='lingyue':
            s=replace(s,'const views={',"""const views={
southgate:['石阶南关 · 城外',[142,42,415],[157,33,373],'从台地下方穿过青石门台，门内右手的值房挨着通往下市的路。'],""")
            s=replace(s,'plan=a;atlas.',"await ProvinceGates.place(scene,['lingyue'],'../gates/gates.json');plan=a;atlas.")
            s=replace(s,'if(oldJade){far[1]',"far[3].visible=false;near[3].visible=false;if(oldJade){far[1]")
            s=replace(s,'const [name,x,y,z]=a.sites[i],e=',"const [name,x,y,originalZ]=a.sites[i],z=i===3?374:originalZ,e=")
        else:
            s=replace(s,'const V={',"""const V={
southgate:['谷口南关 · 城外','南关的门台横跨驿道，车马穿过券洞后，右手边是内侧值房。',[105,17,481],[124.5,12,441]],
northgate:['长谷北关 · 城外','北关两座望楼分立在券洞两边，穿过门洞沿坡下行可到北坊。',[168,28,-26],[149.5,21,11]],""")
            s=replace(s,"if(o.id==='tianheng')continue;const [start,n]","if(['tianheng','gate','north_gate'].includes(o.id))continue;const [start,n]")
            s=replace(s,"data=scene;","await ProvinceGates.place(S,['donghuang-south','donghuang-north'],'../gates/gates.json');data=scene;")
            s=replace(s,"['south','南关',124,16,443]","['southgate','南关',124.5,26,441]")
            s=replace(s,"['north','北关',150,30,16]","['northgate','北关',149.5,33,11]")
            s=replace(s,"data.extra=data.extra.filter(b=>!(treeMaterials.includes(b[6])&&retailLot", """function gatePlant(x,z){return (Math.abs(x-124.5)<21.5&&Math.abs(z-441)<8)||(Math.abs(x-149.5)<17.5&&Math.abs(z-11)<7)||(Math.abs(x-128)<5&&Math.abs(z-423)<4)||(Math.abs(x-155.5)<5&&Math.abs(z-38)<4)}
data.extra=data.extra.filter(b=>!(treeMaterials.includes(b[6])&&gatePlant(b[0]+b[3]/2,b[2]+b[5]/2))).filter(b=>!(treeMaterials.includes(b[6])&&retailLot""")
            s=replace(s,"const b=o.new;const rect=svg", """const gateBox=o.id==='gate'?[105,436,144,446]:o.id==='north_gate'?[134,7,165,15]:null;
 const b=gateBox||o.new;
 if(gateBox){for(const [x,z,w,d] of [[b[0],b[1],(b[2]-b[0]-8)/2,b[3]-b[1]],[b[0]+(b[2]-b[0]+8)/2,b[1],(b[2]-b[0]-8)/2,b[3]-b[1]],o.id==='gate'?[124.4,420.4,7.2,5.2]:[152,35.4,7.2,5.2]]){siteLayer.append(svg('rect',{x,y:z,width:w,height:d,fill:'#a4815d',stroke:'#594f41','stroke-width':.7}))}}
 const rect=svg""")
            s=replace(s,"rect.onclick=()=>{mode='site';","rect.onclick=()=>{if(o.id==='gate'||o.id==='north_gate'){choose(o.id==='gate'?'southgate':'northgate');return}mode='site';")
            if folder=='donghuang-walls':
                s=replace(s,"['whole','top','westwall'","['southgate','northgate','whole','top','westwall'")
        if folder=='donghuang-walls':
            s=replace(s,"'south','north'].includes(id)", "'south','north','road'].includes(id)")
        if folder=='lingyue':
            s=replace(s,'function goto(id){',"""const selectDrive=ProvinceGateDrive.controls(scene,cam,canvas,$('gate-toggle'),draw);
let lastWalkFraction=0;
function goto(id){lastWalkFraction=0;selectDrive(id==='southgate'?'lingyue':null);""")
            s=replace(s,"const f=Number($('range').value)/1000,pts=","const wanted=Number($('range').value)/1000,pts=")
            s=replace(s,"],here=routePoint(pts,f)", """],f=ProvinceGateDrive.limitWalk(scene,pts,lastWalkFraction,wanted),here=routePoint(pts,f)""")
            s=replace(s,"$('pct').value=Math.round(f*100)+'%';","lastWalkFraction=f;$('range').value=Math.round(f*1000);$('pct').value=Math.round(f*100)+'%';")
        else:
            s=replace(s,'function choose(id){mode=id;',"""const selectDrive=ProvinceGateDrive.controls(S,C,canvas,el('gate-toggle'),paint);
function choose(id){selectDrive(id==='southgate'?'donghuang-south':id==='northgate'?'donghuang-north':null);mode=id;""")
            s=replace(s,"walkT=Math.max(0,Math.min(1,t));","walkT=ProvinceGateDrive.limitWalk(S,path,walkT,Math.max(0,Math.min(1,t)),true);")
            s=replace(s,"mode='site';controls.enabled=true;", "mode='site';controls.enabled=true;selectDrive(null);")
        f.write_text(s)
    # 从候选防线中删去被新门台接管的墙身与旧闸板，保留山肩和两处溪关。
    f=root/'donghuang-walls/walls.json'
    studies=json.loads(f.read_text())
    for design in studies.values():
        def keep(b):
            x,y,z,w,h,d,m,*_=b
            # 山肩补托的顶面与地板保持原位。
            if y<=-4 or h<=.16:return True
            cx=x+w/2;cz=z+d/2
            return not (abs(cx-124.5)<13 and 436<=cz<=447 or abs(cx-149.5)<11 and 7<=cz<=18)
        design['boxes']=[b for b in design['boxes'] if keep(b)]
    f.write_text(json.dumps(studies,ensure_ascii=False,separators=(',',':')))
    f=root/'towns/index.html';s=f.read_text()
    s=replace(s,'<a id="current"','<span id="gate-links"></span> <a id="current"')
    s=replace(s," byId('current').href=", """ const gates=city.sites.filter(site=>site[3]==='gate');
 const links=byId('gate-links');links.replaceChildren();
 gates.forEach((g,i)=>{const suffix=gates.length===1?'':i===0?'-south':'-north';const link=document.createElement('a');
 link.href='../gates/index.html#'+city.id+suffix;link.textContent='看'+g[0];links.append(link)});
 byId('current').href=""")
    s=replace(s," if(type==='pass')return;", """ if(type==='pass')return;
 if(type==='gate'){
  const i=city.sites.indexOf(site),route=city.routes.find(r=>r.includes(i)),k=route.indexOf(i),next=route[k===0?1:k-1];
  const point=Array.isArray(next)?next:city.sites[next].slice(1,3),[nx,ny]=xy(...point);
  ctx.save();ctx.translate(x,y);ctx.rotate(Math.atan2(ny-y,nx-x)-Math.PI/2);
  ctx.fillStyle='#584b41';for(const offset of [-16,4])ctx.fillRect(offset,-5,12,10);
  ctx.fillStyle='#b8a180';ctx.fillRect(-16,-5,32,2);ctx.fillStyle='#78654d';ctx.fillRect(6,9,5,4);
  ctx.restore();return;
 }""")
    f.write_text(s)

if __name__=='__main__':
    cli=argparse.ArgumentParser(); cli.add_argument('preview_root',type=Path)
    apply(cli.parse_args().preview_root)
