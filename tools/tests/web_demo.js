// The web demo loads without errors, draws with each brush, animates, Motion moves strokes,
// and Undo / Clear work. Run from the repo root: node tools/tests/web_demo.js [screenshot.png]
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1280, height: 760 } });
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });
  await page.goto('file://' + path.resolve('web/index.html'));
  let fails = 0;
  const need = (ok, what) => { console.log((ok ? 'ok   ' : 'FAIL ') + what); if (!ok) fails++; };
  const box = await page.locator('#canvas').boundingBox();
  const stroke = async (brush, y) => {
    await page.selectOption('#brush', brush);
    await page.mouse.move(box.x + 150, box.y + y);
    await page.mouse.down();
    for (let i = 0; i <= 40; i++) await page.mouse.move(box.x + 150 + i * 22, box.y + y + 60 * Math.sin(i / 6));
    await page.mouse.up();
  };
  // each of the newer brushes draws something of its own on an empty canvas
  for (const b of ['bloom', 'circuit', 'calligraphy', 'trail']) {
    await page.click('#clear');
    const empty = await page.screenshot();
    await stroke(b, 300);
    await page.waitForTimeout(100);
    const drawn = await page.screenshot();
    need(!empty.equals(drawn), b + ' draws');
  }
  // Gradient Trail fades away and leaves
  await page.click('#clear');
  await stroke('trail', 300);
  await page.waitForTimeout(8600);
  need(await page.evaluate(() => window.kinseamDemo.strokes.length) === 0, 'a Gradient Trail stroke fades and leaves');
  await page.click('#clear');
  await stroke('silk', 160); await stroke('glitter', 320); await stroke('dots', 480);
  const n = await page.evaluate(() => window.kinseamDemo.strokes.length);
  need(n === 3, 'three strokes drawn, one per brush (got ' + n + ')');
  const a = await page.screenshot(); await page.waitForTimeout(400); const b = await page.screenshot();
  need(!a.equals(b), 'the strokes animate without music (the idle pulse)');
  const before = await page.evaluate(() => window.kinseamDemo.strokes[0].pts[0].x);
  await page.selectOption('#motion', 'together');
  await page.waitForTimeout(600);
  await page.selectOption('#motion', 'off');
  const after = await page.evaluate(() => window.kinseamDemo.strokes[0].pts[0].x);
  need(Math.abs(after - before) > 1, 'Motion moves what is drawn (' + before.toFixed(1) + ' -> ' + after.toFixed(1) + ')');
  if (process.argv[2]) await page.screenshot({ path: process.argv[2] });
  await page.click('#undo');
  need(await page.evaluate(() => window.kinseamDemo.strokes.length) === 2, 'Undo removes the last stroke');
  await page.click('#clear');
  need(await page.evaluate(() => window.kinseamDemo.strokes.length) === 0, 'Clear empties the canvas');
  need(errors.length === 0, 'no errors in the page' + (errors.length ? ': ' + errors.join(' | ') : ''));
  await browser.close();
  console.log(fails ? 'WEB DEMO FAILED' : 'WEB DEMO OK');
  process.exit(fails ? 1 : 0);
})();
