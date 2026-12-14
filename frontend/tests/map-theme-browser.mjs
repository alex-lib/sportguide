// Production build, synthetic Telegram data and places. Set LIVE_MAP=1 to fetch real OpenFreeMap tiles.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url), 'utf8');
const browser = await chromium.launch({ channel: 'chrome', headless: true, args: ['--enable-unsafe-swiftshader'] });
const venue = { id: 1, name: 'Зал', placeType: 'Тренажерный зал 🏋️', coordinates: 'https://maps.google.com/?q=51.664000,39.199000' };
const launch = new URLSearchParams({
  tgWebAppData: new URLSearchParams({ auth_date: '1806060000', hash: 'a'.repeat(64), user: JSON.stringify({ id: 123, first_name: 'Test' }) }),
  tgWebAppPlatform: 'android', tgWebAppVersion: '8.0', tgWebAppThemeParams: JSON.stringify({ bg_color: '#ffffff' }),
});
try {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  page.setDefaultTimeout(10000);
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  await page.route('https://telegram.org/js/telegram-web-app.js*', r => r.fulfill({ contentType: 'application/javascript', body: sdk }));
  await page.route('https://fonts.googleapis.com/**', r => r.fulfill({ contentType: 'text/css', body: '' }));
  await page.route('https://api.sportguide.online/**', r => {
    const path = new URL(r.request().url()).pathname;
    if (path.endsWith('/auth/telegram')) return r.fulfill({ json: { token: 'test-token' } });
    if (path.endsWith('/shown')) return r.fulfill({ json: true });
    return r.fulfill({ json: { list: [venue], totalPages: 1 } });
  });
  let vectorFailed = false;
  await page.route('https://tiles.openfreemap.org/**', r => {
    if (vectorFailed) return r.abort();
    if (process.env.LIVE_MAP === '1') return r.continue();
    if (r.request().url().endsWith('/planet')) return r.fulfill({ json: {
      tilejson: '3.0.0', tiles: ['https://tiles.openfreemap.org/test/{z}/{x}/{y}.pbf'], maxzoom: 14,
    } });
    return r.fulfill({ status: 204 });
  });
  await page.route('https://*.tile.openstreetmap.org/**', r => r.fulfill({ status: 204 }));
  const telegramTheme = bg_color => page.evaluate(bg => window.Telegram.WebView.receiveEvent('theme_changed', { theme_params: { bg_color: bg } }), bg_color);
  const open = () => page.getByRole('button', { name: 'На карте', exact: true }).click();
  await page.goto(base + '/#/places?' + launch);
  await open();
  const canvas = page.locator('.map-vector canvas');
  await canvas.waitFor();
  await page.locator('[data-style="mint"]').waitFor();
  const info = page.getByRole('button', { name: 'Источники карты' });
  const credits = page.locator('.map-credits');
  assert.equal(await credits.getByRole('link').count(), 3);
  await credits.waitFor({ state: 'hidden' });
  assert.equal(await info.getAttribute('aria-expanded'), 'false');
  await page.screenshot({ path: '/tmp/sg-mint.png' });
  await info.click();
  await credits.waitFor();
  await page.locator('.leaflet-control-zoom-in').click();
  await credits.waitFor({ state: 'hidden' });
  await page.locator('.sport-marker').click();
  const popup = page.locator('.leaflet-popup-content');
  await popup.waitFor();
  await page.waitForTimeout(450);
  const light = await canvas.screenshot();
  const initialPosition = await page.locator('.sport-marker').boundingBox();
  const original = await canvas.elementHandle();
  await telegramTheme('#111111');
  await page.locator('[data-style="midnight"]').waitFor();
  await page.waitForTimeout(700);
  assert.ok(await popup.isVisible());
  assert.ok(await original.evaluate(el => el.isConnected));
  assert.deepEqual(await page.locator('.sport-marker').boundingBox(), initialPosition);
  await page.screenshot({ path: '/tmp/sg-midnight-popup.png' });
  const dark = await canvas.screenshot();
  assert.notDeepEqual(light, dark);
  await page.locator('.leaflet-popup-close-button').click();
  await page.locator('.leaflet-control-zoom-out').click();
  await page.waitForTimeout(process.env.LIVE_MAP ? 1700 : 350);
  await page.screenshot({ path: '/tmp/sg-midnight.png' });
  await page.goBack();
  await page.locator('.map-container').waitFor({ state: 'hidden' });
  for (const [label, telegramColor, style] of [['Светлая', '#111111', 'mint'], ['Тёмная', '#ffffff', 'midnight']]) {
    await page.evaluate(() => { location.hash = '/settings'; });
    await page.getByRole('radio', { name: label, exact: true }).check();
    await page.evaluate(() => { location.hash = '/places'; });
    await open();
    await canvas.waitFor();
    await telegramTheme(telegramColor);
    await page.waitForTimeout(300);
    assert.equal(await page.locator('.map-vector').getAttribute('data-style'), style);
    await page.goBack();
    await page.locator('.map-container').waitFor({ state: 'hidden' });
  }
  vectorFailed = true;
  await open();
  await page.locator('.map-raster').first().waitFor({ state: 'attached' });
  assert.equal(await info.count(), 0);
  assert.equal(await credits.getByRole('link').getAttribute('href'), 'https://www.openstreetmap.org/copyright');
  await page.locator('.sport-marker').click();
  await popup.waitFor();
  assert.deepEqual(errors, []);
  console.log('PASS: mint and midnight, unchanged camera and popup, raster fallback');
} finally { await browser.close(); }
