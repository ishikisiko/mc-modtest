// 直接用网页相机出全景。侧栏与无 WebGL 时的静态图使用相同文件。
const { chromium } = require(process.env.PLAYWRIGHT_CORE || "playwright-core");
const { join, resolve } = require("node:path");
const { pathToFileURL } = require("node:url");

const out = resolve(process.argv[2]);
const ids = process.argv.slice(3);

async function capture(requested) {
  const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM_EXECUTABLE,
    args: ["--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--disable-dev-shm-usage"]
  });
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
        selected($("nearby"), mode==="street" && view!=="whole");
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
    // 整套图册涉及多张城镇网格。分批关闭软件渲染进程，释放上一组的帧缓冲与纹理。
    const batch = wanted.slice(0, 2);
    for (const id of batch) {
      if (id === "empty") {
        await save(homes[0], "island", "before", id);
        continue;
      }
      const mode = wards.includes(id) ? "street" : "home";
      await save(id, mode, "after", id);
      await save(id, mode, "after", id+"-inside", "inside");
      await save(id, mode, "before", id+"-old");
      if (mode === "home") {
        await save(id, "island", "after", id+"-island");
      } else {
        await save(id, mode, "after", id+"-nearby", "nearby");
        await save(id, mode, "before", id+"-old-nearby", "nearby");
      }
    }
    if (errors.length) throw new Error(errors.join("\n"));
    return wanted.slice(batch.length);
  } finally {
    await browser.close();
  }
}

async function main() {
  let pending = ids;
  do {
    pending = await capture(pending);
  } while (pending.length);
}

main().catch(e => { console.error(e); process.exitCode = 1; });
