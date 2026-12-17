// Production bundle, simulated Telegram SDK launch and isolated API fixtures.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const browser = await chromium.launch({ channel: 'chrome', headless: true });
const page = await browser.newPage({ viewport: { width: 320, height: 780 }, timezoneId: 'Europe/Moscow' });
page.setDefaultTimeout(5000);
const place = {
  id: 9,
  name: 'Тестовый зал',
  address: 'ул. Мира, 1',
  coordinates: 'https://maps.google.com/?q=51.66,39.2',
};
const form = {
  name: 'Моя анкета',
  username: '@profile_test',
  age: 30,
  yearsOfExperience: 6,
  phoneNumber: '+79991234567',
  education: 'Институт',
  sex: 'FEMALE',
  sportTypes: ['YOGA'],
  workPlaceIds: [9],
  otherWorkPlaces: '',
  description: 'Индивидуальные занятия',
};
const coach = { ...form, id: 7, workPlaces: [place], telegramUsername: form.username, photoUrl: 'coaches/7/photo.jpg' };
const original = { data: form, workPlaces: [place], photoUrl: coach.photoUrl, version: 2 };
let failSettingsOnce = true;
let admin = false,
  pending = false,
  own = true;
const requests = [],
  errors = [],
  seen = new Set();
const launch = new URLSearchParams({
  tgWebAppData: new URLSearchParams({
    auth_date: '1806060000',
    hash: 'a'.repeat(64),
    user: JSON.stringify({ id: 123, username: 'profile_test' }),
  }),
  tgWebAppPlatform: 'android',
  tgWebAppVersion: '8.0',
});
const photo = await readFile(new URL('../src/assets/sportguide-logo.webp', import.meta.url));
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url));
page.on('pageerror', (e) => errors.push(e.message));
await page.route('**/*', async (r) => {
  const req = r.request(),
    u = new URL(req.url()),
    path = u.pathname;
  if (u.hostname === 'telegram.org') return r.fulfill({ contentType: 'application/javascript', body: sdk });
  if (u.origin === new URL(base).origin) return r.continue();
  if (u.hostname !== 'api.sportguide.online') return r.abort();
  requests.push(req);
  let json = {};
  if (path.endsWith('/telegram')) json = { token: 'smoke-token' };
  if (path === '/api/assistant') {
    const action = u.searchParams.get('action');
    if (action === 'settings' && failSettingsOnce) {
      failSettingsOnce = false;
      return r.fulfill({ status: 503, json: {} });
    }
    if (action) seen.add(action);
    json = [...seen];
  }
  if (path.endsWith('/permissions')) json = { canManage: admin, canEdit: admin };
  if (path.endsWith('/mine')) json = { coachId: own ? 7 : null, pending };
  if (path.endsWith('/7/edit')) json = original;
  if (path.endsWith('/7/profile')) json = coach;
  if (path.endsWith('/photo')) return r.fulfill({ contentType: 'image/webp', body: photo });
  if (path === '/api/submissions/coaches/7' && req.method() === 'POST') pending = true;
  if (path.endsWith('/reviews'))
    json = pending ? [{ id: 18, coachId: 7, original, workPlaces: [place], data: { ...form, name: 'Изменено' } }] : [];
  if (path.endsWith('/reviews/18') && req.method() === 'POST') pending = false;
  if (path === '/api/coaches') json = { list: [coach, { ...coach, id: 8, name: 'Вторая анкета' }] };
  if (path === '/api/places') json = { list: [place] };
  if (path === '/api/events' || path === '/api/joint-trainings') {
    const batch = Number(u.searchParams.get('page')),
      size = Number(u.searchParams.get('size'));
    const list = Array.from({ length: Math.min(size, 23 - batch * size) }, (_, n) => ({
      id: batch * size + n + 1,
      name: 'Событие ' + (batch * size + n + 1),
      title: 'Старт ' + n,
      date: '2099-12-17',
      time: '19:30',
      sportType: 'Бег',
    }));
    json = { list, totalPages: Math.ceil(23 / size) };
  }
  return r.fulfill({ json });
});
const go = (path) =>
  page.evaluate((route) => {
    location.hash = route;
  }, path);
const tip = (key) => page.locator('.sg-help[data-id="' + key + '"]');
const submit = () => page.locator('form button[type=submit]').click();
try {
  await page.goto(base + '/#' + launch);
  await tip('welcome').locator('.sg-go').click();
  assert.equal(await page.locator('.agenda .row').count(), 2);
  await page.locator('.agenda .row').last().click();
  await page.locator('#event-2').waitFor();
  await page.locator('.catalog-grid>.card').last().scrollIntoViewIfNeeded();
  await page.locator('#event-23').waitFor();
  assert.equal(await page.locator('.event-card').count(), 23);
  await go('/coaches');
  await page.getByLabel('Редактировать свою анкету').waitFor();
  assert.equal(await page.getByLabel('Редактировать свою анкету').count(), 1);
  assert.equal(await page.locator('.fab').count(), 0);
  await page.locator('.coach-mini-open').first().click();
  await tip('edit').locator('.sg-go').click();
  await page.locator('.picked img').waitFor();
  assert.equal(await page.locator('[name=age]').inputValue(), '30');
  assert.equal(await page.locator('[name=workPlaceIds]').inputValue(), '9');
  assert.equal(await page.locator('[name=monthsForSubscriptionToBeCoach]').count(), 0);
  await page.locator('[name=name]').fill('Изменено');
  await submit();
  await tip('sent').locator('.sg-go').click();
  await tip('pending').waitFor();
  const update = requests.find((r) => r.url().endsWith('/api/submissions/coaches/7?version=2'));
  assert.ok(update);
  assert.doesNotMatch(update.postDataBuffer().toString(), /name="photo"/);
  assert.match(update.postDataBuffer().toString(), /Изменено/);
  assert.equal(await page.locator('.coach-profile-name').innerText(), form.name);
  admin = true;
  own = false;
  await go('/coaches');
  await page.locator('.moderation button').click();
  await page.locator('.review-body del').first().waitFor();
  await page.getByRole('button', { name: 'Одобрить' }).click();
  await page.locator('.moderation').waitFor({ state: 'detached' });
  assert.equal(pending, false);
  await page.locator('.fab').click();
  assert.equal(await page.getByLabel('Срок публикации, месяцев').inputValue(), '120');
  assert.equal(await page.locator('[name=otherWorkPlaces]').count(), 0);
  await go('/events');
  await page.locator('.fab').click();
  await page.locator('[name=name]').fill('Тестовый старт');
  for (const [key, value] of Object.entries({
    description: 'Забег',
    date: '2099-12-21',
    time: '20:00',
    placeName: 'Парк',
    address: 'Мира, 1',
  })) {
    await page.locator('[name=' + key + ']').fill(value);
  }
  await page.locator('[name=district]').selectOption('CENTRALNYY');
  await submit();
  await page.locator('.event-card').first().waitFor();
  assert.ok(requests.some((r) => r.method() === 'POST' && r.url().endsWith('/api/events')));
  await page.locator('.event-card').first().getByLabel('Удалить').click();
  await page.getByRole('button', { name: 'Подтвердить удаление' }).click();
  await page.locator('.modal').waitFor({ state: 'hidden' });
  assert.ok(requests.some((r) => r.method() === 'DELETE' && r.url().endsWith('/api/events/1')));
  await page.getByLabel('Настройки', { exact: true }).click();
  await tip('settings').waitFor();
  assert.equal(await page.locator('.settings-page section').count(), 2);
  await page.getByRole('switch').last().waitFor();
  assert.equal(await page.getByRole('switch').count(), 5);
  await tip('settings').locator('.sg-hide').click();
  assert.equal(failSettingsOnce, false);
  assert.equal(seen.has('settings'), false);
  const retry = page.waitForResponse(r => r.url().endsWith('/api/assistant?action=settings') && r.ok());
  await page.reload();
  await retry;
  assert.equal(seen.has('settings'), true);
  assert.equal(await tip('settings').count(), 0);
  await go('/');
  await tip('ai').waitFor();
  assert.equal(await tip('welcome').count(), 0);
  await go('/settings');
  await page.locator('.settings-card').waitFor();
  assert.equal(await page.locator('.sg-help').count(), 0);
  assert.deepEqual(errors, []);
  console.log('PASS dashboard, page 2, owner edits, pending, review, admin event create/delete, one-time tips and retry');
} finally {
  await browser.close();
}
