// Use a local production build. No request goes to the production API or Telegram.
import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
const { chromium, webkit } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const browser = process.env.SMOKE_WEBKIT ? await webkit.launch({ executablePath: process.env.WEBKIT_PATH }) : await chromium.launch({ channel: 'chrome', headless: true });
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:18481';
const init = new URLSearchParams({
  auth_date: '1805536800', hash: 'a'.repeat(64),
  user: JSON.stringify({ id: 123, username: 'test_coach', first_name: 'Test' }),
});
const hash = new URLSearchParams({ tgWebAppData: init.toString(), tgWebAppVersion: '8.0', tgWebAppPlatform: 'android' });

try {
  const page = await browser.newPage({ viewport: { width: 375, height: 812 } });
  page.setDefaultTimeout(4500);
  // WebKit omits file bytes from request.postDataBuffer(). Read the submitted
  // JSON blob before the browser serializes the multipart body.
  await page.addInitScript(() => {
    const send = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.send = function (body) {
      if (body instanceof FormData) {
        window.submittedForm = body.get('data').text().then(text => ({
          data: JSON.parse(text), photoSize: body.get('photo').size,
        }));
      }
      return send.call(this, body);
    };
  });
  const sent = [];
  const completed = [];
  const tips = {
    'joint-trainings': 'Ищешь компанию для тренировки? Нажми «+», укажи место и время. После проверки другие участники смогут тебе написать.',
    coaches: 'Проводишь тренировки? Нажми «+», заполни анкету тренера и добавь фото. После проверки её увидят в приложении.',
    places: 'Нашёл зал или площадку? Нажми «+», укажи адрес и добавь фото. После проверки место появится в каталоге.',
    events: 'Знаешь о спортивном событии? Нажми «+» и отправь его на проверку. Фото не нужно.',
  };
  page.on('pageerror', error => console.error(error));
  await page.route('**/*', route => {
    const req = route.request();
    const url = new URL(req.url());
    if (url.pathname.startsWith('/api/')) {
      if (url.pathname === '/api/tours/record') {
        completed.push(url.searchParams.get('route'));
        return route.fulfill({ status: 200, body: '' });
      }
      const section = url.pathname.split('/')[3];
      if (url.pathname.startsWith('/api/tours/') && tips[section]) {
        if (url.pathname.endsWith('/shown')) return route.fulfill({ json: completed.includes(section) });
        const steps = [{ target: '[data-tour="fab-create"]', content: tips[section], placement: 'top', isPrimary: true }];
        if (section === 'events') steps.push({ target: '.filter-toolbar', content: 'Фильтры', placement: 'bottom' });
        return route.fulfill({ json: steps });
      }
      if (url.pathname.startsWith('/api/submissions/')) {
        sent.push(req);
        return route.fulfill({ status: 202, json: {} });
      }
      const result = url.pathname.endsWith('/telegram') ? { token: 'test-token' }
        : url.pathname.endsWith('/shown') ? true
        : url.searchParams.has('search') ? { list: [{ id: 17, name: 'Зал', address: 'ул. Мира, 1' }] }
        : { list: [], canManage: false, canEdit: false };
      return route.fulfill({ json: result });
    }
    return url.origin === new URL(base).origin ? route.continue() : route.abort();
  });
  const openForm = async section => {
    await page.evaluate(path => { location.hash = '/' + path; }, section);
    const button = page.locator('button.fab[data-tour="fab-create"]');
    const tip = page.locator('.tour-tooltip');
    await tip.getByText(tips[section]).waitFor();
    await tip.evaluate(el => Promise.all(el.getAnimations().map(anim => anim.finished)));
    const bounds = await tip.boundingBox();
    const fab = await button.boundingBox();
    assert(bounds.x >= 0 && bounds.x + bounds.width <= page.viewportSize().width, 'Tooltip overflows viewport');
    assert(bounds.y >= 0 && bounds.y + bounds.height <= fab.y, 'Tooltip obscures create button');
    if (process.env.TOUR_CAPTURE) await page.screenshot({path: process.env.TOUR_CAPTURE + '/' + section + '.png'});
    if (section === 'events') {
      await tip.getByText('Далее').click();
      await tip.getByText('Фильтры').waitFor();
    }
    const recorded = page.waitForRequest(req => req.method() === 'POST' && req.url().includes('/api/tours/record?route=' + section));
    await tip.locator(section === 'places' ? '.tour-tooltip-close' : '.tour-btn-next').click();
    await recorded;
    await tip.waitFor({state: 'detached'});
    await button.click();
  };
  const control = key => page.locator('[name="' + key + '"]');
  const fill = (key, value) => control(key).fill(value);
  try {
    await page.goto(base + '/#' + hash);
    await page.waitForSelector('.tab-bar, .page, main');
    await openForm('joint-trainings');
    const date = page.locator('#jt-form input[type=date]');
    const time = page.locator('#jt-form input[type=time]');
    await date.fill('2099-12-30');
    await time.fill('18:30');
    await page.locator('#jt-form').evaluate(form => Promise.all(
      form.closest('.modal').getAnimations().map(animation => animation.finished)
    ));
    for (const width of [320, 360, 375, 390, 430, 768]) {
      await page.setViewportSize({ width, height: 812 });
      const [field, a, b] = await page.locator('#jt-form').evaluate(form =>
        ['text', 'date', 'time'].map(type => form.querySelector('input[type=' + type + ']').getBoundingClientRect().toJSON())
      );
      assert(Math.abs(a.width - b.width) < 1, 'Unequal date and time widths');
      assert(b.x + b.width <= field.x + field.width + 1, 'Time overflows form');
      assert(b.x - a.x - a.width >= 11 || b.y - a.y - a.height >= 11, 'No date/time gap');
      if (b.x > a.x) assert.equal(a.y, b.y, 'Misaligned date and time');
      if (process.env.SMOKE_CAPTURE && width === 375) await page.screenshot({path: process.env.SMOKE_CAPTURE});
      console.log('PASS schedule', width, a.width, b.width, a.y === b.y ? 'row' : 'stacked');
    }
    await page.setViewportSize({ width: 375, height: 812 });
    for (const [i, catalog] of ['coaches', 'places', 'events'].entries()) {
      await openForm(catalog);
      await fill('name', 'Спорт');
      await fill('description', 'Групповые занятия');
      assert.equal(await page.locator('input[type=file]').count(), catalog === 'events' ? 0 : 1);
      const submit = page.getByRole('button', { name: 'Отправить на проверку' });
      if (catalog !== 'events') {
        assert(await submit.isDisabled());
        await page.locator('input[type=file]').setInputFiles(fileURLToPath(new URL('../../landing/assets/images/logo.webp', import.meta.url)));
        await page.waitForSelector('.catalog-photo-preview');
      }
      if (catalog === 'coaches') {
        assert.equal(await control('username').inputValue(), '@test_coach');
        await fill('age', '17');
        await control('sex').selectOption('FEMALE');
        await fill('phoneNumber', '+79991234567');
        await fill('yearsOfExperience', '7');
        await fill('education', 'Академия спорта');
        await page.locator('input[value=YOGA]').check();
        await page.locator('input[value=FITNESS]').check();
        await page.getByLabel('Найти зал').fill('Зал');
        await page.locator('.submission-locations button').click();
        await submit.click();
        assert.equal(sent.length, 0);
        await fill('age', '28');
      } else {
        await control('district').selectOption('CENTRALNYY');
        await fill('address', 'ул. Мира, 1');
        if (catalog === 'places') {
          await control('outdoor').selectOption('false');
          await control('placeType').selectOption('GYM');
        } else {
          await fill('placeName', 'Стадион');
          await fill('date', '2099-12-30');
        }
      }
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
      await submit.click();
      await page.getByText('Заявка отправлена').waitFor();
      assert.equal(sent.length, i + 1);
      assert(sent[i].url().endsWith('/api/submissions/' + catalog));
      assert.equal(sent[i].headers().authorization, 'Bearer test-token');
      if (catalog === 'events') {
        assert.match(sent[i].headers()['content-type'], /application\/json/);
        assert.equal(sent[i].postDataJSON().time, null);
      } else {
        const payload = sent[i].postDataBuffer().toString('utf8');
        assert.match(payload, /name="photo"; filename="photo.jpg"/);
        assert.match(payload, /image\/jpeg/);
        const form = await page.evaluate(() => window.submittedForm);
        assert(form.photoSize > 0 && form.photoSize <= 900000);
        if (catalog === 'coaches') {
          assert.deepEqual(form.data.workPlaceIds, [17]);
          assert.deepEqual(form.data.sportTypes, ['FITNESS', 'YOGA']);
        }
      }
      console.log('PASS', catalog);
    }
    assert.deepEqual(completed, Object.keys(tips));
    const shown = page.waitForResponse(r => r.url().endsWith('/api/tours/events/shown'));
    await page.evaluate(() => { location.hash = '/events'; });
    await shown;
    assert.equal(await page.locator('.tour-tooltip').count(), 0);
    console.log('PASS creation tours');
  } catch (error) {
    console.error(await page.locator('body').innerText());
    throw error;
  }
} finally { await browser.close(); }
