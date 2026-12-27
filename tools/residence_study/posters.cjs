// 直接用网页相机出全景。侧栏与无 WebGL 时的静态图使用相同文件。
const { chromium } = require(process.env.PLAYWRIGHT_CORE || "playwright-core");
const { join, resolve } = require("node:path");
const { pathToFileURL } = require("node:url");
const { writeFileSync } = require("node:fs");

const out = resolve(process.argv[2]);
const ids = process.argv.slice(3);

async function openBrowser() {
  return chromium.launch({
    executablePath: process.env.CHROMIUM_EXECUTABLE,
    args: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--disable-dev-shm-usage",
           "--allow-file-access-from-files"]
  });
}

// 软件渲染进程退出时只重开当前这张图纸，模型错误和场景检查失败直接报错。
async function withBrowserRetry(render, input, progress) {
  try {
    return await render(input, progress);
  } catch (error) {
    if (!error.message.includes("Target page, context or browser has been closed")) throw error;
    console.warn("渲染进程已退出，重新取景", input, error.message);
    return render(input, progress);
  }
}

async function capture(requested) {
  const browser = await openBrowser();
  try {
    const page = await browser.newPage({ viewport: { width: 1740, height: 990 } });
    const errors = [];
    page.on("pageerror", e => errors.push(e.message));
    await page.goto(pathToFileURL(join(out, "index.html")).href);
    await page.waitForFunction(() => window.ready);
    if (!await page.evaluate(() => Boolean(renderer))) throw new Error("需要 WebGL 才能生成全景");
    await page.addStyleTag({content:
      ".float, #picked { display:none !important } #stage { width:1320px; height:828px; border-radius:0 }"
    });

    async function save(id, mode, side, filename, view="whole") {
      await page.evaluate(({id, mode, side, view}) => {
        const list = mode === "street" ? towns : houses;
        show(mode, list.find(h => h.id === id), side);
        if (view==="inside") {
          const index = insideView();
          if (index < 2) throw new Error(id+" 缺少近景机位");
          changeView(index);
        }
      }, { id, mode, side, view });
      await page.waitForFunction(() => !frame);
      await page.locator("#stage").screenshot({
        type:"jpeg", quality:93, path:join(out, filename+".jpg"), timeout:60000
      });
      console.log(filename);
    }

    const [homes, wards] = await page.evaluate(() => [houses.map(h => h.id), towns.map(t => t.id)]);
    const wanted = requested.length ? requested : [...homes, "empty", ...wards];
    // 每处单独回收软件渲染进程，避免连续切换大型网格时积压纹理与帧缓冲。
    const [id,...rest] = wanted;
    if (id === "empty") {
      await save(homes[0], "island", "before", id);
    } else {
      const mode = wards.includes(id) ? "street" : "home";
      await save(id, mode, "after", id);
      await save(id, mode, "after", id+"-inside", "inside");
      await save(id, mode, "before", id+"-old");
      if (mode === "home") {
        await save(id, "island", "after", id+"-island");
      }
    }
    if (errors.length) throw new Error(errors.join("\n"));
    return {rest, city: wards.includes(id) ? id : null};
  } finally {
    await browser.close();
  }
}

async function waitForScene(page) {
  await page.waitForFunction(() => {
    if (pendingFrame) return false;
    const gl = renderer.getContext();
    if (!live || gl.isContextLost()) throw new Error("三维绘制中断");
    return !drawFence || gl.clientWaitSync(drawFence,0,0)!==gl.TIMEOUT_EXPIRED;
  }, null, {timeout:60000});
}

async function captureTree(requested, captured) {
  const browser = await openBrowser();
  try {
    const page = await browser.newPage({viewport:{width:1728,height:1080}});
    const errors = [];
    page.on("pageerror", e => errors.push(e.message));
    page.on("console", m => { if (m.type()==="error") errors.push(m.text()); });
    // 首次出图时按钮还没有缩略图，取景只看 WebGL 画布。
    await page.route("**/*.jpg", route => route.fulfill({path:join(out,"current-iron.png")}));
    await page.goto(pathToFileURL(join(out,"index.html")).href);
    await page.waitForFunction(() => window.ready, null, {timeout:60000});
    if (!await page.evaluate(() => live)) throw new Error("未载入望泉枣三维模型："+errors.join("\n"));
    await page.addStyleTag({content:
      "body{overflow:hidden} header,nav,aside,#skins,#stage>:not(canvas){display:none!important}" +
      "#stage{position:fixed;inset:0;width:100%;height:100%;border-radius:0}"
    });
    await page.waitForFunction(() => canvas.width===innerWidth && canvas.height===innerHeight);
    const shots = await page.evaluate(() => {
      const list = [];
      for (const [key,site] of Object.entries(views)) {
        for (const alt of site.alternate ? [false,true] : [false]) {
          const {visibleBark} = frame(key,alt);
          for (const bark of visibleBark ? skins : [skins[0]]) {
            list.push({key,alt,bark,filename:frame(key,alt,bark).filename});
          }
        }
      }
      return list;
    });
    for (const shot of shots) {
      const {key,filename} = shot;
      if (captured.has(filename) || (requested.length && !requested.includes(key))) continue;
      await page.evaluate(({key,alt,bark}) => {
        skin = bark;
        show(key,alt);
      },shot);
      await waitForScene(page);
      await page.screenshot({type:"jpeg",quality:95,path:join(out,filename),timeout:60000});
      if (errors.length) throw new Error(errors.join("\n"));
      captured.add(filename);
      console.log(filename);
    }
  } finally {
    await browser.close();
  }
}

async function captureCity(id, captured) {
  const browser = await openBrowser();
  const size = [1728,1080];
  try {
    const page = await browser.newPage({viewport:{width:size[0],height:size[1]}});
    const errors = [];
    page.on("pageerror", e => errors.push(e.message));
    page.on("console", m => { if (m.type()==="error") errors.push(m.text()); });
    await page.goto(pathToFileURL(join(out, "city.html")).href+"#"+id+"/city");
    await page.waitForFunction(() => window.ready || statusText.textContent.includes("失败"), null, {timeout:60000});
    if (!await page.evaluate(id => live && window.ready && region===id,id)) {
      throw new Error(id+" 没能打开整城场景");
    }
    // 初次加载与最终取景用同一模型。地界留给网页按画面大小另画，不烘进底图。
    await page.addStyleTag({content:
      "body{padding:0} #viewport{position:fixed;inset:0;width:100%;height:100%;border-radius:0}" +
      "#viewport>*:not([data-study]){display:none!important}"
    });
    await page.waitForFunction(() => canvas.width===innerWidth && canvas.height===innerHeight);
    const views = await page.evaluate(() => [...document.querySelectorAll("#shots button,#closeups button")]
      .map(b=>b.dataset.key));
    for (const key of views) {
      // 只跳过本次运行中两版都拍完的机位，不复用磁盘上可能属于另一版模型的旧图。
      if (captured.has(key)) continue;
      const {side, bounds} = await page.evaluate(key => {
        look(key);
        if (key==="entry") {
          const eye = town.views[0][1].map((n,i) => n+town.origin[i]);
          if (camera.position.distanceTo(new THREE.Vector3(...eye)) > .01) {
            throw new Error(region+" 原入口机位偏移");
          }
        }
        const bounds = {};
        if (Object.hasOwn(shots,key) && key!=="entry") {
          bounds.lot = mapCorners(0,0,...town.lot);
          bounds.reserve = mapCorners(...town.reserve);
        }
        return {side,bounds};
      },key);
      if (bounds.lot) {
        const target = key==="ground" ? bounds.reserve : bounds.lot;
        if (target.length !== 4 || target.some(([x,y])=>x<0||x>size[0]||y<0||y>size[1])) {
          throw new Error(id+" 的地界超出画面："+key);
        }
      }
      const label = key==="ward" ? "nearby" : key;
      for (const version of [side,side==="after" ? "before" : "after"]) {
        await page.evaluate(which=>compare(which),version);
        await waitForScene(page);
        const name = id+(version==="before" ? "-old-" : "-")+label;
        await page.screenshot({type:"jpeg",quality:93,path:join(out,name+".jpg"),timeout:60000});
        if (errors.length) throw new Error(errors.join("\n"));
      }
      captured.set(key,bounds);
      console.log(id,key);
    }
    const frames = {size};
    for (const [key,bounds] of captured) if (bounds.lot) frames[key] = bounds;
    writeFileSync(join(out,id+"-frames.json"),JSON.stringify(frames));
  } finally {
    await browser.close();
  }
}

async function main() {
  if (ids[0] === "sand-tree") return withBrowserRetry(captureTree, ids.slice(1), new Set());
  let pending = ids;
  do {
    const {rest, city} = await withBrowserRetry(capture, pending);
    if (city) await withBrowserRetry(captureCity, city, new Map());
    pending = rest;
  } while (pending.length);
}

main().catch(e => { console.error(e); process.exitCode = 1; });
