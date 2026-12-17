// Production build, synthetic Telegram launch and API fixtures; no production writes.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url), 'utf8');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const description = 'Открытая тренировка для участников с любым уровнем подготовки. '.repeat(5);
const events = [
  { id: 1, name: 'Открытая тренировка по функциональному тренингу', date: '2026-11-29', time: '12:00', placeName: 'HYDRA GYM', address: 'ул. Бакунина, 45А', district: 'Ленинский', description, link: 'https://example.com/event' },
  { id: 2, name: 'Тренировка без ссылки', date: '2027-01-15', time: 'Время уточняется', description, link: '-' },
  { id: 3, name: 'Дата уточняется', date: null, description: 'Короткое описание' },
];
const training = {
  id: 8, title: 'Пробежка', description: 'Встречаемся перед входом', date: '2027-01-05', time: '09:05',
  placeName: 'Парк', district: 'Центральный 🏙', sportType: 'Бег', address: 'ул. Спортивная, 1', phoneNumber: '+79990000000',
};
const errors = [];
let canEdit = false;
const browser = await chromium.launch({ channel: 'chrome', headless: true });
try {
  const ctx = await browser.newContext({ viewport: { width: 390, height: 844 }, timezoneId: 'America/Los_Angeles' });
  await ctx.route('https://telegram.org/js/telegram-web-app.js*', r => r.fulfill({ contentType: 'application/javascript', body: sdk }));
  await ctx.route('https://fonts.googleapis.com/**', r => r.fulfill({ contentType: 'text/css', body: '' }));
  await ctx.route('https://api.sportguide.online/**', r => {
    const url = new URL(r.request().url());
    if (url.pathname === '/api/auth/telegram') return r.fulfill({ json: { token: 'synthetic-test-token' } });
    if (url.pathname.endsWith('/shown')) return r.fulfill({ json: true });
    if (url.pathname === '/api/events/1') {
      if (r.request().method() === 'PUT') return r.fulfill({ json: { ...r.request().postDataJSON(), version: 4 } });
      return r.fulfill({ json: { ...events[0], date: [2026, 11, 29], time: [9, 5, 15], version: 3, district: 'LENINSKYY', coordinates: '51.65, 39.15' } });
    }
    if (url.pathname === '/api/joint-trainings') return r.fulfill({ json: { list: [training] } });
    if (url.pathname === '/api/joint-trainings/8') return r.fulfill({ status: 204 });
    if (url.pathname === '/api/events') return r.fulfill({ json: { list: events } });
    return r.fulfill({ json: { list: [], canEdit } });
  });
  const page = await ctx.newPage();
  page.on('pageerror', e => errors.push(e.message));
  const launch = new URLSearchParams({ tgWebAppData: new URLSearchParams({ auth_date: '1806060000', hash: 'a'.repeat(64), user: JSON.stringify({ id: 123, first_name: 'Test' }) }).toString(), tgWebAppVersion: '8.0', tgWebAppPlatform: 'android', tgWebAppThemeParams: '{}' });
  await page.goto(`${base}/#${launch}`);
  await page.waitForSelector('.tabbar');
  await page.evaluate(() => { location.hash = '/events'; });
  const cards = page.locator('[data-tour="event-card"]');
  await cards.first().waitFor();
  assert.equal(await cards.count(), 3);
  const first = cards.first();
  assert.equal(await first.locator('.event-card-date').innerText(), '29 ноября 2026');
  assert.equal(await first.locator('.date-badge').count(), 0);
  await first.getByText('воскресенье', { exact: true }).waitFor();
  await first.getByText('2026', { exact: true }).waitFor();
  await first.getByText('12:00', { exact: true }).waitFor();
  assert.equal(await first.locator('.event-card-fact dt').allTextContents().then(v => v.join(',')), 'Когда,Где');
  const order = await first.locator('.event-card-when').evaluate(e => {
    const date = e.querySelector('.event-card-date').getBoundingClientRect();
    const weekday = e.querySelector('.event-card-weekday').getBoundingClientRect();
    const time = e.querySelector('.event-card-time').getBoundingClientRect();
    return date.bottom <= weekday.top && weekday.bottom <= time.top;
  });
  assert.equal(order, true, 'Date, weekday, then time as plain lines');
  assert.equal(await first.locator('.event-card-when').evaluate(e => {
    const styles = [...e.querySelectorAll('p')].map(el => getComputedStyle(el));
    return styles.every(s => ['fontFamily', 'fontSize', 'fontWeight', 'color'].every(key => s[key] === styles[2][key]));
  }), true, 'Date and weekday match time typography');
  await first.getByText('ул. Бакунина, 45А', { exact: true }).waitFor();
  await first.getByText('Ленинский', { exact: true }).waitFor();
  const addressLines = await first.locator('.event-card-location p').evaluateAll(els => els.map(e => e.getBoundingClientRect().top));
  assert.ok(addressLines[1] > addressLines[0]);
  const more = first.getByRole('link', { name: 'Подробнее', exact: true });
  assert.equal(await more.locator('svg').count(), 0);
  assert.equal(await more.evaluate(el => getComputedStyle(el).justifyContent), 'center');
  assert.equal(await more.getAttribute('href'), events[0].link);
  assert.equal(await more.getAttribute('target'), '_blank');
  assert.equal(await page.getByRole('link', { name: 'Редактировать событие', exact: true }).count(), 0);
  assert.equal(await cards.nth(1).getByRole('link', { name: 'Подробнее', exact: true }).count(), 0);
  await cards.nth(1).getByText('2027', { exact: true }).waitFor();
  await cards.nth(1).getByText('время уточняется', { exact: true }).waitFor();
  await cards.nth(2).getByText('время уточняется', { exact: true }).waitFor();
  assert.equal(await cards.nth(2).locator('.event-card-date').innerText(), 'Дата уточняется');
  const text = first.locator('.event-card-description-text');
  assert.ok(await text.evaluate(e => e.scrollHeight > e.clientHeight));
  await first.getByText('Развернуть описание', { exact: true }).click();
  assert.equal(await text.innerText(), description.trim());
  assert.ok(await text.evaluate(e => e.clientHeight >= e.scrollHeight));
  await first.getByText('Свернуть описание', { exact: true }).click();
  await cards.nth(1).locator('summary').focus();
  await page.keyboard.press('Enter');
  assert.equal(await cards.nth(1).locator('details').getAttribute('open'), '');
  for (const width of [320, 390, 1440]) {
    await page.setViewportSize({ width, height: 844 });
    for (const theme of ['light', 'dark']) {
      await page.evaluate(theme => { document.documentElement.dataset.theme = theme; window.scrollTo(0, 0); }, theme);
      await page.waitForTimeout(200);
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
      await page.screenshot({ path: `/tmp/sportguide-event-cards-${theme}-${width}.png` });
    }
  }
  await page.setViewportSize({ width: 390, height: 844 });
  canEdit = true;
  await page.reload();
  await page.getByRole('link', { name: 'Редактировать событие', exact: true }).first().waitFor();
  assert.equal(await first.getByRole('link', { name: 'Редактировать событие', exact: true }).getAttribute('href'), '#/events/1/edit');
  await first.getByRole('link', { name: 'Редактировать событие' }).click();
  await page.getByLabel('Адрес').waitFor();
  assert.equal(await page.getByLabel('Координаты').count(), 0);
  const timeInput = page.getByLabel('Время', { exact: true });
  const dateInput = page.getByLabel('Дата', { exact: true });
  assert.equal(await dateInput.inputValue(), '2026-11-29');
  assert.equal(await timeInput.inputValue(), '09:05:15');
  await page.getByLabel('Описание').fill('Изменили только описание');
  const updated = page.waitForRequest(r => r.method() === 'PUT' && r.url().endsWith('/api/events/1'));
  await page.getByRole('button', { name: 'Сохранить изменения' }).click();
  const body = (await updated).postDataJSON();
  assert.equal('coordinates' in body, false);
  assert.equal(body.version, 3);
  assert.equal(body.address, events[0].address);
  await page.getByText('Изменения сохранены').waitFor();
  assert.equal(body.date, '2026-11-29');
  assert.equal(body.time, '09:05:15');
  assert.equal(body.description, 'Изменили только описание');
  assert.equal(await dateInput.inputValue(), body.date);
  assert.equal(await timeInput.inputValue(), body.time);
  await timeInput.fill('');
  assert(await timeInput.evaluate(input => input.validity.valueMissing));

  await page.evaluate(() => { location.hash = '/joint-trainings'; });
  await page.locator('[data-tour="training-edit"]').click();
  const form = page.locator('#jt-form');
  assert.equal(await form.locator('[type="date"]').inputValue(), training.date);
  assert.equal(await form.locator('[type="time"]').inputValue(), training.time);
  assert.equal(await form.locator('select').first().inputValue(), 'RUNNING');
  assert.equal(await form.locator('select').last().inputValue(), 'CENTRALNYY');
  await form.locator('textarea').fill('Сбор у входа в парк');
  const saveTraining = page.waitForRequest(r => r.method() === 'PUT' && r.url().endsWith('/api/joint-trainings/8'));
  await page.getByRole('button', { name: 'Сохранить', exact: true }).click();
  const payload = (await saveTraining).postDataJSON();
  assert.equal(payload.description, 'Сбор у входа в парк');
  assert.equal(payload.date, training.date);
  assert.equal(payload.time, training.time);
  assert.equal(payload.district, 'CENTRALNYY');
  assert.equal(payload.sportType, 'RUNNING');
  assert.deepEqual(errors, []);
  console.log('PASS: event date/weekday/year across timezones, time/location, expandable full description without external link, keyboard, event and training edits preserving date/time, 320/390/1440 layouts in both themes');
} finally { await browser.close(); }
