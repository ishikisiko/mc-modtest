// 截取预设视角：node tools/wonders/capture.cjs <预览目录> [视角名,...]；--thumbs 同时写缩略图。
const path=require('path'),fs=require('fs');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
(async()=>{
  const [dir,only='']=process.argv.slice(2).filter(a=>!a.startsWith('--'));
  const thumbs=process.argv.includes('--thumbs'),big=process.argv.includes('--big');
  const root=path.resolve(dir),out=path.join(root,'shots');
  fs.mkdirSync(out,{recursive:true});fs.mkdirSync(path.join(root,'views'),{recursive:true});
  const browser=await chromium.launch({executablePath:process.env.CHROME_BIN,
    args:['--use-gl=angle','--use-angle=swiftshader','--enable-unsafe-swiftshader','--ignore-gpu-blocklist','--allow-file-access-from-files']});
  const page=await browser.newPage({viewport:big?{width:1600,height:900}:process.argv.includes('--draft')?{width:800,height:450}:{width:1120,height:630}});
  page.on('console',m=>{if(m.type()==='error'&&!/ERR_FILE_NOT_FOUND/.test(m.text()))console.log('页面报错',m.text())});
  page.on('pageerror',e=>console.log('页面异常',e.message));
  const t=Date.now();
  await page.goto('file://'+root+'/index.html');
  await page.waitForFunction('window.__ready',null,{timeout:110000});
  await page.evaluate(()=>{document.body.classList.add('focus')});
  await page.waitForTimeout(200);
  console.log('载入',Date.now()-t,'ms，面数',await page.evaluate('window.faceCount'));
  const keys=await page.evaluate(()=>DATA.scene.views.map(v=>v.key));
  for(const spec of only?only.split(';'):keys){
    const t0=Date.now(),[name,extra]=spec.split('=');
    if(extra)await page.evaluate(x=>eval(x),extra);
    else await page.evaluate(k=>preview.apply(k),name);
    await page.evaluate(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r))));
    const url=await page.evaluate(([w,th])=>{
      const c=document.querySelector('canvas');if(!th)return c.toDataURL('image/jpeg',.9);
      const s=document.createElement('canvas');s.width=w;s.height=Math.round(w/1.8);
      const h=c.width/1.8;s.getContext('2d').drawImage(c,0,(c.height-h)/2,c.width,h,0,0,s.width,s.height);
      return [c.toDataURL('image/jpeg',.9),s.toDataURL('image/webp',.82)];
    },[320,thumbs]);
    const [full,small]=[].concat(url);
    fs.writeFileSync(path.join(out,name+'.jpg'),Buffer.from(full.split(',')[1],'base64'));
    if(small)fs.writeFileSync(path.join(root,'views',name+'.webp'),Buffer.from(small.split(',')[1],'base64'));
    console.log(name,Date.now()-t0,'ms');
  }
  await browser.close();
})().catch(e=>{console.error(e);process.exit(1)});
