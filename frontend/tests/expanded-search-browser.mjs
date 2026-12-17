// Production UI and SDK with synthetic launch data and mocked API responses.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url), 'utf8');
const browser = await chromium.launch({ channel: 'chrome', headless: true });
try {
  const context = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const errors = [];
  await context.route('https://telegram.org/js/telegram-web-app.js*', r => r.fulfill({ contentType: 'application/javascript', body: sdk }));
  await context.route('https://fonts.googleapis.com/**', r => r.fulfill({ contentType: 'text/css', body: '' }));
  await context.route('https://api.sportguide.online/**', r => {
    const path = new URL(r.request().url()).pathname;
    if (path === '/api/auth/telegram') return r.fulfill({ json: { token: 'synthetic-test-token' } });
    if (path.endsWith('/api/assistant')) return r.fulfill({ json: ['disabled'] });
    return r.fulfill({ json: { list: [], totalPages: 0, canManage: false, canEdit: false } });
  });
  const page = await context.newPage(); page.on('pageerror', error => errors.push(error.message));
  const launch = new URLSearchParams({ tgWebAppData: new URLSearchParams({ auth_date: '1806060000', hash: 'a'.repeat(64), user: JSON.stringify({ id: 123, first_name: 'Test' }) }).toString(), tgWebAppVersion: '8.0', tgWebAppPlatform: 'android', tgWebAppThemeParams: '{}' });
  await page.goto(`${base}/#${launch}`); await page.locator('.hero').waitFor();
  for (const [route, placeholder, quick, key] of [
    ['events', 'Поиск событий', 'Сегодня', 'date'],
    ['places', 'Поиск мест', 'Залы', 'placeType'],
    ['joint-trainings', 'Поиск тренировок', 'Сегодня', 'date'],
    ['coaches', 'Поиск тренеров', 'Фитнес', 'sportTypes'],
  ]) {
    await page.evaluate(path => { location.hash = `/${path}`; }, route);
    const toolbar = page.locator('.filter-toolbar');
    const responseWith = match => page.waitForResponse(r => new URL(r.url()).pathname === `/api/${route}` && match(new URL(r.url()).searchParams));
    const initial = responseWith(params => !!params.get(key));
    await toolbar.getByRole('button', { name: quick, exact: true }).click(); await initial;
    await page.getByRole('button', { name: 'Развернуть поиск', exact: true }).click();
    const input = page.getByRole('searchbox', { name: placeholder, exact: true });
    assert.equal(await input.evaluate(e => e === document.activeElement), true);
    assert.equal(await toolbar.locator('.chip-rail').count(), 0);
    const searched = responseWith(params => params.get('search') === 'парк' && !!params.get(key));
    await input.fill('парк'); await searched;
    await toolbar.getByRole('button', { name: /^Фильтры/ }).click();
    const sheet = page.getByRole('dialog', { name: 'Фильтры', exact: true });
    await sheet.getByRole('button', { name: 'Применить', exact: true }).click();
    assert.equal(await input.inputValue(), 'парк');
    await page.getByRole('button', { name: 'Свернуть поиск', exact: true }).click();
    await page.waitForFunction(() => document.activeElement?.getAttribute('aria-label') === 'Развернуть поиск');
    assert.equal(await input.count(), 0);
    assert.equal(await toolbar.getByRole('button', { name: quick, exact: true }).getAttribute('aria-pressed'), 'true');
    await page.getByRole('button', { name: 'Убрать поиск: парк', exact: true }).waitFor();
    await page.getByRole('button', { name: 'Развернуть поиск', exact: true }).click();
    assert.equal(await input.inputValue(), 'парк');
    const cleared = responseWith(params => !params.has('search') && !!params.get(key));
    await page.getByRole('button', { name: 'Очистить поиск', exact: true }).click(); await cleared;
    assert.equal(await input.inputValue(), '');
    await input.fill('длинный поисковый запрос');
    for (const width of [320, 390, 1440]) {
      await page.setViewportSize({ width, height: 844 });
      for (const theme of ['light', 'dark']) {
        await page.evaluate(t => { document.documentElement.dataset.theme = t; }, theme);
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
        const boxes = await toolbar.evaluate(e => { const input = e.querySelector('input').getBoundingClientRect(); const panel = e.getBoundingClientRect(); return { fits: input.left >= panel.left && input.right <= panel.right, width: input.width }; });
        assert.ok(boxes.fits && boxes.width >= 60, `${route} ${width}: ${JSON.stringify(boxes)}`);
        if (width === 390) { await page.waitForTimeout(100); await page.screenshot({ path: `/tmp/sg59-expanded-${route}-${theme}.png` }); }
      }
    }
    await page.setViewportSize({ width: 390, height: 844 });
    await input.focus(); await page.keyboard.press('Escape');
    await page.getByRole('button', { name: 'Убрать поиск: длинный поисковый запрос', exact: true }).click();
    assert.equal(await toolbar.getByRole('button', { name: quick, exact: true }).getAttribute('aria-pressed'), 'true');
  }
  assert.deepEqual(errors, []);
  console.log('PASS: expanded search across events/places/trainings/coaches; query + quick filters; sheet access, collapse/reopen/Escape/focus, independent clear, both themes and 320–1440px.');
} finally { await browser.close(); }
