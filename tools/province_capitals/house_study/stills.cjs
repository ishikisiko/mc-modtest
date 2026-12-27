// 同一机位导出建筑图册。关闭硬件加速的浏览器也能逐栋比对。
const {chromium} = require(process.env.PLAYWRIGHT_CORE || "playwright-core");
const fs = require("node:fs");
const path = require("node:path");
const {fileURLToPath,pathToFileURL} = require("node:url");
const {createHash} = require("node:crypto");

const root = path.resolve(process.argv[2]);
const regions = process.argv.slice(3);
const target = path.join(root,"stills");
fs.mkdirSync(target,{recursive:true});

// 软件渲染中途退出后按栋恢复。模型、相机或渲染器变化时不给旧截图放行。
function fingerprint(assets) {
  const hash = createHash("sha256").update(fs.readFileSync(__filename));
  for (const asset of ["three.min.js","OrbitControls.js","study.css",...assets]) {
    hash.update(fs.readFileSync(path.join(root,asset)));
  }
  return hash.digest("hex");
}
const key = fingerprint(["models.js","book.js","scene.js","index.html"]);
const stamp = path.join(root,".photo-sources.json");
const history = fs.existsSync(stamp) ? JSON.parse(fs.readFileSync(stamp,"utf8")) : {};

function save(file,jpg) {
  fs.writeFileSync(file+".tmp",Buffer.from(jpg,"base64"));
  fs.renameSync(file+".tmp",file);
}

function remember(slot,source) {
  history[slot] = source;
  fs.writeFileSync(stamp+".tmp", JSON.stringify(history));
  fs.renameSync(stamp+".tmp",stamp);
  console.log(slot);
}

async function open() {
  return chromium.launch({
    executablePath:process.env.CHROMIUM_EXECUTABLE,
    args:["--use-angle=swiftshader","--enable-unsafe-swiftshader","--disable-dev-shm-usage",
          "--allow-file-access-from-files"]
  });
}

async function capture(browser, region) {
  const page = await browser.newPage({viewport:{width:1560,height:956}});
  const errors = [];
  page.on("pageerror",e=>errors.push(e.message));
  await page.goto(pathToFileURL(path.join(root,"index.html")).href+"#"+region);
  await page.waitForFunction(()=>window.ready);
  if (!await page.evaluate(()=>Boolean(painter))) throw Error("需要 WebGL 才能出图");
  await page.addStyleTag({content:
    "#stage{flex:none;width:1160px;height:724px}.tools,#bottom,#inspect,#status{display:none!important}"});
  const items = await page.evaluate(()=>{
    painter.resize();
    return city.buildings.map(b=>[b.id,b.levels]);
  });
  for (const [id,levels] of items) {
    const views = ["outside","floor","inside"];
    if (levels>1) views.push("upstairs","guest");
    const filename = (side,mode) => path.join(target,[region,id,side,mode].join("-")+".jpg");
    const slot = region+"/"+id;
    if (history[slot]===key && views.every(mode=>["after","before"].every(side=>fs.existsSync(filename(side,mode))))) continue;
    for (const mode of views) {
      for (const side of ["after","before"]) {
        const file = filename(side,mode);
        const jpg = await page.evaluate(async ([id,mode,side])=>{
          const b = city.buildings.find(b=>b.id===id);
          await show(b,mode,side,side==="before");
          await new Promise(resolve=>requestAnimationFrame(resolve));
          const surface = document.createElement("canvas");
          surface.width = painter.canvas.width;
          surface.height = painter.canvas.height;
          const ctx = surface.getContext("2d");
          const gradient = ctx.createLinearGradient(0,0,0,surface.height);
          gradient.addColorStop(0,"#c9dde1");
          gradient.addColorStop(.49,"#e5eeea");
          gradient.addColorStop(1,"#f1ede0");
          ctx.fillStyle = gradient;
          ctx.fillRect(0,0,surface.width,surface.height);
          ctx.drawImage(painter.canvas,0,0);
          const gl = painter.renderer.getContext();
          if (gl.isContextLost() || !painter.building.children.length || !rows.length)
            throw Error("图纸没有正常显示："+id);
          return surface.toDataURL("image/jpeg",.91).split(",")[1];
        },[id,mode,side]);
        if (errors.length) throw Error(errors.join("\n"));
        save(file,jpg);
      }
    }
    remember(slot,key);
  }
  await page.close();
}

async function streets(browser, region) {
  const assets = fs.readdirSync(root).filter(name=>name.startsWith(region)).sort();
  const source = fingerprint([...assets,"town.html","town.js","towns.js","viewer.js","doors.js",
    "current-iron.png","current-plank.png"]);
  const page = await browser.newPage({viewport:{width:1320,height:886}});
  const errors = [];
  page.on("pageerror",e=>errors.push(e.message));
  await page.route("file://**/*.gz",route=>route.fulfill({
    path:fileURLToPath(route.request().url()),contentType:"application/octet-stream"
  }));
  await page.goto(pathToFileURL(path.join(root,"town.html")).href+"#"+region);
  await page.waitForFunction(()=>window.ready || statusText.textContent.includes("失败"),null,{timeout:90000});
  const ids = await page.evaluate(()=>{
    if (stills || !window.ready) throw new Error(statusText.textContent || "整城出图需要 WebGL");
    return city.buildings.map(b=>b.id);
  });
  for (const id of ["city",...ids]) {
    const slot = "town/"+region+"/"+id;
    const views = id==="city" ? ["whole","top"] : ["near"];
    const filename = (side,mode) => path.join(target,[region,id,side,mode].join("-")+".jpg");
    if (history[slot]===source && views.every(v=>["after","before"].every(s=>fs.existsSync(filename(s,v))))) continue;
    for (const mode of views) {
      for (const side of ["after","before"]) {
        const jpg = await page.evaluate(([id,mode,side])=>{
          look(id,mode);
          compare(side);
          renderer.render(scene,camera);
          if (renderer.getContext().isContextLost() || !renderer.info.render.triangles)
            throw Error("街景未能正常显示："+id);
          return canvas.toDataURL("image/jpeg",.91).split(",")[1];
        },[id,mode,side]);
        if (errors.length) throw Error(errors.join("\n"));
        save(filename(side,mode),jpg);
      }
    }
    remember(slot,source);
  }
  await page.close();
}

async function run() {
  const browser = await open();
  try {
    const book = fs.readFileSync(path.join(root,"review.json"),"utf8");
    const selected = regions.length ? regions : Object.keys(JSON.parse(book));
    for (const id of selected) await capture(browser,id);
    if (fs.existsSync(path.join(root,"towns.js"))) {
      for (const id of selected) await streets(browser,id);
    }
  } finally {
    await browser.close();
  }
}

run().catch(error=>{console.error(error);process.exitCode=1;});
