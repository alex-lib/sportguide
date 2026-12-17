// Verify the browser fallback under the parent iframe's real Permissions Policy.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE || 'playwright');
const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:4175';
const sdk = await readFile(new URL('../node_modules/@twa-dev/sdk/dist/telegram-web-apps.js', import.meta.url), 'utf8');
const browser = await chromium.launch({ channel: 'chrome', headless: true });
try {
  for (const allow of [false, true]) {
    const ctx = await browser.newContext({ permissions: ['geolocation'], geolocation: { latitude: 51.666, longitude: 39.202 } });
    const page = await ctx.newPage();
    const errors = [];
    page.on('pageerror', e => errors.push(e.message));
    const hash = new URLSearchParams({
      tgWebAppData: new URLSearchParams({ auth_date: '1806060000', hash: 'a'.repeat(64), user: JSON.stringify({ id: 123, first_name: 'Test' }) }),
      tgWebAppPlatform: 'webk', tgWebAppVersion: '8.0',
    });
    await ctx.route('https://web.telegram.org/demo', r => r.fulfill({ contentType: 'text/html',
      body: `<iframe width="390" height="740" ${allow ? 'allow="geolocation"' : ''} src="https://sportguide.test/#/places?${hash}"></iframe>` }));
    await ctx.route('https://sportguide.test/**', async r => {
      const url = new URL(r.request().url());
      await r.fulfill({ response: await ctx.request.get(base + url.pathname + url.search) });
    });
    await ctx.route('https://telegram.org/js/telegram-web-app.js*', r => r.fulfill({ contentType: 'application/javascript', body: sdk }));
    await ctx.route('https://fonts.googleapis.com/**', r => r.fulfill({ contentType: 'text/css', body: '' }));
    await ctx.route('https://api.sportguide.online/**', r => {
      const url = new URL(r.request().url());
      assert.ok(!url.href.includes('51.666') && !url.href.includes('39.202'));
      if (url.pathname === '/api/auth/telegram') return r.fulfill({ json: { token: 'test-token' } });
      if (url.pathname.endsWith('/api/assistant')) return r.fulfill({ json: ['disabled'] });
      return r.fulfill({ json: { list: [{ id: 1, name: 'Зал', coordinates: 'https://maps.google.com/?q=51.667,39.202' }], totalPages: 1 } });
    });
    await page.goto('https://web.telegram.org/demo');
    const app = page.frameLocator('iframe');
    const near = app.getByRole('button', { name: 'Рядом со мной' });
    await app.getByText('Зал', { exact: true }).first().waitFor();
    await near.click();
    if (allow) await app.getByText('110 м по прямой').waitFor();
    else await app.getByText(/Геопозиция недоступна/).waitFor();
    assert.equal(await near.getAttribute('aria-pressed'), String(allow));
    assert.equal(await app.locator('[data-testid="place-card"]').count(), 1);
    assert.deepEqual(errors, []);
    await ctx.close();
  }
  console.log('PASS: Telegram Web iframe with geolocation allowed and blocked');
} finally { await browser.close(); }
