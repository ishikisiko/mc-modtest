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

const file = (region,id,side,mode) => path.join(target,[region,id,side,mode].join("-")+".jpg");

function needed(region, id, views, source, prefix="") {
  const slot = prefix+region+"/"+id;
  const filename = (side,mode) => file(region,id,side,mode);
  const complete = history[slot]===source &&
    views.every(view=>["after","before"].every(side=>fs.existsSync(filename(side,view))));
  return complete ? null : {id,views,slot,filename};
}

async function capture(browser, region, buildings) {
  const remaining = buildings.map(({id,levels})=>{
    const views = ["outside","floor","inside"];
    if (levels>1) views.push("upstairs","guest");
    if (levels>2) views.push("third","loft");
    return needed(region,id,views,key);
  }).filter(Boolean);
  if (!remaining.length) return;
  const page = await browser.newPage({viewport:{width:1560,height:956}});
  const errors = [];
  page.on("pageerror",e=>errors.push(e.message));
  await page.goto(pathToFileURL(path.join(root,"index.html")).href+"#"+region);
  await page.waitForFunction(()=>window.ready);
  if (!await page.evaluate(()=>Boolean(painter))) throw Error("需要 WebGL 才能出图");
  await page.addStyleTag({content:
    "#stage{flex:none;width:1160px;height:724px}.tools,#bottom,#inspect,#status{display:none!important}"});
  await page.evaluate(()=>painter.resize());
  for (const {id,views,slot,filename} of remaining) {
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

async function streets(browser, region, buildings) {
  const assets = fs.readdirSync(root).filter(name=>name.startsWith(region)).sort();
  const source = fingerprint([...assets,"town.html","town.js","towns.js","viewer.js","doors.js",
    "current-iron.png","current-plank.png"]);
  const remaining = [needed(region,"city",["whole","top"],source,"town/"),
    ...buildings.map(({id})=>needed(region,id,["near"],source,"town/"))].filter(Boolean);
  if (!remaining.length) return;
  const page = await browser.newPage({viewport:{width:1320,height:886}});
  const errors = [];
  page.on("pageerror",e=>errors.push(e.message));
  await page.route("file://**/*.gz",route=>route.fulfill({
    path:fileURLToPath(route.request().url()),contentType:"application/octet-stream"
  }));
  await page.goto(pathToFileURL(path.join(root,"town.html")).href+"#"+region);
  await page.waitForFunction(()=>window.ready || statusText.textContent.includes("失败"),null,{timeout:90000});
  await page.evaluate(()=>{
    if (stills || !window.ready) throw new Error(statusText.textContent || "整城出图需要 WebGL");
  });
  for (const {id,views,slot,filename} of remaining) {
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
    const text = fs.readFileSync(path.join(root,"models.js"),"utf8").trim();
    const book = JSON.parse(text.slice("const BOOK = ".length,-1));
    const selected = regions.length ? regions : Object.keys(book.cities);
    for (const id of selected) {
      const buildings = book.cities[id].buildings;
      await capture(browser,id,buildings);
      if (book.towns) await streets(browser,id,buildings);
    }
  } finally {
    await browser.close();
  }
}

run().catch(error=>{console.error(error);process.exitCode=1;});
