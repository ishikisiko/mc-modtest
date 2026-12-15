'use strict';
// 从本地导出取同机位截图及界面检查，不启动静态服务。
const assert = require('node:assert/strict');
const {join, resolve} = require('node:path');
const {pathToFileURL} = require('node:url');
const {chromium} = require(process.env.PLAYWRIGHT_MODULE || 'playwright');

const out = resolve(process.argv[2]);
const keys = ['current', 'stone', 'gallery'];
const walls = ['gallery-wall', 'gallery-wall-vanilla', 'gallery-wall-masonry'];
async function main() {
  const browser = await chromium.launch({executablePath:process.env.CHROME_BIN, args:[
    '--allow-file-access-from-files','--no-sandbox','--enable-unsafe-swiftshader','--use-angle=swiftshader',
  ]});
  try {
    const errors = [];
    const page = await browser.newPage({viewport:{width:1120, height:660}, deviceScaleFactor:1});
    page.on('pageerror', e => errors.push(e.message));
    page.on('console', m => { if (m.type()==='error') errors.push(m.text()); });
    await page.goto(pathToFileURL(join(out, 'index.html')).href);
    await page.waitForFunction(() => !document.querySelector('#door').disabled);
    const pose = () => page.evaluate(() => [camera.position.toArray(), controls.target.toArray(), camera.fov]);
    const capture = async (view, variants) => {
      await page.locator(`[data-view="${view}"]`).click();
      const start = await pose();
      for (const variant of variants) {
        await page.locator(`button[data-sample="${variant}"]`).click();
        await page.waitForFunction(id => document.documentElement.dataset.sample === id, variant);
        assert.deepEqual(await pose(), start, `切换到 ${variant} 时机位发生变化`);
        await page.evaluate(() => {
          renderer.render(scene, camera);
          renderer.getContext().finish();
        });
        await page.locator('canvas').screenshot({
          path:join(out, `${view}-${variant}.png`), style:'header, footer, #status { visibility: hidden }',
        });
      }
    };
    await capture('road', keys);
    await capture('oblique', [...keys, ...walls]);
    await capture('wall', ['gallery', ...walls]);
    await capture('wall-top', walls);
    await capture('near', ['gallery']);
    await capture('corner', ['gallery-wall-masonry', 'corner']);
    for (const view of ['corner-near', 'corner-top', 'corner-inside']) await capture(view, ['corner']);
    await page.locator('#door').click();
    await page.waitForFunction(() => {
      const leaves = scene.children.find(c=>c.isGroup && c.children.length===2 && c.children.every(p=>p.userData.side));
      return leaves && Math.abs(leaves.children[0].position.x) === 2.25;
    });
    await page.locator('button[data-sample="current"]').click();
    await page.waitForFunction(() => document.documentElement.dataset.sample === 'current');
    assert.equal(await page.locator('#door').innerText(), '开门');
    await page.locator('#door').click();
    await page.waitForFunction(() => {
      const leaves = scene.children.find(c=>c.isGroup && c.children.length===2 && c.children.every(p=>p.userData.side));
      return leaves && Math.abs(leaves.children[0].position.x) === 7.05;
    });
    await page.setViewportSize({width:390, height:780});
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    assert.equal(await page.locator('#status').innerText(), '');
    assert.deepEqual(errors, []);
    console.log('城门、墙面与西端角台均已截取同机位对照；门扇完成开合，切换版本保留状态，移动端无横向溢出。');
  } finally {
    await browser.close();
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
