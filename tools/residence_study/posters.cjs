// 直接用网页相机出全景。侧栏与无 WebGL 时的静态图使用相同文件。
const { chromium } = require(process.env.PLAYWRIGHT_CORE || "playwright-core");
const { join, resolve } = require("node:path");
const { pathToFileURL } = require("node:url");

const out = resolve(process.argv[2]);
const ids = process.argv.slice(3);

async function capture() {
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

    async function save(id, mode, side, filename) {
      await page.evaluate(({id, mode, side}) => {
        const list = mode === "street" ? towns : houses;
        const near = mode === "inside";
        show(near ? "home" : mode, list.find(h => h.id === id), side);
        if (near) {
          const index = insideView();
          if (index < 2) throw new Error(id+" 缺少院内取景");
          changeView(index);
        }
      }, { id, mode, side });
      await page.waitForFunction(() => !frame);
      await page.locator("#stage").screenshot({
        type:"jpeg", quality:93, path:join(out, filename+".jpg"), timeout:60000
      });
      console.log(filename);
    }

    const all = await page.evaluate(() => houses.map(h => h.id));
    const wanted = ids.length ? ids : [...all, "empty", "donghuang"];
    for (const id of wanted) {
      if (id === "empty") {
        await save(all[0], "island", "before", id);
        continue;
      }
      if (id === "donghuang") {
        await save(id, "street", "after", id);
        continue;
      }
      await save(id, "home", "after", id);
      await save(id, "inside", "after", id+"-inside");
      await save(id, "home", "before", id+"-old");
      await save(id, "island", "after", id+"-island");
    }
    if (errors.length) throw new Error(errors.join("\n"));
  } finally {
    await browser.close();
  }
}

capture().catch(e => { console.error(e); process.exitCode = 1; });
