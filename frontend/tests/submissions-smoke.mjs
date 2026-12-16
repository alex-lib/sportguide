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
  const trainings = [];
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
      if (url.pathname === '/api/joint-trainings' && req.method() === 'POST') {
        trainings.push(req.postDataJSON());
        return route.fulfill({ status: 200, json: {} });
      }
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
  const checkCreationLayout = async () => {
    for (const width of [320, 375, 430, 768, 1440]) {
      await page.setViewportSize({ width, height: 812 });
      const [title, label, input, submit, cancel] = await page.evaluate(() => {
        const form = document.querySelector('.form-fields');
        return [
          document.querySelector('.form-header h1'), form.querySelector('.field label'),
          form.querySelector('input'), ...form.querySelectorAll(':scope > button'),
        ].map(el => el.getBoundingClientRect().toJSON());
      });
      assert.equal(title.left, label.left);
      assert.equal(title.left, input.left);
      assert(title.right <= width && title.bottom < label.top);
      assert.equal(submit.left, title.left);
      assert.equal(cancel.left, title.left);
      assert.equal(submit.width, cancel.width);
      assert(submit.bottom < cancel.top && cancel.right <= width);
    }
    await page.setViewportSize({ width: 375, height: 812 });
  };
  const checkSchedule = async selector => {
    for (const width of [320, 360, 375, 390, 430, 768]) {
      await page.setViewportSize({ width, height: 812 });
      const [field, date, time] = await page.locator(selector).evaluate(form =>
        ['input', 'input[type=date]', 'input[type=time]'].map(css => form.querySelector(css).getBoundingClientRect().toJSON())
      );
      assert(Math.abs(date.width - time.width) < 1, 'Unequal date and time widths');
      assert(date.left >= field.left - 1 && time.right <= field.right + 1 && time.right <= width, 'Schedule overflows form');
      if (width <= 430) {
        assert(Math.abs(field.width - time.width) < 1, 'Schedule should fill the form');
        assert(time.top - date.bottom >= 16, 'No vertical date/time gap');
      } else {
        assert.equal(date.top, time.top, 'Misaligned date and time');
        assert(time.left - date.right >= 16, 'No horizontal date/time gap');
      }
      if (process.env.SMOKE_CAPTURE && selector === '#jt-form' && width === 375) await page.screenshot({path: process.env.SMOKE_CAPTURE});
    }
    await page.setViewportSize({ width: 375, height: 812 });
    console.log('PASS schedule', selector);
  };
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
    await checkSchedule('#jt-form');
    await page.getByRole('heading', { name: 'Совместная тренировка', exact: true }).waitFor();
    await checkCreationLayout();
    const trainingBackground = page.locator('.modal > .app-atmosphere');
    await trainingBackground.waitFor();
    assert.deepEqual(await trainingBackground.boundingBox(), { x: 0, y: 0, ...page.viewportSize() });
    await page.getByRole('button', { name: 'Отмена', exact: true }).click();
    await trainingBackground.waitFor({ state: 'detached' });
    assert.equal(trainings.length, 0);
    await page.locator('button.fab[data-tour="fab-create"]').click();
    const training = page.locator('#jt-form');
    await training.locator('input[type=text]').first().fill('Утренняя пробежка');
    await training.locator('textarea').fill('Лёгкий темп');
    await date.fill('2099-12-30');
    await time.fill('09:30');
    await training.locator('select').first().selectOption({ index: 1 });
    await training.locator('input[type=text]').nth(1).fill('Парк');
    await training.locator('select').last().selectOption('CENTRALNYY');
    await training.locator('input[type=text]').last().fill('Мира, 1');
    await training.locator('input[type=tel]').fill('9991234567');
    await training.getByRole('button', { name: 'Отправить', exact: true }).click();
    await training.waitFor({ state: 'detached' });
    assert.equal(trainings.length, 1);
    assert.equal(trainings[0].title, 'Утренняя пробежка');
    assert.equal(trainings[0].phoneNumber, '+79991234567');
    for (const [i, catalog] of ['coaches', 'places', 'events'].entries()) {
      await openForm(catalog);
      await fill('name', 'Спорт');
      await checkCreationLayout();
      await fill('description', 'Групповые занятия');
      assert.equal(await page.locator('input[type=file]').count(), catalog === 'events' ? 0 : 1);
      assert.equal(await control('coordinates').count(), catalog === 'places' ? 1 : 0);
      const submit = page.getByRole('button', { name: 'Отправить', exact: true });
      assert.equal(await page.locator('.page-header .eyebrow, .submission-form > fieldset > .catalog-hint').count(), 0);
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
          for (const value of ['', ' ', '51.65', '91, 39', '51, 181', '51, 39, 12']) {
            await fill('coordinates', value);
            await submit.click();
            assert.equal(await control('coordinates').evaluate(input => input.validity.valid), false);
            assert.equal(sent.length, i);
          }
          await fill('coordinates', '51.65, 39.15');
        } else {
          await fill('placeName', 'Стадион');
          await checkSchedule('.submission-form');
          await fill('date', '2099-12-30');
          await submit.click();
          assert(await control('time').evaluate(input => input.validity.valueMissing));
          assert.equal(sent.length, i);
          await fill('time', '18:30');
          await checkSchedule('.submission-form');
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
        assert.equal(sent[i].postDataJSON().time, '18:30');
        assert.equal('coordinates' in sent[i].postDataJSON(), false);
      } else {
        const payload = sent[i].postDataBuffer().toString('utf8');
        assert.match(payload, /name="photo"; filename="photo.jpg"/);
        assert.match(payload, /image\/jpeg/);
        const form = await page.evaluate(() => window.submittedForm);
        if (catalog === 'places') assert.equal(form.data.coordinates, '51.65, 39.15');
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
