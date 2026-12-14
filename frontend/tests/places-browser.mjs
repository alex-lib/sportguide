// Production UI with synthetic Telegram launch data and mocked API; no real bot calls.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url), 'utf8');
const browser = await chromium.launch({ channel: 'chrome', headless: true });
const places = Array.from({ length: 45 }, (_, i) => ({ id: i + 1, name: `Место ${i + 1}`, address: 'Воронеж', coordinates: `https://maps.google.com/?q=${51.65 + i / 1000},39.2` }));
const requests = [];
const errors = [];
let failMap = false;
let delayPage = false;
const tile = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==', 'base64');
try {
  const ctx = await browser.newContext({ viewport: { width: 390, height: 844 } });
  await ctx.route('https://telegram.org/js/telegram-web-app.js*', r => r.fulfill({ contentType: 'application/javascript', body: sdk }));
  await ctx.route('https://fonts.googleapis.com/**', r => r.fulfill({ contentType: 'text/css', body: '' }));
  await ctx.route('https://*.tile.openstreetmap.org/**', r => r.fulfill({ contentType: 'image/png', body: tile }));
  await ctx.route('https://unpkg.com/**', r => r.fulfill({ contentType: 'image/png', body: tile }));
  await ctx.route('https://api.sportguide.online/**', async r => {
    const u = new URL(r.request().url());
    if (u.pathname === '/api/auth/telegram') return r.fulfill({ json: { token: 'synthetic-test-token' } });
    if (u.pathname.endsWith('/shown')) return r.fulfill({ json: true });
    if (u.pathname === '/api/places') {
      const params = Object.fromEntries(u.searchParams); requests.push(params);
      const page = Number(params.page || 0), size = Number(params.size || 20);
      let selected = params.placeType ? places.slice(0, 8) : places;
      if (params.search === 'ничего') selected = [];
      if (delayPage && params.page === '1') await new Promise(resolve => setTimeout(resolve, 500));
      if (params.page === undefined && failMap) return r.fulfill({ status: 503, json: { error: 'Временная ошибка' } });
      return r.fulfill({ json: params.page === undefined ? { list: selected } : {
        list: selected.slice(page * size, (page + 1) * size), page, size,
        totalElements: selected.length, totalPages: Math.ceil(selected.length / size),
      } });
    }
    if (u.pathname === '/api/events') return r.fulfill({ json: { list: [{ id: 1, name: 'Тренировка', date: '2026-11-24' }], canEdit: false } });
    return r.fulfill({ json: { list: [], canManage: false } });
  });
  const page = await ctx.newPage();
  page.on('pageerror', e => errors.push(e.message));
  const launch = new URLSearchParams({ tgWebAppData: new URLSearchParams({ auth_date: '1806060000', hash: 'a'.repeat(64), user: JSON.stringify({ id: 123, first_name: 'Test' }) }).toString(), tgWebAppVersion: '8.0', tgWebAppPlatform: 'android', tgWebAppThemeParams: JSON.stringify({ bg_color: '#ffffff' }) });
  await page.goto(`${base}/#${launch}`);
  await page.waitForSelector('[data-theme]');
  await page.evaluate(() => { location.hash = '/places'; });
  const cards = page.locator('[data-tour="place-card"]');
  await cards.first().waitFor();
  assert.equal(await cards.count(), 20);
  assert.equal(await page.locator('.page-header .eyebrow').count(), 0);
  assert.equal(requests.every(r => r.page === '0' && r.size === '20'), true);
  await cards.first().getByRole('button', { name: 'На карте', exact: true }).click();
  const chooser = page.getByRole('dialog', { name: 'Выберите карту' });
  const marker = page.locator('.leaflet-marker-icon');
  await marker.waitFor();
  const waitForPlaceCount = n => page.waitForFunction(count =>
    [...document.querySelectorAll('.sport-marker [data-count]')].reduce((sum, pin) => sum + Number(pin.dataset.count), 0) === count, n);
  assert.equal(await marker.count(), 1);
  assert.equal(await marker.getAttribute('title'), places[0].name);
  assert.equal(await chooser.count(), 0);
  await marker.click();
  const popup = page.locator('.leaflet-popup-content');
  await popup.getByRole('button', { name: 'Открыть на другой карте' }).click();
  await chooser.waitFor();
  assert.equal(await chooser.getByRole('link').count(), 3);
  assert.equal(await chooser.getByRole('link', { name: 'Google Maps' }).getAttribute('href'), places[0].coordinates);
  assert.equal(await chooser.getByRole('link', { name: '2ГИС' }).getAttribute('href'), 'https://2gis.ru/geo/39.2,51.65');
  await page.evaluate(() => window.Telegram.WebView.receiveEvent('back_button_pressed'));
  await chooser.waitFor({ state: 'hidden' });
  assert.ok(await popup.isVisible());
  await popup.getByRole('button', { name: 'Открыть карточку' }).click();
  const placeCard = page.getByRole('dialog', { name: 'Карточка места' });
  await placeCard.waitFor();
  assert.equal(await placeCard.getByRole('button', { name: 'На карте', exact: true }).count(), 0);
  assert.equal(await placeCard.locator('.card-actions, .divider').count(), 0);
  await placeCard.getByRole('button', { name: 'Вернуться к карте' }).click();
  await placeCard.waitFor({ state: 'hidden' });
  assert.equal(await chooser.count(), 0);
  assert.ok(await popup.isVisible());
  await page.goBack();
  await page.locator('.map-modal-body').waitFor({ state: 'hidden' });
  assert.ok(requests.every(r => r.page !== undefined), 'A single pin does not need the entire catalog');
  await page.evaluate(() => window.scrollTo(0, 600));
  await page.waitForTimeout(150);
  const toolbar = await page.locator('.filter-toolbar').boundingBox();
  assert.ok(Math.abs(toolbar.y - 8) < 2, 'Filters remain pinned while scrolling');
  await page.getByRole('button', { name: /Фильтры/ }).click();
  await page.getByRole('dialog', { name: 'Фильтры', exact: true }).waitFor();
  await page.keyboard.press('Escape');
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.getByRole('button', { name: 'Далее', exact: true }).click();
  await page.getByText('Место 21', { exact: true }).waitFor();
  assert.equal(await cards.count(), 20);
  await page.getByRole('button', { name: 'Далее', exact: true }).click();
  await page.getByText('Место 41', { exact: true }).waitFor();
  await cards.last().getByRole('button', { name: 'На карте', exact: true }).click();
  assert.equal(await marker.getAttribute('title'), places[44].name);
  await page.evaluate(() => window.Telegram.WebView.receiveEvent('back_button_pressed'));
  await page.locator('.map-modal-body').waitFor({ state: 'hidden' });
  assert.equal(await cards.first().locator('.card-title').innerText(), places[40].name);
  assert.equal(await cards.count(), 5);
  assert.equal(await page.getByRole('button', { name: 'Далее', exact: true }).isDisabled(), true);
  await page.getByRole('button', { name: 'Карта', exact: true }).click();
  await waitForPlaceCount(45);
  assert.ok(await page.locator('.sport-cluster').count() > 0);
  const markerCount = await marker.count();
  // At zoom 14 these points are ~19 px apart, so every second pin fits.
  assert.equal(markerCount, 23);
  assert.equal(requests.at(-1).page, undefined);
  const markerBefore = await page.locator('.leaflet-marker-icon').first().getAttribute('style');
  await page.locator('.leaflet-control-zoom-in').click();
  await page.waitForFunction(before => document.querySelector('.leaflet-marker-icon').getAttribute('style') !== before, markerBefore);
  await page.waitForFunction(n => document.querySelectorAll('.sport-marker').length > n, markerCount);
  await waitForPlaceCount(45);
  assert.equal(await marker.count(), 45, 'At zoom 15 all pins are ~38 px apart and should be separate');
  await page.locator('.leaflet-control-zoom-out').click();
  const zoomButton = await page.locator('.leaflet-bottom.leaflet-right .leaflet-control-zoom-in').boundingBox();
  assert.ok(zoomButton.width >= 44 && zoomButton.height >= 44);
  for (const viewport of [{ width: 390, height: 844 }, { width: 390, height: 600 }, { width: 844, height: 390 }, { width: 1440, height: 900 }]) {
    await page.setViewportSize(viewport);
    await page.waitForTimeout(400);
    const rect = await page.evaluate(() => {
      const body = document.querySelector('.map-modal-body');
      const map = document.querySelector('.map-container');
      const b = body.getBoundingClientRect(), m = map.getBoundingClientRect();
      const css = getComputedStyle(body);
      return { gap: b.bottom - m.bottom, padding: parseFloat(css.paddingBottom), height: m.height, overflow: body.scrollHeight > body.clientHeight, widthOverflow: document.documentElement.scrollWidth > innerWidth };
    });
    assert.ok(Math.abs(rect.gap - rect.padding) < 2, JSON.stringify(rect));
    assert.ok(rect.height > viewport.height * .65, JSON.stringify(rect));
    assert.equal(rect.overflow, false); assert.equal(rect.widthOverflow, false);
  }
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({ path: '/tmp/sportguide-map-expanded.png' });
  assert.equal(await page.getByRole('button', { name: 'Отмена', exact: true }).count(), 0);
  assert.equal(await page.getByRole('button', { name: 'Закрыть карту', exact: true }).count(), 0);
  await page.evaluate(() => window.Telegram.WebView.receiveEvent('back_button_pressed'));

  await page.locator('.map-modal-body').waitFor({ state: 'hidden' });
  assert.equal(new URL(page.url()).hash, '#/places');
  await page.getByRole('button', { name: /Фильтры/ }).click();
  const sheet = page.getByRole('dialog', { name: 'Фильтры', exact: true });
  assert.equal(await page.evaluate(() => document.body.style.overflow), 'hidden');
  await page.keyboard.press('Shift+Tab');
  assert.equal(await sheet.getByRole('button', { name: 'Применить', exact: true }).evaluate(e => e === document.activeElement), true);
  await page.keyboard.press('Escape');
  assert.equal(await sheet.count(), 0);
  assert.equal(await page.getByRole('button', { name: /Фильтры/ }).evaluate(e => e === document.activeElement), true);
  await page.getByRole('button', { name: /Фильтры/ }).click();
  await page.getByRole('button', { name: 'Тренажерный зал', exact: true }).click();
  await page.getByRole('button', { name: 'Применить', exact: true }).click();
  await page.waitForFunction(() => document.querySelectorAll('[data-tour="place-card"]').length === 8);
  assert.equal(requests.at(-1).page, '0'); assert.equal(requests.at(-1).placeType, 'GYM');
  await page.getByRole('button', { name: 'Убрать фильтр: Тип места: Тренажерный зал', exact: true }).click();
  await page.waitForFunction(() => document.querySelectorAll('[data-tour="place-card"]').length === 20);
  assert.equal(requests.at(-1).placeType, undefined);
  await page.getByRole('button', { name: /Фильтры/ }).click();
  await page.getByRole('button', { name: 'Тренажерный зал', exact: true }).click();
  await page.getByRole('button', { name: 'Применить', exact: true }).click();
  await page.waitForFunction(() => document.querySelectorAll('[data-tour="place-card"]').length === 8);
  assert.equal(await page.getByRole('navigation', { name: 'Страницы мест' }).count(), 0);
  failMap = true;
  await page.getByRole('button', { name: 'Карта', exact: true }).click();
  await page.getByRole('alert').waitFor(); failMap = false;
  await page.getByRole('button', { name: 'Повторить', exact: true }).click();
  await waitForPlaceCount(8);
  assert.equal(requests.at(-1).placeType, 'GYM'); assert.equal(requests.at(-1).page, undefined);
  await page.goBack();
  await page.locator('.map-modal-body').waitFor({ state: 'hidden' });
  await page.getByRole('button', { name: 'Развернуть поиск', exact: true }).click();
  await page.getByPlaceholder('Поиск мест').fill('ничего');
  await page.getByText('Мест не найдено', { exact: true }).waitFor();
  await page.getByRole('button', { name: 'Карта', exact: true }).click();
  await page.getByText('По выбранным фильтрам нет мест с координатами.', { exact: true }).waitFor();
  await page.goBack();
  await page.locator('.map-modal-body').waitFor({ state: 'hidden' });
  await page.getByPlaceholder('Поиск мест').fill('');
  await page.getByRole('button', { name: /Фильтры/ }).click();
  await page.getByRole('button', { name: 'Сбросить', exact: true }).click();
  await page.getByRole('button', { name: 'Применить', exact: true }).click();
  await page.getByText('Страница 1 из 3', { exact: true }).waitFor();
  delayPage = true;
  await page.getByRole('button', { name: 'Далее', exact: true }).click();
  await page.getByPlaceholder('Поиск мест').fill('ничего');
  await page.getByText('Мест не найдено', { exact: true }).waitFor();
  await page.waitForTimeout(700);
  assert.equal(await cards.count(), 0);
  // The last place in the catalog is closest; it must appear first even from page one.
  await page.evaluate(() => {
    window.locationRequests = 0;
    window.allowPosition = false;
    window.TelegramWebviewProxy = {
      postEvent(type) {
        const send = (name, data) => setTimeout(() => window.Telegram.WebView.receiveEvent(name, data), 0);
        if (type === 'web_app_check_location') {
          send('location_checked', { available: true, access_requested: true, access_granted: window.allowPosition });
        }
        if (type === 'web_app_request_location') {
          window.locationRequests++;
          send('location_requested', { available: window.allowPosition, latitude: 51.694, longitude: 39.2, horizontal_accuracy: 24 });
        }
      },
    };
    location.hash = '/';
  });
  await page.locator('[data-tour="places-map-btn"]').waitFor({ state: 'hidden' });
  await page.evaluate(() => { location.hash = '/places'; });
  await cards.first().waitFor();
  const near = page.getByRole('button', { name: 'Рядом со мной' });
  assert.equal(await page.evaluate(() => window.locationRequests), 0);
  await near.click();
  await page.getByText(/Нет доступа к геопозиции/).waitFor();
  assert.equal(await near.getAttribute('aria-pressed'), 'false');
  assert.equal(await cards.count(), 20);
  await page.locator('[data-tour="places-map-btn"]').click();
  const locate = page.getByRole('button', { name: 'Моё местоположение' });
  await locate.click();
  await page.locator('.map-location-message').filter({ hasText: /Нет доступа к геопозиции/ }).waitFor();
  await page.locator('.leaflet-control-zoom-in').click();
  await page.evaluate(() => { window.allowPosition = true; });
  await locate.click();
  await page.locator('.user-position').waitFor();
  const pin = await page.locator('.user-position').boundingBox();
  const mapBox = await page.locator('.map-container').boundingBox();
  assert.ok(Math.abs(pin.x + pin.width / 2 - mapBox.x - mapBox.width / 2) <= 2);
  assert.ok(Math.abs(pin.y + pin.height / 2 - mapBox.y - mapBox.height / 2) <= 2);
  await page.goBack();
  await page.locator('.map-modal-body').waitFor({ state: 'hidden' });
  assert.equal(await page.locator('.place-distance').count(), 20);
  await near.click();
  await page.getByText('Страница 1 из 2', { exact: true }).waitFor();
  assert.equal(await cards.first().locator('.card-title').innerText(), 'Место 45');
  const radius = page.getByRole('combobox', { name: 'Радиус поиска' });
  await radius.selectOption('1000');
  await page.waitForFunction(() => document.querySelectorAll('[data-tour="place-card"]').length === 9);
  await page.locator('[data-tour="places-map-btn"]').click();
  await waitForPlaceCount(9);
  await page.goBack();
  await radius.selectOption('Infinity');
  await page.getByText('Страница 1 из 3', { exact: true }).waitFor();
  await page.getByRole('button', { name: 'Далее', exact: true }).click();
  assert.equal(await cards.first().locator('.card-title').innerText(), 'Место 25');
  await near.click();
  await page.getByText('Место 1', { exact: true }).waitFor();
  assert.ok(requests.every(params => Object.keys(params).every(key => ['page', 'size', 'search', 'placeType'].includes(key))));
  await page.evaluate(() => { location.hash = '/events'; });
  await page.getByText('Тренировка', { exact: true }).waitFor();
  assert.equal(await page.locator('.page-header .eyebrow').count(), 0);
  assert.deepEqual(errors, []);
  console.log('PASS: geolocation denial/retry, local distances, nearby filter and pagination, database page requests, last page, filter/search reset, stale responses, all filtered map markers, map retry/empty states, full map height at four sizes, no catalog counters or page errors');
} finally { await browser.close(); }
