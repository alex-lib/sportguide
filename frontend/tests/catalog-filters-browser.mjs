// Real production UI, synthetic SDK launch data and mocked API; never writes to the server.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { SPORT_TYPES } from '../src/constants/filters.js';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url), 'utf8');
const browser = await chromium.launch({ channel: 'chrome', headless: true });
try {
  const context = await browser.newContext({ viewport: { width: 390, height: 844 }, timezoneId: 'Europe/Moscow' });
  const requests = [], errors = [];
  await context.route('https://telegram.org/js/telegram-web-app.js*', r => r.fulfill({ contentType: 'application/javascript', body: sdk }));
  await context.route('https://fonts.googleapis.com/**', r => r.fulfill({ contentType: 'text/css', body: '' }));
  await context.route('https://api.sportguide.online/**', r => {
    const u = new URL(r.request().url());
    if (u.pathname === '/api/auth/telegram') return r.fulfill({ json: { token: 'synthetic-test-token' } });
    if (u.pathname.endsWith('/shown')) return r.fulfill({ json: true });
    if (u.pathname.endsWith('/permissions')) return r.fulfill({ json: { canManage: true, canEdit: true } });
    requests.push({ path: u.pathname, params: Object.fromEntries(u.searchParams) });
    if (u.pathname === '/api/places') return r.fulfill({ json: { list: [{ id: 1, name: 'Зал', placeType: 'Тренажерный зал', address: 'ул. Спортивная, 1', district: 'Ленинский', webSite: 'https://example.com', coordinates: 'https://maps.google.com/?q=51.65,39.2' }], totalPages: 3 } });
    return r.fulfill({ json: { list: [] } });
  });
  const page = await context.newPage(); page.on('pageerror', e => errors.push(e.message));
  const launch = new URLSearchParams({ tgWebAppData: new URLSearchParams({ auth_date: '1806060000', hash: 'a'.repeat(64), user: JSON.stringify({ id: 123, first_name: 'Test' }) }).toString(), tgWebAppVersion: '8.0', tgWebAppPlatform: 'android', tgWebAppThemeParams: '{}' });
  await page.goto(`${base}/#${launch}`); await page.locator('.hero').waitFor();
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    const layout = await page.locator('.hero').evaluate(e => {
      const a = e.querySelector('.hero-title-intro'), b = e.querySelector('.hero-title-accent'), p = e.querySelector('p');
      const x = getComputedStyle(a), y = getComputedStyle(b);
      const ar = a.getBoundingClientRect(), br = b.getBoundingClientRect(), pr = p.getBoundingClientRect(), brand = e.querySelector('.hero-brand').getBoundingClientRect();
      return { same: ['fontFamily', 'fontWeight', 'fontSize', 'color'].every(k => x[k] === y[k]), aligned: Math.abs(ar.bottom - br.top) < 1, brandBetween: brand.top >= br.bottom && brand.bottom <= pr.top };
    });
    assert.ok(layout.same && layout.aligned && layout.brandBetween, JSON.stringify(layout));
  }
  await page.setViewportSize({ width: 390, height: 844 });
  const go = async path => { await page.evaluate(path => { location.hash = path; }, path); };
  const clickRequest = async (label, path, match) => {
    const response = page.waitForResponse(r => new URL(r.url()).pathname === path && match(Object.fromEntries(new URL(r.url()).searchParams)));
    await page.getByRole('button', { name: label, exact: true }).click(); await response;
  };
  const sheet = page.getByRole('dialog', { name: 'Фильтры', exact: true });
  const openFilters = () => page.getByRole('button', { name: /^Фильтры/ }).click();
  await go('/coaches'); await openFilters();
  const glyphs = [];
  for (const sport of SPORT_TYPES) {
    const glyph = sheet.getByRole('button', { name: sport.label, exact: true }).locator('svg');
    assert.equal(await glyph.count(), 1, sport.label);
    glyphs.push(await glyph.innerHTML());
  }
  assert.equal(new Set(glyphs).size, SPORT_TYPES.length, 'Every sport has its own glyph');
  await sheet.getByRole('button', { name: 'Женщина', exact: true }).click();
  await sheet.getByLabel('Возраст: от', { exact: true }).fill('25');
  await sheet.getByLabel('Возраст: до', { exact: true }).fill('40');
  await sheet.getByLabel('Опыт работы: от', { exact: true }).fill('0');
  const ranged = page.waitForResponse(r => new URL(r.url()).searchParams.get('experienceTo') === '10');
  await sheet.getByLabel('Опыт работы: до', { exact: true }).fill('10'); await ranged;
  assert.deepEqual(requests.at(-1).params, { ageFrom: '25', ageTo: '40', sex: 'FEMALE', experienceFrom: '0', experienceTo: '10' });
  await sheet.getByLabel('Возраст: от', { exact: true }).fill('50');
  await sheet.getByRole('alert').waitFor();
  assert.equal(await sheet.getByRole('button', { name: 'Применить', exact: true }).isDisabled(), true);
  await page.waitForTimeout(100);
  assert.equal(requests.some(r => r.params.ageFrom === '50'), false, 'Invalid range is not submitted');
  await sheet.getByLabel('Возраст: от', { exact: true }).fill('25');
  for (const theme of ['light', 'dark']) {
    await page.evaluate(t => { document.documentElement.dataset.theme = t; }, theme);
    await sheet.screenshot({ path: `/tmp/sg59-filters-${theme}.png` });
  }
  await sheet.getByRole('button', { name: 'Применить', exact: true }).click();
  await clickRequest('Опыт от 5 лет', '/api/coaches', p => p.experienceFrom === '5');
  assert.deepEqual(requests.at(-1).params, { ageFrom: '25', ageTo: '40', sex: 'FEMALE', experienceFrom: '5' });
  await clickRequest('Растяжка', '/api/coaches', p => p.sportTypes === 'STRETCHING');
  assert.equal(requests.at(-1).params.experienceFrom, undefined);
  await clickRequest('Все', '/api/coaches', p => !p.sportTypes);
  assert.equal(requests.at(-1).params.ageFrom, '25');
  await openFilters(); await sheet.getByRole('button', { name: 'Сбросить', exact: true }).click();
  assert.equal(await sheet.getByLabel('Возраст: от', { exact: true }).inputValue(), '');
  await sheet.getByRole('button', { name: 'Применить', exact: true }).click();
  await go('/places'); await page.getByText('Зал', { exact: true }).first().waitFor();
  const address = page.locator('.place-address').first();
  assert.equal(await address.innerText(), 'ул. Спортивная, 1\nЛенинский');
  const lines = await address.locator('span').evaluateAll(els => els.map(e => e.getBoundingClientRect().top));
  assert.ok(lines[1] > lines[0]);
  await page.getByRole('button', { name: 'Далее', exact: true }).click();
  await page.getByText('Страница 2 из 3', { exact: true }).waitFor();
  await clickRequest('Залы', '/api/places', p => p.placeType === 'GYM');
  assert.equal(requests.at(-1).params.page, '0');
  await clickRequest('На улице', '/api/places', p => p.outdoor === 'true');
  assert.equal(requests.at(-1).params.placeType, undefined);
  await clickRequest('Бассейны', '/api/places', p => p.placeType === 'SWIMMING_POOL');
  assert.equal(requests.at(-1).params.outdoor, undefined);
  await clickRequest('Все', '/api/places', p => !p.placeType && !p.outdoor);
  for (const width of [320, 390, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    for (const theme of ['light', 'dark']) {
      await page.evaluate(t => { document.documentElement.dataset.theme = t; }, theme);
      const sizes = await page.locator('[data-tour="place-card"] .btn').evaluateAll(buttons => buttons.map(b => { const r = b.getBoundingClientRect(); return [r.width, r.height]; }));
      for (const size of sizes) { assert.ok(Math.abs(size[0] - sizes[0][0]) < 1); assert.equal(size[1], sizes[0][1]); }
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
      await page.waitForTimeout(100);
      await page.screenshot({ path: `/tmp/sg59-places-${theme}-${width}.png`, fullPage: true });
    }
  }
  await page.setViewportSize({ width: 390, height: 844 });
  await go('/joint-trainings');
  await clickRequest('Сегодня', '/api/joint-trainings', p => !!p.date);
  const today = requests.at(-1).params.date;
  await clickRequest('Завтра', '/api/joint-trainings', p => p.date && p.date !== today);
  const tomorrow = requests.at(-1).params.date;
  assert.equal((new Date(tomorrow) - new Date(today)) / 86400000, 1);
  await clickRequest('Все', '/api/joint-trainings', p => !p.date);
  assert.deepEqual(errors, []);
  console.log('PASS: hero typography/spacing, 28 distinct sport glyphs, valid/invalid/open ranges and zero, preserved filters, quick presets and page reset, equal action sizes, both themes at 320–1440px, training dates.');
} finally { await browser.close(); }
